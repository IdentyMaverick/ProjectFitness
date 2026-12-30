package data.local.util

import com.grozzbear.projectfitness.data.local.entity.SetEntity
import com.grozzbear.projectfitness.data.local.entity.WorkoutEntity
import com.grozzbear.projectfitness.data.local.entity.WorkoutExerciseEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateSyncTest {
    private val ownedWorkout =
        WorkoutEntity(workoutId = "mine", workoutName = "Push", ownerUid = "user-a")
    private val otherWorkout =
        WorkoutEntity(workoutId = "theirs", workoutName = "Pull", ownerUid = "user-b")
    private val seededChallenge =
        WorkoutEntity(workoutId = "push", workoutName = "Push Challenge", ownerUid = null)

    private val keptExercise =
        WorkoutExerciseEntity(
            exerciseId = "ex-keep",
            workoutOwnerId = "mine",
            exerciseName = "Bench",
            bodyPart = "Chest",
            secondaryMuscles = listOf("Triceps"),
            orderIndex = 0,
        )
    private val removedExercise =
        WorkoutExerciseEntity(
            exerciseId = "ex-gone",
            workoutOwnerId = "mine",
            exerciseName = "Fly",
            orderIndex = 1,
        )
    private val otherExercise =
        WorkoutExerciseEntity(
            exerciseId = "ex-other",
            workoutOwnerId = "theirs",
            exerciseName = "Row",
        )
    private val seededExercise =
        WorkoutExerciseEntity(
            exerciseId = "ex-seed",
            workoutOwnerId = "push",
            exerciseName = "Dumbbell Bench Press",
        )

    private val keptSet =
        SetEntity(setId = "set-keep", exerciseOwnerId = "ex-keep", reps = 8, weight = 60f)
    private val removedSet =
        SetEntity(setId = "set-gone", exerciseOwnerId = "ex-keep", reps = 6, weight = 70f)
    private val otherSet =
        SetEntity(setId = "set-other", exerciseOwnerId = "ex-other", reps = 10, weight = 40f)
    private val seededSet =
        SetEntity(setId = "set-seed", exerciseOwnerId = "ex-seed", reps = 12, weight = 30f)

    @Test
    fun deletesLocalExercisesAndSetsRemovedFromOwnedCloudTemplate() {
        val plan =
            TemplateSync.planReconcile(
                signedInUid = "user-a",
                localWorkouts = listOf(ownedWorkout, otherWorkout, seededChallenge),
                localExercises = listOf(keptExercise, removedExercise, otherExercise, seededExercise),
                localSets = listOf(keptSet, removedSet, otherSet, seededSet),
                remoteWorkoutIds = setOf("mine"),
                remoteExerciseIdsByWorkout = mapOf("mine" to setOf("ex-keep")),
                remoteSetIdsByExercise = mapOf("ex-keep" to setOf("set-keep")),
            )

        assertEquals(listOf("ex-gone"), plan.exerciseIdsToDelete)
        assertEquals(listOf("set-gone"), plan.setIdsToDelete)
        assertTrue(plan.workoutIdsToDelete.isEmpty())
    }

    @Test
    fun deletesOwnedTemplateMissingFromCloud() {
        val plan =
            TemplateSync.planReconcile(
                signedInUid = "user-a",
                localWorkouts = listOf(ownedWorkout, otherWorkout, seededChallenge),
                localExercises = listOf(keptExercise, otherExercise, seededExercise),
                localSets = listOf(keptSet, otherSet, seededSet),
                remoteWorkoutIds = emptySet(),
                remoteExerciseIdsByWorkout = emptyMap(),
                remoteSetIdsByExercise = emptyMap(),
            )

        assertEquals(listOf("mine"), plan.workoutIdsToDelete)
        assertFalse(plan.workoutIdsToDelete.contains("theirs"))
        assertFalse(plan.workoutIdsToDelete.contains("push"))
        assertTrue(plan.exerciseIdsToDelete.isEmpty())
        assertTrue(plan.setIdsToDelete.isEmpty())
    }

    @Test
    fun doesNotDeleteAnotherUsersTemplatesExercisesOrSets() {
        val plan =
            TemplateSync.planReconcile(
                signedInUid = "user-a",
                localWorkouts = listOf(otherWorkout),
                localExercises = listOf(otherExercise),
                localSets = listOf(otherSet),
                remoteWorkoutIds = emptySet(),
                remoteExerciseIdsByWorkout = emptyMap(),
                remoteSetIdsByExercise = emptyMap(),
            )

        assertTrue(plan.workoutIdsToDelete.isEmpty())
        assertTrue(plan.exerciseIdsToDelete.isEmpty())
        assertTrue(plan.setIdsToDelete.isEmpty())
    }

    @Test
    fun doesNotDeleteSeededChallengesWithNullOwner() {
        val plan =
            TemplateSync.planReconcile(
                signedInUid = "user-a",
                localWorkouts = listOf(seededChallenge),
                localExercises = listOf(seededExercise),
                localSets = listOf(seededSet),
                remoteWorkoutIds = emptySet(),
                remoteExerciseIdsByWorkout = emptyMap(),
                remoteSetIdsByExercise = emptyMap(),
            )

        assertTrue(plan.workoutIdsToDelete.isEmpty())
        assertTrue(plan.exerciseIdsToDelete.isEmpty())
        assertTrue(plan.setIdsToDelete.isEmpty())
    }

    @Test
    fun blankUidProducesNoDeletes() {
        val plan =
            TemplateSync.planReconcile(
                signedInUid = "",
                localWorkouts = listOf(ownedWorkout),
                localExercises = listOf(removedExercise),
                localSets = listOf(removedSet),
                remoteWorkoutIds = emptySet(),
                remoteExerciseIdsByWorkout = emptyMap(),
                remoteSetIdsByExercise = emptyMap(),
            )

        assertTrue(plan.workoutIdsToDelete.isEmpty())
        assertTrue(plan.exerciseIdsToDelete.isEmpty())
        assertTrue(plan.setIdsToDelete.isEmpty())
    }

    @Test
    fun remoteExerciseMappingKeepsMuscleImageAndOrderFields() {
        val mapped =
            TemplateSync.exerciseFromRemote(
                exerciseId = "ex-1",
                workoutId = "mine",
                fields =
                    mapOf(
                        "workoutId" to "mine",
                        "exerciseName" to "Lat Pulldown",
                        "catalogExerciseId" to "lat",
                        "exerciseImage" to "lat.png",
                        "bodyPart" to "Back",
                        "secondaryMuscles" to listOf("Biceps", "Rear delts"),
                        "orderIndex" to 2L,
                    ),
            )

        assertEquals("Back", mapped.bodyPart)
        assertEquals(listOf("Biceps", "Rear delts"), mapped.secondaryMuscles)
        assertEquals("lat.png", mapped.exerciseImage)
        assertEquals(2, mapped.orderIndex)
        assertEquals("mine", mapped.workoutOwnerId)
    }

    @Test
    fun missingMuscleFieldsStayEmptyRatherThanInvented() {
        val mapped =
            TemplateSync.exerciseFromRemote(
                exerciseId = "ex-1",
                workoutId = "mine",
                fields = mapOf("exerciseName" to "Old Lift"),
            )

        assertEquals("", mapped.bodyPart)
        assertEquals(emptyList<String>(), mapped.secondaryMuscles)
        assertEquals(null, mapped.exerciseImage)
        assertEquals(0, mapped.orderIndex)
        assertEquals("mine", mapped.workoutOwnerId)
    }
}
