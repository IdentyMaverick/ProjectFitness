package data.local.util

import org.junit.Assert.assertEquals
import org.junit.Test

class OneRepMaxTest {
    @Test
    fun singleRepReturnsLiftedWeight() {
        assertEquals(100.0, OneRepMax.estimate(100.0, 1), 0.0001)
    }

    @Test
    fun multiRepUsesEpley() {
        // 100 * (1 + 5/30) = 116.666...
        assertEquals(116.6667, OneRepMax.estimate(100.0, 5), 0.0001)
    }

    @Test
    fun liveSessionAndManualSubmitShareTheSameEstimate() {
        val live = OneRepMax.estimate(80f, 8)
        val manual = OneRepMax.estimate("80", "8")
        assertEquals(live, manual, 0.0001)
        assertEquals(80.0 * (1.0 + 8 / 30.0), live, 0.0001)
    }

    @Test
    fun invalidInputsReturnZero() {
        assertEquals(0.0, OneRepMax.estimate(0.0, 5), 0.0)
        assertEquals(0.0, OneRepMax.estimate(100.0, 0), 0.0)
        assertEquals(0.0, OneRepMax.estimate("abc", "5"), 0.0)
        assertEquals(0.0, OneRepMax.estimate("100", ""), 0.0)
    }
}
