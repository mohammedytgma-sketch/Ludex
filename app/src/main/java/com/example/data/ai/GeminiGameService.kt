package com.example.data.ai

import android.util.Log
import com.example.data.GameJsonCodec
import com.example.model.GameDeepDiveGuide
import com.example.model.GameDossier
import com.example.model.GameRecommendation
import com.example.model.GameSummary
import com.example.model.PlatformFilter
import com.example.model.normalizeGameId
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "GeminiGameService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class GeminiGameService {

    private val dossierSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Official full title of the video game"),
            "tagline" to Schema.string(description = "Crisp 1-sentence editorial hook describing the game"),
            "overview" to Schema.string(description = "2 short factual paragraphs summarizing premise, gameplay loop, and critical legacy"),
            "criticScore" to Schema.integer(description = "Approximate Metacritic/OpenCritic aggregate critic score out of 100. Null if unreleased.", nullable = true),
            "userScore" to Schema.double(description = "Approximate aggregate player score out of 10.0 (e.g. 8.9). Null if unreleased.", nullable = true),
            "releaseDate" to Schema.string(description = "Original release date formatted like 'Feb 25, 2022', or expected window if upcoming"),
            "releaseYear" to Schema.string(description = "4-digit release year or 'TBA'"),
            "developer" to Schema.string(description = "Primary developer studio"),
            "publisher" to Schema.string(description = "Primary publisher"),
            "genres" to Schema.array(items = Schema.string(), description = "2 to 4 concise genre labels"),
            "platforms" to Schema.array(items = Schema.string(), description = "Key platforms including mobile when applicable (e.g. PC, PS5, Xbox Series X, Switch, iOS, Android)"),
            "modes" to Schema.array(items = Schema.string(), description = "Play modes like Single-player, Co-op, Online Multiplayer"),
            "ageRating" to Schema.string(description = "ESRB or PEGI rating (e.g. ESRB M / PEGI 16)"),
            "playtimeHours" to Schema.string(description = "Typical completion range like '45–65 hrs'"),
            "seriesOrEngine" to Schema.string(description = "Game series or notable engine"),
            "highlights" to Schema.array(items = Schema.string(), description = "3 to 4 concise strengths praised by critics and players"),
            "drawbacks" to Schema.array(items = Schema.string(), description = "2 to 3 honest criticisms or caveats"),
            "sentiment" to Schema.obj(
                properties = mapOf(
                    "positivePercent" to Schema.integer(description = "Share of positive reviews (0-100)"),
                    "mixedPercent" to Schema.integer(description = "Share of mixed reviews (0-100)"),
                    "negativePercent" to Schema.integer(description = "Share of negative reviews (0-100)"),
                    "consensusLabel" to Schema.string(description = "Short label like 'Universal Acclaim', 'Overwhelmingly Positive', 'Mixed Reception', or 'Anticipated'")
                )
            ),
            "reviews" to Schema.array(
                description = "4 concise editorial summary reviews capturing real consensus from major gaming outlets and representative player sentiment (2 CRITIC, 2 PLAYER). Paraphrase faithfully instead of fabricating verbatim quotes.",
                items = Schema.obj(
                    properties = mapOf(
                        "source" to Schema.string(description = "Publication name (e.g. IGN Consensus, Eurogamer Consensus) or player community (e.g. Steam Players, Console Community)"),
                        "author" to Schema.string(description = "Reviewer type label (e.g. Editorial Summary, Community Verdict)"),
                        "type" to Schema.enumeration(values = listOf("CRITIC", "PLAYER")),
                        "score" to Schema.string(description = "Display score such as '9.5/10', '94/100', or 'Recommended'"),
                        "numericScore" to Schema.integer(description = "Normalized 0-100 score"),
                        "headline" to Schema.string(description = "Short punchy review headline"),
                        "excerpt" to Schema.string(description = "2-sentence summary capturing that perspective honestly"),
                        "date" to Schema.string(description = "Month/year or release period")
                    )
                )
            ),
            "similarGames" to Schema.array(items = Schema.string(), description = "4 to 5 notable similar game titles")
        ),
        optionalProperties = listOf("criticScore", "userScore")
    )

    private val searchSchema = Schema.obj(
        properties = mapOf(
            "games" to Schema.array(
                description = "Up to 8 matching real video games",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Exact official game title"),
                        "releaseDate" to Schema.string(description = "Short release date like 'Feb 25, 2022' or 'TBA'"),
                        "releaseYear" to Schema.string(description = "4-digit year or 'TBA'"),
                        "developer" to Schema.string(description = "Primary developer studio"),
                        "primaryGenre" to Schema.string(description = "Main genre"),
                        "genres" to Schema.array(items = Schema.string(), description = "2-3 concise genres"),
                        "platforms" to Schema.array(items = Schema.string(), description = "Short platform tags including mobile (e.g. PC, PS5, Xbox, Switch, iOS, Android)"),
                        "criticScore" to Schema.integer(description = "Approximate critic score 1-100, null if unreleased", nullable = true),
                        "userScore" to Schema.double(description = "Approximate player score 0-10, null if unreleased", nullable = true),
                        "shortSummary" to Schema.string(description = "Crisp 1-sentence description")
                    ),
                    optionalProperties = listOf("criticScore", "userScore")
                )
            )
        )
    )

    private val deepDiveSchema = Schema.obj(
        properties = mapOf(
            "loreSummary" to Schema.string(description = "2 rich, spoiler-conscious paragraphs unpacking the story mythology, themes, and world history"),
            "worldBuildingHighlights" to Schema.array(
                items = Schema.string(),
                description = "3 concise lore details about factions, setting, or environmental storytelling"
            ),
            "bestBuilds" to Schema.array(
                items = Schema.string(),
                description = "3 to 4 standout builds, loadouts, character paths, or skill setups with concise explanations (adapt sensibly for non-RPG games, e.g., optimal playstyles/routes)"
            ),
            "bossStrategies" to Schema.array(
                items = Schema.string(),
                description = "3 to 4 key boss encounters, major challenges, or difficult sections with crisp tactical tips"
            ),
            "strategyTips" to Schema.array(
                items = Schema.string(),
                description = "4 actionable gameplay, economy, pacing, or progression tips"
            ),
            "secretsAndTrivia" to Schema.array(
                items = Schema.string(),
                description = "3 fascinating behind-the-scenes facts, hidden mechanics, or Easter eggs"
            ),
            "recommendedPlaystyle" to Schema.string(description = "1 crisp sentence describing the ideal way or mindset to experience the game"),
            "mobileControlSettings" to Schema.array(
                items = Schema.string(),
                description = "Only for mobile (iOS/Android) games: 4 actionable tips covering optimal camera/ADS/gyro sensitivity ranges, HUD/claw layout, graphics vs FPS balance, and touch control tips. Leave empty array [] for PC/Console-only games."
            )
        ),
        optionalProperties = listOf("mobileControlSettings")
    )

    private val priceEstimateSchema = Schema.obj(
        properties = mapOf(
            "steamEstimate" to Schema.string(description = "Typical US Steam price range or MSRP, e.g. '$59.99 (often ~$35 on sale)', 'Free to Play', or 'N/A (Console Exclusive)'"),
            "playStationEstimate" to Schema.string(description = "Typical US PlayStation Store price range or MSRP, or 'N/A' if not on PlayStation"),
            "xboxEstimate" to Schema.string(description = "Typical US Xbox Store price range or MSRP / 'Game Pass' note, or 'N/A' if not on Xbox"),
            "dealAdvice" to Schema.string(description = "1 crisp sentence on typical sale timing or best platform value")
        )
    )

    private val recommendationSchema = Schema.obj(
        properties = mapOf(
            "recommendations" to Schema.array(
                description = "5 tailored real video game recommendations",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Exact official game title"),
                        "releaseDate" to Schema.string(description = "Short release date like 'Feb 25, 2022'"),
                        "releaseYear" to Schema.string(description = "4-digit release year"),
                        "developer" to Schema.string(description = "Primary developer studio"),
                        "primaryGenre" to Schema.string(description = "Main genre"),
                        "genres" to Schema.array(items = Schema.string(), description = "2-3 concise genres"),
                        "platforms" to Schema.array(items = Schema.string(), description = "Short platform tags"),
                        "criticScore" to Schema.integer(description = "Approximate critic score 1-100, null if unreleased", nullable = true),
                        "userScore" to Schema.double(description = "Approximate player score 0-10, null if unreleased", nullable = true),
                        "shortSummary" to Schema.string(description = "Crisp 1-sentence description"),
                        "matchTag" to Schema.string(description = "Short 2-word hook like 'TIGHT COMBAT', 'DEEP LORE', or 'COZY PICK'"),
                        "matchReason" to Schema.string(description = "1-2 concise sentences explaining why this matches the user's taste and vibe")
                    ),
                    optionalProperties = listOf("criticScore", "userScore")
                )
            )
        )
    )

    private val encyclopedicSystemInstruction: Content = content {
        text(
            "You are Ludex, a precise, concise, objective video game encyclopedia covering PC, console, " +
                "and mobile (iOS & Android) games. Provide accurate release dates, developers, publishers, " +
                "platforms (explicitly tagging iOS and Android whenever playable on mobile), genres, " +
                "approximate public critic/player aggregate ratings, and faithful paraphrased summaries " +
                "of critic and player consensus. For unreleased games, set criticScore and userScore to null, " +
                "use 'TBA' or known release window, and explain anticipation objectively."
        )
    }

    private fun createDossierModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = encyclopedicSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = dossierSchema
                maxOutputTokens = 6144
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createSearchModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = encyclopedicSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = searchSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createQaModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content {
                text(
                    "You are Ludex, a concise gaming guide. Answer the user's question about the specified " +
                        "video game clearly in 2-4 crisp sentences or short bullet points. Avoid unrequested major spoilers " +
                        "unless the user explicitly asks for endings or story spoilers."
                )
            },
            generationConfig = generationConfig {
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createDeepDiveModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = encyclopedicSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = deepDiveSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createRecommendationModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = encyclopedicSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = recommendationSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryDossierModel by lazy {
        createDossierModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }
    private val fallbackDossierModel by lazy {
        createDossierModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val primarySearchModel by lazy {
        createSearchModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }
    private val fallbackSearchModel by lazy {
        createSearchModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val primaryQaModel by lazy {
        createQaModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }
    private val fallbackQaModel by lazy {
        createQaModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val primaryDeepDiveModel by lazy {
        createDeepDiveModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }
    private val fallbackDeepDiveModel by lazy {
        createDeepDiveModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val primaryRecommendationModel by lazy {
        createRecommendationModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }
    private val fallbackRecommendationModel by lazy {
        createRecommendationModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val priceEstimateModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            systemInstruction = encyclopedicSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = priceEstimateSchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun fetchGameDossier(title: String): GameDossier {
        val prompt = "Compile a complete, objective game encyclopedia dossier for the video game: \"$title\". " +
            "Include accurate release date, developer, publisher, platforms, genres, age rating, playtime, " +
            "aggregate critic score (0-100) and player score (0-10.0), sentiment split summing to 100, " +
            "3-4 highlights, 2-3 drawbacks, 4 summarized reviews (2 CRITIC, 2 PLAYER), and 4-5 similar games."

        val rawJson = runWithFallback(primaryDossierModel, fallbackDossierModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Empty response received while researching $title.")
        }
        return GameJsonCodec.dossierFromJson(
            jsonString = rawJson,
            fetchedAtMillis = System.currentTimeMillis(),
            isFromCache = false
        )
    }

    suspend fun searchGames(
        query: String,
        platformFilter: PlatformFilter = PlatformFilter.ALL
    ): List<GameSummary> {
        val platformClause = when (platformFilter) {
            PlatformFilter.MOBILE -> " Focus strictly on Mobile games available on iOS and/or Android (tag platforms accurately with iOS/Android)."
            PlatformFilter.PC_CONSOLE -> " Focus on PC and Console games (PS5, PS4, Xbox, Switch, PC)."
            PlatformFilter.ALL -> " Include PC, Console, and Mobile (iOS & Android) games where relevant."
        }
        val prompt = if (query.startsWith("genre:", ignoreCase = true)) {
            val genre = query.substringAfter(":").trim()
            if (genre.equals("Mobile", ignoreCase = true)) {
                "List 8 standout, wildly popular or critically acclaimed Mobile games for iOS & Android (such as PUBG Mobile, Genshin Impact, Brawl Stars, Call of Duty: Mobile, Clash Royale, Honkai: Star Rail, etc.). Include accurate release dates, studios, platforms (iOS, Android), and approximate ratings."
            } else {
                "List 8 standout, critically acclaimed or widely discussed video games in the \"$genre\" category/genre.$platformClause " +
                    "Include accurate release dates, studios, platforms, and approximate ratings."
            }
        } else {
            "Find up to 8 real video games matching the search query: \"$query\".$platformClause " +
                "Prioritize the exact title first, then sequels, expansions, spin-offs, or closely related games."
        }

        val rawJson = runWithFallback(primarySearchModel, fallbackSearchModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Empty search response received.")
        }

        val root = JSONObject(rawJson)
        val array = root.optJSONArray("games") ?: JSONArray()
        return (0 until array.length()).mapNotNull { idx ->
            val obj = array.optJSONObject(idx) ?: return@mapNotNull null
            val title = obj.optString("title", "").trim()
            if (title.isEmpty()) return@mapNotNull null
            val releaseDate = obj.optString("releaseDate", "TBA").trim()
            val releaseYear = obj.optString("releaseYear", "").trim().ifBlank {
                Regex("\\b(19|20)\\d{2}\\b").find(releaseDate)?.value ?: "TBA"
            }
            val criticScore = if (obj.has("criticScore") && !obj.isNull("criticScore")) {
                obj.optInt("criticScore", -1).takeIf { it in 1..100 }
            } else {
                null
            }
            val userScore = if (obj.has("userScore") && !obj.isNull("userScore")) {
                obj.optDouble("userScore", -1.0).takeIf { it > 0.0 && it <= 10.0 }
            } else {
                null
            }
            val genresArr = obj.optJSONArray("genres") ?: JSONArray()
            val genres = (0 until genresArr.length())
                .map { genresArr.optString(it, "").trim() }
                .filter { it.isNotEmpty() }
            val platformsArr = obj.optJSONArray("platforms") ?: JSONArray()
            val platforms = (0 until platformsArr.length())
                .map { platformsArr.optString(it, "").trim() }
                .filter { it.isNotEmpty() }

            GameSummary(
                id = normalizeGameId(title),
                title = title,
                releaseDate = releaseDate,
                releaseYear = releaseYear,
                developer = obj.optString("developer", "Unknown"),
                primaryGenre = obj.optString("primaryGenre", genres.firstOrNull() ?: "Game"),
                genres = genres,
                platforms = platforms,
                criticScore = criticScore,
                userScore = userScore,
                shortSummary = obj.optString("shortSummary", "")
            )
        }
    }

    suspend fun askAboutGame(
        gameTitle: String,
        question: String,
        priorHistory: List<Pair<Boolean, String>>,
        onDelta: (String) -> Unit
    ): String {
        val sdkHistory = priorHistory.map { (isUser, text) ->
            content(role = if (isUser) "user" else "model") { text(text) }
        }
        val contextualPrompt = if (priorHistory.isEmpty()) {
            "Game: \"$gameTitle\". Question: $question"
        } else {
            question
        }
        return runWithFallback(primaryQaModel, fallbackQaModel) { model ->
            val chat = model.startChat(history = sdkHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(contextualPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onDelta(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun fetchDeepDiveGuide(
        gameTitle: String,
        isMobileGame: Boolean = false
    ): GameDeepDiveGuide {
        val mobileClause = if (isMobileGame) {
            " This title is playable on Mobile (iOS/Android), so tune bestBuilds/strategyTips to include competitive mobile loadouts & tactics, " +
                "AND populate mobileControlSettings with 4 crisp, actionable entries covering optimal sensitivity settings (camera, ADS, gyroscope where applicable), " +
                "HUD / finger claw layout, graphics vs FPS settings (e.g. Smooth + Extreme / 60-120 FPS), and touchscreen control tips."
        } else {
            " If this title is NOT playable on mobile (iOS/Android), leave mobileControlSettings as an empty array []."
        }
        val prompt = "Write an exclusive Ludex Pro guide & lore companion for \"$gameTitle\". " +
            "Cover its mythology and narrative themes without spoiling the final ending twist, " +
            "3 world-building details, 3-4 best builds or optimal loadouts/playstyles, " +
            "3-4 boss strategies or toughest encounter tactics, 4 concrete gameplay/progression tips, " +
            "3 hidden secrets or trivia facts, and 1 recommended playstyle line.$mobileClause"

        val rawJson = runWithFallback(primaryDeepDiveModel, fallbackDeepDiveModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Empty deep-dive guide received for $gameTitle.")
        }

        val json = JSONObject(rawJson)
        return GameDeepDiveGuide(
            gameTitle = gameTitle,
            loreSummary = json.optString("loreSummary", "").trim(),
            worldBuildingHighlights = json.optStringList("worldBuildingHighlights"),
            bestBuilds = json.optStringList("bestBuilds"),
            bossStrategies = json.optStringList("bossStrategies"),
            strategyTips = json.optStringList("strategyTips"),
            secretsAndTrivia = json.optStringList("secretsAndTrivia"),
            recommendedPlaystyle = json.optString("recommendedPlaystyle", "").trim(),
            mobileControlSettings = json.optStringList("mobileControlSettings")
        )
    }

    data class EstimatedStorePrices(
        val steamEstimate: String,
        val playStationEstimate: String,
        val xboxEstimate: String,
        val dealAdvice: String
    )

    suspend fun estimateStorePrices(gameTitle: String): EstimatedStorePrices {
        val prompt = "Provide approximate typical US digital store pricing (MSRP and common sale note) for \"$gameTitle\" " +
            "on Steam, PlayStation Store, and Xbox Store, plus 1 crisp tip on when/where it typically goes on sale."
        return try {
            val rawJson = withTimeout(18_000L) {
                val buffer = StringBuilder()
                priceEstimateModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return EstimatedStorePrices("", "", "", "Compare live storefront pages for current discounts.")
            }
            val json = JSONObject(rawJson)
            EstimatedStorePrices(
                steamEstimate = json.optString("steamEstimate", "").trim(),
                playStationEstimate = json.optString("playStationEstimate", "").trim(),
                xboxEstimate = json.optString("xboxEstimate", "").trim(),
                dealAdvice = json.optString("dealAdvice", "").trim()
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Store price estimate failed for '$gameTitle': ${e.message}")
            EstimatedStorePrices("", "", "", "Tap each store below to check live pricing and active sales.")
        }
    }

    suspend fun fetchRecommendations(
        favoriteTitles: List<String>,
        vibe: String
    ): List<GameRecommendation> {
        val cleanFavorites = favoriteTitles.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(8)
        val seedClause = if (cleanFavorites.isNotEmpty()) {
            "The player enjoys or has explored: ${cleanFavorites.joinToString(", ")}. Do not repeat those exact titles."
        } else {
            "The player is new to Ludex; pick standout critically acclaimed modern & classic gems."
        }
        val vibeClause = if (vibe.isNotBlank() && !vibe.equals("Any", ignoreCase = true)) {
            "Focus on games with a \"$vibe\" feel."
        } else {
            "Offer a curated variety across pacing and genres."
        }
        val prompt = "Recommend 5 real video games for this Ludex Pro member. $seedClause $vibeClause " +
            "Include accurate release years, studios, approximate ratings, a 2-word matchTag, and a sharp matchReason."

        val rawJson = runWithFallback(primaryRecommendationModel, fallbackRecommendationModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Empty recommendations response received.")
        }

        val root = JSONObject(rawJson)
        val array = root.optJSONArray("recommendations") ?: JSONArray()
        return (0 until array.length()).mapNotNull { idx ->
            val obj = array.optJSONObject(idx) ?: return@mapNotNull null
            val title = obj.optString("title", "").trim()
            if (title.isEmpty()) return@mapNotNull null
            val releaseDate = obj.optString("releaseDate", "TBA").trim()
            val releaseYear = obj.optString("releaseYear", "").trim().ifBlank {
                Regex("\\b(19|20)\\d{2}\\b").find(releaseDate)?.value ?: "TBA"
            }
            val criticScore = if (obj.has("criticScore") && !obj.isNull("criticScore")) {
                obj.optInt("criticScore", -1).takeIf { it in 1..100 }
            } else null
            val userScore = if (obj.has("userScore") && !obj.isNull("userScore")) {
                obj.optDouble("userScore", -1.0).takeIf { it > 0.0 && it <= 10.0 }
            } else null
            val genres = obj.optStringList("genres")
            val platforms = obj.optStringList("platforms")

            GameRecommendation(
                summary = GameSummary(
                    id = normalizeGameId(title),
                    title = title,
                    releaseDate = releaseDate,
                    releaseYear = releaseYear,
                    developer = obj.optString("developer", "Unknown"),
                    primaryGenre = obj.optString("primaryGenre", genres.firstOrNull() ?: "Game"),
                    genres = genres,
                    platforms = platforms,
                    criticScore = criticScore,
                    userScore = userScore,
                    shortSummary = obj.optString("shortSummary", "")
                ),
                matchReason = obj.optString("matchReason", "").trim(),
                matchTag = obj.optString("matchTag", "AI PICK").trim().uppercase().ifBlank { "AI PICK" }
            )
        }
    }

    private fun JSONObject.optStringList(key: String): List<String> {
        val arr = optJSONArray(key) ?: return emptyList()
        return (0 until arr.length())
            .map { arr.optString(it, "").trim() }
            .filter { it.isNotEmpty() }
    }
}
