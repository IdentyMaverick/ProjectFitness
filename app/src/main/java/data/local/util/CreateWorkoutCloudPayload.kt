package data.local.util

import com.grozzbear.projectfitness.data.local.entity.WorkoutExerciseEntity

/**
 * Fields written to a custom workout's cloud exercise documents.
 *
 * Equipment is not a muscle. Secondary muscles come from the catalog, and
 * `bodyPart` plus `orderIndex` must be present so analysis and restore keep
 * the same muscle chart and exercise order the user saved.
 */
object CreateWorkoutCloudPayload {
    fun secondaryMusclesFromCatalog(catalogSecondaryMuscles: List<String>): List<String> =
        catalogSecondaryMuscles.filter { it.isNotBlank() }

    fun exerciseForSync(
        exerciseId: String,
        workoutId: String,
        name: String,
        catalogExerciseId: String,
        bodyPart: String,
        secondaryMuscles: List<String>,
        orderIndex: Int,
    ): WorkoutExerciseEntity =
        WorkoutExerciseEntity(
            exerciseId = exerciseId,
            workoutOwnerId = workoutId,
            exerciseName = name,
            catalogExerciseId = catalogExerciseId,
            bodyPart = bodyPart,
            secondaryMuscles = secondaryMusclesFromCatalog(secondaryMuscles),
            orderIndex = orderIndex,
        )
}
