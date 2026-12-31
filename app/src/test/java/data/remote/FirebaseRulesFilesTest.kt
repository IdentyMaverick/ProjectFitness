package data.remote

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseRulesFilesTest {
    @Test
    fun firestoreRulesLockLeaderboardFollowsAndNotifications() {
        val rules = readRepoFile("firestore.rules")
        assertTrue(rules.contains("match /googlecloudleaderboard/{entryId}"))
        assertTrue(rules.contains("request.resource.data.userId == request.auth.uid"))
        assertTrue(rules.contains("match /googlecloudworkouts/{sessionId}"))
        assertTrue(rules.contains("allow write: if isOwner(userId)"))
        assertTrue(rules.contains("match /followers/{followId}"))
        assertTrue(rules.contains("request.resource.data.followerUid == request.auth.uid"))
        assertTrue(rules.contains("match /notifications/{notificationId}"))
        assertTrue(rules.contains("allow read: if isOwner(userId)"))
        assertTrue(rules.contains("request.resource.data.fromUid == request.auth.uid"))
        assertTrue(rules.contains("affectedKeys().hasOnly(['isRead'])"))
    }

    @Test
    fun storageRulesKeepProofsAndProfilePhotosOnOwnerPaths() {
        val rules = readRepoFile("storage.rules")
        assertTrue(rules.contains("match /profile_photos/{userId}/{fileName}"))
        assertTrue(rules.contains("request.auth.uid == userId"))
        assertTrue(rules.contains("match /proofs/{fileName}"))
        assertTrue(rules.contains("fileName.matches(request.auth.uid + '_.*\\\\.mp4')"))
        assertTrue(rules.contains("match /cloudgoogle/{allPaths=**}"))
    }

    @Test
    fun firebaseJsonPointsAtOwnedRuleFiles() {
        val json = readRepoFile("firebase.json")
        assertTrue(json.contains("\"rules\": \"firestore.rules\""))
        assertTrue(json.contains("\"rules\": \"storage.rules\""))
        assertTrue(json.contains("\"indexes\": \"firestore.indexes.json\""))
    }

    @Test
    fun firestoreIndexesCoverVerifiedLeaderboardQuery() {
        val indexes = readRepoFile("firestore.indexes.json")
        assertTrue(indexes.contains("googlecloudleaderboard"))
        assertTrue(indexes.contains("verificationStatus"))
        assertTrue(indexes.contains("exerciseName"))
        assertTrue(indexes.contains("\"weight\""))
    }

    private fun readRepoFile(name: String): String {
        val candidates =
            listOf(
                File(name),
                File("../$name"),
                File("../../$name"),
            )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("Could not find $name from ${File(".").canonicalPath}")
        return file.readText()
    }
}
