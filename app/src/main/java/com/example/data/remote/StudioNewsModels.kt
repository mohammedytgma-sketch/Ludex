package com.example.data.remote

import com.example.model.GameSummary

const val STUDIO_NEWS_CACHE_TTL_MS = 30L * 60L * 1000L // 30 minutes
const val STUDIO_GAME_FOLLOW_PREFIX = "game:"

enum class DiscoverSubTab {
    EXPLORE_GAMES,
    STUDIO_NEWS
}

enum class StudioCategory {
    STUDIO,
    GAME
}

data class StudioFollowItem(
    val key: String,
    val name: String,
    val category: StudioCategory,
    val keywords: List<String>
)

data class StudioNewsArticle(
    val id: String,
    val title: String,
    val summary: String,
    val sourceName: String,
    val studioBadge: String,
    val studioKey: String,
    val articleUrl: String,
    val imageUrl: String? = null,
    val publishedAtMillis: Long = 0L,
    val isAiSummarized: Boolean = false
)

sealed interface StudioNewsUiState {
    data object Idle : StudioNewsUiState
    data object Loading : StudioNewsUiState
    data class Success(
        val articles: List<StudioNewsArticle>,
        val lastUpdatedMillis: Long,
        val isFromCache: Boolean = false,
        val isRefreshing: Boolean = false,
        val warningMessage: String? = null
    ) : StudioNewsUiState

    data class Error(val message: String) : StudioNewsUiState
}

data class NewsReaderContent(
    val keyTakeaways: List<String>,
    val paragraphs: List<String>,
    val readTimeMinutes: Int,
    val isAiEnhanced: Boolean
)

sealed interface NewsReaderUiState {
    data object Idle : NewsReaderUiState
    data object Loading : NewsReaderUiState
    data class Success(val content: NewsReaderContent) : NewsReaderUiState
    data class Error(val message: String) : NewsReaderUiState
}

