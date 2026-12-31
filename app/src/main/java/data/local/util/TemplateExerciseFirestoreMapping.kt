package data.local.util

import com.grozzbear.projectfitness.data.local.entity.WorkoutExerciseEntity

/**
 * Template sync must restore every exercise field written on save.
 * Dropping `bodyPart` or `secondaryMuscles` wipes local muscle data and
 * empties the workout analysis chart after the next Activity refresh.
 */
object TemplateExerciseFirestoreMapping {
    fun fromDocument(
        exerciseId: String,
        workoutId: String,
        data: Map<String, Any?>?,
    ): WorkoutExerciseEntity {
        val fields = data.orEmpty()
        val ownerId =
            stringValue(fields["workoutId"])
                ?: stringValue(fields["workoutOwnerId"])
                ?: ""
        return WorkoutExerciseEntity(
            exerciseId = exerciseId,
            workoutOwnerId = ownerId.ifBlank { workoutId },
            exerciseName = stringValue(fields["exerciseName"]).orEmpty(),
            catalogExerciseId = stringValue(fields["catalogExerciseId"]),
            exerciseImage = stringValue(fields["exerciseImage"]),
            bodyPart = stringValue(fields["bodyPart"]).orEmpty(),
            secondaryMuscles = stringList(fields["secondaryMuscles"]),
            orderIndex = intValue(fields["orderIndex"]),
        )
    }

    private fun stringValue(raw: Any?): String? =
        when (raw) {
            null -> null
            is String -> raw
            else -> raw.toString()
        }?.takeIf { it.isNotBlank() }

    private fun intValue(raw: Any?): Int =
        when (raw) {
            is Number -> raw.toInt()
            is String -> raw.toIntOrNull() ?: 0
            else -> 0
        }

    private fun stringList(raw: Any?): List<String> {
        val values =
            when (raw) {
                is List<*> -> raw
                is Array<*> -> raw.toList()
                else -> emptyList()
            }
        return values.mapNotNull { item ->
            stringValue(item)
        }
    }
}
