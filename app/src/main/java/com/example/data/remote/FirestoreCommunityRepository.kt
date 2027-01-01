package com.example.data.remote

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FirestoreCommunityRepository(private val db: FirebaseFirestore) {

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in with Google to participate in the Community.")

    private fun currentUserIsAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email?.trim()?.equals(COMMUNITY_ADMIN_EMAIL, ignoreCase = true) == true
    }

    fun observePosts(): Flow<List<CommunityPost>> = flow {
        val uid = requireUserId()
        val path = "community_posts"
        emitAll(
            db.collection("community_posts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc -> doc.toCommunityPost() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeComments(postId: String): Flow<List<CommunityComment>> = flow {
        val uid = requireUserId()
        val path = "community_posts/$postId/comments"
        emitAll(
            db.collection("community_posts").document(postId)
                .collection("comments")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(200)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc -> doc.toCommunityComment(postId) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createPost(
        authorName: String,
        authorPhotoUrl: String?,
        authorIsPro: Boolean,
        gameTag: String,
        postType: CommunityPostType,
        rating: Int?,
        text: String,
        imageBase64: String? = null,
        clipUrl: String? = null
    ): Result<Unit> {
        val postId = UUID.randomUUID().toString()
        val docPath = "community_posts/$postId"
        return try {
            val uid = requireUserId()
            val cleanName = authorName.trim().take(100).ifBlank { "Player" }
            val cleanTag = gameTag.trim().take(80)
            val cleanText = text.trim().take(COMMUNITY_POST_MAX_LENGTH)
            val cleanImage = imageBase64?.trim()?.takeIf { it.isNotEmpty() }
            val cleanClip = clipUrl?.trim()?.takeIf { it.isNotEmpty() }
            require(cleanTag.isNotEmpty()) { "Please enter a game tag." }
            require(cleanText.isNotEmpty()) { "Please write something before publishing." }
            require(cleanImage == null || cleanImage.length <= COMMUNITY_IMAGE_BASE64_MAX_LENGTH) {
                "Attached image is too large. Please pick another photo."
            }
            require(cleanClip == null || CommunityMediaHelper.parseClipUrl(cleanClip) != null) {
                "Please enter a valid https:// video clip link."
            }

            val payload = mutableMapOf<String, Any>(
                "authorId" to uid,
                "authorName" to cleanName,
                "authorIsPro" to authorIsPro,
                "gameTag" to cleanTag,
                "postType" to postType.key,
                "text" to cleanText,
                "edited" to false,
                "likeCount" to 0,
                "commentCount" to 0,
                "likedBy" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanPhoto = authorPhotoUrl?.trim()?.takeIf { it.startsWith("https://") }?.take(500)
            if (cleanPhoto != null) {
                payload["authorPhotoUrl"] = cleanPhoto
            }
            if (rating != null && rating in 1..5) {
                payload["rating"] = rating
            }
            if (cleanImage != null) {
                payload["imageBase64"] = cleanImage
            }
            if (cleanClip != null) {
                payload["clipUrl"] = cleanClip
            }

            db.collection("community_posts").document(postId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePost(
        postId: String,
        gameTag: String,
        postType: CommunityPostType,
        rating: Int?,
        text: String,
        imageBase64: String? = null,
        clipUrl: String? = null
    ): Result<Unit> {
        val docPath = "community_posts/$postId"
        return try {
            requireUserId()
            val cleanTag = gameTag.trim().take(80)
            val cleanText = text.trim().take(COMMUNITY_POST_MAX_LENGTH)
            val cleanImage = imageBase64?.trim()?.takeIf { it.isNotEmpty() }
            val cleanClip = clipUrl?.trim()?.takeIf { it.isNotEmpty() }
            require(cleanTag.isNotEmpty()) { "Please enter a game tag." }
            require(cleanText.isNotEmpty()) { "Please write something before saving." }
            require(cleanImage == null || cleanImage.length <= COMMUNITY_IMAGE_BASE64_MAX_LENGTH) {
                "Attached image is too large. Please pick another photo."
            }
            require(cleanClip == null || CommunityMediaHelper.parseClipUrl(cleanClip) != null) {
                "Please enter a valid https:// video clip link."
            }

            val updates = mutableMapOf<String, Any>(
                "gameTag" to cleanTag,
                "postType" to postType.key,
                "text" to cleanText,
                "edited" to true,
                "updatedAt" to FieldValue.serverTimestamp(),
                "rating" to if (rating != null && rating in 1..5) rating else FieldValue.delete(),
                "imageBase64" to (cleanImage ?: FieldValue.delete()),
                "clipUrl" to (cleanClip ?: FieldValue.delete())
            )

            db.collection("community_posts").document(postId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleLike(postId: String): Result<Unit> {
        val docPath = "community_posts/$postId"
        return try {
            val uid = requireUserId()
            val postRef = db.collection("community_posts").document(postId)
            db.runTransaction { transaction ->
                val snapshot = transaction.get(postRef)
                if (!snapshot.exists()) return@runTransaction
                val currentLikedBy = (snapshot.get("likedBy") as? List<*>)
                    ?.mapNotNull { it as? String }
                    .orEmpty()
                val currentCount = (snapshot.get("likeCount") as? Number)?.toLong() ?: 0L
                val alreadyLiked = uid in currentLikedBy
                val updatedLikedBy = if (alreadyLiked) {
                    currentLikedBy.filterNot { it == uid }
                } else {
                    (currentLikedBy + uid).distinct()
                }
                val updatedCount = if (alreadyLiked) {
                    (currentCount - 1L).coerceAtLeast(0L)
                } else {
                    currentCount + 1L
                }
                transaction.update(
                    postRef,
                    mapOf(
                        "likedBy" to updatedLikedBy,
                        "likeCount" to updatedCount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addComment(
        postId: String,
        authorName: String,
        authorPhotoUrl: String?,
        authorIsPro: Boolean,
        text: String
    ): Result<Unit> {
        val commentId = UUID.randomUUID().toString()
        val path = "community_posts/$postId/comments/$commentId"
        return try {
            val uid = requireUserId()
            val cleanName = authorName.trim().take(100).ifBlank { "Player" }
            val cleanText = text.trim().take(COMMUNITY_COMMENT_MAX_LENGTH)
            require(cleanText.isNotEmpty()) { "Comment cannot be empty." }

            val postRef = db.collection("community_posts").document(postId)
            val commentRef = postRef.collection("comments").document(commentId)

            val payload = mutableMapOf<String, Any>(
                "postId" to postId,
                "authorId" to uid,
                "authorName" to cleanName,
                "authorIsPro" to authorIsPro,
                "text" to cleanText,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanPhoto = authorPhotoUrl?.trim()?.takeIf { it.startsWith("https://") }?.take(500)
            if (cleanPhoto != null) {
                payload["authorPhotoUrl"] = cleanPhoto
            }

            db.runTransaction { transaction ->
                val postSnap = transaction.get(postRef)
                if (!postSnap.exists()) {
                    throw IllegalStateException("This post no longer exists.")
                }
                val nextCount = ((postSnap.get("commentCount") as? Number)?.toLong() ?: 0L) + 1L
                transaction.set(commentRef, payload)
                transaction.update(
                    postRef,
                    mapOf(
                        "commentCount" to nextCount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteComment(postId: String, commentId: String): Result<Unit> {
        val path = "community_posts/$postId/comments/$commentId"
        return try {
            requireUserId()
            val postRef = db.collection("community_posts").document(postId)
            val commentRef = postRef.collection("comments").document(commentId)

            db.runTransaction { transaction ->
                val postSnap = transaction.get(postRef)
                val commentSnap = transaction.get(commentRef)
                if (!commentSnap.exists()) return@runTransaction
                transaction.delete(commentRef)
                if (postSnap.exists()) {
                    val currentCount = (postSnap.get("commentCount") as? Number)?.toLong() ?: 0L
                    val nextCount = (currentCount - 1L).coerceAtLeast(0L)
                    if (nextCount != currentCount) {
                        transaction.update(
                            postRef,
                            mapOf(
                                "commentCount" to nextCount,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> {
        val path = "community_posts/$postId"
        return try {
            requireUserId()
            val postRef = db.collection("community_posts").document(postId)
            // When moderating as admin, best-effort clean up child comments too
            if (currentUserIsAdmin()) {
                val commentsSnap = postRef.collection("comments").get().await()
                if (!commentsSnap.isEmpty) {
                    val batch = db.batch()
                    commentsSnap.documents.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            postRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun DocumentSnapshot.toCommunityPost(): CommunityPost? {
        val text = getString("text").orEmpty()
        if (text.isBlank()) return null
        val likedByList = (get("likedBy") as? List<*>)
            ?.mapNotNull { it as? String }
            .orEmpty()
        val safeRating = (get("rating") as? Number)?.toInt()?.takeIf { it in 1..5 }
        return CommunityPost(
            id = id,
            authorId = getString("authorId").orEmpty(),
            authorName = getString("authorName")?.ifBlank { "Player" } ?: "Player",
            authorPhotoUrl = getString("authorPhotoUrl")?.takeIf { it.isNotBlank() },
            authorIsPro = getBoolean("authorIsPro") ?: false,
            gameTag = getString("gameTag").orEmpty(),
            postType = getString("postType") ?: CommunityPostType.DISCUSSION.key,
            rating = safeRating,
            text = text,
            imageBase64 = getString("imageBase64")?.takeIf { it.isNotBlank() },
            clipUrl = getString("clipUrl")?.takeIf { it.isNotBlank() },
            edited = getBoolean("edited") ?: false,
            likeCount = (get("likeCount") as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
            commentCount = (get("commentCount") as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
            likedBy = likedByList,
            createdAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    private fun DocumentSnapshot.toCommunityComment(parentPostId: String): CommunityComment? {
        val text = getString("text").orEmpty()
        if (text.isBlank()) return null
        return CommunityComment(
            id = id,
            postId = getString("postId") ?: parentPostId,
            authorId = getString("authorId").orEmpty(),
            authorName = getString("authorName")?.ifBlank { "Player" } ?: "Player",
            authorPhotoUrl = getString("authorPhotoUrl")?.takeIf { it.isNotBlank() },
            authorIsPro = getBoolean("authorIsPro") ?: false,
            text = text,
            createdAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }
}
