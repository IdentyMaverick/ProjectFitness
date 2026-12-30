package data.local.util

/**
 * Leaderboard pages are limited to 20 rows. The Verified tab must apply
 * `verificationStatus == verified` in the Firestore query before that limit,
 * otherwise verified lifts outside the mixed top 20 never appear.
 */
object LeaderboardQuery {
    const val PAGE_SIZE = 20
    const val VERIFIED_STATUS = "verified"

    data class Plan(
        val exerciseName: String,
        val verifiedOnly: Boolean,
        val pageSize: Int = PAGE_SIZE,
    ) {
        val verificationStatusEquals: String?
            get() = if (verifiedOnly) VERIFIED_STATUS else null
    }

    fun plan(exerciseName: String, verifiedOnly: Boolean): Plan =
        Plan(exerciseName = exerciseName, verifiedOnly = verifiedOnly)
}
