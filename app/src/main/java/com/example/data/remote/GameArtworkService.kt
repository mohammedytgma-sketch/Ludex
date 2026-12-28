package com.example.data.remote

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val TAG = "GameArtworkService"
private const val USER_AGENT = "LudexAndroid/1.0 (https://example.com/ludex; contact@ludex.app)"
private const val CONNECT_TIMEOUT_MS = 8_000
private const val READ_TIMEOUT_MS = 10_000

data class ResolvedArtwork(
    val imageUrl: String,
    val source: String
)

/**
 * Resolves real game cover/key art URLs automatically with zero API keys required.
 *
 * Fallback chain:
 * 1. Steam Store Search API (official landscape header/capsule art for PC & multiplatform games)
 * 2. iTunes App Store Search API (official 512px game art for iOS & Android mobile games)
 * 3. Wikipedia MediaWiki Search API (official box art / key art thumbnails for console & retro games)
 * 4. Wikipedia REST Summary API (direct slug lookup fallback)
 */
class GameArtworkService {

    suspend fun fetchCoverArt(title: String): ResolvedArtwork? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return@withContext null

        // 1. Try Steam Store API first for crisp official landscape key art (PC & cross-platform)
        val fromSteam = tryFetchFromSteam(cleanTitle)
        if (fromSteam != null) return@withContext fromSteam

        // 2. Try iTunes App Store Search API (covers iOS & Android hits like PUBG Mobile, Brawl Stars, Clash Royale)
        val fromAppStore = tryFetchFromItunesAppStore(cleanTitle)
        if (fromAppStore != null) return@withContext fromAppStore

        // 3. Try Wikipedia MediaWiki search API with pageimages (covers Nintendo/PlayStation/Retro/etc.)
        val fromWikiSearch = tryFetchFromWikipediaSearch(cleanTitle)
        if (fromWikiSearch != null) return@withContext fromWikiSearch

