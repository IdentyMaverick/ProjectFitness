package data.local.util

import com.grozzbear.projectfitness.data.local.entity.ExerciseCatalogEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSyncTest {
    private val bench =
        ExerciseCatalogEntity(
            id = "bench",
            name = "Bench Press",
            bodyPart = "Chest",
            isActive = true,
        )
    private val squat =
        ExerciseCatalogEntity(
            id = "squat",
            name = "Squat",
            bodyPart = "Legs",
            isActive = true,
        )

    @Test
    fun emptyLocalCatalogRefreshes() {
        assertTrue(CatalogSync.shouldRefresh(emptyList(), listOf(bench, squat)))
    }

    @Test
    fun sameSizeContentEditRefreshes() {
        val renamed = bench.copy(name = "Barbell Bench Press")
        assertTrue(CatalogSync.shouldRefresh(listOf(bench, squat), listOf(renamed, squat)))
    }

    @Test
    fun identicalCatalogDoesNotRefresh() {
        assertFalse(CatalogSync.shouldRefresh(listOf(bench, squat), listOf(squat, bench)))
    }

    @Test
    fun countDifferenceStillRefreshes() {
        assertTrue(CatalogSync.shouldRefresh(listOf(bench), listOf(bench, squat)))
    }

    @Test
    fun inactiveRemoteRowChangesHashEvenWhenActiveCountMatches() {
        val inactiveSquat = squat.copy(isActive = false)
        assertTrue(CatalogSync.shouldRefresh(listOf(bench, squat), listOf(bench, inactiveSquat)))
    }

    @Test
    fun localActiveRowMissingFromRemoteIsDeactivated() {
        assertEquals(
            listOf("squat"),
            CatalogSync.localIdsToDeactivate(listOf(bench, squat), listOf(bench)),
        )
    }

    @Test
    fun alreadyInactiveLocalRowIsNotListedAgain() {
        val inactiveSquat = squat.copy(isActive = false)
        assertEquals(
            emptyList<String>(),
            CatalogSync.localIdsToDeactivate(listOf(bench, inactiveSquat), listOf(bench)),
        )
    }

    @Test
    fun inactiveRowsAreExcludedFromActiveBrowseSet() {
        val inactiveSquat = squat.copy(isActive = false)
        assertEquals(listOf(bench), CatalogSync.activeRows(listOf(bench, inactiveSquat)))
    }
}
