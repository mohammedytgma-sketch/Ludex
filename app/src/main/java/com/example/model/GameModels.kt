package com.example.model

enum class ReviewType {
    CRITIC,
    PLAYER
}

data class GameReview(
    val source: String,
    val author: String,
    val type: ReviewType,
    val score: String,
    val numericScore: Int,
    val headline: String,
    val excerpt: String,
    val date: String
)

data class GameSentiment(
    val positivePercent: Int,
    val mixedPercent: Int,
    val negativePercent: Int,
    val consensusLabel: String
)

data class GameDossier(
    val id: String,
    val title: String,
    val tagline: String,
    val overview: String,
    val criticScore: Int?,
    val userScore: Double?,
    val releaseDate: String,
    val releaseYear: String,
    val developer: String,
    val publisher: String,
    val genres: List<String>,
    val platforms: List<String>,
    val modes: List<String>,
    val ageRating: String,
    val playtimeHours: String,
    val seriesOrEngine: String,
    val highlights: List<String>,
    val drawbacks: List<String>,
    val sentiment: GameSentiment,
    val reviews: List<GameReview>,
    val similarGames: List<String>,
    val fetchedAtMillis: Long = System.currentTimeMillis(),
    val isFromCache: Boolean = false
)

data class GameSummary(
    val id: String,
    val title: String,
    val releaseDate: String,
    val releaseYear: String,
    val developer: String,
    val primaryGenre: String,
    val genres: List<String>,
    val platforms: List<String>,
    val criticScore: Int?,
    val userScore: Double?,
    val shortSummary: String,
    val isBookmarked: Boolean = false,
    val isCached: Boolean = false,
    val customList: String = ""
)

data class QaMessage(
    val id: String,
    val isUser: Boolean,
    val text: String
)

sealed interface SearchUiState {
    data object Idle : SearchUiState
    data class Loading(val query: String) : SearchUiState
    data class Results(val query: String, val items: List<GameSummary>) : SearchUiState
    data class Error(val query: String, val message: String) : SearchUiState
}

sealed interface DetailUiState {
    data object Idle : DetailUiState
    data class Loading(val title: String) : DetailUiState
    data class Success(val dossier: GameDossier) : DetailUiState
    data class Error(val title: String, val message: String) : DetailUiState
}

data class GameDeepDiveGuide(
    val gameTitle: String,
    val loreSummary: String,
    val worldBuildingHighlights: List<String>,
    val bestBuilds: List<String>,
    val bossStrategies: List<String>,
    val strategyTips: List<String>,
    val secretsAndTrivia: List<String>,
    val recommendedPlaystyle: String,
    val mobileControlSettings: List<String> = emptyList()
)

sealed interface DeepDiveUiState {
    data object Idle : DeepDiveUiState
    data object Loading : DeepDiveUiState
    data class Success(val guide: GameDeepDiveGuide) : DeepDiveUiState
    data class Error(val message: String) : DeepDiveUiState
}

data class StoreDeal(
    val storeName: String,
    val platformLabel: String,
    val priceText: String,
    val originalPrice: String?,
    val discountPercent: Int,
    val isLivePrice: Boolean,
    val dealNote: String,
    val storeUrl: String
)

data class GameDealsInfo(
    val deals: List<StoreDeal>,
    val dealAdvice: String
)

sealed interface DealsUiState {
    data object Idle : DealsUiState
    data object Loading : DealsUiState
    data class Success(val info: GameDealsInfo) : DealsUiState
    data class Error(val message: String) : DealsUiState
}

data class GameRecommendation(
    val summary: GameSummary,
    val matchReason: String,
    val matchTag: String
)

sealed interface RecommendationsUiState {
    data object Idle : RecommendationsUiState
    data object Loading : RecommendationsUiState
    data class Success(val vibe: String, val items: List<GameRecommendation>) : RecommendationsUiState
    data class Error(val message: String) : RecommendationsUiState
}

enum class AppTab {
    DISCOVER,
    SEARCH,
    SAVED,
    PROFILE
}

enum class SavedFilter {
    BOOKMARKS,
    HISTORY
}

enum class PlatformFilter(val label: String) {
    ALL("All"),
    PC_CONSOLE("PC & Console"),
    MOBILE("Mobile")
}

private val MOBILE_PLATFORM_TOKENS = listOf("ios", "android", "mobile", "iphone", "ipad")

fun List<String>.hasMobilePlatform(): Boolean =
    any { platform ->
        val lower = platform.lowercase()
        MOBILE_PLATFORM_TOKENS.any { token -> token in lower }
    }

fun GameSummary.isMobileGame(): Boolean = platforms.hasMobilePlatform()

fun GameDossier.isMobileGame(): Boolean = platforms.hasMobilePlatform()

fun normalizeGameId(title: String): String =
    title.trim()
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')
        .ifBlank { "game" }
