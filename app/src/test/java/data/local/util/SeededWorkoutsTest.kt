package data.local.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeededWorkoutsTest {
    @Test
    fun pullChallengeIsSeededAsChallenge() {
        assertEquals("pull", SeededWorkouts.PULL_ID)
        assertEquals("Pull Challenge", SeededWorkouts.PULL_NAME)
        assertEquals("challenge", SeededWorkouts.PULL_TYPE)
        assertTrue(SeededWorkouts.PULL_TYPE != "coach")
    }
}
