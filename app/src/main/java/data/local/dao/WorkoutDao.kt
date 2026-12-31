package com.grozzbear.projectfitness.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.grozzbear.projectfitness.data.local.entity.SetEntity
import com.grozzbear.projectfitness.data.local.entity.WorkoutEntity
import com.grozzbear.projectfitness.data.local.entity.WorkoutExerciseEntity
import com.grozzbear.projectfitness.data.local.entity.WorkoutFull
import com.grozzbear.projectfitness.data.local.entity.WorkoutWithExercises
import data.local.entity.ExerciseLogEntity
import data.local.entity.SetLogEntity
import data.local.entity.WorkoutHistoryEntity
import data.local.entity.WorkoutHistoryFull
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkout(workout: WorkoutEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllWorkouts(workoutEntityList: List<WorkoutEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercise(exercise: WorkoutExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoricalExercise(log: ExerciseLogEntity): Long

    @Query("SELECT * FROM exercise_logs WHERE logId = :exerciseId")
    suspend fun observeHistoricalExercise(exerciseId: String): ExerciseLogEntity

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoricalSet(setLog: SetLogEntity): Long

    @Query("UPDATE set_logs SET log = :log WHERE logOwnerId = :logOwnerId AND setIndex = :setIndex")
    suspend fun updateSetNote(log: String, logOwnerId: Long, setIndex: Int = 0)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoricalWorkout(workout: WorkoutHistoryEntity)

    @Query("DELETE FROM workout_history WHERE sessionId = :sessionId")
    suspend fun deleteHistoricalWorkoutById(sessionId: String)

    @Query("DELETE FROM exercise_logs WHERE sessionOwnerId = :sessionId")
    suspend fun deleteExerciseLogsForSession(sessionId: String)

    @Query("UPDATE workout_history SET syncState = :syncState WHERE sessionId = :sessionId")
    suspend fun updateWorkoutHistorySyncState(sessionId: String, syncState: Boolean)

    @Query(
        """
        SELECT * FROM workout_history
        WHERE ownerUid = :uid AND isCompleted = 1
        """,
    )
    suspend fun getCompletedWorkoutHistoryForUser(uid: String): List<WorkoutHistoryEntity>

    @Transaction
    suspend fun replaceHistorySessionGraph(
        history: WorkoutHistoryEntity,
        exercises: List<ExerciseLogEntity>,
        setsByLogId: Map<Long, List<SetLogEntity>>,
    ) {
        deleteExerciseLogsForSession(history.sessionId)
        insertHistoricalWorkout(history)
        exercises.forEach { exercise ->
            val logId = insertHistoricalExercise(exercise)
            setsByLogId[exercise.logId].orEmpty().forEach { setLog ->
                insertHistoricalSet(setLog.copy(logOwnerId = logId))
            }
        }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoricalExercises(logs: List<ExerciseLogEntity>)

    @Delete
    suspend fun deleteHistoricalSet(set: SetLogEntity): Int

    @Query(
        "UPDATE workout_history SET dateTimestamp = :dateTimestamp, totalDuration = :duration, syncState = :isSynced, isCompleted = :isCompleted WHERE sessionId = :id",
    )
    suspend fun completeWorkout(
        id: String,
        dateTimestamp: Long,
        duration: Long,
        isSynced: Boolean = false,
        isCompleted: Boolean,
    )

    @Query("UPDATE exercise_logs SET log = :log WHERE logId = :logId")
    suspend fun updateExerciseNote(logId: Long, log: String)

    @Transaction
    suspend fun saveWorkoutResult(history: WorkoutHistoryEntity, logs: List<ExerciseLogEntity>) {
        insertHistoricalWorkout(history)
        insertHistoricalExercises(logs)
    }

    @Transaction
    @Query("SELECT * FROM workout_history WHERE sessionId = :sessionId")
    fun observeWorkoutHistoryExerciseList(sessionId: String): WorkoutHistoryFull

    @Transaction
    @Query(
        """
        SELECT * FROM workout_history
        WHERE ownerUid = :uid AND isCompleted = 1
        ORDER BY dateTimestamp DESC
        """,
    )
    fun observeCompletedWorkoutHistoryForUser(uid: String): Flow<List<WorkoutHistoryFull>>

    @Transaction
    @Query(
        """
        SELECT * FROM workout_history
        WHERE ownerUid = :uid AND isCompleted = 1
        ORDER BY dateTimestamp DESC
        """,
    )
    fun observeWorkoutHistoryOther(uid: String): Flow<List<WorkoutHistoryFull>>

    @Query(
        """
        UPDATE workout_history
        SET ownerUid = :uid
        WHERE sessionId = :sessionId AND (ownerUid IS NULL OR ownerUid = '' OR ownerUid = :uid)
        """,
    )
    suspend fun claimWorkoutHistoryForUser(sessionId: String, uid: String)

    @Query(
        """
        UPDATE workout_history
        SET ownerUid = :uid,
            isCompleted = CASE WHEN :isCompleted = 1 THEN 1 ELSE isCompleted END,
            totalDuration = CASE WHEN :isCompleted = 1 THEN :duration ELSE totalDuration END,
            dateTimestamp = CASE WHEN :isCompleted = 1 THEN :dateTimestamp ELSE dateTimestamp END
        WHERE sessionId = :sessionId AND (ownerUid IS NULL OR ownerUid = '' OR ownerUid = :uid)
        """,
    )
    suspend fun claimAndRefreshWorkoutHistoryForUser(
        sessionId: String,
        uid: String,
        isCompleted: Boolean,
        duration: Long,
        dateTimestamp: Long,
    )

    @Query("DELETE FROM workout_history WHERE ownerUid = :uid")
    suspend fun deleteWorkoutHistoryForUser(uid: String)

    @Query("DELETE FROM workout_history WHERE ownerUid IS NULL OR ownerUid = ''")
    suspend fun deleteUnownedWorkoutHistory()

    @Transaction
    @Query("SELECT * FROM workout_history WHERE sessionId = :sessionId")
    fun observeWorkoutHistory(sessionId: String): WorkoutHistoryFull

    @Query("SELECT * FROM workout_history WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getWorkoutByIdDirect(sessionId: String): WorkoutHistoryEntity?

    @Transaction
    @Query("SELECT * FROM workout_history WHERE sessionId = :sessionId")
    fun observeWorkoutHistoryFull(sessionId: String): Flow<WorkoutHistoryFull>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSet(set: SetEntity): Long

    @Query("DELETE FROM exercise_set WHERE setId = :setId")
    suspend fun deleteSet(setId: String)

    @Transaction
    @Query("SELECT * FROM workout WHERE workoutType != 'User' ORDER BY workoutId DESC")
    fun observeWorkouts(): Flow<List<WorkoutWithExercises>>

    @Transaction
    @Query("SELECT * FROM workout WHERE workoutId = :id")
    fun observeWorkoutFull(id: String): Flow<WorkoutFull>

    @Transaction
    @Query("SELECT * FROM workout WHERE workoutId = :id")
    fun observeMySelectedWorkout(id: String): Flow<WorkoutWithExercises>

    @Query("DELETE FROM workout WHERE workoutId = :id")
    suspend fun deleteWorkout(id: String)

    @Query("SELECT COUNT(*) FROM workout")
    suspend fun workoutCount(): Int

    @Query("SELECT * FROM workout WHERE ownerUid = :uid")
    fun observeMyWorkouts(uid: String): Flow<List<WorkoutEntity>>

    @Query("SELECT * FROM workout WHERE ownerUid = :uid")
    suspend fun getWorkoutsForOwner(uid: String): List<WorkoutEntity>

    @Query("SELECT * FROM exercise WHERE workoutOwnerId = :workoutId")
    suspend fun getExercisesForWorkout(workoutId: String): List<WorkoutExerciseEntity>

    @Query("SELECT * FROM exercise_set WHERE exerciseOwnerId = :exerciseId")
    suspend fun getSetsForExercise(exerciseId: String): List<SetEntity>

    @Query("DELETE FROM exercise_set WHERE setId IN (:setIds)")
    suspend fun deleteSetsByIds(setIds: List<String>)

    @Query("DELETE FROM exercise WHERE exerciseId IN (:exerciseIds)")
    suspend fun deleteExercisesByIds(exerciseIds: List<String>)

    @Query("DELETE FROM exercise WHERE exerciseId = :exerciseId")
    suspend fun deleteSelectedExercise(exerciseId: String)

    @Query("UPDATE workout SET syncState = 0 WHERE workoutId = :workoutId")
    suspend fun touchWorkout(workoutId: String)

    @Query("UPDATE exercise SET exerciseImage = :imageName WHERE exerciseName = :name")
    suspend fun updateExerciseImage(name: String, imageName: String)

    @Query("UPDATE exercise SET exerciseImage = :imageUrl WHERE exerciseName = :name")
    suspend fun updateExerciseLogImage(name: String, imageUrl: String)

    @Query("UPDATE set_logs SET clicked = :isClicked WHERE setId = :setId")
    suspend fun updateSetLogClick(isClicked: Boolean, setId: Long)

    @Query("DELETE FROM set_logs WHERE setId IN (:setId)")
    suspend fun deleteMultipleSets(setId: List<Long>)

    @Query("UPDATE exercise_set SET reps = :reps, weight = :weight WHERE setId = :setId")
    suspend fun updateSet(setId: String, reps: Int, weight: Float)

    @Delete
    suspend fun deleteSet(set: SetEntity)

    @Query(
        """
        SELECT MAX(orderIndex) FROM exercise
        WHERE workoutOwnerId = :workoutId
        """,
    )
    suspend fun getMaxOrderIndex(workoutId: String): Int?

    @Query(
        """
        UPDATE exercise
        SET orderIndex = :orderIndex
        WHERE exerciseId = :exerciseId
        """,
    )
    suspend fun updateExerciseOrder(exerciseId: String, orderIndex: Int)

    @Query(
        """
        SELECT MAX(setIndex) FROM exercise_set
        WHERE exerciseOwnerId = :exerciseId
        """,
    )
    suspend fun getMaxOfExerciseSet(exerciseId: String): Int?

    @Query(
        """
        UPDATE workout_history
        SET totalDuration = :duration
        WHERE sessionID = :sessionId
        """,
    )
    suspend fun updateSessionDuration(sessionId: String, duration: Long)

    @Query("UPDATE exercise_logs SET setOrder = :setOrder WHERE logId = :logId")
    suspend fun updateExerciseLogOrder(logId: Long, setOrder: Int)

    @Query("UPDATE workout SET workoutType = 'challenge' WHERE LOWER(workoutType) = 'challange'")
    suspend fun migrateChallengeSpelling()

    @Query(
        """
        UPDATE workout
        SET workoutType = 'challenge'
        WHERE workoutId = 'pull' AND LOWER(workoutType) != 'challenge'
        """,
    )
    suspend fun relabelSeededPullChallenge()
}
