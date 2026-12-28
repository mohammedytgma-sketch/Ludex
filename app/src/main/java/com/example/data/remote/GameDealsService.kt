package com.example.data.remote

import android.util.Log
import com.example.model.StoreDeal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

private const val TAG = "GameDealsService"
private const val USER_AGENT = "LudexAndroid/1.0 (https://example.com/ludex; contact@ludex.app)"
private const val CONNECT_TIMEOUT_MS = 7_000
private const val READ_TIMEOUT_MS = 8_000

private val ALLOWED_STORE_HOSTS = setOf(
    "store.steampowered.com",
    "store.playstation.com",
    "www.xbox.com"
)

data class LiveSteamDeal(
    val appId: Int,
    val priceDisplay: String,
    val originalPrice: String?,
    val discountPercent: Int,
    val storeUrl: String
)

/**
 * Resolves live PC/Steam pricing via Steam's public Store API (no API key required)
 * and builds verified HTTPS search/product URLs for Steam, PlayStation, and Xbox.
 */
class GameDealsService {

    suspend fun fetchLiveSteamDeal(title: String): LiveSteamDeal? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return@withContext null

        try {
            val encoded = URLEncoder.encode(cleanTitle, "UTF-8")
            val searchUrl = "https://store.steampowered.com/api/storesearch/?term=$encoded&l=english&cc=US"
            val searchBody = httpGet(searchUrl) ?: return@withContext null
            val items = JSONObject(searchBody).optJSONArray("items") ?: return@withContext null
            val normalizedQuery = normalizeForMatch(cleanTitle)

            var bestAppId = -1
            var bestScore = -1
            for (i in 0 until minOf(items.length(), 6)) {
                val item = items.optJSONObject(i) ?: continue
                val type = item.optString("type", "")
                if (type.isNotEmpty() && !type.equals("app", ignoreCase = true)) continue
                val score = titleMatchScore(normalizedQuery, normalizeForMatch(item.optString("name", "")))
                if (score >= 70 && score > bestScore) {
                    bestScore = score
                    bestAppId = item.optInt("id", -1)
                }
            }
            if (bestAppId <= 0) return@withContext null

            val detailsUrl = "https://store.steampowered.com/api/appdetails?appids=$bestAppId&cc=us&filters=price_overview,is_free"
            val detailsBody = httpGet(detailsUrl) ?: return@withContext null
            val wrapper = JSONObject(detailsBody).optJSONObject(bestAppId.toString()) ?: return@withContext null
            if (!wrapper.optBoolean("success", false)) return@withContext null
            val data = wrapper.optJSONObject("data") ?: return@withContext null

            val productUrl = "https://store.steampowered.com/app/$bestAppId/"
            if (data.optBoolean("is_free", false)) {
                return@withContext LiveSteamDeal(
                    appId = bestAppId,
                    priceDisplay = "Free to Play",
                    originalPrice = null,
                    discountPercent = 0,
                    storeUrl = productUrl
                )
            }

            val priceObj = data.optJSONObject("price_overview") ?: return@withContext null
            val finalFormatted = priceObj.optString("final_formatted", "").trim()
            if (finalFormatted.isEmpty()) return@withContext null
            val discount = priceObj.optInt("discount_percent", 0).coerceIn(0, 100)
            val initialFormatted = priceObj.optString("initial_formatted", "").trim()
                .takeIf { discount > 0 && it.isNotEmpty() }

            LiveSteamDeal(
                appId = bestAppId,
                priceDisplay = finalFormatted,
                originalPrice = initialFormatted,
                discountPercent = discount,
                storeUrl = productUrl
            )
        } catch (e: Exception) {
            Log.w(TAG, "Live Steam deal lookup failed for '$title': ${e.message}")
            null
        }
    }

    fun buildStoreLinks(
        title: String,
        steamDeal: LiveSteamDeal?,
        estimatedSteamPrice: String,
        estimatedPsPrice: String,
        estimatedXboxPrice: String
    ): List<StoreDeal> {
        val query = URLEncoder.encode(title.trim(), "UTF-8")
        val pathQuery = query.replace("+", "%20")

        val steamUrl = steamDeal?.storeUrl ?: "https://store.steampowered.com/search/?term=$query"
        val playStationUrl = "https://store.playstation.com/en-us/search/$pathQuery"
        val xboxUrl = "https://www.xbox.com/en-US/Search/Results?q=$query"

        val steam = if (steamDeal != null) {
            StoreDeal(
                storeName = "Steam",
                platformLabel = "PC",
                priceText = steamDeal.priceDisplay,
                originalPrice = steamDeal.originalPrice,
                discountPercent = steamDeal.discountPercent,
                isLivePrice = true,
                dealNote = if (steamDeal.discountPercent > 0) "On sale now" else "Live US store price",
                storeUrl = steamUrl
            )
        } else {
            StoreDeal(
                storeName = "Steam",
                platformLabel = "PC",
                priceText = estimatedSteamPrice.ifBlank { "Check store" },
                originalPrice = null,
                discountPercent = 0,
                isLivePrice = false,
                dealNote = "Est. price · Tap for live deals",
                storeUrl = steamUrl
            )
        }

        val ps = StoreDeal(
            storeName = "PlayStation",
            platformLabel = "PS4 / PS5",
            priceText = estimatedPsPrice.ifBlank { "Check store" },
            originalPrice = null,
            discountPercent = 0,
            isLivePrice = false,
            dealNote = "Est. price · Tap for live deals",
            storeUrl = playStationUrl
        )

        val xbox = StoreDeal(
            storeName = "Xbox",
            platformLabel = "Xbox / PC",
            priceText = estimatedXboxPrice.ifBlank { "Check store" },
            originalPrice = null,
            discountPercent = 0,
            isLivePrice = false,
            dealNote = "Est. price · Tap for live deals",
            storeUrl = xboxUrl
        )

        return listOf(steam, ps, xbox)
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
            } else null
        } finally {
            connection?.disconnect()
        }
    }

    private fun normalizeForMatch(raw: String): String =
        raw.lowercase()
            .replace("'", "")
            .replace("’", "")
            .replace(":", "")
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
        return if (ratio >= 0.85 && candidateTokens.size <= queryTokens.size + 2) {
            (ratio * 85).toInt()
        } else {
            (ratio * 55).toInt()
        }
    }

    companion object {
        fun safeStoreUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            return try {
                val uri = URI(trimmed)
                val scheme = uri.scheme?.lowercase()
                val host = uri.host?.lowercase()
                if (scheme == "https" && host != null && host in ALLOWED_STORE_HOSTS) trimmed else null
            } catch (_: Exception) {
                null
            }
        }
    }
}
