package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FirestoreUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val themeMode: String = "DARK",
    @get:PropertyName("isPro")
    @PropertyName("isPro")
    val isPro: Boolean = false,
    val accentTheme: String = "LIME",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreSavedGame(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val releaseDate: String = "TBA",
    val releaseYear: String = "TBA",
    val developer: String = "Unknown",
    val primaryGenre: String = "Game",
    val genres: List<String> = emptyList(),
    val platforms: List<String> = emptyList(),
    val criticScore: Long? = null,
    val userScore: Double? = null,
    val shortSummary: String = "",
    val bookmarked: Boolean = false,
    val customList: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val lastViewedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreSearchHistory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val query: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
