package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val COMMUNITY_ADMIN_EMAIL = "mohammedytgma@gmail.com"
const val COMMUNITY_POST_MAX_LENGTH = 400
const val COMMUNITY_COMMENT_MAX_LENGTH = 300
const val COMMUNITY_IMAGE_BASE64_MAX_LENGTH = 260_000
const val COMMUNITY_IMAGE_TARGET_BYTES = 100 * 1024
const val COMMUNITY_IMAGE_MAX_WIDTH = 720
const val COMMUNITY_CLIP_URL_MAX_LENGTH = 300

enum class CommunityPostType(val key: String, val label: String) {
    REVIEW("Review", "Review"),
    TIP("Tip", "Tip"),
    QUESTION("Question", "Question"),
    DISCUSSION("Discussion", "Discussion");

    companion object {
        fun fromKey(raw: String): CommunityPostType =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) } ?: DISCUSSION
    }
}

enum class CommunityFilter(val label: String, val postTypeKey: String?) {
    ALL("All", null),
    REVIEWS("Reviews", "Review"),
    TIPS("Tips", "Tip"),
    QUESTIONS("Questions", "Question")
}

val CommunityQuickGameTags = listOf(
    "Elden Ring",
    "GTA VI",
    "Baldur's Gate 3",
    "Cyberpunk 2077",
    "Rocket League",
    "Red Dead Redemption 2",
    "Hollow Knight",
    "PUBG Mobile",
    "Valorant",
    "Minecraft"
)

@Keep
@IgnoreExtraProperties
data class CommunityPost(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "Player",
    val authorPhotoUrl: String? = null,
    val authorIsPro: Boolean = false,
    val gameTag: String = "",
    val postType: String = CommunityPostType.DISCUSSION.key,
    val rating: Int? = null,
    val text: String = "",
    val imageBase64: String? = null,
    val clipUrl: String? = null,
    val edited: Boolean = false,
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val likedBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommunityComment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorId: String = "",
    val authorName: String = "Player",
    val authorPhotoUrl: String? = null,
    val authorIsPro: Boolean = false,
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface CommunityFeedUiState {
    data object Loading : CommunityFeedUiState
    data class Success(val posts: List<CommunityPost>) : CommunityFeedUiState
    data class Error(val message: String) : CommunityFeedUiState
}
