package com.grozzbear.projectfitness.data.local.repository

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.grozzbear.projectfitness.data.local.dao.ExerciseCatalogDao
import com.grozzbear.projectfitness.data.local.dao.WorkoutDao
import com.grozzbear.projectfitness.data.remote.Workoutin
import com.grozzbear.projectfitness.data.remote.toEntity
import data.local.util.CatalogSync
import data.remote.FirestorePaths
import kotlinx.coroutines.tasks.await

/**
 * Movement catalog: Room `exercise_catalog`, sourced from Firestore [FirestorePaths.CATALOG].
 * Read-mostly. Does not write workout templates or session logs.
 */
class CatalogStore(
    private val dao: WorkoutDao,
    private val catalogDao: ExerciseCatalogDao,
    private val firestore: FirebaseFirestore,
) {
    fun observeAllActive() = catalogDao.observeAllActive()

    suspend fun syncCatalog() {
        try {
            val snap =
                firestore
                    .collection(FirestorePaths.CATALOG)
                    .get()
                    .await()
            val remote =
                snap.documents.mapNotNull { doc ->
                    val dto = doc.toObject(Workoutin::class.java) ?: return@mapNotNull null
                    dto.toEntity(doc.id).copy(isActive = doc.getBoolean("isActive") == true)
                }
            val local = catalogDao.getAll()
            if (CatalogSync.shouldRefresh(local, remote)) {
                if (remote.isNotEmpty()) {
                    catalogDao.upsertAll(remote)
                }
                val staleIds = CatalogSync.localIdsToDeactivate(local, remote)
                if (staleIds.isNotEmpty()) {
                    catalogDao.deactivateByIds(staleIds)
                }
            }
        } catch (e: Exception) {
            Log.e("SyncCatalog", "Hata: ${e.message}")
        }
    }

    suspend fun syncExerciseImagesFromCatalog() {
        try {
            val snapshot = firestore.collection(FirestorePaths.CATALOG).get().await()
            for (doc in snapshot) {
                val imageName = doc.getString("exerciseImage") ?: ""
                val name = doc.getString("name") ?: ""
                dao.updateExerciseLogImage(name = name, imageUrl = imageName)
            }
        } catch (e: Exception) {
            Log.e("SyncExercises", "Hata: ${e.message}")
        }
    }
}
