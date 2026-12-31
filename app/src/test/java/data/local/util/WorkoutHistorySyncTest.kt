package data.local.util

import data.local.entity.WorkoutHistoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutHistorySyncTest {
    private val syncedOwned =
        WorkoutHistoryEntity(
            sessionId = "session-1",
            isCompleted = true,
            ownerUid = "user-a",
            syncState = true,
            totalDuration = 90,
        )

    @Test
    fun missingLocalSessionIsInserted() {
        assertEquals(
            WorkoutHistorySync.DownloadAction.INSERT,
            WorkoutHistorySync.downloadAction(null, "user-a"),
        )
    }

    @Test
    fun syncedOwnedSessionIsRefreshedFromCloud() {
        assertEquals(
            WorkoutHistorySync.DownloadAction.REFRESH_FROM_CLOUD,
            WorkoutHistorySync.downloadAction(syncedOwned, "user-a"),
        )
    }

    @Test
    fun unsyncedCompletedSessionRetriesUpload() {
        val unsynced = syncedOwned.copy(syncState = false)
        assertEquals(
            WorkoutHistorySync.DownloadAction.RETRY_LOCAL_UPLOAD,
            WorkoutHistorySync.downloadAction(unsynced, "user-a"),
        )
    }

    @Test
    fun inProgressLocalSessionIsKept() {
        val inProgress = syncedOwned.copy(isCompleted = false, syncState = false)
        assertEquals(
            WorkoutHistorySync.DownloadAction.KEEP_LOCAL,
            WorkoutHistorySync.downloadAction(inProgress, "user-a", cloudCompleted = false),
        )
    }

    @Test
    fun incompleteLocalSessionTakesCompletedCloudCopy() {
        val incomplete = syncedOwned.copy(isCompleted = false, syncState = true, totalDuration = 0)
        assertEquals(
            WorkoutHistorySync.DownloadAction.REFRESH_FROM_CLOUD,
            WorkoutHistorySync.downloadAction(incomplete, "user-a", cloudCompleted = true),
        )
        assertEquals(
            WorkoutHistorySync.DownloadAction.SKIP,
            WorkoutHistorySync.downloadAction(incomplete, "user-b", cloudCompleted = true),
        )
    }

    @Test
    fun anotherAccountsSessionIsSkipped() {
        assertEquals(
            WorkoutHistorySync.DownloadAction.SKIP,
            WorkoutHistorySync.downloadAction(syncedOwned, "user-b"),
        )
        assertEquals(
            WorkoutHistorySync.DownloadAction.SKIP,
            WorkoutHistorySync.downloadAction(null, ""),
        )
    }

    @Test
    fun unsyncedLocalSessionMissingFromCloudIsUploaded() {
        val unsynced = syncedOwned.copy(syncState = false)
        assertTrue(
            WorkoutHistorySync.shouldRetryUploadWhenMissingFromCloud(
                unsynced,
                emptySet(),
                "user-a",
            ),
        )
        assertFalse(
            WorkoutHistorySync.shouldRemoveSyncedLocalMissingFromCloud(
                unsynced,
                emptySet(),
                "user-a",
            ),
        )
    }

    @Test
    fun syncedLocalSessionMissingFromCloudIsRemoved() {
        assertTrue(
            WorkoutHistorySync.shouldRemoveSyncedLocalMissingFromCloud(
                syncedOwned,
                emptySet(),
                "user-a",
            ),
        )
        assertFalse(
            WorkoutHistorySync.shouldRemoveSyncedLocalMissingFromCloud(
                syncedOwned,
                setOf("session-1"),
                "user-a",
            ),
        )
        assertFalse(
            WorkoutHistorySync.shouldRemoveSyncedLocalMissingFromCloud(
                syncedOwned,
                emptySet(),
                "user-b",
            ),
        )
    }

    @Test
    fun historyWritesStayOnTheSignedInAccount() {
        assertTrue(WorkoutHistorySync.canWriteOwnHistory("user-a", "user-a"))
        assertFalse(WorkoutHistorySync.canWriteOwnHistory("user-a", "user-b"))
        assertFalse(WorkoutHistorySync.canWriteOwnHistory(null, "user-a"))
    }
}
