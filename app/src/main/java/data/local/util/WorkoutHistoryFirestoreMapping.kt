package data.local.util

import data.local.entity.WorkoutHistoryEntity

/**
 * Firestore maps Kotlin `isCompleted` to the field name `completed`.
 * Restore must read that field, and also accept a literal `isCompleted` key.
 */
object WorkoutHistoryFirestoreMapping {
    const val COMPLETED_FIELD = "completed"
    const val IS_COMPLETED_FIELD = "isCompleted"

    fun completedFrom(data: Map<String, Any?>?, mappedDefault: Boolean = false): Boolean {
        if (data == null) return mappedDefault
        booleanValue(data[COMPLETED_FIELD])?.let { return it }
        booleanValue(data[IS_COMPLETED_FIELD])?.let { return it }
        return mappedDefault
    }

    fun withCompletedFlag(
        history: WorkoutHistoryEntity,
        data: Map<String, Any?>?,
    ): WorkoutHistoryEntity = history.copy(isCompleted = completedFrom(data, history.isCompleted))

    private fun booleanValue(raw: Any?): Boolean? =
        when (raw) {
            is Boolean -> raw
            is Number -> raw.toInt() != 0
            is String ->
                when (raw.lowercase()) {
                    "true", "1" -> true
                    "false", "0" -> false
                    else -> null
                }
            else -> null
        }
}
