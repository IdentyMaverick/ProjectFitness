package com.grozzbear.projectfitness.data.local.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.grozzbear.projectfitness.data.local.dao.WorkoutDao
import data.local.entity.ExerciseLogEntity
import data.local.entity.ExerciseLogWithSets
import data.local.entity.SetLogEntity
import data.local.entity.WorkoutHistoryEntity
import data.local.entity.WorkoutHistoryFull
import data.local.util.LiftedVolume
import data.local.util.WorkoutHistoryFirestoreMapping
import data.local.util.WorkoutHistorySync
import data.local.util.WorkoutHistoryVisibility
import data.remote.FirebaseWriteAccess
import data.remote.FirestorePaths
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Completed / in-progress sessions: Room tables `workout_history`, `exercise_logs`,
 * `set_logs` and Firestore `googlecloudusers/{uid}/googlecloudworkouts/{sessionId}`.
 *
 * Write rule: persist Room first. Cloud history is written via
 * [saveWorkoutHistoryToFirebase] after the session finishes, and again after
 * a finished session is edited. Deletes remove the signed-in user's cloud copy.
 */
class SessionWorkoutStore internal constructor(
    private val dao: WorkoutDao,
    private val firestore: FirebaseFirestore,
    private val fs: WorkoutFirestore,
) {
    fun observeHistoricalWorkouts(uid: String): Flow<List<WorkoutHistoryFull>> {
        if (uid.isBlank()) return flowOf(emptyList())
        return dao.observeCompletedWorkoutHistoryForUser(uid)
    }

    fun observeHistoricalWorkoutExercise(sessionId: String) = dao.observeWorkoutHistoryExerciseList(sessionId)

    fun observeWorkoutHistoryFull(sessionId: String) =
        dao.observeWorkoutHistoryFull(sessionId).map { it.sortedByExerciseOrder() }

    fun observeWorkoutHistoryOther(uid: String): Flow<List<WorkoutHistoryFull>> = dao.observeWorkoutHistoryOther(uid)

    suspend fun fetchOtherUserWorkoutDetails(userId: String, sessionId: String): WorkoutHistoryFull? {
        return withContext(Dispatchers.IO) {
            try {
                val workoutRef = fs.historyRef(userId, sessionId)

                val historyDoc = workoutRef.get().await()
                val mappedHistory =
                    historyDoc.toObject(WorkoutHistoryEntity::class.java) ?: return@withContext null
                val history =
                    WorkoutHistoryFirestoreMapping.withCompletedFlag(mappedHistory, historyDoc.data)

                val exercisesSnap = workoutRef.collection(FirestorePaths.EXERCISES).get().await()
                val exerciseList =
                    exercisesSnap
                        .map { exDoc ->
                            val exLog = exDoc.toObject(ExerciseLogEntity::class.java)
                            val setsSnap = fs.loadSetDocuments(exDoc.reference)
                            val sets =
                                setsSnap
                                    .toObjects(SetLogEntity::class.java)
                                    .sortedBy { it.setIndex }
                            ExerciseLogWithSets(exLog, sets)
                        }.sortedBy { it.exerciseLog.setOrder }

                WorkoutHistoryFull(history, exerciseList)
            } catch (e: Exception) {
                Log.e("FetchDetails", "Hata: ${e.message}")
                null
            }
        }
    }

    suspend fun startHistoricalWorkout(workoutName: String, workoutId: String): String {
        val newSessionId = UUID.randomUUID().toString()
        val ownerUid =
            FirebaseAuth
                .getInstance()
                .currentUser
                ?.uid
                ?.takeIf { it.isNotBlank() }
        dao.insertHistoricalWorkout(
            WorkoutHistoryEntity(
                sessionId = newSessionId,
                workoutId = workoutId,
                workoutName = workoutName,
                dateTimestamp = System.currentTimeMillis(),
                totalDuration = 0,
                syncState = false,
                isCompleted = false,
                ownerUid = ownerUid,
            ),
        )
        return newSessionId
    }

    suspend fun clearLocalHistoryForLogout(uid: String) {
        withContext(Dispatchers.IO) {
            if (uid.isNotBlank()) {
                dao.deleteWorkoutHistoryForUser(uid)
            }
            dao.deleteUnownedWorkoutHistory()
        }
    }

    suspend fun deleteHistoricalWorkoutById(sessionId: String) {
        val existing = dao.getWorkoutByIdDirect(sessionId)
        val signedInUid = signedInUid()
        val ownsLocalSession =
            existing == null ||
                (
                    signedInUid != null &&
                        WorkoutHistoryVisibility.canClaimLocalSession(existing.ownerUid, signedInUid)
                    )
        if (signedInUid != null && ownsLocalSession) {
            val cloudDeleted = deleteWorkoutHistoryFromFirebase(signedInUid, sessionId)
            if (!cloudDeleted && existing?.isCompleted == true) {
                return
            }
        }
        dao.deleteHistoricalWorkoutById(sessionId)
    }

    suspend fun addExerciseLog(
        sessionId: String,
        exerciseName: String,
        bodyPart: String,
        secondaryMuscles: List<String>,
        setOrder: Int = 0,
    ): Long = dao.insertHistoricalExercise(
        ExerciseLogEntity(
            sessionOwnerId = sessionId,
            exerciseName = exerciseName,
            weight = 0.0,
            reps = 0,
            setOrder = setOrder,
            log = "",
            imageUrl = "",
            bodyPart = bodyPart,
            secondaryMuscles = secondaryMuscles,
        ),
    )

    suspend fun updateExerciseLogOrder(logId: Long, setOrder: Int) {
        dao.updateExerciseLogOrder(logId, setOrder)
    }

    suspend fun addSetLog(
        logOwnerId: Long,
        setId: Long,
        reps: Int,
        weight: Float,
        setIndex: Int,
        clicked: Boolean = false,
    ): Long = dao.insertHistoricalSet(
        SetLogEntity(
            logOwnerId = logOwnerId,
            reps = reps,
            weight = weight,
            log = "",
            setIndex = setIndex,
            setId = setId,
            clicked = clicked,
        ),
    )

    suspend fun deleteHistoricalSet(setLog: SetLogEntity): Int = dao.deleteHistoricalSet(setLog)

    suspend fun finishWorkout(sessionId: String, dateTimestamp: Long, duration: Long, isCompleted: Boolean) {
        dao.completeWorkout(sessionId, dateTimestamp, duration, false, isCompleted)
    }

    suspend fun markHistoryUnsynced(sessionId: String) {
        if (sessionId.isBlank()) return
        dao.updateWorkoutHistorySyncState(sessionId, false)
    }

    suspend fun observeHistoricalExercise(exerciseId: String) = dao.observeHistoricalExercise(exerciseId)

    suspend fun updateExerciseNote(logId: Long, log: String) {
        dao.updateExerciseNote(logId, log)
    }

    suspend fun updateSetNote(log: String, logOwnerId: Long, setIndex: Int) {
        dao.updateSetNote(log, logOwnerId, setIndex)
    }

    suspend fun updateSetLogClick(isClicked: Boolean, setId: Long) {
        dao.updateSetLogClick(isClicked, setId)
    }

    suspend fun deleteMultipleSets(setId: List<Long>) {
        dao.deleteMultipleSets(setId)
    }

    suspend fun syncFinishedSessionToCloud(sessionId: String): Boolean {
        val userId = signedInUid() ?: return false
        return saveWorkoutHistoryToFirebase(userId, sessionId)
    }

    suspend fun saveWorkoutHistoryToFirebase(userId: String, sessionId: String): Boolean {
        if (!FirebaseWriteAccess.canWriteOwnHistory(signedInUid(), userId) || sessionId.isBlank()) {
            return false
        }
        return withContext(Dispatchers.IO) {
            try {
                val historyFull = dao.observeWorkoutHistory(sessionId)
                val localHistory = historyFull.workoutHistory
                if (!localHistory.isCompleted) return@withContext false
                if (!WorkoutHistoryVisibility.canClaimLocalSession(localHistory.ownerUid, userId)) {
                    return@withContext false
                }

                val historyToUpload =
                    localHistory.copy(
                        ownerUid = userId,
                        isCompleted = true,
                    )
                val workoutRef = fs.historyRef(userId, sessionId)
                val localLogIds =
                    historyFull.exerciseWithSets
                        .map { it.exerciseLog.logId.toString() }
                        .toSet()
                val remoteExercises = workoutRef.collection(FirestorePaths.EXERCISES).get().await()

                val batch = firestore.batch()
                batch.set(workoutRef, historyToUpload)

                for (exerciseDoc in remoteExercises) {
                    if (exerciseDoc.id !in localLogIds) {
                        fs.deleteSetDocuments(exerciseDoc.reference, batch)
                        batch.delete(exerciseDoc.reference)
                    }
                }

                historyFull.exerciseWithSets.forEach { exerciseWith ->
                    val exerciseLog = exerciseWith.exerciseLog
                    val exerciseRef =
                        workoutRef
                            .collection(FirestorePaths.EXERCISES)
                            .document(exerciseLog.logId.toString())

                    batch.set(exerciseRef, exerciseLog)

                    val localSetIds =
                        exerciseWith.setLogs
                            .map { it.setId.toString() }
                            .toSet()
                    val remoteSets = fs.loadSetDocuments(exerciseRef)
                    for (setDoc in remoteSets) {
                        if (setDoc.id !in localSetIds) {
                            batch.delete(setDoc.reference)
                        }
                    }

                    exerciseWith.setLogs.sortedBy { it.setIndex }.forEach { setLog ->
                        val setRef =
                            exerciseRef
                                .collection(FirestorePaths.SETS)
                                .document(setLog.setId.toString())
                        batch.set(setRef, setLog)
                    }

                    val legacySets =
                        exerciseRef.collection(FirestorePaths.SETS_LEGACY).get().await()
                    for (legacyDoc in legacySets) {
                        batch.delete(legacyDoc.reference)
                    }
                }

                batch.commit().await()
                if (localHistory.ownerUid != userId) {
                    dao.claimWorkoutHistoryForUser(sessionId, userId)
                }
                dao.updateWorkoutHistorySyncState(sessionId, true)
                true
            } catch (e: Exception) {
                Log.e("FirebaseError", "Hata: ${e.localizedMessage}")
                false
            }
        }
    }

    suspend fun deleteWorkoutHistoryFromFirebase(userId: String, sessionId: String): Boolean {
        if (!FirebaseWriteAccess.canWriteOwnHistory(signedInUid(), userId) || sessionId.isBlank()) {
            return false
        }
        return withContext(Dispatchers.IO) {
            try {
                val workoutRef = fs.historyRef(userId, sessionId)
                val batch = firestore.batch()
                val exerciseSnapshot = workoutRef.collection(FirestorePaths.EXERCISES).get().await()
                for (exerciseDoc in exerciseSnapshot) {
                    fs.deleteSetDocuments(exerciseDoc.reference, batch)
                    batch.delete(exerciseDoc.reference)
                }
                batch.delete(workoutRef)
                batch.commit().await()
                true
            } catch (e: Exception) {
                Log.e("FirebaseError", "History delete failed: ${e.localizedMessage}")
                false
            }
        }
    }

    /**
     * Downloads the signed-in user's cloud history. Missing sessions are inserted.
     * Synced local sessions are replaced from the cloud copy, including exercises
     * and sets. Unsynced completed local sessions are uploaded again.
     * An incomplete local row is updated when the cloud copy is completed.
     */
    suspend fun syncHistoryFromCloud(userId: String) {
        if (!FirebaseWriteAccess.canWriteOwnHistory(signedInUid(), userId)) return
        withContext(Dispatchers.IO) {
            val snapshot = fs.historyCol(userId).get().await()
            val remoteSessionIds = mutableSetOf<String>()

            for (document in snapshot) {
                val mappedWorkout = document.toObject(WorkoutHistoryEntity::class.java) ?: continue
                val workout =
                    WorkoutHistoryFirestoreMapping.withCompletedFlag(mappedWorkout, document.data)
                val sessionId = workout.sessionId.ifBlank { document.id }
                remoteSessionIds.add(sessionId)
                val existing = dao.getWorkoutByIdDirect(sessionId)
                when (
                    WorkoutHistorySync.downloadAction(
                        existing,
                        userId,
                        cloudCompleted = workout.isCompleted,
                    )
                ) {
                    WorkoutHistorySync.DownloadAction.INSERT,
                    WorkoutHistorySync.DownloadAction.REFRESH_FROM_CLOUD,
                    -> {
                        val fullData = fetchOtherUserWorkoutDetails(userId, document.id) ?: continue
                        val restored =
                            fullData.copy(
                                workoutHistory =
                                    fullData.workoutHistory.copy(
                                        sessionId = sessionId,
                                        ownerUid = userId,
                                        isCompleted = workout.isCompleted,
                                        totalDuration = workout.totalDuration,
                                        dateTimestamp = workout.dateTimestamp,
                                        syncState = true,
                                    ),
                            )
                        if (existing == null) {
                            restoreHistorySession(restored, userId)
                        } else {
                            replaceLocalHistoryFromCloud(restored, userId)
                        }
                    }
                    WorkoutHistorySync.DownloadAction.RETRY_LOCAL_UPLOAD -> {
                        saveWorkoutHistoryToFirebase(userId, sessionId)
                    }
                    WorkoutHistorySync.DownloadAction.KEEP_LOCAL,
                    WorkoutHistorySync.DownloadAction.SKIP,
                    -> Unit
                }
            }

            dao.getCompletedWorkoutHistoryForUser(userId).forEach { local ->
                when {
                    WorkoutHistorySync.shouldRetryUploadWhenMissingFromCloud(
                        local,
                        remoteSessionIds,
                        userId,
                    ) -> saveWorkoutHistoryToFirebase(userId, local.sessionId)
                    WorkoutHistorySync.shouldRemoveSyncedLocalMissingFromCloud(
                        local,
                        remoteSessionIds,
                        userId,
                    ) -> dao.deleteHistoricalWorkoutById(local.sessionId)
                }
            }
        }
    }

    fun observeUserWorkoutHistory(nickname: String): Flow<List<WorkoutHistoryEntity>> = callbackFlow {
        if (nickname.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        var workoutsListener: ListenerRegistration? = null
        val userQuery =
            firestore
                .collection(FirestorePaths.USERS)
                .whereEqualTo("nickname", nickname)

        val userListener =
            userQuery.addSnapshotListener { userSnapshot, userError ->
                if (userError != null) {
                    Log.e("Firebase", "Kullanıcı sorgulama hatası: ${userError.message}")
                    close(userError)
                    return@addSnapshotListener
                }

                workoutsListener?.remove()
                workoutsListener = null

                val userId = userSnapshot?.documents?.firstOrNull()?.id
                if (userId != null) {
                    workoutsListener =
                        fs
                            .historyCol(userId)
                            .orderBy("dateTimestamp", Query.Direction.DESCENDING)
                            .addSnapshotListener { workoutSnapshot, workoutError ->
                                if (workoutError != null) {
                                    Log.e("Firebase", "Antrenman çekme hatası: ${workoutError.message}")
                                    return@addSnapshotListener
                                }
                                val history =
                                    workoutSnapshot?.toObjects(WorkoutHistoryEntity::class.java)
                                        ?: emptyList()
                                trySend(history)
                            }
                } else {
                    trySend(emptyList())
                }
            }

        awaitClose {
            workoutsListener?.remove()
            userListener.remove()
        }
    }

    suspend fun getUserTotalWorkoutNumber(userId: String): Long = try {
        val query = fs.historyCol(userId).count()
        val snapshot = query.get(AggregateSource.SERVER).await()
        snapshot.count
    } catch (e: Exception) {
        0L
    }

    suspend fun getTotalLiftedWeight(userId: String): Long {
        var totalWeight = 0.0

        try {
            val workoutsSnapshot = fs.historyCol(userId).get().await()

            for (workoutDoc in workoutsSnapshot.documents) {
                val exercisesSnapshot =
                    workoutDoc.reference
                        .collection(FirestorePaths.EXERCISES)
                        .get()
                        .await()

                for (exerciseDoc in exercisesSnapshot.documents) {
                    val setSnapshot = fs.loadSetDocuments(exerciseDoc.reference)

                    for (setDoc in setSnapshot.documents) {
                        totalWeight =
                            LiftedVolume.addSet(
                                totalWeight,
                                setDoc.get("weight") as? Number,
                                setDoc.get("reps") as? Number,
                            )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("FirebaseStats", "Ağırlık hesaplanırken hata oluştu: ${e.message}")
        }

        return totalWeight.toLong()
    }

    suspend fun getTotalSpentTime(userId: String): Long = try {
        val querySnapshot = fs.historyCol(userId).get().await()
        querySnapshot.documents.sumOf { document ->
            val seconds = document.getLong("totalDuration") ?: 0L
            seconds / 60
        }
    } catch (e: Exception) {
        Log.e("FirebaseStats", "Dakika hesaplama hatası: ${e.message}")
        0L
    }

    suspend fun checkWorkoutExists(sessionId: String): WorkoutHistoryEntity? = dao.getWorkoutByIdDirect(sessionId)

    suspend fun insertFullHistory(historyFull: WorkoutHistoryFull, ownerUid: String? = null) {
        withContext(Dispatchers.IO) {
            val history =
                if (!ownerUid.isNullOrBlank()) {
                    historyFull.workoutHistory.copy(ownerUid = ownerUid)
                } else {
                    historyFull.workoutHistory
                }
            dao.insertHistoricalWorkout(history.copy(syncState = history.syncState || !ownerUid.isNullOrBlank()))

            historyFull.exerciseWithSets.forEach { exerciseWith ->
                val newLogId = dao.insertHistoricalExercise(exerciseWith.exerciseLog)

                exerciseWith.setLogs.forEach { setLog ->
                    dao.insertHistoricalSet(setLog.copy(logOwnerId = newLogId))
                }
            }
        }
    }

    /**
     * Inserts a cloud session for [ownerUid], or claims a leftover local row with the
     * same sessionId when it is unowned or already belongs to this user.
     */
    suspend fun restoreHistorySession(historyFull: WorkoutHistoryFull, ownerUid: String) {
        if (ownerUid.isBlank()) return
        withContext(Dispatchers.IO) {
            val sessionId = historyFull.workoutHistory.sessionId
            val existing = dao.getWorkoutByIdDirect(sessionId)
            if (existing == null) {
                insertFullHistory(historyFull, ownerUid)
            } else {
                claimLocalHistorySession(
                    sessionId = sessionId,
                    ownerUid = ownerUid,
                    cloudHistory = historyFull.workoutHistory,
                )
            }
        }
    }

    suspend fun claimLocalHistorySession(
        sessionId: String,
        ownerUid: String,
        cloudHistory: WorkoutHistoryEntity? = null,
    ) {
        if (sessionId.isBlank() || ownerUid.isBlank()) return
        withContext(Dispatchers.IO) {
            val existing = dao.getWorkoutByIdDirect(sessionId) ?: return@withContext
            if (!WorkoutHistoryVisibility.canClaimLocalSession(existing.ownerUid, ownerUid)) {
                return@withContext
            }
            if (cloudHistory != null) {
                dao.claimAndRefreshWorkoutHistoryForUser(
                    sessionId = sessionId,
                    uid = ownerUid,
                    isCompleted = cloudHistory.isCompleted,
                    duration = cloudHistory.totalDuration,
                    dateTimestamp = cloudHistory.dateTimestamp,
                )
            } else {
                dao.claimWorkoutHistoryForUser(sessionId, ownerUid)
            }
        }
    }

    suspend fun replaceLocalHistoryFromCloud(historyFull: WorkoutHistoryFull, ownerUid: String) {
        if (ownerUid.isBlank()) return
        withContext(Dispatchers.IO) {
            val sessionId = historyFull.workoutHistory.sessionId
            val existing = dao.getWorkoutByIdDirect(sessionId) ?: return@withContext
            if (!WorkoutHistoryVisibility.canClaimLocalSession(existing.ownerUid, ownerUid)) {
                return@withContext
            }
            val exercises =
                historyFull.exerciseWithSets.map { exerciseWith ->
                    exerciseWith.exerciseLog.copy(sessionOwnerId = sessionId)
                }
            val setsByLogId =
                historyFull.exerciseWithSets.associate { exerciseWith ->
                    exerciseWith.exerciseLog.logId to exerciseWith.setLogs
                }
            dao.replaceHistorySessionGraph(
                history =
                    historyFull.workoutHistory.copy(
                        ownerUid = ownerUid,
                        syncState = true,
                    ),
                exercises = exercises,
                setsByLogId = setsByLogId,
            )
        }
    }

    suspend fun updateSessionDuration(sessionId: String, duration: Long) {
        dao.updateSessionDuration(sessionId, duration)
        markHistoryUnsynced(sessionId)
    }

    private fun signedInUid(): String? =
        FirebaseWriteAccess.signedInUid(FirebaseAuth.getInstance().currentUser?.uid)

    private fun WorkoutHistoryFull.sortedByExerciseOrder() = copy(
        exerciseWithSets = exerciseWithSets.sortedBy { it.exerciseLog.setOrder },
    )
}