        // 4. Direct Wikipedia REST summary lookup as final fallback
        tryFetchFromWikipediaSummary(cleanTitle)
    }

    private fun tryFetchFromSteam(title: String): ResolvedArtwork? {
        return try {
            val encoded = URLEncoder.encode(title, "UTF-8")
            val url = "https://store.steampowered.com/api/storesearch/?term=$encoded&l=english&cc=US"
            val body = httpGet(url) ?: return null
            val root = JSONObject(body)
            val items = root.optJSONArray("items") ?: return null
            val normalizedQuery = normalizeForMatch(title)

            var bestMatchUrl: String? = null
            var bestScore = -1

            for (i in 0 until minOf(items.length(), 8)) {
                val item = items.optJSONObject(i) ?: continue
                val type = item.optString("type", "")
                if (type.isNotEmpty() && !type.equals("app", ignoreCase = true)) continue
                val itemName = item.optString("name", "")
                val score = titleMatchScore(normalizedQuery, normalizeForMatch(itemName))
                if (score < 70) continue

                val appId = item.optInt("id", -1)
                val tinyImage = item.optString("tiny_image", "").trim()
                val headerUrl = if (appId > 0) {
                    "https://cdn.akamai.steamstatic.com/steam/apps/$appId/header.jpg"
                } else {
                    tinyImage.takeIf { it.startsWith("https://") }
                }

                if (!headerUrl.isNullOrBlank() && score > bestScore) {
                    bestScore = score
                    bestMatchUrl = headerUrl
                }
            }

            bestMatchUrl?.let { ResolvedArtwork(imageUrl = it, source = "steam") }
        } catch (e: Exception) {
            Log.w(TAG, "Steam artwork lookup failed for '$title': ${e.message}")
            null
        }
    }

    private fun tryFetchFromItunesAppStore(title: String): ResolvedArtwork? {
        return try {
            val encoded = URLEncoder.encode(title, "UTF-8")
            val url = "https://itunes.apple.com/search?term=$encoded&entity=software&limit=8&country=us"
            val body = httpGet(url) ?: return null
            val results = JSONObject(body).optJSONArray("results") ?: return null
            val normalizedQuery = normalizeForMatch(title)
            val noiseWords = listOf("guide for", "wiki for", "wallpaper", "companion", "cheats", "tracker for", "soundboard")

            var bestUrl: String? = null
            var bestScore = -1

            for (i in 0 until minOf(results.length(), 8)) {
                val app = results.optJSONObject(i) ?: continue
                val trackName = app.optString("trackName", "").trim()
                val lowerTrack = trackName.lowercase()
                if (noiseWords.any { it in lowerTrack }) continue

                val primaryGenre = app.optString("primaryGenreName", "")
                val genresArr = app.optJSONArray("genres")
                val isGame = primaryGenre.equals("Games", ignoreCase = true) ||
                    (genresArr != null && (0 until genresArr.length()).any {
                        genresArr.optString(it, "").equals("Games", ignoreCase = true)
                    })
                if (!isGame) continue

                val cleanTrackName = trackName
                    .substringBefore(" - ")
                    .substringBefore(" – ")
                    .trim()
                val fullScore = titleMatchScore(normalizedQuery, normalizeForMatch(trackName))
                val shortScore = titleMatchScore(normalizedQuery, normalizeForMatch(cleanTrackName))
                val score = maxOf(fullScore, shortScore)
                if (score < 72) continue

                val rawArt = app.optString("artworkUrl512", "").trim()
                    .ifBlank { app.optString("artworkUrl100", "").trim() }
                if (!rawArt.startsWith("https://")) continue
                val highResArt = rawArt.replace(Regex("\\d+x\\d+bb"), "512x512bb")

                if (score > bestScore) {
                    bestScore = score
                    bestUrl = highResArt
                }
            }

            bestUrl?.let { ResolvedArtwork(imageUrl = it, source = "itunes") }
        } catch (e: Exception) {
            Log.w(TAG, "iTunes App Store artwork lookup failed for '$title': ${e.message}")
            null
        }
    }

    private fun tryFetchFromWikipediaSearch(title: String): ResolvedArtwork? {
        return try {
            val searchQuery = URLEncoder.encode("$title video game", "UTF-8")
            val url = "https://en.wikipedia.org/w/api.php" +
                "?action=query&generator=search&gsrsearch=$searchQuery" +
                "&gsrnamespace=0&gsrlimit=6" +
                "&prop=pageimages|description&piprop=thumbnail&pithumbsize=640" +
                "&format=json&origin=*"
            val body = httpGet(url) ?: return null
            val root = JSONObject(body)
            val queryObj = root.optJSONObject("query") ?: return null
            val pagesObj = queryObj.optJSONObject("pages") ?: return null
            val normalizedQuery = normalizeForMatch(title)

            var bestUrl: String? = null
            var bestRank = -1

            val keys = pagesObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val page = pagesObj.optJSONObject(key) ?: continue
                val pageTitle = page.optString("title", "")
                val description = page.optString("description", "").lowercase()
                val thumb = page.optJSONObject("thumbnail")?.optString("source", "")?.trim()
                if (thumb.isNullOrBlank() || !thumb.startsWith("https://")) continue

                // Avoid generic icons/SVG/UI logos
                val lowerThumb = thumb.lowercase()
                if (lowerThumb.endsWith(".svg") || lowerThumb.contains("disambig") || lowerThumb.contains("commons-logo")) {
                    continue
                }

                val cleanPageTitle = pageTitle.replace(Regex("\\s*\\([^)]*\\)\\s*"), " ").trim()
                var rank = titleMatchScore(normalizedQuery, normalizeForMatch(cleanPageTitle))
                if (description.contains("video game") || description.contains("action role-playing") || description.contains("role-playing") || description.contains("platform game")) {
                    rank += 25
                }
                if (pageTitle.contains("(video game)", ignoreCase = true)) {
                    rank += 20
                }
                if (rank < 70) continue

                if (rank > bestRank) {
                    bestRank = rank
                    bestUrl = thumb
                }
            }

            bestUrl?.let { ResolvedArtwork(imageUrl = it, source = "wikimedia") }
        } catch (e: Exception) {
            Log.w(TAG, "Wikipedia search artwork lookup failed for '$title': ${e.message}")
            null
        }
    }

    private fun tryFetchFromWikipediaSummary(title: String): ResolvedArtwork? {
        val candidates = listOf("${title}_(video_game)", title)
        for (candidate in candidates) {
            try {
                val slug = URLEncoder.encode(candidate.replace(' ', '_'), "UTF-8")
                    .replace("%28", "(")
                    .replace("%29", ")")
                    .replace("%3A", ":")
                val url = "https://en.wikipedia.org/api/rest_v1/page/summary/$slug"
                val body = httpGet(url) ?: continue
                val root = JSONObject(body)
                val description = root.optString("description", "").lowercase()
                if (candidate == title && !description.contains("game") && description.isNotBlank()) {
                    continue
                }
                val thumb = root.optJSONObject("thumbnail")?.optString("source", "")?.trim()
                if (!thumb.isNullOrBlank() && thumb.startsWith("https://") && !thumb.lowercase().endsWith(".svg")) {
                    return ResolvedArtwork(imageUrl = thumb, source = "wikimedia_summary")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Wikipedia summary lookup failed for '$candidate': ${e.message}")
            }
        }
        return null
    }

    private fun httpGet(urlString: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            if (code in 200..299) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } finally {
            connection?.disconnect()
        }
    }

    private fun normalizeForMatch(raw: String): String =
        raw.lowercase()
            .replace("'", "")
            .replace("’", "")
            .replace(":", "")
            .replace("ö", "o")
            .replace("é", "e")
            .replace(Regex("[^a-z0-9 ]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun titleMatchScore(query: String, candidate: String): Int {
        if (query.isEmpty() || candidate.isEmpty()) return 0
        if (query == candidate) return 100
        if (candidate.startsWith(query) || query.startsWith(candidate)) {
            val lenDiff = kotlin.math.abs(candidate.length - query.length)
            return (92 - (lenDiff * 2)).coerceAtLeast(60)
        }
        val queryTokens = query.split(" ").filter { it.length > 1 }.toSet()
        val candidateTokens = candidate.split(" ").filter { it.length > 1 }.toSet()
        if (queryTokens.isEmpty() || candidateTokens.isEmpty()) return 0
        val overlap = queryTokens.intersect(candidateTokens).size
        val ratio = overlap.toDouble() / queryTokens.size.toDouble()
        // Reject sequels/DLC with wildly different titles
        if (ratio >= 0.85 && candidateTokens.size <= queryTokens.size + 2) {
            return (ratio * 85).toInt()
        }
        return (ratio * 55).toInt()
    }
}
