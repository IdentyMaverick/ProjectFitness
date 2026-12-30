package data.remote

import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.tasks.await

class StorageRepository(private val storage: FirebaseStorage = FirebaseStorage.getInstance()) {
    suspend fun uploadProfilePhoto(uid: String, uri: Uri): String {
        val signedInUid =
            FirebaseWriteAccess.signedInUid(FirebaseAuth.getInstance().currentUser?.uid)
                ?: error("Not signed in")
        if (!FirebaseWriteAccess.canUploadProfilePhoto(signedInUid, uid)) {
            error("Cannot upload another user's profile photo")
        }
        val ref = storage.reference.child(FirebaseWriteAccess.profilePhotoPath(signedInUid))
        ref.putFile(uri).await()
        return ref.downloadUrl.await().toString()
    }
}
