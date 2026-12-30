package viewmodel

import android.annotation.SuppressLint
import android.util.Log
import androidx.annotation.Keep
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.Query
import data.remote.FirebaseWriteAccess
import data.remote.FirestorePaths
import data.remote.FirestoreRepository
import data.remote.User
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Keep
data class NotificationModel(
    val id: String = "",
    val title: String = "",
    val message: String = "",
    // Firestore'a "isRead" alanını gördüğünde bu değişkene yazmasını zorla söylüyoruz
    @get:PropertyName("isRead")
    @set:PropertyName("isRead")
    var isRead: Boolean = false,
    val time: Long = System.currentTimeMillis(),
)

class SocialViewModel(private val repository: FirestoreRepository) : ViewModel() {
    // Mevcut kullanıcının nickname'ini tutar
    private val _nickname = MutableStateFlow("")
    val nickname: StateFlow<String> = _nickname

    fun setNickname(newNickname: String) {
        _nickname.value = newNickname
    }

    fun followUser(followerNickname: String, followingNickname: String) {
        viewModelScope.launch {
            try {
                repository.followUser(followerNickname, followingNickname)
                writeFollowNotification(followingNickname)
            } catch (e: Exception) {
                Log.e("Social", "Follow failed", e)
            }
        }
    }

    fun unfollowUser(followerNickname: String, followingNickname: String) {
        viewModelScope.launch {
            try {
                repository.unfollowUser(followerNickname, followingNickname)
            } catch (e: Exception) {
                Log.e("Social", "Unfollow failed", e)
            }
        }
    }

    fun markAllAsRead(nickname: String) {
        if (nickname.isBlank()) return
        val signedInUid =
            FirebaseWriteAccess.signedInUid(FirebaseAuth.getInstance().currentUser?.uid)
                ?: return
        if (!FirebaseWriteAccess.canMarkNotificationsRead(signedInUid, signedInUid)) return

        viewModelScope.launch {
            val db = FirebaseFirestore.getInstance()
            try {
                val unreadDocs =
                    db
                        .collection(FirestorePaths.USERS)
                        .document(signedInUid)
                        .collection(FirestorePaths.NOTIFICATIONS)
                        .whereEqualTo("isRead", false)
                        .get()
                        .await()
                if (unreadDocs.isEmpty) return@launch
                val batch = db.batch()
                unreadDocs.documents.forEach { doc ->
                    batch.update(doc.reference, "isRead", true)
                }
                batch.commit().await()
            } catch (e: Exception) {
                Log.e("Notifications", "Failed to mark as read", e)
            }
        }
    }

    private suspend fun writeFollowNotification(followingNickname: String) {
        val fromUid =
            FirebaseWriteAccess.signedInUid(FirebaseAuth.getInstance().currentUser?.uid)
                ?: return
        val follower = repository.getUserById(fromUid)
        val followerNickname = follower?.nickname?.takeIf { it.isNotBlank() } ?: return
        val target = repository.getUserByNickname(followingNickname) ?: return
        if (target.id == fromUid) return
        val notification =
            FirebaseWriteAccess.followNotificationPayload(
                fromUid = fromUid,
                followerNickname = followerNickname,
                time = System.currentTimeMillis(),
            ) ?: return

        FirebaseFirestore
            .getInstance()
            .collection(FirestorePaths.USERS)
            .document(target.id)
            .collection(FirestorePaths.NOTIFICATIONS)
            .add(notification)
            .await()
    }

    fun getFollowers(nickname: String): Flow<List<String>> = repository.observeFollowers(nickname)

    fun getFollowing(nickname: String): Flow<List<String>> = repository.observeFollowing(nickname)

    @SuppressLint("RestrictedApi")
    fun getUserByNicknameLive(nickname: String): LiveData<User?> {
        val userLiveData = MutableLiveData<User?>()
        viewModelScope.launch {
            val user = repository.getUserByNickname(nickname)
            userLiveData.postValue(user)
        }
        return userLiveData
    }

    fun getAllUsers(): Flow<List<User>> = repository.observeAllUsers()

    fun getNotification(nickname: String): Flow<List<NotificationModel>> = callbackFlow {
        val signedInUid =
            FirebaseWriteAccess.signedInUid(FirebaseAuth.getInstance().currentUser?.uid)
        if (signedInUid == null || nickname.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val db = FirebaseFirestore.getInstance()
        val notificationsRegistration =
            db
                .collection(FirestorePaths.USERS)
                .document(signedInUid)
                .collection(FirestorePaths.NOTIFICATIONS)
                .orderBy("time", Query.Direction.DESCENDING)
                .addSnapshotListener { notificationSnapshots, notificationException ->
                    if (notificationException != null) {
                        Log.e("Firestore", "Notification Error", notificationException)
                        return@addSnapshotListener
                    }
                    val list =
                        notificationSnapshots?.documents?.mapNotNull { doc ->
                            // Read isRead from the document explicitly — Kotlin Boolean
                            // "isRead" often fails to map via toObject alone.
                            NotificationModel(
                                id = doc.id,
                                title = doc.getString("title").orEmpty(),
                                message = doc.getString("message").orEmpty(),
                                isRead = doc.getBoolean("isRead") ?: false,
                                time = doc.getLong("time") ?: 0L,
                            )
                        } ?: emptyList()
                    trySend(list)
                }
        awaitClose {
            notificationsRegistration.remove()
        }
    }
}
