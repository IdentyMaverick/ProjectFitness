package data.local.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LeaderboardQueryTest {
    @Test
    fun allTabDoesNotRequireVerifiedStatus() {
        val plan = LeaderboardQuery.plan("Dumbbell Bench Press", verifiedOnly = false)
        assertNull(plan.verificationStatusEquals)
        assertEquals(20, plan.pageSize)
    }

    @Test
    fun verifiedTabFiltersStatusInTheQueryBeforeThePageLimit() {
        val plan = LeaderboardQuery.plan("Dumbbell Bench Press", verifiedOnly = true)
        assertEquals("verified", plan.verificationStatusEquals)
        assertEquals(20, plan.pageSize)
        assertEquals("Dumbbell Bench Press", plan.exerciseName)
    }
}
