package com.example.data.remote

import android.util.Log
import com.example.model.normalizeGameId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val TAG = "TrailerLookupService"
private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

private val VIDEO_RENDERER_REGEX =
    Regex(""""videoRenderer"\s*:\s*\{\s*"videoId"\s*:\s*"([A-Za-z0-9_-]{11})"""")
private val VIDEO_ID_STRICT = Regex("^[A-Za-z0-9_-]{11}$")
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")

data class ResolvedTrailer(
    val directVideoUrl: String? = null,
    val directVideoType: String? = null,
    val previewImageUrl: String? = null,
    val trailerName: String? = null,
    val youtubeWatchUrl: String,
    val youtubeSearchUrl: String
)

/**
 * Resolves official game trailers WITHOUT embedding YouTube iframes (avoiding
 * "Sign in to confirm you're not a bot" blocks on cloud/emulator IPs):
 *
 * 1. Steam Store API (zero API key): fetches official direct MP4/WebM/HLS trailer URLs
 *    plus high-resolution trailer thumbnails / screenshots for native in-app video playback.
 * 2. iTunes App Store API (zero API key): fetches high-res landscape screenshots for mobile games
 *    to power the sleek clickable preview card when no direct stream exists.
 * 3. YouTube watch URL resolver (zero API key): finds the exact official trailer watch link
 *    for the "Watch Official Trailer on YouTube" button fallback.
 */
object TrailerLookupService {
    private val cache = ConcurrentHashMap<String, ResolvedTrailer>()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun buildSearchQuery(gameTitle: String): String = "${gameTitle.trim()} Official Game Trailer"

    fun buildSearchUrl(gameTitle: String): String {
        val encoded = URLEncoder.encode(buildSearchQuery(gameTitle), "UTF-8")
        return "https://www.youtube.com/results?search_query=$encoded"
    }

    fun buildWatchUrl(videoId: String): String =
        "https://www.youtube.com/watch?v=$videoId"

    suspend fun resolveOfficialTrailer(gameTitle: String): ResolvedTrailer =
        withContext(Dispatchers.IO) {
            val cleanTitle = gameTitle.trim()
            val searchUrl = buildSearchUrl(cleanTitle)
            if (cleanTitle.isEmpty()) {
                return@withContext ResolvedTrailer(
                    youtubeWatchUrl = searchUrl,
                    youtubeSearchUrl = searchUrl
                )
            }

            val cacheKey = normalizeGameId(cleanTitle)
            cache[cacheKey]?.let { return@withContext it }

            // 1. Try Steam Store API for direct official trailer video (MP4/WebM/HLS) + HD screenshot
            val steamTrailer = tryFetchSteamTrailer(cleanTitle)

            // 2. If no Steam thumbnail/screenshot, try iTunes App Store for high-res mobile screenshots
            val previewImage = steamTrailer?.previewImageUrl
                ?: tryFetchMobileScreenshot(cleanTitle)

            // 3. Resolve exact YouTube watch URL as backup / fallback button target
            val topYouTubeId = fetchTopYouTubeVideoId(buildSearchQuery(cleanTitle))
            val watchUrl = if (topYouTubeId != null) buildWatchUrl(topYouTubeId) else searchUrl

            val resolved = ResolvedTrailer(
                directVideoUrl = steamTrailer?.directVideoUrl,
                directVideoType = steamTrailer?.directVideoType,
                previewImageUrl = previewImage,
                trailerName = steamTrailer?.trailerName,
                youtubeWatchUrl = watchUrl,
                youtubeSearchUrl = searchUrl
            )
            cache[cacheKey] = resolved
            resolved
        }

    private data class SteamTrailerData(
        val directVideoUrl: String?,
        val directVideoType: String?,
        val previewImageUrl: String?,
        val trailerName: String?
    )

    private fun tryFetchSteamTrailer(title: String): SteamTrailerData? {
        val appId = findSteamAppId(title) ?: return null
        val detailsUrl = "https://store.steampowered.com/api/appdetails?appids=$appId&l=english&cc=US"
        val body = httpGet(detailsUrl) ?: return null

        return try {
            val root = JSONObject(body)
            val appNode = root.optJSONObject(appId.toString()) ?: return null
            if (!appNode.optBoolean("success", false)) return null
            val data = appNode.optJSONObject("data") ?: return null

            val screenshots = data.optJSONArray("screenshots")
            val firstScreenshotUrl = screenshots?.optJSONObject(0)
                ?.optString("path_full", "")
                ?.toHttpsUrl()
                ?.takeIf { it.isNotBlank() }

            val movies = data.optJSONArray("movies")
            if (movies != null && movies.length() > 0) {
                var bestVideoUrl: String? = null
                var bestVideoType: String? = null
                var bestThumb: String? = null
                var bestName: String? = null

                for (i in 0 until minOf(movies.length(), 4)) {
                    val movie = movies.optJSONObject(i) ?: continue
                    val mp4 = movie.optJSONObject("mp4")
                    val webm = movie.optJSONObject("webm")
                    val mp4Max = mp4?.optString("max", "")?.toHttpsUrl()
                    val mp4Low = mp4?.optString("480", "")?.toHttpsUrl()
                    val hls = movie.optString("hls_h264", "").toHttpsUrl()
                    val webmMax = webm?.optString("max", "")?.toHttpsUrl()
                    val webmLow = webm?.optString("480", "")?.toHttpsUrl()

                    val candidateUrl = mp4Max ?: mp4Low ?: hls ?: webmMax ?: webmLow
                    val candidateType = when {
                        mp4Max != null || mp4Low != null -> "MP4"
                        hls != null -> "HLS"
                        webmMax != null || webmLow != null -> "WEBM"
                        else -> null
                    }
                    val thumb = movie.optString("thumbnail", "").toHttpsUrl()
                    val name = movie.optString("name", "").trim().takeIf { it.isNotBlank() }

                    if (bestThumb == null && thumb != null) bestThumb = thumb
                    if (candidateUrl != null) {
                        bestVideoUrl = candidateUrl
                        bestVideoType = candidateType
                        bestThumb = thumb ?: firstScreenshotUrl
                        bestName = name
                        break
                    }
                }

                return SteamTrailerData(
                    directVideoUrl = bestVideoUrl,
                    directVideoType = bestVideoType,
                    previewImageUrl = bestThumb ?: firstScreenshotUrl,
                    trailerName = bestName
                )
            }

            // No movies, still return screenshot for sleek preview card
            SteamTrailerData(
                directVideoUrl = null,
                directVideoType = null,
                previewImageUrl = firstScreenshotUrl,
                trailerName = null
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse Steam appdetails for '$title': ${e.message}")
            null
        }
    }

    private fun findSteamAppId(title: String): Int? {
        val encoded = URLEncoder.encode(title, "UTF-8")
        val searchUrl = "https://store.steampowered.com/api/storesearch/?term=$encoded&l=english&cc=US"
        val body = httpGet(searchUrl) ?: return null

        return try {
            val items = JSONObject(body).optJSONArray("items") ?: return null
            val target = normalizeForMatch(title)
            var bestId: Int? = null
            var bestScore = -1
            for (i in 0 until minOf(items.length(), 8)) {
                val item = items.optJSONObject(i) ?: continue
                val type = item.optString("type", "")
                if (type.isNotEmpty() && !type.equals("app", ignoreCase = true)) continue
                val name = item.optString("name", "")
                val score = titleMatchScore(target, normalizeForMatch(name))
                val id = item.optInt("id", -1)
                if (id > 0 && score >= 70 && score > bestScore) {
                    bestScore = score
                    bestId = id
                }
            }
            bestId
        } catch (e: Exception) {
            Log.w(TAG, "Steam search failed for '$title': ${e.message}")
            null
        }
    }

    private fun tryFetchMobileScreenshot(title: String): String? {
        val encoded = URLEncoder.encode(title, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&entity=software&limit=6&country=us"
        val body = httpGet(url) ?: return null

        return try {
            val results = JSONObject(body).optJSONArray("results") ?: return null
            val target = normalizeForMatch(title)
            var bestShot: String? = null
            var bestScore = -1

            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val genre = item.optString("primaryGenreName", "")
                val genres = item.optJSONArray("genres")
                val isGame = genre.equals("Games", ignoreCase = true) ||
                    (genres != null && (0 until genres.length()).any {
                        genres.optString(it).equals("Games", ignoreCase = true)
                    })
                if (!isGame) continue
                val name = item.optString("trackName", "")
                val score = titleMatchScore(target, normalizeForMatch(name))
                if (score < 72 || score <= bestScore) continue

                val screenshots = item.optJSONArray("screenshotUrls")
                val ipadShots = item.optJSONArray("ipadScreenshotUrls")
                val chosen = ipadShots?.optString(0)?.toHttpsUrl()
                    ?: screenshots?.optString(0)?.toHttpsUrl()
                    ?: item.optString("artworkUrl512").toHttpsUrl()
                if (!chosen.isNullOrBlank()) {
                    bestScore = score
                    bestShot = chosen
                }
            }
            bestShot
        } catch (e: Exception) {
            Log.w(TAG, "iTunes screenshot lookup failed for '$title': ${e.message}")
            null
        }
    }

    private fun fetchTopYouTubeVideoId(query: String): String? {
        val payload = JSONObject().apply {
            put("query", query)
            put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "WEB")
                        .put("clientVersion", "2.20250101.00.00")
                        .put("hl", "en")
                        .put("gl", "US")
                )
            )
        }
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return null
                VIDEO_RENDERER_REGEX.findAll(body)
                    .map { it.groupValues[1] }
                    .firstOrNull { VIDEO_ID_STRICT.matches(it) }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun httpGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Accept", "application/json")
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()
            }
        } catch (e: Exception) {
            Log.w(TAG, "GET failed for $url: ${e.message}")
            null
        }
    }

    private fun String.toHttpsUrl(): String? {
        val trimmed = trim()
        if (trimmed.isEmpty()) return null
        return when {
            trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("http://") -> "https://" + trimmed.removePrefix("http://")
            else -> null
        }
    }

    private fun normalizeForMatch(text: String): String =
        text.lowercase()
            .replace(NON_ALNUM_REGEX, " ")
            .trim()

    private fun titleMatchScore(target: String, candidate: String): Int {
        if (target.isEmpty() || candidate.isEmpty()) return 0
        if (target == candidate) return 100
        if (candidate.startsWith(target)) return 90
        if (target in candidate) return 82
        val targetTokens = target.split(" ").filter { it.length >= 2 }.toSet()
        if (targetTokens.isEmpty()) return 0
        val candidateTokens = candidate.split(" ").filter { it.length >= 2 }.toSet()
        val overlap = targetTokens.intersect(candidateTokens).size
        return ((overlap.toDouble() / targetTokens.size.toDouble()) * 85).toInt()
    }
}
