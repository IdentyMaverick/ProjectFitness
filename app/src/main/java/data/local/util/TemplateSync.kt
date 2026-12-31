package data.local.util

import com.grozzbear.projectfitness.data.local.entity.SetEntity
import com.grozzbear.projectfitness.data.local.entity.WorkoutEntity
import com.grozzbear.projectfitness.data.local.entity.WorkoutExerciseEntity

/**
 * Reconcile a signed-in user's local templates against that user's cloud copy.
 * Seeded challenges (`ownerUid = null`) and other accounts are left untouched.
 */
object TemplateSync {
    data class Plan(
        val workoutIdsToDelete: List<String> = emptyList(),
        val exerciseIdsToDelete: List<String> = emptyList(),
        val setIdsToDelete: List<String> = emptyList(),
    )

    fun isOwnedByUser(workout: WorkoutEntity, signedInUid: String): Boolean {
        if (signedInUid.isBlank()) return false
        return workout.ownerUid == signedInUid
    }

    fun planReconcile(
        signedInUid: String,
        localWorkouts: List<WorkoutEntity>,
        localExercises: List<WorkoutExerciseEntity>,
        localSets: List<SetEntity>,
        remoteWorkoutIds: Set<String>,
        remoteExerciseIdsByWorkout: Map<String, Set<String>>,
        remoteSetIdsByExercise: Map<String, Set<String>>,
    ): Plan {
        if (signedInUid.isBlank()) return Plan()

        val ownedLocal = localWorkouts.filter { isOwnedByUser(it, signedInUid) }
        val ownedIds = ownedLocal.map { it.workoutId }.toSet()
        val workoutIdsToDelete = ownedLocal.map { it.workoutId }.filter { it !in remoteWorkoutIds }

        val remainingOwnedIds = ownedIds - workoutIdsToDelete.toSet()
        val localExercisesOnOwned =
            localExercises.filter { it.workoutOwnerId in remainingOwnedIds }

        val exerciseIdsToDelete =
            localExercisesOnOwned
                .filter { exercise ->
                    val remoteIds = remoteExerciseIdsByWorkout[exercise.workoutOwnerId].orEmpty()
                    exercise.exerciseId !in remoteIds
                }.map { it.exerciseId }

        val remainingExerciseIds =
            localExercisesOnOwned
                .map { it.exerciseId }
                .filter { it !in exerciseIdsToDelete }
                .toSet()

        val setIdsToDelete =
            localSets
                .filter { it.exerciseOwnerId in remainingExerciseIds }
                .filter { set ->
                    val remoteIds = remoteSetIdsByExercise[set.exerciseOwnerId].orEmpty()
                    set.setId !in remoteIds
                }.map { it.setId }

        return Plan(
            workoutIdsToDelete = workoutIdsToDelete,
            exerciseIdsToDelete = exerciseIdsToDelete,
            setIdsToDelete = setIdsToDelete,
        )
    }

    fun exerciseFromRemote(
        exerciseId: String,
        workoutId: String,
        fields: Map<String, *>,
    ): WorkoutExerciseEntity {
        val ownerId =
            (fields["workoutId"] as? String)
                ?: (fields["workoutOwnerId"] as? String)
                ?: workoutId
        return WorkoutExerciseEntity(
            exerciseId = exerciseId,
            workoutOwnerId = ownerId.ifBlank { workoutId },
            exerciseName = fields["exerciseName"] as? String ?: "",
            catalogExerciseId = fields["catalogExerciseId"] as? String,
            exerciseImage = fields["exerciseImage"] as? String,
            bodyPart = fields["bodyPart"] as? String ?: "",
            secondaryMuscles = stringList(fields["secondaryMuscles"]),
            orderIndex = intValue(fields["orderIndex"]),
        )
    }

    fun setFromRemote(
        setId: String,
        exerciseId: String,
        fields: Map<String, *>,
    ): SetEntity =
        SetEntity(
            setId = setId,
            exerciseOwnerId = exerciseId,
            reps = intValue(fields["reps"]),
            weight = floatValue(fields["weight"]),
            note = fields["note"] as? String,
            setIndex = intValue(fields["setIndex"]),
        )

    fun stringList(value: Any?): List<String> =
        when (value) {
            is List<*> -> value.mapNotNull { it as? String }
            else -> emptyList()
        }

    private fun intValue(value: Any?): Int =
        when (value) {
            is Number -> value.toInt()
            else -> 0
        }

    private fun floatValue(value: Any?): Float =
        when (value) {
            is Number -> value.toFloat()
            else -> 0f
        }
}
