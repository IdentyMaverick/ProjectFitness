package data.local.util

/**
 * Lifetime volume is the sum of `weight * reps` for every logged set.
 * Own-profile and other-user profile totals both use this definition.
 */
object LiftedVolume {
    fun setVolume(weight: Number?, reps: Number?): Double {
        val lifted = weight?.toDouble() ?: 0.0
        val count = reps?.toDouble() ?: 0.0
        return lifted * count
    }

    fun addSet(total: Double, weight: Number?, reps: Number?): Double =
        total + setVolume(weight, reps)
}
