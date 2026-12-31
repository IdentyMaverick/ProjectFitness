package data.local.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CreateWorkoutCloudPayloadTest {
    @Test
    fun secondaryMusclesComeFromCatalogNotEquipment() {
        val muscles = CreateWorkoutCloudPayload.secondaryMusclesFromCatalog(listOf("Triceps", "Front delts"))
        assertEquals(listOf("Triceps", "Front delts"), muscles)
        assertFalse(muscles.contains("dumbbell"))
    }

    @Test
    fun cloudExerciseKeepsBodyPartOrderAndSecondaryMuscles() {
        val entity =
            CreateWorkoutCloudPayload.exerciseForSync(
                exerciseId = "ex-1",
                workoutId = "workout-1",
                name = "Dumbbell Bench Press",
                catalogExerciseId = "catalog-1",
                bodyPart = "Chest",
                secondaryMuscles = listOf("Triceps", "Front delts"),
                orderIndex = 2,
            )
        assertEquals("Chest", entity.bodyPart)
        assertEquals(listOf("Triceps", "Front delts"), entity.secondaryMuscles)
        assertEquals(2, entity.orderIndex)
        assertEquals("Dumbbell Bench Press", entity.exerciseName)
        assertEquals("workout-1", entity.workoutOwnerId)
    }
}
