package data.local.util

import data.local.entity.WorkoutHistoryEntity

/**
 * Signed-in history, consistency, and meal trained-today reads only include
 * completed sessions owned by the current uid.
 */
object WorkoutHistoryVisibility {
    fun isVisibleCompletedSession(history: WorkoutHistoryEntity, uid: String): Boolean {
        if (uid.isBlank()) return false
        return history.ownerUid == uid && history.isCompleted
    }

    fun canClaimLocalSession(existingOwnerUid: String?, signedInUid: String): Boolean {
        if (signedInUid.isBlank()) return false
        return existingOwnerUid.isNullOrBlank() || existingOwnerUid == signedInUid
    }
}
