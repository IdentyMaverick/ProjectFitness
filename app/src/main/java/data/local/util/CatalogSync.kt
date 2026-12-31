package data.local.util

import com.grozzbear.projectfitness.data.local.entity.ExerciseCatalogEntity

/**
 * Catalog refresh is based on document content, not row counts.
 * Inactive remote rows stay inactive locally so they do not appear in browse/search.
 */
object CatalogSync {
    fun shouldRefresh(
        local: List<ExerciseCatalogEntity>,
        remote: List<ExerciseCatalogEntity>,
    ): Boolean = contentHash(local) != contentHash(remote)

    fun contentHash(items: List<ExerciseCatalogEntity>): String =
        items
            .sortedBy { it.id }
            .joinToString(separator = "\u001e") { fingerprint(it) }

    fun localIdsToDeactivate(
        local: List<ExerciseCatalogEntity>,
        remote: List<ExerciseCatalogEntity>,
    ): List<String> {
        val remoteIds = remote.map { it.id }.toSet()
        return local
            .filter { it.isActive && it.id !in remoteIds }
            .map { it.id }
    }

    fun activeRows(items: List<ExerciseCatalogEntity>): List<ExerciseCatalogEntity> =
        items.filter { it.isActive }

    private fun fingerprint(item: ExerciseCatalogEntity): String =
        listOf(
            item.id,
            item.instructions,
            item.level,
            item.gifUrl.orEmpty(),
            item.muscle.orEmpty(),
            item.name,
            item.bodyPart,
            item.equipment,
            item.movementType,
            item.secondaryMuscles.joinToString(separator = "\u001f"),
            item.isActive.toString(),
        ).joinToString(separator = "\u001d")
}
