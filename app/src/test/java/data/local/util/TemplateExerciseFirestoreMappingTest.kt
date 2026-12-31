package data.local.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TemplateExerciseFirestoreMappingTest {
    @Test
    fun syncRestoreKeepsBodyPartMusclesImageAndOrder() {
        val restored =
            TemplateExerciseFirestoreMapping.fromDocument(
                exerciseId = "ex-1",
                workoutId = "workout-1",
                data =
                    mapOf(
                        "workoutId" to "workout-1",
                        "exerciseName" to "Lat Pulldown",
                        "catalogExerciseId" to "catalog-lat",
                        "exerciseImage" to "https://example.test/lat.gif",
                        "bodyPart" to "Back",
                        "secondaryMuscles" to listOf("Biceps", "Rear delts"),
                        "orderIndex" to 0,
                    ),
            )

        assertEquals("ex-1", restored.exerciseId)
        assertEquals("workout-1", restored.workoutOwnerId)
        assertEquals("Lat Pulldown", restored.exerciseName)
        assertEquals("catalog-lat", restored.catalogExerciseId)
        assertEquals("https://example.test/lat.gif", restored.exerciseImage)
        assertEquals("Back", restored.bodyPart)
        assertEquals(listOf("Biceps", "Rear delts"), restored.secondaryMuscles)
        assertEquals(0, restored.orderIndex)
    }

    @Test
    fun missingOwnerFallsBackToWorkoutId() {
        val restored =
            TemplateExerciseFirestoreMapping.fromDocument(
                exerciseId = "ex-2",
                workoutId = "workout-2",
                data = mapOf("exerciseName" to "Dumbbell Bench Press", "bodyPart" to "Chest"),
            )
        assertEquals("workout-2", restored.workoutOwnerId)
        assertEquals("Chest", restored.bodyPart)
        assertEquals(emptyList<String>(), restored.secondaryMuscles)
        assertNull(restored.catalogExerciseId)
    }

    @Test
    fun blankMuscleFieldsStayEmptyInsteadOfDroppingTheExercise() {
        val restored =
            TemplateExerciseFirestoreMapping.fromDocument(
                exerciseId = "ex-3",
                workoutId = "workout-3",
                data =
                    mapOf(
                        "workoutOwnerId" to "workout-3",
                        "exerciseName" to "Custom Move",
                        "bodyPart" to "",
                        "secondaryMuscles" to emptyList<String>(),
                        "orderIndex" to 2L,
                    ),
            )
        assertEquals("", restored.bodyPart)
        assertEquals(emptyList<String>(), restored.secondaryMuscles)
        assertEquals(2, restored.orderIndex)
    }
}
