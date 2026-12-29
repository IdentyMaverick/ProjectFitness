package data.local.util

import com.google.firebase.firestore.PropertyName
import data.local.entity.WorkoutHistoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutHistoryFirestoreMappingTest {
    @Test
    fun firestoreCompletedFieldMapsOntoIsCompleted() {
        val history =
            WorkoutHistoryEntity(
                sessionId = "session-1",
                isCompleted = false,
                ownerUid = "user-a",
            )

        val restored =
            WorkoutHistoryFirestoreMapping.withCompletedFlag(
                history,
                mapOf("completed" to true, "ownerUid" to "user-a"),
            )

        assertTrue(restored.isCompleted)
        assertEquals("user-a", restored.ownerUid)
    }

    @Test
    fun literalIsCompletedFieldIsAccepted() {
        assertTrue(
            WorkoutHistoryFirestoreMapping.completedFrom(
                mapOf("isCompleted" to true),
            ),
        )
    }

    @Test
    fun missingCompletedFieldKeepsMappedDefault() {
        assertFalse(WorkoutHistoryFirestoreMapping.completedFrom(emptyMap(), mappedDefault = false))
        assertTrue(WorkoutHistoryFirestoreMapping.completedFrom(null, mappedDefault = true))
    }

    @Test
    fun numericCompletedFlagIsTreatedAsBoolean() {
        assertTrue(WorkoutHistoryFirestoreMapping.completedFrom(mapOf("completed" to 1)))
        assertFalse(WorkoutHistoryFirestoreMapping.completedFrom(mapOf("completed" to 0)))
    }

    @Test
    fun entityPropertyNameMatchesFirestoreCompletedField() {
        val getter = WorkoutHistoryEntity::class.java.getMethod("isCompleted")
        val propertyName = getter.getAnnotation(PropertyName::class.java)
        assertEquals(WorkoutHistoryFirestoreMapping.COMPLETED_FIELD, propertyName?.value)
    }
}
