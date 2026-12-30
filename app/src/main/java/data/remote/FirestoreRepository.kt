package data.remote

import android.annotation.SuppressLint
import android.util.Log
import androidx.annotation.Keep
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

@Keep
data class User(
    var id: String = "",
    val first: String = "",
    val email: String = "",
    val nickname: String = "",
    val password: String = "",
    val isOnline: Boolean = false,
    val userPhotoUri: String = "",
) {
    constructor() : this("", "", "", "", "", false)
}

@Keep
data class Follow(
    val followerId: String = "",
    val followingId: String = "",
    val followerUid: String = "",
    val followingUid: String = "",
)

class FirestoreRepository {
    val firestore = FirebaseFirestore.getInstance()

    suspend fun followUser(followerNickname: String, followingNickname: String) {
        val followerUid =
            FirebaseWriteAccess.signedInUid(FirebaseAuth.getInstance().currentUser?.uid)
                ?: return
        val ownNickname = currentNickname(followerUid) ?: followerNickname
        val target = getUserByNickname(followingNickname) ?: return
        val payload =
            FirebaseWriteAccess.followPayload(
                followerUid = followerUid,
                followingUid = target.id,
                followerNickname = ownNickname,
                followingNickname = target.nickname.ifBlank { followingNickname },
            ) ?: return
        firestore
            .collection(FirestorePaths.FOLLOWERS)
            .document(FirebaseWriteAccess.followDocumentId(followerUid, target.id))
            .set(payload)
            .await()
    }

    suspend fun unfollowUser(followerNickname: String, followingNickname: String) {
        val followerUid =
            FirebaseWriteAccess.signedInUid(FirebaseAuth.getInstance().currentUser?.uid)
                ?: return
        val ownNickname = currentNickname(followerUid) ?: followerNickname
        val target = getUserByNickname(followingNickname)
        if (target != null) {
            firestore
                .collection(FirestorePaths.FOLLOWERS)
                .document(FirebaseWriteAccess.followDocumentId(followerUid, target.id))
                .delete()
                .await()
        }

        val documents =
            firestore
                .collection(FirestorePaths.FOLLOWERS)
                .whereEqualTo("followerId", ownNickname)
                .whereEqualTo("followingId", followingNickname)
                .get()
                .await()
        for (document in documents) {
            val followerDocUid = document.getString("followerUid")
            val followerDocNickname = document.getString("followerId").orEmpty()
            if (
                FirebaseWriteAccess.canDeleteFollow(
                    signedInUid = followerUid,
                    signedInNickname = ownNickname,
                    followerUid = followerDocUid,
                    followerNickname = followerDocNickname,
                )
            ) {
                firestore.collection(FirestorePaths.FOLLOWERS).document(document.id).delete().await()
            }
        }
    }

    fun observeFollowers(nickname: String): Flow<List<String>> = callbackFlow {
        if (nickname.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val registration =
            firestore
                .collection(FirestorePaths.FOLLOWERS)
                .whereEqualTo("followingId", nickname)
                .addSnapshotListener { snapshots, e ->
                    if (e != null || snapshots == null) {
                        if (e != null) Log.e("Firestore", "Followers listener error", e)
                        return@addSnapshotListener
                    }
                    trySend(snapshots.documents.mapNotNull { it.getString("followerId") })
                }
        awaitClose { registration.remove() }
    }

    fun observeFollowing(nickname: String): Flow<List<String>> = callbackFlow {
        if (nickname.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val registration =
            firestore
                .collection(FirestorePaths.FOLLOWERS)
                .whereEqualTo("followerId", nickname)
                .addSnapshotListener { snapshots, e ->
                    if (e != null || snapshots == null) {
                        if (e != null) Log.e("Firestore", "Following listener error", e)
                        return@addSnapshotListener
                    }
                    trySend(snapshots.documents.mapNotNull { it.getString("followingId") })
                }
        awaitClose { registration.remove() }
    }

    @SuppressLint("RestrictedApi")
    suspend fun getUserByNickname(nickname: String): User? = try {
        val querySnapshot =
            firestore
                .collection(FirestorePaths.USERS)
                .whereEqualTo("nickname", nickname)
                .get()
                .await()

        if (!querySnapshot.isEmpty) {
            val documentSnapshot = querySnapshot.documents.first()
            documentSnapshot.toObject(User::class.java)?.apply {
                id = documentSnapshot.id
            }
        } else {
            null
        }
    } catch (e: Exception) {
        null
    }

    @SuppressLint("RestrictedApi")
    suspend fun getUserById(id: String): User? {
        if (id.isBlank()) return null
        return try {
            val documentSnapshot =
                firestore
                    .collection(FirestorePaths.USERS)
                    .document(id)
                    .get()
                    .await()
            if (!documentSnapshot.exists()) return null
            documentSnapshot.toObject(User::class.java)?.apply {
                this.id = documentSnapshot.id
            }
        } catch (e: Exception) {
            Log.e("Firestore", "getUserById failed", e)
            null
        }
    }

    fun observeAllUsers(): Flow<List<User>> = callbackFlow {
        val registration =
            firestore
                .collection(FirestorePaths.USERS)
                .addSnapshotListener { snapshot, exception ->
                    if (exception != null) {
                        Log.e("Firestore", "Users listener error", exception)
                        return@addSnapshotListener
                    }
                    val users =
                        snapshot?.documents?.mapNotNull { document ->
                            document.toObject(User::class.java)?.apply { id = document.id }
                        } ?: emptyList()
                    trySend(users)
                }
        awaitClose { registration.remove() }
    }

    private suspend fun currentNickname(uid: String): String? {
        val profile = getUserById(uid) ?: return null
        return profile.nickname.takeIf { it.isNotBlank() }
    }
}
