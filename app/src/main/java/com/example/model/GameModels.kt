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
    val text: String,
    val isPriority: Boolean = false
)

sealed interface SearchUiState {
    data object Idle : SearchUiState
    data class Loading(val query: String) : SearchUiState
    data class Results(
        val query: String,
        val items: List<GameSummary>,
        val page: Int = 1,
        val isLoadingMore: Boolean = false,
        val hasMore: Boolean = true,
        val loadMoreError: String? = null
    ) : SearchUiState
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

data class DeviceOptimizationResult(
    val deviceName: String,
    val targetFps: String,
    val resolution: String,
    val graphicsPreset: String,
    val settings: List<String>,
    val sensitivityTips: List<String>,
    val performanceNote: String
)

sealed interface DeviceOptimizerUiState {
    data object Idle : DeviceOptimizerUiState
    data object Loading : DeviceOptimizerUiState
    data class Success(val result: DeviceOptimizationResult) : DeviceOptimizerUiState
    data class Error(val message: String) : DeviceOptimizerUiState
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
    COMMUNITY,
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

enum class SearchSortOption(val label: String, val subtitle: String) {
    MOST_POPULAR("Most Popular", "Best acclaim & relevance first"),
    HIGHEST_RATED("Highest Rated", "Critic & player scores high to low"),
    RELEASE_DATE("Release Date", "Newest & upcoming releases first")
}

val SEARCH_GENRE_FILTERS = listOf(
    "All",
    "Action",
    "RPG",
    "Racing",
    "Shooter",
    "Sports",
    "Adventure",
    "Horror"
)

fun GameSummary.matchesGenreFilter(genreFilter: String): Boolean {
    val clean = genreFilter.trim()
    if (clean.isEmpty() || clean.equals("All", ignoreCase = true)) return true
    val needle = clean.lowercase()
    val haystack = buildString {
        append(primaryGenre).append(' ')
        genres.forEach { append(it).append(' ') }
        append(shortSummary)
    }.lowercase()
    return when (needle) {
        "rpg" -> "rpg" in haystack || "role-playing" in haystack || "role playing" in haystack
        "action" -> "action" in haystack || "hack" in haystack || "soulslike" in haystack || "platformer" in haystack
        "racing" -> "racing" in haystack || "driving" in haystack || "motorsport" in haystack || "rally" in haystack
        "shooter" -> "shooter" in haystack || "fps" in haystack || "tps" in haystack || "battle royale" in haystack
        "sports" -> "sport" in haystack || "football" in haystack || "soccer" in haystack || "basketball" in haystack || "tennis" in haystack
        "adventure" -> "adventure" in haystack || "open-world" in haystack || "open world" in haystack || "exploration" in haystack
        "horror" -> "horror" in haystack || "survival horror" in haystack
        else -> needle in haystack
    }
}

fun GameSummary.popularityRatingRank(): Double {
    val critic = criticScore?.toDouble() ?: 0.0
    val user = (userScore ?: 0.0) * 10.0
    val hasScore = criticScore != null || userScore != null
    val weighted = when {
        criticScore != null && userScore != null -> (critic * 0.65) + (user * 0.35)
        criticScore != null -> critic
        userScore != null -> user
        else -> 0.0
    }
    return weighted + (if (hasScore) 15.0 else 0.0)
}

private fun GameSummary.parsedReleaseYear(): Int {
    val match = Regex("\\b(19|20)\\d{2}\\b").find(releaseYear)
        ?: Regex("\\b(19|20)\\d{2}\\b").find(releaseDate)
    return match?.value?.toIntOrNull() ?: 0
}

/**
 * Computes the effective release / season year for sorting live-service and annual sports games.
 * For example, "eFootball 2026" -> 2026, "EA Sports FC 25" -> 2025, "NBA 2K26" -> 2026,
 * "F1 25" -> 2025, "eFootball PES 2021" -> 2021. Falls back to [parsedReleaseYear].
 */
fun GameSummary.effectiveSeasonYear(): Int {
    val titleLower = title.lowercase()
    val explicitYear = Regex("\\b(20\\d{2}|199\\d)\\b").findAll(titleLower)
        .mapNotNull { it.value.toIntOrNull() }
        .maxOrNull()
    val twoKYear = Regex("\\b2k(\\d{2})\\b").find(titleLower)?.groupValues?.get(1)?.toIntOrNull()
        ?.let { 2000 + it }
    val sportsShortYear = if (
        SPORTS_SHORT_YEAR_PREFIXES.any { it in titleLower }
    ) {
        Regex("\\b(1[5-9]|2[0-9]|3[0-5])\\b").findAll(titleLower)
            .mapNotNull { it.value.toIntOrNull() }
            .lastOrNull()
            ?.let { 2000 + it }
    } else null

    val titleSeasonYear = listOfNotNull(explicitYear, twoKYear, sportsShortYear).maxOrNull() ?: 0
    val release = parsedReleaseYear()
    return maxOf(titleSeasonYear, release)
}

private val SPORTS_SHORT_YEAR_PREFIXES = listOf(
    "ea sports fc",
    "fc ",
    "fifa ",
    "pes ",
    "f1 ",
    "madden",
    "nhl ",
    "mlb the show",
    "moto gp",
    "motogp",
    "wrc ",
    "pga tour"
)

private val FRANCHISE_ALIAS_GROUPS = listOf(
    listOf("pes", "pro evolution soccer", "winning eleven", "efootball", "e football"),
    listOf("fifa", "ea sports fc", "ea fc", "easportsfc"),
    listOf("pubg mobile", "battlegrounds mobile", "bgmi")
)

fun franchiseRelevanceRank(queryNeedle: String, title: String): Int {
    if (queryNeedle.isEmpty()) return 0
    val titleLower = title.lowercase().replace(Regex("[^a-z0-9 ]+"), " ").replace(Regex("\\s+"), " ").trim()
    if (titleLower == queryNeedle) return 4
    if (titleLower.startsWith("$queryNeedle ") || titleLower.startsWith(queryNeedle)) return 3
    if (queryNeedle in titleLower) return 2
    val matchingGroup = FRANCHISE_ALIAS_GROUPS.firstOrNull { group ->
        group.any { alias -> queryNeedle == alias || queryNeedle.startsWith("$alias ") || alias in queryNeedle }
    }
    if (matchingGroup != null && matchingGroup.any { alias -> alias in titleLower }) {
        return 3
    }
    return 0
}

fun List<GameSummary>.applyGenreAndSort(
    genreFilter: String,
    sortOption: SearchSortOption,
    relevanceQuery: String = ""
): List<GameSummary> {
    val filtered = filter { it.matchesGenreFilter(genreFilter) }
    val needle = relevanceQuery.trim().lowercase().replace(Regex("[^a-z0-9 ]+"), " ")
        .replace(Regex("\\s+"), " ").trim()
    val hasRelevance = needle.isNotEmpty() &&
        !needle.startsWith("genre ") &&
        !needle.startsWith("discover ")

    return when (sortOption) {
        SearchSortOption.MOST_POPULAR -> {
            if (hasRelevance) {
                filtered.sortedWith(
                    compareByDescending<GameSummary> { franchiseRelevanceRank(needle, it.title) }
                        .thenByDescending { it.effectiveSeasonYear() }
                        .thenByDescending { it.popularityRatingRank() }
                        .thenByDescending { it.criticScore ?: -1 }
                        .thenByDescending { it.userScore ?: -1.0 }
                )
            } else {
                filtered.sortedWith(
                    compareByDescending<GameSummary> { it.popularityRatingRank() }
                        .thenByDescending { it.criticScore ?: -1 }
                        .thenByDescending { it.userScore ?: -1.0 }
                        .thenBy { it.title.lowercase() }
                )
            }
        }

        SearchSortOption.HIGHEST_RATED -> {
            filtered.sortedWith(
                compareByDescending<GameSummary> { it.criticScore ?: -1 }
                    .thenByDescending { it.userScore ?: -1.0 }
                    .thenByDescending { it.effectiveSeasonYear() }
                    .thenBy { it.title.lowercase() }
            )
        }

        SearchSortOption.RELEASE_DATE -> {
            filtered.sortedWith(
                compareByDescending<GameSummary> {
                    if (hasRelevance) (if (franchiseRelevanceRank(needle, it.title) > 0) 1 else 0) else 0
                }.thenByDescending {
                    val y = it.effectiveSeasonYear()
                    when {
                        y > 0 -> y
                        it.releaseDate.contains("TBA", ignoreCase = true) ||
                            it.releaseYear.contains("TBA", ignoreCase = true) ||
                            it.releaseDate.contains("Upcoming", ignoreCase = true) -> 2027
                        else -> 0
                    }
                }.thenByDescending { it.popularityRatingRank() }
                    .thenBy { it.title.lowercase() }
            )
        }
    }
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
