package com.example.data.cloud

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Real Firebase Firestore cloud sync repository targeting the app's provisioned named database.
 * Keeps Room strictly as a local cache/fallback while syncing multi-user posts, profiles,
 * likes, comments, shares, views, and follows in real time across devices.
 */
class FirebaseCloudSyncRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in to use cloud features.")
    }

    /**
     * Verifies server-assigned Firebase Custom Claim `admin == true` directly from the signed ID token.
     * Never trusts client-side Room roles or editable Firestore profile fields.
     * Fails closed (returns false) whenever unauthenticated or claim is absent/non-boolean.
     */
    suspend fun verifyAdminCustomClaim(forceRefresh: Boolean = false): Result<Boolean> {
        val currentUser = auth.currentUser ?: return Result.success(false)
        return try {
            val tokenResult = currentUser.getIdToken(forceRefresh).await()
            val isAdmin = tokenResult.claims["admin"] == true
            Result.success(isAdmin)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchIdToken(forceRefresh: Boolean = false): String {
        val currentUser = auth.currentUser ?: return ""
        return try {
            currentUser.getIdToken(forceRefresh).await().token.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Ensures a user document exists in Firestore.
     * Returns Result.success(true) if the user document already existed (returning user),
     * or Result.success(false) if a brand-new profile document was just created.
     */
    suspend fun upsertSignedInUser(
        displayName: String,
        handle: String,
        avatarUrl: String
    ): Result<Boolean> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            val safeName = displayName.trim().ifBlank { "Creator BD" }.take(50)
            val safeHandle = handle.trim().ifBlank { "@creator_${uid.takeLast(4)}" }.take(40)
            val safeAvatar = avatarUrl.trim().takeIf { it.startsWith("https://") }.orEmpty().take(500)
            if (!snapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "username" to safeName,
                    "handle" to safeHandle,
                    "bio" to "",
                    "avatarUrl" to safeAvatar,
                    "balance" to 0L,
                    "followersCount" to 0L,
                    "followingCount" to 0L,
                    "strikeCount" to 0L,
                    "accountStatus" to "ACTIVE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(false)
            } else {
                // Only update timestamp so custom display name, username, and avatar stay intact on repeat logins
                docRef.update(mapOf("updatedAt" to FieldValue.serverTimestamp())).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchUserProfile(uid: String): Result<CloudUser?> {
        val docPath = "users/$uid"
        return try {
            val snapshot = db.collection("users").document(uid).get().await()
            if (!snapshot.exists()) {
                Result.success(null)
            } else {
                Result.success(
                    snapshot.toObject(
                        CloudUser::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCloudProfile(
        displayName: String,
        bio: String,
        handle: String? = null,
        avatarUrl: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val safeName = displayName.trim().ifBlank { "Creator BD" }.take(50)
            val safeBio = bio.trim().take(200)
            val safeHandle = handle?.trim()?.takeIf { it.isNotBlank() }?.let { raw ->
                (if (raw.startsWith("@")) raw else "@$raw").take(40)
            }
            val safeAvatar = avatarUrl?.trim()?.takeIf { it.isBlank() || it.startsWith("https://") }?.take(500)

            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "username" to safeName,
                    "handle" to (safeHandle ?: "@creator_${uid.takeLast(4)}"),
                    "bio" to safeBio,
                    "avatarUrl" to safeAvatar.orEmpty(),
                    "balance" to 0L,
                    "followersCount" to 0L,
                    "followingCount" to 0L,
                    "strikeCount" to 0L,
                    "accountStatus" to "ACTIVE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "username" to safeName,
                    "bio" to safeBio,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeHandle != null) {
                    updates["handle"] = safeHandle
                }
                if (safeAvatar != null) {
                    updates["avatarUrl"] = safeAvatar
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observePublicPosts(): Flow<List<CloudVideoPost>> = flow {
        val uid = requireUserId()
        val path = "posts"
        emitAll(
            db.collection("posts")
                .whereEqualTo("visibility", "PUBLIC")
                .whereEqualTo("status", "ACTIVE")
                .whereEqualTo("moderationStatus", "APPROVED")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudVideoPost::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyPosts(): Flow<List<CloudVideoPost>> = flow {
        val uid = requireUserId()
        val path = "posts"
        emitAll(
            db.collection("posts")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudVideoPost::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeComments(postId: String): Flow<List<CloudComment>> = flow {
        val uid = requireUserId()
        if (postId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "posts/$postId/comments"
        emitAll(
            db.collection("posts").document(postId).collection("comments")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudComment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeFollowingIds(): Flow<Set<String>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/following"
        emitAll(
            db.collection("users").document(uid).collection("following")
                .snapshots()
                .map { snapshot -> snapshot.documents.map { it.id }.toSet() }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Publishes a video/photo metadata record to Firestore ONLY when mediaUrl is a real HTTPS URL
     * (e.g. from Cloudinary), preventing broken file:// URIs from showing up on other users' phones.
     */
    suspend fun publishCloudPost(
        creatorName: String,
        creatorHandle: String,
        creatorAvatar: String,
        title: String,
        caption: String,
        category: String,
        mediaUrl: String,
        mediaType: String,
        visibility: String,
        moderationStatus: String,
        durationSec: Int,
        fileSizeBytes: Long
    ): Result<String> {
        var docPath = "posts"
        return try {
            val uid = requireUserId()
            require(mediaUrl.startsWith("https://")) {
                "Only cloud HTTPS media URLs can be published for other users."
            }
            val docRef = db.collection("posts").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "creatorName" to creatorName.trim().ifBlank { "Creator BD" }.take(50),
                "creatorHandle" to creatorHandle.trim().ifBlank { "@creator" }.take(40),
                "creatorAvatar" to creatorAvatar.take(500),
                "title" to title.trim().take(100),
                "caption" to caption.trim().take(500),
                "category" to category.trim().ifBlank { "General" }.take(50),
                "mediaUrl" to mediaUrl.trim().take(500),
                "mediaType" to mediaType.take(32),
                "durationSec" to durationSec.toLong().coerceIn(0L, 3600L),
                "fileSizeBytes" to fileSizeBytes.coerceIn(0L, 104857600L),
                "visibility" to visibility.take(32),
                "status" to "ACTIVE",
                "moderationStatus" to moderationStatus.take(32),
                "likeCount" to 0L,
                "commentCount" to 0L,
                "shareCount" to 0L,
                "viewCount" to 0L,
                "sponsored" to false,
                "adInstallUrl" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudPost(postId: String): Result<Unit> {
        val docPath = "posts/$postId"
        return try {
            requireUserId()
            require(postId.isNotBlank()) { "Post ID required" }
            db.collection("posts").document(postId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleLike(postId: String): Result<Boolean> {
        val docPath = "posts/$postId"
        return try {
            val uid = requireUserId()
            val postRef = db.collection("posts").document(postId)
            val likeRef = postRef.collection("likes").document(uid)
            val existing = likeRef.get().await()
            val batch = db.batch()
            val nowLiked = if (existing.exists()) {
                batch.delete(likeRef)
                batch.update(
                    postRef,
                    mapOf(
                        "likeCount" to FieldValue.increment(-1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                false
            } else {
                batch.set(
                    likeRef,
                    mapOf(
                        "userId" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    postRef,
                    mapOf(
                        "likeCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                true
            }
            batch.commit().await()
            Result.success(nowLiked)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addComment(
        postId: String,
        authorName: String,
        authorHandle: String,
        text: String
    ): Result<Unit> {
        val cleanText = text.trim()
        if (cleanText.isBlank()) return Result.failure(IllegalArgumentException("Comment cannot be empty"))
        val docPath = "posts/$postId/comments"
        return try {
            val uid = requireUserId()
            val postRef = db.collection("posts").document(postId)
            val commentRef = postRef.collection("comments").document()
            val batch = db.batch()
            batch.set(
                commentRef,
                mapOf(
                    "userId" to uid,
                    "authorName" to authorName.trim().ifBlank { "Creator BD" }.take(50),
                    "authorHandle" to authorHandle.trim().ifBlank { "@creator" }.take(40),
                    "text" to cleanText.take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                postRef,
                mapOf(
                    "commentCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun incrementShare(postId: String): Result<Unit> = safeIncrementCounter(postId, "shareCount")

    suspend fun incrementView(postId: String): Result<Unit> = safeIncrementCounter(postId, "viewCount")

    private suspend fun safeIncrementCounter(postId: String, field: String): Result<Unit> {
        val docPath = "posts/$postId"
        return try {
            requireUserId()
            if (postId.isBlank()) return Result.success(Unit)
            db.collection("posts").document(postId).update(
                mapOf(
                    field to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleFollow(targetUserId: String): Result<Boolean> {
        val docPath = "users/${auth.currentUser?.uid ?: "none"}/following/$targetUserId"
        return try {
            val uid = requireUserId()
            if (targetUserId.isBlank() || targetUserId == uid) return Result.success(false)
            val followRef = db.collection("users").document(uid).collection("following").document(targetUserId)
            val existing = followRef.get().await()
            if (existing.exists()) {
                followRef.delete().await()
                Result.success(false)
            } else {
                followRef.set(
                    mapOf(
                        "targetUserId" to targetUserId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
