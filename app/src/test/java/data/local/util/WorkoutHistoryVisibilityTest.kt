package data.local.util

import data.local.entity.WorkoutHistoryEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutHistoryVisibilityTest {
    private val completedOwned =
        WorkoutHistoryEntity(
            sessionId = "session-1",
            isCompleted = true,
            ownerUid = "user-a",
        )

    @Test
    fun completedSessionOwnedByCurrentUserIsVisible() {
        assertTrue(WorkoutHistoryVisibility.isVisibleCompletedSession(completedOwned, "user-a"))
    }

    @Test
    fun anotherAccountsSessionIsHidden() {
        assertFalse(WorkoutHistoryVisibility.isVisibleCompletedSession(completedOwned, "user-b"))
    }

    @Test
    fun incompleteSessionIsHidden() {
        val incomplete = completedOwned.copy(isCompleted = false)
        assertFalse(WorkoutHistoryVisibility.isVisibleCompletedSession(incomplete, "user-a"))
    }

    @Test
    fun unownedLegacySessionIsHidden() {
        val unowned = completedOwned.copy(ownerUid = null)
        assertFalse(WorkoutHistoryVisibility.isVisibleCompletedSession(unowned, "user-a"))
    }

    @Test
    fun blankUidHidesHistory() {
        assertFalse(WorkoutHistoryVisibility.isVisibleCompletedSession(completedOwned, ""))
    }

    @Test
    fun unownedOrSameOwnerRowsCanBeClaimedOnRestore() {
        assertTrue(WorkoutHistoryVisibility.canClaimLocalSession(null, "user-a"))
        assertTrue(WorkoutHistoryVisibility.canClaimLocalSession("", "user-a"))
        assertTrue(WorkoutHistoryVisibility.canClaimLocalSession("user-a", "user-a"))
    }

    @Test
    fun anotherAccountsLeftoverRowIsNotClaimed() {
        assertFalse(WorkoutHistoryVisibility.canClaimLocalSession("user-b", "user-a"))
        assertFalse(WorkoutHistoryVisibility.canClaimLocalSession(null, ""))
    }
}
