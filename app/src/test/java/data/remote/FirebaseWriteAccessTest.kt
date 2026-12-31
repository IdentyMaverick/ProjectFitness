package data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseWriteAccessTest {
    @Test
    fun signedInUserCanWriteOwnLeaderboardOnly() {
        assertTrue(FirebaseWriteAccess.canWriteOwnLeaderboard("user-a", "user-a"))
        assertFalse(FirebaseWriteAccess.canWriteOwnLeaderboard("user-a", "user-b"))
        assertFalse(FirebaseWriteAccess.canWriteOwnLeaderboard(null, "user-a"))
        assertFalse(FirebaseWriteAccess.canWriteOwnLeaderboard("", "user-a"))
    }

    @Test
    fun signedInUserCanWriteOwnHistoryOnly() {
        assertTrue(FirebaseWriteAccess.canWriteOwnHistory("user-a", "user-a"))
        assertFalse(FirebaseWriteAccess.canWriteOwnHistory("user-a", "user-b"))
        assertFalse(FirebaseWriteAccess.canWriteOwnHistory(null, "user-a"))
        assertFalse(FirebaseWriteAccess.canWriteOwnHistory("", "user-a"))
        assertFalse(FirebaseWriteAccess.canWriteOwnHistory("user-a", ""))
    }

    @Test
    fun leaderboardDocumentIdUsesOwnerAndExercise() {
        assertEquals(
            "user-a_Bench Press",
            FirebaseWriteAccess.leaderboardDocumentId("user-a", "Bench Press"),
        )
    }

    @Test
    fun autoLeaderboardCreateStartsUnverified() {
        val payload =
            FirebaseWriteAccess.autoLeaderboardPayload(
                signedInUid = "user-a",
                exerciseName = "Squat",
                weight = 120.0,
                userName = "athlete",
                existingWeight = null,
                existingProofUrl = null,
                existingStatus = null,
            )
        assertNotNull(payload)
        assertEquals("user-a", payload!!["userId"])
        assertEquals(FirebaseWriteAccess.STATUS_NOT_VERIFIED, payload["verificationStatus"])
        assertEquals("", payload["proofUrl"])
    }

    @Test
    fun autoLeaderboardUpdateKeepsVerifiedProof() {
        val payload =
            FirebaseWriteAccess.autoLeaderboardPayload(
                signedInUid = "user-a",
                exerciseName = "Squat",
                weight = 140.0,
                userName = "athlete",
                existingWeight = 120.0,
                existingProofUrl = "https://example.test/proof.mp4",
                existingStatus = FirebaseWriteAccess.STATUS_VERIFIED,
            )
        assertNotNull(payload)
        assertEquals(FirebaseWriteAccess.STATUS_VERIFIED, payload!!["verificationStatus"])
        assertEquals("https://example.test/proof.mp4", payload["proofUrl"])
        assertEquals(140.0, payload["weight"])
    }

    @Test
    fun autoLeaderboardRejectsEqualOrLowerWeight() {
        assertNull(
            FirebaseWriteAccess.autoLeaderboardPayload(
                signedInUid = "user-a",
                exerciseName = "Squat",
                weight = 120.0,
                userName = "athlete",
                existingWeight = 120.0,
                existingProofUrl = null,
                existingStatus = FirebaseWriteAccess.STATUS_NOT_VERIFIED,
            ),
        )
    }

    @Test
    fun proofUploadKeepsExistingWeightWhenSubmitWeightIsZero() {
        val payload =
            FirebaseWriteAccess.proofLeaderboardPayload(
                signedInUid = "user-a",
                exerciseName = "Deadlift",
                proofUrl = "https://example.test/proof.mp4",
                nickname = "",
                submittedWeight = 0.0,
                existingWeight = 180.0,
            )
        assertNotNull(payload)
        assertEquals(180.0, payload!!["weight"])
        assertEquals(FirebaseWriteAccess.STATUS_PENDING, payload["verificationStatus"])
        assertFalse(payload.containsKey("userName"))
    }

    @Test
    fun proofUploadRejectsZeroWeightWithoutExistingEntry() {
        assertNull(
            FirebaseWriteAccess.proofLeaderboardPayload(
                signedInUid = "user-a",
                exerciseName = "Deadlift",
                proofUrl = "https://example.test/proof.mp4",
                nickname = "athlete",
                submittedWeight = 0.0,
                existingWeight = null,
            ),
        )
    }

    @Test
    fun followPayloadRequiresDistinctSignedInUsers() {
        val payload =
            FirebaseWriteAccess.followPayload(
                followerUid = "user-a",
                followingUid = "user-b",
                followerNickname = "alpha",
                followingNickname = "beta",
            )
        assertNotNull(payload)
        assertEquals("user-a", payload!!["followerUid"])
        assertEquals("user-b", payload["followingUid"])
        assertEquals(
            "user-a_user-b",
            FirebaseWriteAccess.followDocumentId("user-a", "user-b"),
        )
        assertNull(
            FirebaseWriteAccess.followPayload(
                followerUid = "user-a",
                followingUid = "user-a",
                followerNickname = "alpha",
                followingNickname = "alpha",
            ),
        )
    }

    @Test
    fun unfollowAllowsOwnUidAndLegacyNicknameOnly() {
        assertTrue(
            FirebaseWriteAccess.canDeleteFollow(
                signedInUid = "user-a",
                signedInNickname = "alpha",
                followerUid = "user-a",
                followerNickname = "alpha",
            ),
        )
        assertFalse(
            FirebaseWriteAccess.canDeleteFollow(
                signedInUid = "user-a",
                signedInNickname = "alpha",
                followerUid = "user-b",
                followerNickname = "alpha",
            ),
        )
        assertTrue(
            FirebaseWriteAccess.canDeleteFollow(
                signedInUid = "user-a",
                signedInNickname = "alpha",
                followerUid = null,
                followerNickname = "alpha",
            ),
        )
        assertFalse(
            FirebaseWriteAccess.canDeleteFollow(
                signedInUid = "user-a",
                signedInNickname = "alpha",
                followerUid = "",
                followerNickname = "beta",
            ),
        )
    }

    @Test
    fun followNotificationIsUnreadAndStampedWithWriter() {
        val payload =
            FirebaseWriteAccess.followNotificationPayload(
                fromUid = "user-a",
                followerNickname = "alpha",
                time = 10L,
            )
        assertNotNull(payload)
        assertEquals(FirebaseWriteAccess.FOLLOW_TITLE, payload!!["title"])
        assertEquals("alpha has followed you.", payload["message"])
        assertEquals(false, payload["isRead"])
        assertEquals("user-a", payload["fromUid"])
    }

    @Test
    fun notificationsCanBeMarkedReadOnlyByInboxOwner() {
        assertTrue(FirebaseWriteAccess.canMarkNotificationsRead("user-a", "user-a"))
        assertFalse(FirebaseWriteAccess.canMarkNotificationsRead("user-a", "user-b"))
    }

    @Test
    fun storagePathsStayUnderTheSignedInUser() {
        assertEquals(
            "proofs/user-a_Squat_nonce.mp4",
            FirebaseWriteAccess.proofStoragePath("user-a", "Squat", "nonce"),
        )
        assertEquals(
            "profile_photos/user-a/profile.jpg",
            FirebaseWriteAccess.profilePhotoPath("user-a"),
        )
        assertTrue(FirebaseWriteAccess.canUploadProof("user-a", "user-a"))
        assertFalse(FirebaseWriteAccess.canUploadProof("user-a", "user-b"))
        assertTrue(FirebaseWriteAccess.canUploadProfilePhoto("user-a", "user-a"))
        assertFalse(FirebaseWriteAccess.canUploadProfilePhoto("user-a", "user-b"))
    }
}
