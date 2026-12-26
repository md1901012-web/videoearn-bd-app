package com.example.data.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val handle: String = "",
    val bio: String = "",
    val avatarUrl: String = "",
    val balance: Long = 0L,
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val strikeCount: Long = 0L,
    val accountStatus: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudVideoPost(
    @DocumentId val id: String = "",
    val userId: String = "",
    val creatorName: String = "",
    val creatorHandle: String = "",
    val creatorAvatar: String = "",
    val title: String = "",
    val caption: String = "",
    val category: String = "General",
    val mediaUrl: String = "",
    val mediaType: String = "VIDEO",
    val durationSec: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val visibility: String = "PUBLIC",
    val status: String = "ACTIVE",
    val moderationStatus: String = "APPROVED",
    val likeCount: Long = 0L,
    val commentCount: Long = 0L,
    val shareCount: Long = 0L,
    val viewCount: Long = 0L,
    @get:PropertyName("sponsored") @PropertyName("sponsored") val sponsored: Boolean = false,
    val adInstallUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudComment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val authorHandle: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudFollow(
    @DocumentId val id: String = "",
    val targetUserId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
