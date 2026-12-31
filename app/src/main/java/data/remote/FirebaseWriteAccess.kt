package data.remote

/**
 * Client-side write guards that match [firestore.rules] and [storage.rules].
 * Firestore still enforces the same ownership checks after a live rules deploy.
 */
object FirebaseWriteAccess {
    const val STATUS_NOT_VERIFIED = "notVerified"
    const val STATUS_PENDING = "pendent"
    const val STATUS_VERIFIED = "verified"
    const val FOLLOW_TITLE = "Follow"

    fun signedInUid(uid: String?): String? = uid?.takeIf { it.isNotBlank() }

    fun leaderboardDocumentId(uid: String, exerciseName: String): String = "${uid}_$exerciseName"

    fun proofStoragePath(uid: String, exerciseName: String, nonce: String): String =
        "proofs/${uid}_${exerciseName}_$nonce.mp4"

    fun profilePhotoPath(uid: String): String = "profile_photos/$uid/profile.jpg"

    fun followDocumentId(followerUid: String, followingUid: String): String =
        "${followerUid}_$followingUid"

    fun canWriteOwnLeaderboard(signedInUid: String?, entryUserId: String): Boolean {
        val uid = signedInUid(signedInUid) ?: return false
        return uid == entryUserId
    }

    fun canWriteOwnHistory(signedInUid: String?, targetUid: String): Boolean {
        val uid = signedInUid(signedInUid) ?: return false
        return targetUid.isNotBlank() && uid == targetUid
    }

    fun canUploadProof(signedInUid: String?, requestedUid: String): Boolean =
        canWriteOwnLeaderboard(signedInUid, requestedUid)

    fun canUploadProfilePhoto(signedInUid: String?, requestedUid: String): Boolean =
        canWriteOwnLeaderboard(signedInUid, requestedUid)

    fun canMarkNotificationsRead(signedInUid: String?, inboxUid: String): Boolean =
        canWriteOwnLeaderboard(signedInUid, inboxUid)

    fun canDeleteFollow(
        signedInUid: String?,
        signedInNickname: String,
        followerUid: String?,
        followerNickname: String,
    ): Boolean {
        val uid = signedInUid(signedInUid) ?: return false
        if (!followerUid.isNullOrBlank()) return followerUid == uid
        return signedInNickname.isNotBlank() && followerNickname == signedInNickname
    }

    fun preservedVerificationStatus(existingStatus: String?): String {
        return when (existingStatus) {
            STATUS_VERIFIED, STATUS_PENDING, STATUS_NOT_VERIFIED -> existingStatus
            else -> STATUS_NOT_VERIFIED
        }
    }

    fun autoLeaderboardPayload(
        signedInUid: String,
        exerciseName: String,
        weight: Double,
        userName: String,
        existingWeight: Double?,
        existingProofUrl: String?,
        existingStatus: String?,
    ): Map<String, Any>? {
        if (exerciseName.isBlank() || weight <= 0.0) return null
        if (existingWeight != null && weight <= existingWeight) return null
        val payload =
            mutableMapOf<String, Any>(
                "userId" to signedInUid,
                "exerciseName" to exerciseName,
                "weight" to weight,
                "userName" to userName,
                "verificationStatus" to preservedVerificationStatus(existingStatus),
            )
        if (!existingProofUrl.isNullOrBlank()) {
            payload["proofUrl"] = existingProofUrl
        } else if (existingWeight == null) {
            payload["proofUrl"] = ""
        }
        return payload
    }

    fun proofLeaderboardPayload(
        signedInUid: String,
        exerciseName: String,
        proofUrl: String,
        nickname: String,
        submittedWeight: Double,
        existingWeight: Double?,
    ): Map<String, Any>? {
        if (exerciseName.isBlank() || proofUrl.isBlank()) return null
        val weight =
            when {
                submittedWeight > 0.0 && (existingWeight == null || submittedWeight >= existingWeight) ->
                    submittedWeight
                existingWeight != null && existingWeight > 0.0 -> existingWeight
                else -> return null
            }
        val payload =
            mutableMapOf<String, Any>(
                "userId" to signedInUid,
                "exerciseName" to exerciseName,
                "proofUrl" to proofUrl,
                "verificationStatus" to STATUS_PENDING,
                "weight" to weight,
            )
        if (nickname.isNotBlank()) {
            payload["userName"] = nickname
        }
        return payload
    }

    fun followPayload(
        followerUid: String,
        followingUid: String,
        followerNickname: String,
        followingNickname: String,
    ): Map<String, String>? {
        if (followerUid.isBlank() || followingUid.isBlank()) return null
        if (followerUid == followingUid) return null
        if (followerNickname.isBlank() || followingNickname.isBlank()) return null
        if (followerNickname == followingNickname) return null
        return mapOf(
            "followerUid" to followerUid,
            "followingUid" to followingUid,
            "followerId" to followerNickname,
            "followingId" to followingNickname,
        )
    }

    fun followNotificationPayload(
        fromUid: String,
        followerNickname: String,
        time: Long,
    ): Map<String, Any>? {
        if (fromUid.isBlank() || followerNickname.isBlank()) return null
        return mapOf(
            "title" to FOLLOW_TITLE,
            "message" to "$followerNickname has followed you.",
            "isRead" to false,
            "time" to time,
            "fromUid" to fromUid,
        )
    }
}
