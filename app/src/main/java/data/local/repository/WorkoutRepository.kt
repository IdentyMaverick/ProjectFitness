package com.grozzbear.projectfitness.data.local.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.grozzbear.projectfitness.data.local.dao.ExerciseCatalogDao
import com.grozzbear.projectfitness.data.local.dao.WorkoutDao
import data.local.util.LeaderboardQuery
import data.remote.FirebaseWriteAccess
import data.remote.FirestorePaths
import data.remote.LeaderboardEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/**
 * Single entry point for workout data.
 *
 * Domain split (Room tables stay separate; do not merge them):
 * - [templates] planned workouts (`workout` / `exercise` / `exercise_set`)
 * - [sessions] logged sessions (`workout_history` / `exercise_logs` / `set_logs`)
 * - [catalog] exercise catalog (`exercise_catalog`)
 */
class WorkoutRepository(
    dao: WorkoutDao,
    catalogdao: ExerciseCatalogDao,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    private val fs = WorkoutFirestore(firestore)

    val templates = TemplateWorkoutStore(dao, catalogdao, firestore, fs)
    val sessions = SessionWorkoutStore(dao, firestore, fs)
    val catalog = CatalogStore(dao, catalogdao, firestore)

    suspend fun updateLeaderboard(entry: LeaderboardEntry): Boolean {
        val signedInUid =
            FirebaseWriteAccess.signedInUid(FirebaseAuth.getInstance().currentUser?.uid)
                ?: return false
        if (!FirebaseWriteAccess.canWriteOwnLeaderboard(signedInUid, entry.userId)) {
            return false
        }
        val docId = FirebaseWriteAccess.leaderboardDocumentId(signedInUid, entry.exerciseName)
        return try {
            val document =
                firestore
                    .collection(FirestorePaths.LEADERBOARD)
                    .document(docId)
                    .get()
                    .await()
            val payload =
                FirebaseWriteAccess.autoLeaderboardPayload(
                    signedInUid = signedInUid,
                    exerciseName = entry.exerciseName,
                    weight = entry.weight,
                    userName = entry.userName,
                    existingWeight =
                        if (document.exists()) document.getDouble("weight") ?: 0.0 else null,
                    existingProofUrl =
                        if (document.exists()) document.getString("proofUrl") else null,
                    existingStatus =
                        if (document.exists()) document.getString("verificationStatus") else null,
                ) ?: return false
            firestore
                .collection(FirestorePaths.LEADERBOARD)
                .document(docId)
                .set(payload, SetOptions.merge())
                .await()
            true
        } catch (e: Exception) {
            Log.e("PR_Check", "Hata: ${e.message}")
            false
        }
    }

    fun getLeaderboard(
        exerciseName: String,
        verifiedOnly: Boolean = false,
    ): Flow<List<LeaderboardEntry>> = kotlinx.coroutines.flow.flow {
        val plan = LeaderboardQuery.plan(exerciseName, verifiedOnly)
        try {
            emit(queryLeaderboard(plan, orderAndLimit = true))
        } catch (e: Exception) {
            if (plan.verifiedOnly) {
                try {
                    emit(queryLeaderboard(plan, orderAndLimit = false))
                    return@flow
                } catch (fallback: Exception) {
                    Log.e("LeaderboardError", "Veri çekme hatası: ${fallback.message}")
                }
            } else {
                Log.e("LeaderboardError", "Veri çekme hatası: ${e.message}")
            }
            emit(emptyList())
        }
    }

    private suspend fun queryLeaderboard(
        plan: LeaderboardQuery.Plan,
        orderAndLimit: Boolean,
    ): List<LeaderboardEntry> {
        var query =
            firestore
                .collection(FirestorePaths.LEADERBOARD)
                .whereEqualTo("exerciseName", plan.exerciseName)
        plan.verificationStatusEquals?.let { status ->
            query = query.whereEqualTo("verificationStatus", status)
        }
        val snapshot =
            if (orderAndLimit) {
                query
                    .orderBy(
                        "weight",
                        com.google.firebase.firestore.Query.Direction.DESCENDING,
                    ).limit(plan.pageSize.toLong())
                    .get()
                    .await()
            } else {
                query.get().await()
            }
        val entries = snapshot.toObjects(LeaderboardEntry::class.java)
        return if (orderAndLimit) {
            entries
        } else {
            entries.sortedByDescending { it.weight }.take(plan.pageSize)
        }
    }
}
