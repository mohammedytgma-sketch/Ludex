package com.example.data.ai

import android.util.Log
import com.example.data.GameJsonCodec
import com.example.model.DeviceOptimizationResult
import com.example.model.GameDeepDiveGuide
import com.example.model.GameDossier
import com.example.model.GameRecommendation
import com.example.model.GameSummary
import com.example.model.PlatformFilter
import com.example.model.effectiveSeasonYear
import com.example.model.franchiseRelevanceRank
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
// gemini-3.5-flash-lite (MINIMAL thinking) is the fastest supported low-latency model on Firebase AI Logic;
// gemini-2.5-flash is deprecated/unsupported and fails at runtime.
private const val PRIMARY_MODEL = "gemini-3.5-flash-lite"
private const val FALLBACK_MODEL = "gemini-4-hydrogen"
private const val PRIMARY_TIMEOUT_MS = 15_000L
private const val FALLBACK_TIMEOUT_MS = 25_000L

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
            "title" to Schema.string(description = "Official full title"),
            "tagline" to Schema.string(description = "Short 1-sentence hook"),
            "overview" to Schema.string(description = "1 concise factual paragraph covering premise, gameplay, and reception"),
            "criticScore" to Schema.integer(description = "Critic score 0-100, null if unreleased", nullable = true),
            "userScore" to Schema.double(description = "Player score 0-10.0, null if unreleased", nullable = true),
            "releaseDate" to Schema.string(description = "e.g. 'Feb 25, 2022' or 'TBA'"),
            "releaseYear" to Schema.string(description = "4-digit year or 'TBA'"),
            "developer" to Schema.string(description = "Primary developer"),
            "publisher" to Schema.string(description = "Primary publisher"),
            "genres" to Schema.array(items = Schema.string(), description = "2-3 short genres"),
            "platforms" to Schema.array(items = Schema.string(), description = "Short platform tags incl. iOS/Android if mobile"),
            "modes" to Schema.array(items = Schema.string(), description = "1-3 play modes"),
            "ageRating" to Schema.string(description = "ESRB/PEGI rating"),
            "playtimeHours" to Schema.string(description = "e.g. '30-50 hrs'"),
            "seriesOrEngine" to Schema.string(description = "Series or engine"),
            "highlights" to Schema.array(items = Schema.string(), description = "3 brief strengths"),
            "drawbacks" to Schema.array(items = Schema.string(), description = "2 brief caveats"),
            "sentiment" to Schema.obj(
                properties = mapOf(
                    "positivePercent" to Schema.integer(description = "0-100"),
                    "mixedPercent" to Schema.integer(description = "0-100"),
                    "negativePercent" to Schema.integer(description = "0-100"),
                    "consensusLabel" to Schema.string(description = "e.g. 'Universal Acclaim' or 'Mixed'")
                )
            ),
            "reviews" to Schema.array(
                description = "4 ultra-concise paraphrased reviews (2 CRITIC, 2 PLAYER)",
                items = Schema.obj(
                    properties = mapOf(
                        "source" to Schema.string(description = "Outlet or player group"),
                        "author" to Schema.string(description = "e.g. 'Editorial Summary'"),
                        "type" to Schema.enumeration(values = listOf("CRITIC", "PLAYER")),
                        "score" to Schema.string(description = "e.g. '9/10' or '94/100'"),
                        "numericScore" to Schema.integer(description = "0-100"),
                        "headline" to Schema.string(description = "Short headline"),
                        "excerpt" to Schema.string(description = "1 crisp sentence summary"),
                        "date" to Schema.string(description = "Month/year")
                    )
                )
            ),
            "similarGames" to Schema.array(items = Schema.string(), description = "4 similar titles")
        ),
        optionalProperties = listOf("criticScore", "userScore")
    )

    private val searchSchema = Schema.obj(
        properties = mapOf(
            "games" to Schema.array(
                description = "Up to 10 distinct matching real video games (return exactly 10 when loading a batch or more games)",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Exact official game title"),
                        "releaseDate" to Schema.string(description = "Short release date like 'Feb 25, 2022' or 'TBA'"),
                        "releaseYear" to Schema.string(description = "4-digit year or 'TBA'"),
                        "developer" to Schema.string(description = "Primary developer studio"),
                        "primaryGenre" to Schema.string(description = "Main genre"),
                        "genres" to Schema.array(items = Schema.string(), description = "1-2 short genres"),
                        "platforms" to Schema.array(items = Schema.string(), description = "Short platform tags (e.g. PC, PS5, Xbox, Switch, iOS, Android)"),
                        "criticScore" to Schema.integer(description = "Approximate critic score 1-100, null if unreleased", nullable = true),
                        "userScore" to Schema.double(description = "Approximate player score 0-10, null if unreleased", nullable = true),
                        "shortSummary" to Schema.string(description = "Ultra-concise summary, max 12 words")
                    ),
                    optionalProperties = listOf("criticScore", "userScore")
                )
            )
        )
    )

    private val autocompleteSchema = Schema.obj(
        properties = mapOf(
            "games" to Schema.array(
                description = "Up to 5 matching real video game autocomplete suggestions",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Exact official game title"),
                        "releaseYear" to Schema.string(description = "4-digit release year or 'TBA'"),
                        "developer" to Schema.string(description = "Primary developer"),
                        "primaryGenre" to Schema.string(description = "Main genre"),
                        "platforms" to Schema.array(items = Schema.string(), description = "Short platform tags"),
                        "criticScore" to Schema.integer(description = "Critic score 1-100, null if unreleased", nullable = true)
                    ),
                    optionalProperties = listOf("criticScore")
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

    private val deviceOptimizerSchema = Schema.obj(
        properties = mapOf(
            "targetFps" to Schema.string(description = "Realistic target FPS e.g. '60 FPS Stable', '90 FPS', or '45-60 FPS'"),
            "resolution" to Schema.string(description = "Recommended resolution/scale e.g. '1080p Medium', '720p Smooth', or 'Native 1080p'"),
            "graphicsPreset" to Schema.string(description = "Preset label e.g. 'Balanced', 'Smooth + Extreme', or 'Low-Medium Mix'"),
            "settings" to Schema.array(
                items = Schema.string(),
                description = "5 to 6 concise key-value graphics tweaks (e.g. 'Shadows: Medium', 'Anti-Aliasing: TAA', 'Ray Tracing: Off')"
            ),
            "sensitivityTips" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 crisp sensitivity/FOV/control settings tailored to the device type"
            ),
            "performanceNote" to Schema.string(description = "1 crisp sentence with thermal, driver, or FPS-cap advice")
        )
    )

    private val priceEstimateSchema = Schema.obj(
        properties = mapOf(
            "steamEstimate" to Schema.string(description = "Typical US Steam price range or MSRP, e.g. '$59.99 (often ~$35 on sale)', 'Free to Play', or 'N/A (Not on Steam)'"),
            "epicEstimate" to Schema.string(description = "Typical US Epic Games Store price range or MSRP, e.g. '$59.99', 'Free to Play', or 'N/A' if not available on Epic Games Store / PC"),
            "playStationEstimate" to Schema.string(description = "Typical US PlayStation Store price range or MSRP, 'Free to Play', or 'N/A' if not on PlayStation"),
            "xboxEstimate" to Schema.string(description = "Typical US Xbox Store price range or MSRP / 'Game Pass' note, 'Free to Play', or 'N/A' if not on Xbox"),
            "nintendoEstimate" to Schema.string(description = "Typical US Nintendo eShop price range or MSRP, 'Free to Play', or 'N/A' if not on Nintendo Switch"),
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
                maxOutputTokens = 3072
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createAutocompleteModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = encyclopedicSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = autocompleteSchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryAutocompleteModel by lazy {
        createAutocompleteModel(PRIMARY_MODEL, ThinkingLevel.MINIMAL)
    }
    private val fallbackAutocompleteModel by lazy {
        createAutocompleteModel(FALLBACK_MODEL, ThinkingLevel.LOW)
    }

    private fun createSearchModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = encyclopedicSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = searchSchema
                maxOutputTokens = 6144
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createQaModel(
        modelName: String,
        level: ThinkingLevel,
        maxTokens: Int = 768,
        priorityMode: Boolean = false
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content {
                text(
                    buildString {
                        append(
                            "You are Ludex AI Game Coach, an expert competitive & strategy coach dedicated to helping " +
                                "players master the exact video game specified. Give concrete, actionable advice " +
                                "tailored to that game's real mechanics, builds, bosses, weapons, cars, controls, and " +
                                "graphics/60fps performance settings. Keep answers concise, scannable, and practical " +
                                "using 2-5 short bullet points or crisp sentences (plain text bullets with '• ', no " +
                                "markdown headers or code blocks). Avoid unrequested major story/ending spoilers."
                        )
                        if (priorityMode) {
                            append(
                                " Ludex Pro Priority Mode: Respond immediately with high-precision numbers, " +
                                    "specific setting values, exact gear/skill recommendations, and step-by-step tactical tips."
                            )
                        }
                    }
                )
            },
            generationConfig = generationConfig {
                maxOutputTokens = maxTokens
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
                maxOutputTokens = 2560
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryDossierModel by lazy {
        createDossierModel(PRIMARY_MODEL, ThinkingLevel.MINIMAL)
    }
    private val fallbackDossierModel by lazy {
        createDossierModel(FALLBACK_MODEL, ThinkingLevel.LOW)
    }

    private val primarySearchModel by lazy {
        createSearchModel(PRIMARY_MODEL, ThinkingLevel.MINIMAL)
    }
    private val fallbackSearchModel by lazy {
        createSearchModel(FALLBACK_MODEL, ThinkingLevel.LOW)
    }

    private val primaryQaModel by lazy {
        createQaModel(PRIMARY_MODEL, ThinkingLevel.MINIMAL, maxTokens = 640, priorityMode = false)
    }
    private val fallbackQaModel by lazy {
        createQaModel(FALLBACK_MODEL, ThinkingLevel.LOW, maxTokens = 768, priorityMode = false)
    }

    private val priorityCoachPrimaryModel by lazy {
        createQaModel(PRIMARY_MODEL, ThinkingLevel.MINIMAL, maxTokens = 1024, priorityMode = true)
    }
    private val priorityCoachFallbackModel by lazy {
        createQaModel(FALLBACK_MODEL, ThinkingLevel.LOW, maxTokens = 1024, priorityMode = true)
    }

    private val primaryDeepDiveModel by lazy {
        createDeepDiveModel(PRIMARY_MODEL, ThinkingLevel.MINIMAL)
    }
    private val fallbackDeepDiveModel by lazy {
        createDeepDiveModel(FALLBACK_MODEL, ThinkingLevel.LOW)
    }

    private fun createDeviceOptimizerModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content {
                text(
                    "You are Ludex Performance Lab, an expert PC hardware and mobile gaming FPS tuning engineer. " +
                        "Recommend realistic, honest, stutter-free graphics, resolution, and sensitivity settings " +
                        "for the exact game and device specified (targeting smooth 60fps when hardware allows). " +
                        "Be specific with real in-game setting names and exact values."
                )
            },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = deviceOptimizerSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryDeviceOptimizerModel by lazy {
        createDeviceOptimizerModel(PRIMARY_MODEL, ThinkingLevel.MINIMAL)
    }
    private val fallbackDeviceOptimizerModel by lazy {
        createDeviceOptimizerModel(FALLBACK_MODEL, ThinkingLevel.LOW)
    }

    private val primaryRecommendationModel by lazy {
        createRecommendationModel(PRIMARY_MODEL, ThinkingLevel.MINIMAL)
    }
    private val fallbackRecommendationModel by lazy {
        createRecommendationModel(FALLBACK_MODEL, ThinkingLevel.LOW)
    }

    private val priceEstimateModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            systemInstruction = encyclopedicSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = priceEstimateSchema
                maxOutputTokens = 768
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
        val combined = buildString {
            append(e.message.orEmpty())
            append(' ')
            append(e.cause?.message.orEmpty())
        }.lowercase()
        if ("app check" in combined || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combined)) {
            return false
        }
        if (e is ServerException) {
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combined) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in combined }
        }
        // Retry Firebase AI Logic UnknownException ("Something unexpected happened") and JSON/stream errors
        if ("unexpected" in combined ||
            "json" in combined ||
            "eof" in combined ||
            "reset" in combined ||
            "broken pipe" in combined ||
            "serialization" in combined
        ) {
            return true
        }
        return e.javaClass.simpleName.contains("UnknownException", ignoreCase = true)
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
        val prompt = "Return a concise JSON game dossier for \"$title\": release date, developer, publisher, " +
            "platforms, genres, age rating, playtime, criticScore (0-100), userScore (0-10.0), sentiment summing to 100, " +
            "1 short paragraph overview, 3 brief highlights, 2 brief drawbacks, 4 1-sentence reviews (2 CRITIC, 2 PLAYER), " +
            "and 4 similar titles."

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

    suspend fun fetchAutocompleteSuggestions(
        query: String,
        platformFilter: PlatformFilter = PlatformFilter.ALL
    ): List<GameSummary> {
        val platformNote = when (platformFilter) {
            PlatformFilter.MOBILE -> " Only mobile (iOS/Android) games."
            PlatformFilter.PC_CONSOLE -> " Only PC/Console games."
            PlatformFilter.ALL -> ""
        }
        val prompt = "Return up to 6 real video game autocomplete suggestions matching \"$query\".$platformNote " +
            "Expand abbreviations and rebrands (e.g. GTA 6 -> Grand Theft Auto VI, PES -> eFootball 2026 / eFootball 2025 first, FIFA -> EA Sports FC 26 / EA Sports FC 25 first). " +
            "For live-service or annual sports franchises, ALWAYS put the latest active 2025/2026 release/season FIRST, followed by older entries."

        val rawJson = runWithFallback(primaryAutocompleteModel, fallbackAutocompleteModel) { model ->
            model.generateContent(prompt).text.orEmpty()
        }
        if (rawJson.isBlank()) return emptyList()
        return parseGameSummariesSafely(rawJson)
    }

    suspend fun searchGames(
        query: String,
        platformFilter: PlatformFilter = PlatformFilter.ALL,
        page: Int = 1,
        excludeTitles: List<String> = emptyList()
    ): List<GameSummary> {
        val platformClause = when (platformFilter) {
            PlatformFilter.MOBILE -> " Only iOS/Android mobile games."
            PlatformFilter.PC_CONSOLE -> " PC and Console games only."
            PlatformFilter.ALL -> ""
        }
        val compactExcludes = excludeTitles
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { normalizeGameId(it) }
            .take(25)
        val excludeClause = if (compactExcludes.isNotEmpty()) {
            " Skip ALL already-loaded titles: ${compactExcludes.joinToString("; ")}."
        } else {
            ""
        }

        val isDiscover = query.startsWith("discover:", ignoreCase = true)
        val isGenre = query.startsWith("genre:", ignoreCase = true)
        val genre = if (isGenre) query.substringAfter(":").trim() else ""

        val primaryPrompt = when {
            isDiscover ->
                "List EXACTLY 10 distinct, notable, acclaimed video games (batch $page).$platformClause$excludeClause " +
                    "Do NOT repeat any skipped title. Keep shortSummary under 12 words. Accurate dates, studios, platforms, ratings."

            isGenre && genre.equals("Mobile", ignoreCase = true) ->
                "List EXACTLY 10 distinct, acclaimed iOS/Android mobile games (batch $page).$excludeClause " +
                    "Do NOT repeat any skipped title. Keep shortSummary under 12 words."

            isGenre ->
                "List EXACTLY 10 distinct, acclaimed \"$genre\" video games (batch $page).$platformClause$excludeClause " +
                    "Do NOT repeat any skipped title. Keep shortSummary under 12 words."

            page == 1 ->
                "Find up to 10 real video games for query \"$query\".$platformClause " +
                    "For live-service or annual sports franchises and rebrands, ALWAYS return the latest active 2025/2026 release/season FIRST, " +
                    "followed by older entries in reverse chronological order " +
                    "(e.g. 'PES' -> 'eFootball 2026', 'eFootball 2025', 'eFootball 2024', 'eFootball 2023', 'eFootball 2022', 'eFootball PES 2021', 'eFootball PES 2020', 'PES 2019'; " +
                    "'EA Sports FC' or 'FIFA' -> 'EA Sports FC 26', 'EA Sports FC 25', 'EA Sports FC 24', 'FIFA 23', 'FIFA 22'; " +
                    "'PUBG Mobile' -> 'PUBG Mobile' current 2025/2026 active season first). " +
                    "For other franchises/series (e.g. Forza Horizon, GTA, Resident Evil, Zelda), return mainline installments from NEWEST/upcoming down to earliest. " +
                    "Do NOT include unrelated games before matching series entries. " +
                    "Give distinct season-specific titles (include the year for annual sports releases). " +
                    "For upcoming titles set criticScore/userScore to null and releaseDate to 'TBA' or announced window. " +
                    "Keep shortSummary under 12 words."

            else ->
                "List EXACTLY 10 MORE distinct real games matching \"$query\" (batch $page).$platformClause$excludeClause " +
                    "Continue with remaining franchise entries, older seasons, or closely related titles. " +
                    "Do NOT repeat any skipped title. Keep shortSummary under 12 words."
        }

        val retryPrompt = when {
            isDiscover -> "List EXACTLY 10 distinct acclaimed video games not in [${compactExcludes.take(40).joinToString(", ")}].$platformClause Very brief 8-word summaries."
            isGenre -> "List EXACTLY 10 distinct \"$genre\" games not in [${compactExcludes.take(40).joinToString(", ")}].$platformClause Very brief 8-word summaries."
            else -> "List up to 10 MORE distinct real games matching \"$query\" (latest 2025/2026 active seasons FIRST; e.g. PES -> eFootball 2026/2025, FIFA -> EA Sports FC 26/25).$excludeClause Very brief 8-word summaries."
        }

        val parsed = try {
            val raw = withTimeout(PRIMARY_TIMEOUT_MS) {
                primarySearchModel.generateContent(primaryPrompt).text.orEmpty()
            }
            val list = parseGameSummariesSafely(raw)
            if (list.isNotEmpty()) list else throw IllegalStateException("Empty or unparseable JSON from primary model.")
        } catch (e: CancellationException) {
            if (e !is TimeoutCancellationException) throw e
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary search timed out for '$query' page=$page; retrying fallback", e)
            retrySearchWithFallback(retryPrompt, query)
        } catch (e: Exception) {
            val detail = e.cause?.message ?: e.message.orEmpty()
            Log.w(TAG, "Primary search failed for '$query' page=$page ($detail); retrying fallback", e)
            if (!isTransientAiFailure(e) && "empty" !in detail.lowercase() && "unparseable" !in detail.lowercase()) {
                throw e
            }
            retrySearchWithFallback(retryPrompt, query)
        }

        // Guarantee newest active release/season first for franchise and sports searches
        return if (!isDiscover && !isGenre && page == 1) {
            orderFranchiseResultsNewestFirst(query, parsed)
        } else {
            parsed
        }
    }

    private suspend fun retrySearchWithFallback(prompt: String, query: String): List<GameSummary> {
        val raw = withTimeout(FALLBACK_TIMEOUT_MS) {
            fallbackSearchModel.generateContent(prompt).text.orEmpty()
        }
        val list = parseGameSummariesSafely(raw)
        if (list.isEmpty()) {
            throw IllegalStateException("Could not parse game results for \"$query\". Please tap Retry.")
        }
        return list
    }

    private fun orderFranchiseResultsNewestFirst(
        rawQuery: String,
        items: List<GameSummary>
    ): List<GameSummary> {
        if (items.size < 2) return items
        val needle = rawQuery.trim().lowercase().replace(Regex("[^a-z0-9 ]+"), " ")
            .replace(Regex("\\s+"), " ").trim()
        if (needle.isEmpty()) return items
        val (matching, others) = items.partition { game ->
            franchiseRelevanceRank(needle, game.title) > 0
        }
        if (matching.isEmpty()) return items
        val sortedMatching = matching.sortedWith(
            compareByDescending<GameSummary> { it.effectiveSeasonYear() }
                .thenByDescending { extractInstallmentOrder(it.title) }
                .thenByDescending { franchiseRelevanceRank(needle, it.title) }
                .thenBy { it.title.lowercase() }
        )
        return sortedMatching + others
    }

    private fun extractInstallmentOrder(title: String): Int {
        val tokens = title.lowercase().replace(Regex("[^a-z0-9 ]+"), " ").trim().split(" ")
        val last = tokens.lastOrNull() ?: return 0
        last.toIntOrNull()?.takeIf { it in 1..25 }?.let { return it }
        return when (last) {
            "i" -> 1
            "ii" -> 2
            "iii" -> 3
            "iv" -> 4
            "v" -> 5
            "vi" -> 6
            "vii" -> 7
            "viii" -> 8
            "ix" -> 9
            "x" -> 10
            else -> 0
        }
    }

    /**
     * Parses a JSON response defensively: strips markdown fences, attempts full JSON parsing,
     * and if truncated mid-stream, salvages every complete game object inside the "games" array.
     */
    private fun parseGameSummariesSafely(rawText: String): List<GameSummary> {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        if (cleaned.isEmpty()) return emptyList()

        // Fast path: valid complete JSON
        try {
            val startIdx = cleaned.indexOf('{')
            val endIdx = cleaned.lastIndexOf('}')
            val jsonSlice = if (startIdx >= 0 && endIdx > startIdx) {
                cleaned.substring(startIdx, endIdx + 1)
            } else {
                cleaned
            }
            val root = JSONObject(jsonSlice)
            val array = root.optJSONArray("games") ?: JSONArray()
            return (0 until array.length()).mapNotNull { idx ->
                array.optJSONObject(idx)?.toGameSummaryOrNull()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Full JSON parse failed (${e.message}); attempting truncated-array salvage")
        }

        // Salvage path: extract every complete balanced `{ ... }` item inside `"games": [`
        val gamesKeyIdx = cleaned.indexOf("\"games\"")
        val arrayStart = if (gamesKeyIdx >= 0) cleaned.indexOf('[', gamesKeyIdx) else cleaned.indexOf('[')
        if (arrayStart < 0) return emptyList()

        val salvaged = mutableListOf<GameSummary>()
        var i = arrayStart + 1
        while (i < cleaned.length) {
            val objStart = cleaned.indexOf('{', i)
            if (objStart < 0) break
            var depth = 0
            var inString = false
            var escaped = false
            var objEnd = -1
            for (j in objStart until cleaned.length) {
                val c = cleaned[j]
                if (escaped) {
                    escaped = false
                    continue
                }
                if (c == '\\' && inString) {
                    escaped = true
                    continue
                }
                if (c == '"') {
                    inString = !inString
                    continue
                }
                if (!inString) {
                    if (c == '{') depth++
                    else if (c == '}') {
                        depth--
                        if (depth == 0) {
                            objEnd = j
                            break
                        }
                    }
                }
            }
            if (objEnd < 0) break
            try {
                JSONObject(cleaned.substring(objStart, objEnd + 1))
                    .toGameSummaryOrNull()
                    ?.let { salvaged.add(it) }
            } catch (_: Exception) {
                // Skip single malformed entry and continue salvaging remaining items
            }
            i = objEnd + 1
        }
        return salvaged
    }

    private fun JSONObject.toGameSummaryOrNull(): GameSummary? {
        val title = optString("title", "").trim()
        if (title.isEmpty()) return null
        val releaseDate = optString("releaseDate", "TBA").trim().ifBlank { "TBA" }
        val releaseYear = optString("releaseYear", "").trim().ifBlank {
            Regex("\\b(19|20)\\d{2}\\b").find(releaseDate)?.value ?: "TBA"
        }
        val criticScore = if (has("criticScore") && !isNull("criticScore")) {
            optInt("criticScore", -1).takeIf { it in 1..100 }
        } else {
            null
        }
        val userScore = if (has("userScore") && !isNull("userScore")) {
            optDouble("userScore", -1.0).takeIf { it > 0.0 && it <= 10.0 }
        } else {
            null
        }
        val genresArr = optJSONArray("genres") ?: JSONArray()
        val genres = (0 until genresArr.length())
            .map { genresArr.optString(it, "").trim() }
            .filter { it.isNotEmpty() }
        val platformsArr = optJSONArray("platforms") ?: JSONArray()
        val platforms = (0 until platformsArr.length())
            .map { platformsArr.optString(it, "").trim() }
            .filter { it.isNotEmpty() }

        return GameSummary(
            id = normalizeGameId(title),
            title = title,
            releaseDate = releaseDate,
            releaseYear = releaseYear,
            developer = optString("developer", "Unknown").trim().ifBlank { "Unknown" },
            primaryGenre = optString("primaryGenre", genres.firstOrNull() ?: "Game").trim().ifBlank { "Game" },
            genres = genres,
            platforms = platforms,
            criticScore = criticScore,
            userScore = userScore,
            shortSummary = optString("shortSummary", "").trim()
        )
    }

    suspend fun askAboutGame(
        gameTitle: String,
        question: String,
        priorHistory: List<Pair<Boolean, String>>,
        gameGenres: List<String> = emptyList(),
        gamePlatforms: List<String> = emptyList(),
        releaseYear: String = "",
        isPro: Boolean = false,
        onDelta: (String) -> Unit
    ): String {
        val sdkHistory = priorHistory.map { (isUser, text) ->
            content(role = if (isUser) "user" else "model") { text(text) }
        }
        val contextMeta = buildList {
            if (releaseYear.isNotBlank()) add("Year: $releaseYear")
            if (gameGenres.isNotEmpty()) add("Genre: ${gameGenres.joinToString("/")}")
            if (gamePlatforms.isNotEmpty()) add("Platforms: ${gamePlatforms.joinToString(", ")}")
        }.joinToString(" | ")

        val contextualPrompt = if (priorHistory.isEmpty()) {
            buildString {
                append("Game: \"").append(gameTitle).append("\"")
                if (contextMeta.isNotBlank()) {
                    append(" (").append(contextMeta).append(")")
                }
                append(".\nPlayer question: ").append(question)
            }
        } else {
            "About \"$gameTitle\": $question"
        }

        val primary = if (isPro) priorityCoachPrimaryModel else primaryQaModel
        val fallback = if (isPro) priorityCoachFallbackModel else fallbackQaModel

        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = sdkHistory)
            val buffer = StringBuilder()
            try {
                chat.sendMessageStream(contextualPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onDelta(buffer.toString())
                    }
                }
                buffer.toString()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (buffer.isNotEmpty() || !isTransientAiFailure(e)) throw e
                Log.w(TAG, "Coach stream hit transient error; retrying unary sendMessage", e)
                val reply = chat.sendMessage(contextualPrompt).text.orEmpty()
                if (reply.isNotBlank()) onDelta(reply)
                reply
            }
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
        val prompt = "Write a concise Ludex Pro guide & lore companion for \"$gameTitle\". " +
            "Cover its setting and themes without spoiling the final ending twist (2 short paragraphs), " +
            "3 brief world-building details, 3-4 best builds or optimal loadouts/playstyles, " +
            "3-4 boss strategies or toughest encounter tactics, 4 concrete gameplay/progression tips, " +
            "3 hidden secrets or trivia facts, and 1 recommended playstyle line.$mobileClause"

        val retryPrompt = "Return a compact JSON Pro guide for \"$gameTitle\": " +
            "loreSummary (1 short spoiler-free paragraph), 3 worldBuildingHighlights, " +
            "3 bestBuilds/loadouts, 3 bossStrategies/hard encounter tips, 3 strategyTips, " +
            "2 secretsAndTrivia, 1 recommendedPlaystyle" +
            if (isMobileGame) {
                ", and 3 mobileControlSettings (sensitivity, claw HUD, 60-120fps graphics)."
            } else {
                ", and empty mobileControlSettings []."
            }

        val rawJson = try {
            runWithFallback(primaryDeepDiveModel, fallbackDeepDiveModel) { model ->
                model.generateContent(prompt).text.orEmpty()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Deep-dive guide hit transient error for '$gameTitle'; retrying compact prompt", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                fallbackDeepDiveModel.generateContent(retryPrompt).text.orEmpty()
            }
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Empty deep-dive guide received for $gameTitle.")
        }

        val cleaned = rawJson
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val startIdx = cleaned.indexOf('{')
        val endIdx = cleaned.lastIndexOf('}')
        val jsonSlice = if (startIdx >= 0 && endIdx > startIdx) {
            cleaned.substring(startIdx, endIdx + 1)
        } else {
            cleaned
        }

        val json = JSONObject(jsonSlice)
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

    suspend fun fetchDeviceOptimization(
        gameTitle: String,
        deviceName: String,
        gameGenres: List<String> = emptyList(),
        gamePlatforms: List<String> = emptyList()
    ): DeviceOptimizationResult {
        val cleanDevice = deviceName.trim()
        val platformNote = if (gamePlatforms.isNotEmpty()) {
            " Platforms: ${gamePlatforms.joinToString(", ")}."
        } else ""
        val genreNote = if (gameGenres.isNotEmpty()) {
            " Genres: ${gameGenres.joinToString("/")}."
        } else ""

        val prompt = "Optimize \"$gameTitle\" for smooth 60fps gameplay on device: \"$cleanDevice\".$platformNote$genreNote " +
            "Return realistic targetFps, resolution, graphicsPreset, 5-6 concise setting tweaks (e.g. 'Shadows: Medium'), " +
            "2-3 sensitivity/control tips tailored to this device, and 1 crisp performanceNote."

        val retryPrompt = "Best 60fps settings for \"$gameTitle\" on \"$cleanDevice\": " +
            "targetFps, resolution, graphicsPreset, 5 short settings, 2 sensitivityTips, 1 performanceNote."

        val rawJson = try {
            runWithFallback(primaryDeviceOptimizerModel, fallbackDeviceOptimizerModel) { model ->
                model.generateContent(prompt).text.orEmpty()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Device optimizer hit transient error for '$gameTitle'/'$cleanDevice'; retrying", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                fallbackDeviceOptimizerModel.generateContent(retryPrompt).text.orEmpty()
            }
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Empty optimization received for $cleanDevice.")
        }

        val cleaned = rawJson
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val startIdx = cleaned.indexOf('{')
        val endIdx = cleaned.lastIndexOf('}')
        val jsonSlice = if (startIdx >= 0 && endIdx > startIdx) {
            cleaned.substring(startIdx, endIdx + 1)
        } else {
            cleaned
        }
        val json = JSONObject(jsonSlice)
        return DeviceOptimizationResult(
            deviceName = cleanDevice,
            targetFps = json.optString("targetFps", "60 FPS").trim().ifBlank { "60 FPS" },
            resolution = json.optString("resolution", "1080p").trim().ifBlank { "1080p" },
            graphicsPreset = json.optString("graphicsPreset", "Balanced").trim().ifBlank { "Balanced" },
            settings = json.optStringList("settings"),
            sensitivityTips = json.optStringList("sensitivityTips"),
            performanceNote = json.optString("performanceNote", "").trim()
        )
    }

    data class EstimatedStorePrices(
        val steamEstimate: String,
        val epicEstimate: String,
        val playStationEstimate: String,
        val xboxEstimate: String,
        val nintendoEstimate: String,
        val dealAdvice: String
    )

    suspend fun estimateStorePrices(gameTitle: String): EstimatedStorePrices {
        val prompt = "Provide approximate typical US digital store pricing (MSRP, 'Free to Play', or common sale note; use 'N/A' if unavailable on that store) for \"$gameTitle\" " +
            "on Steam, Epic Games Store, PlayStation Store, Xbox Store, and Nintendo eShop, plus 1 crisp tip on when/where it typically goes on sale."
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
                return EstimatedStorePrices("", "", "", "", "", "Compare live storefront pages for current discounts.")
            }
            val json = JSONObject(rawJson)
            EstimatedStorePrices(
                steamEstimate = json.optString("steamEstimate", "").trim(),
                epicEstimate = json.optString("epicEstimate", "").trim(),
                playStationEstimate = json.optString("playStationEstimate", "").trim(),
                xboxEstimate = json.optString("xboxEstimate", "").trim(),
                nintendoEstimate = json.optString("nintendoEstimate", "").trim(),
                dealAdvice = json.optString("dealAdvice", "").trim()
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Store price estimate failed for '$gameTitle': ${e.message}")
            EstimatedStorePrices("", "", "", "", "", "Tap each store below to check live pricing and active sales.")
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
