package data.local.util

/**
 * Shared 1RM estimate for live sessions and manual leaderboard submits.
 *
 * Uses the Epley formula `weight * (1 + reps / 30)`. A completed single is the
 * lifted weight, matching a true 1RM rather than Epley's 1-rep overestimate.
 */
object OneRepMax {
    fun estimate(weight: Double, reps: Int): Double {
        if (weight <= 0.0 || reps <= 0) return 0.0
        if (reps == 1) return weight
        return weight * (1.0 + reps / 30.0)
    }

    fun estimate(weight: Float, reps: Int): Double = estimate(weight.toDouble(), reps)

    fun estimate(weight: String, reps: String): Double {
        val weightVal = weight.toDoubleOrNull() ?: 0.0
        val repsVal = reps.toIntOrNull() ?: reps.toDoubleOrNull()?.toInt() ?: 0
        return estimate(weightVal, repsVal)
    }
}