object StudioCatalog {
    val majorStudios: List<StudioFollowItem> = listOf(
        StudioFollowItem(
            key = "rockstar_games",
            name = "Rockstar Games",
            category = StudioCategory.STUDIO,
            keywords = listOf("rockstar", "gta 6", "gta vi", "grand theft auto", "red dead", "max payne")
        ),
        StudioFollowItem(
            key = "playstation",
            name = "PlayStation",
            category = StudioCategory.STUDIO,
            keywords = listOf(
                "playstation", "ps5", "ps4", "ps plus", "sony interactive", "naughty dog",
                "insomniac", "santa monica studio", "ghost of yotei", "ghost of tsushima",
                "spider-man", "last of us", "god of war", "horizon", "astro bot", "death stranding"
            )
        ),
        StudioFollowItem(
            key = "xbox",
            name = "Xbox",
            category = StudioCategory.STUDIO,
            keywords = listOf(
                "xbox", "game pass", "microsoft gaming", "halo", "forza", "gears of war",
                "bethesda", "starfield", "elder scrolls", "fable", "doom", "avowed", "indiana jones"
            )
        ),
        StudioFollowItem(
            key = "nintendo",
            name = "Nintendo",
            category = StudioCategory.STUDIO,
            keywords = listOf(
                "nintendo", "switch 2", "switch", "zelda", "mario", "metroid", "pokemon",
                "donkey kong", "animal crossing", "splatoon", "kirby", "xenoblade", "smash bros"
            )
        ),
        StudioFollowItem(
            key = "ubisoft",
            name = "Ubisoft",
            category = StudioCategory.STUDIO,
            keywords = listOf(
                "ubisoft", "assassin's creed", "assassins creed", "far cry", "rainbow six",
                "splinter cell", "prince of persia", "the division", "star wars outlaws"
            )
        ),
        StudioFollowItem(
            key = "ea_sports",
            name = "EA Sports",
            category = StudioCategory.STUDIO,
            keywords = listOf(
                "ea sports", "electronic arts", "fc 25", "fc 26", "fifa", "madden",
                "battlefield", "apex legends", "mass effect", "the sims", "f1 25", "college football"
            )
        ),
        StudioFollowItem(
            key = "riot_games",
            name = "Riot Games",
            category = StudioCategory.STUDIO,
            keywords = listOf(
                "riot games", "valorant", "league of legends", "teamfight tactics",
                "wild rift", "arcane", "2xko", "legends of runeterra"
            )
        ),
        StudioFollowItem(
            key = "fromsoftware",
            name = "FromSoftware",
            category = StudioCategory.STUDIO,
            keywords = listOf(
                "fromsoftware", "from software", "elden ring", "dark souls", "bloodborne",
                "sekiro", "armored core", "nightreign", "duskbloods", "shadow of the erdtree"
            )
        ),
        StudioFollowItem(
            key = "capcom",
            name = "Capcom",
            category = StudioCategory.STUDIO,
            keywords = listOf(
                "capcom", "resident evil", "monster hunter", "street fighter",
                "devil may cry", "dragon's dogma", "pragmata", "mega man", "onimusha", "dead rising"
            )
        ),
        StudioFollowItem(
            key = "konami",
            name = "Konami",
            category = StudioCategory.STUDIO,
            keywords = listOf(
                "konami", "metal gear", "silent hill", "efootball", "castlevania",
                "suikoden", "yu-gi-oh", "pes "
            )
        ),
        StudioFollowItem(
            key = "valve",
            name = "Valve",
            category = StudioCategory.STUDIO,
            keywords = listOf("valve", "steam deck", "steamos", "counter-strike", "cs2", "dota 2", "half-life", "deadlock")
        ),
        StudioFollowItem(
            key = "cd_projekt",
            name = "CD Projekt Red",
            category = StudioCategory.STUDIO,
            keywords = listOf("cd projekt", "cyberpunk", "the witcher", "witcher 4")
        ),
        StudioFollowItem(
            key = "epic_games",
            name = "Epic Games",
            category = StudioCategory.STUDIO,
            keywords = listOf("epic games", "fortnite", "unreal engine", "rocket league")
        ),
        StudioFollowItem(
            key = "square_enix",
            name = "Square Enix",
            category = StudioCategory.STUDIO,
            keywords = listOf("square enix", "final fantasy", "kingdom hearts", "dragon quest", "nier")
        ),
        StudioFollowItem(
            key = "bandai_namco",
            name = "Bandai Namco",
            category = StudioCategory.STUDIO,
            keywords = listOf("bandai namco", "tekken", "dragon ball", "little nightmares", "ace combat")
        ),
        StudioFollowItem(
            key = "hoyoverse",
            name = "HoYoverse",
            category = StudioCategory.STUDIO,
            keywords = listOf("hoyoverse", "genshin impact", "honkai", "zenless zone zero")
        )
    )

    private val studiosByKey: Map<String, StudioFollowItem> = majorStudios.associateBy { it.key }

    fun fromGameTitle(title: String): StudioFollowItem {
        val clean = title.trim()
        val key = "$STUDIO_GAME_FOLLOW_PREFIX$clean"
        val lower = clean.lowercase()
        val keywords = buildList {
            add(lower)
            val baseTitle = lower.substringBefore(":").substringBefore(" - ").trim()
            if (baseTitle.length >= 4 && baseTitle != lower) {
                add(baseTitle)
            }
        }
        return StudioFollowItem(
            key = key,
            name = clean,
            category = StudioCategory.GAME,
            keywords = keywords
        )
    }

    fun resolveFollowItems(keys: Set<String>): List<StudioFollowItem> =
        keys.mapNotNull { key ->
            studiosByKey[key] ?: if (key.startsWith(STUDIO_GAME_FOLLOW_PREFIX)) {
                val gameTitle = key.removePrefix(STUDIO_GAME_FOLLOW_PREFIX).trim()
                if (gameTitle.isNotEmpty()) fromGameTitle(gameTitle) else null
            } else {
                null
            }
        }.sortedWith(compareBy<StudioFollowItem> { it.category.ordinal }.thenBy { it.name.lowercase() })

    fun savedGameFollowOptions(
        bookmarkedGames: List<GameSummary>,
        recentGames: List<GameSummary>
    ): List<StudioFollowItem> =
        (bookmarkedGames + recentGames)
            .map { it.title.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .take(15)
            .map { fromGameTitle(it) }
}
