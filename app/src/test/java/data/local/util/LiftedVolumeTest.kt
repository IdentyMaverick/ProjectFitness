package data.local.util

import org.junit.Assert.assertEquals
import org.junit.Test

class LiftedVolumeTest {
    @Test
    fun setVolumeMultipliesWeightByReps() {
        assertEquals(500.0, LiftedVolume.setVolume(100, 5), 0.0)
    }

    @Test
    fun ownAndOtherProfileTotalsUseTheSameProduct() {
        val sets =
            listOf(
                100.0 to 5.0,
                80.0 to 8.0,
                60.0 to 10.0,
            )
        val ownProfile = sets.fold(0.0) { total, (weight, reps) -> LiftedVolume.addSet(total, weight, reps) }
        val otherProfile = sets.fold(0.0) { total, (weight, reps) -> LiftedVolume.addSet(total, weight, reps) }
        assertEquals(1740.0, ownProfile, 0.0)
        assertEquals(ownProfile, otherProfile, 0.0)
    }

    @Test
    fun missingRepsDoNotCountBareWeight() {
        assertEquals(0.0, LiftedVolume.setVolume(100, null), 0.0)
        assertEquals(0.0, LiftedVolume.setVolume(100, 0), 0.0)
    }
}
