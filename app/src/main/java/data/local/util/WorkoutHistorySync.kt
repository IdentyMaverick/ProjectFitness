package data.local.util

import data.local.entity.WorkoutHistoryEntity

/**
 * Download and upload decisions for signed-in workout history.
 *
 * Unsynced local completed sessions stay local and are retried. Synced sessions
 * can be replaced from the cloud copy, including nested exercises and sets.
 * An incomplete local row is replaced when the cloud copy of the same session
 * is already completed.
 */
object WorkoutHistorySync {
    enum class DownloadAction {
        INSERT,
        REFRESH_FROM_CLOUD,
        RETRY_LOCAL_UPLOAD,
        KEEP_LOCAL,
        SKIP,
    }

    fun canWriteOwnHistory(signedInUid: String?, targetUid: String): Boolean {
        if (signedInUid.isNullOrBlank() || targetUid.isBlank()) return false
        return signedInUid == targetUid
    }

    fun downloadAction(
        local: WorkoutHistoryEntity?,
        signedInUid: String,
        cloudCompleted: Boolean = false,
    ): DownloadAction {
        if (signedInUid.isBlank()) return DownloadAction.SKIP
        if (local == null) return DownloadAction.INSERT
        if (!WorkoutHistoryVisibility.canClaimLocalSession(local.ownerUid, signedInUid)) {
            return DownloadAction.SKIP
        }
        if (!local.isCompleted) {
            return if (cloudCompleted) {
                DownloadAction.REFRESH_FROM_CLOUD
            } else {
                DownloadAction.KEEP_LOCAL
            }
        }
        if (!local.syncState) return DownloadAction.RETRY_LOCAL_UPLOAD
        return DownloadAction.REFRESH_FROM_CLOUD
    }

    fun shouldRetryUploadWhenMissingFromCloud(
        local: WorkoutHistoryEntity,
        remoteSessionIds: Set<String>,
        signedInUid: String,
    ): Boolean {
        if (signedInUid.isBlank()) return false
        if (local.ownerUid != signedInUid) return false
        if (!local.isCompleted || local.syncState) return false
        return local.sessionId !in remoteSessionIds
    }

    fun shouldRemoveSyncedLocalMissingFromCloud(
        local: WorkoutHistoryEntity,
        remoteSessionIds: Set<String>,
        signedInUid: String,
    ): Boolean {
        if (signedInUid.isBlank()) return false
        if (local.ownerUid != signedInUid) return false
        if (!local.isCompleted || !local.syncState) return false
        return local.sessionId !in remoteSessionIds
    }
}
