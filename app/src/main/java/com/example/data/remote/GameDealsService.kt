package com.example.data.remote

import android.util.Log
import com.example.model.StoreDeal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

private const val TAG = "GameDealsService"
private const val USER_AGENT = "LudexAndroid/1.0 (https://example.com/ludex; contact@ludex.app)"
private const val CONNECT_TIMEOUT_MS = 7_000
private const val READ_TIMEOUT_MS = 8_000
private const val EPIC_FREE_CACHE_TTL_MS = 10 * 60 * 1_000L
private const val EPIC_CHEAPSHARK_STORE_ID = "25"

private val ALLOWED_STORE_HOSTS = setOf(
    "store.steampowered.com",
    "store.epicgames.com",
    "store.playstation.com",
    "www.xbox.com",
    "www.nintendo.com"
)

private val SAFE_SLUG_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9\\-_]{0,120}$")

data class LiveSteamDeal(
    val appId: Int,
    val priceDisplay: String,
    val originalPrice: String?,
    val discountPercent: Int,
    val storeUrl: String
)

data class LiveEpicDeal(
    val priceDisplay: String,
    val originalPrice: String?,
    val discountPercent: Int,
    val isFreePromo: Boolean,
    val storeUrl: String
)

private data class EpicFreePromoEntry(
    val normalizedTitle: String,
    val originalPrice: String?,
    val storeUrl: String
)

/**
 * Resolves live PC pricing via Steam's public Store API and Epic Games Store / CheapShark API
 * (no API key required) and builds verified HTTPS store URLs for Steam, Epic Games Store,
 * PlayStation, Xbox, and Nintendo eShop.
 */
class GameDealsService {

    @Volatile
    private var cachedEpicFreePromos: List<EpicFreePromoEntry> = emptyList()

    @Volatile
    private var epicFreePromosFetchedAtMs: Long = 0L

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

    suspend fun fetchLiveEpicDeal(title: String): LiveEpicDeal? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return@withContext null

        val normalizedQuery = normalizeForMatch(cleanTitle)
        val pathQuery = URLEncoder.encode(cleanTitle, "UTF-8").replace("+", "%20")
        val fallbackSearchUrl = "https://store.epicgames.com/en-US/browse?q=$pathQuery"

        // 1. Check active Epic Games Store free promotions (cached for 10 min)
        val freeMatch = findEpicFreePromo(normalizedQuery)
        if (freeMatch != null) {
            return@withContext LiveEpicDeal(
                priceDisplay = "Free Now",
                originalPrice = freeMatch.originalPrice,
                discountPercent = 100,
                isFreePromo = true,
                storeUrl = freeMatch.storeUrl
            )
        }

        // 2. Check CheapShark public API for Epic Games Store (storeID = 25)
        try {
            val encoded = URLEncoder.encode(cleanTitle, "UTF-8")
            val dealsUrl =
                "https://www.cheapshark.com/api/1.0/deals?storeID=$EPIC_CHEAPSHARK_STORE_ID&title=$encoded&pageSize=10&exact=0"
            val body = httpGet(dealsUrl) ?: return@withContext null
            val items = JSONArray(body)

            var bestObj: JSONObject? = null
            var bestScore = -1
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                if (item.optString("storeID") != EPIC_CHEAPSHARK_STORE_ID) continue
                val candidateTitle = item.optString("title", "")
                val score = titleMatchScore(normalizedQuery, normalizeForMatch(candidateTitle))
                if (score >= 75 && score > bestScore) {
                    bestScore = score
                    bestObj = item
                }
            }
            val matched = bestObj ?: return@withContext null
            val salePrice = matched.optString("salePrice", "").toDoubleOrNull() ?: return@withContext null
            val normalPrice = matched.optString("normalPrice", "").toDoubleOrNull() ?: salePrice
            val savings = matched.optString("savings", "0").toDoubleOrNull() ?: 0.0
            val isOnSale = matched.optString("isOnSale", "0") == "1"

            when {
                salePrice <= 0.0 && normalPrice <= 0.0 -> LiveEpicDeal(
                    priceDisplay = "Free to Play",
                    originalPrice = null,
                    discountPercent = 0,
                    isFreePromo = false,
                    storeUrl = fallbackSearchUrl
                )

                salePrice <= 0.0 && normalPrice > 0.0 -> LiveEpicDeal(
                    priceDisplay = "Free Now",
                    originalPrice = formatUsd(normalPrice),
                    discountPercent = 100,
                    isFreePromo = true,
                    storeUrl = fallbackSearchUrl
                )

                else -> {
                    val discount = if (isOnSale && normalPrice > salePrice) {
                        savings.roundToInt().coerceIn(0, 100)
                    } else {
                        0
                    }
                    LiveEpicDeal(
                        priceDisplay = formatUsd(salePrice),
                        originalPrice = if (discount > 0) formatUsd(normalPrice) else null,
                        discountPercent = discount,
                        isFreePromo = false,
                        storeUrl = fallbackSearchUrl
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Live Epic Games deal lookup failed for '$title': ${e.message}")
            null
        }
    }

    private fun findEpicFreePromo(normalizedQuery: String): EpicFreePromoEntry? {
        val promos = loadEpicFreePromos()
        var bestEntry: EpicFreePromoEntry? = null
        var bestScore = -1
        for (entry in promos) {
            val score = titleMatchScore(normalizedQuery, entry.normalizedTitle)
            if (score >= 85 && score > bestScore) {
                bestScore = score
                bestEntry = entry
            }
        }
        return bestEntry
    }

    private fun loadEpicFreePromos(): List<EpicFreePromoEntry> {
        val now = System.currentTimeMillis()
        if (now - epicFreePromosFetchedAtMs < EPIC_FREE_CACHE_TTL_MS && cachedEpicFreePromos.isNotEmpty()) {
            return cachedEpicFreePromos
        }
        return try {
            val url =
                "https://store-site-backend-static.ak.epicgames.com/freeGamesPromotions?locale=en-US&country=US&allowCountries=US"
            val body = httpGet(url) ?: return cachedEpicFreePromos
            val elements = JSONObject(body)
                .optJSONObject("data")
                ?.optJSONObject("Catalog")
                ?.optJSONObject("searchStore")
                ?.optJSONArray("elements") ?: return cachedEpicFreePromos

            val parsed = mutableListOf<EpicFreePromoEntry>()
            for (i in 0 until elements.length()) {
                val el = elements.optJSONObject(i) ?: continue
                val title = el.optString("title", "").trim()
                if (title.isEmpty()) continue

                val totalPrice = el.optJSONObject("price")?.optJSONObject("totalPrice") ?: continue
                val discountPrice = totalPrice.optInt("discountPrice", -1)
                val originalPrice = totalPrice.optInt("originalPrice", 0)
                if (discountPrice != 0 || originalPrice <= 0) continue

                if (!hasActiveFreeOffer(el.optJSONObject("promotions"), now)) continue

                val fmtOriginal = totalPrice.optJSONObject("fmtPrice")
                    ?.optString("originalPrice", "")
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() && it != "0" }

                val slug = extractEpicSlug(el)
                val storeUrl = if (slug != null) {
                    "https://store.epicgames.com/en-US/p/$slug"
                } else {
                    val encoded = URLEncoder.encode(title, "UTF-8").replace("+", "%20")
                    "https://store.epicgames.com/en-US/browse?q=$encoded"
                }

                parsed.add(
                    EpicFreePromoEntry(
                        normalizedTitle = normalizeForMatch(title),
                        originalPrice = fmtOriginal,
                        storeUrl = storeUrl
                    )
                )
            }
            cachedEpicFreePromos = parsed
            epicFreePromosFetchedAtMs = now
            parsed
        } catch (e: Exception) {
            Log.w(TAG, "Epic free games lookup failed: ${e.message}")
            cachedEpicFreePromos
        }
    }

    private fun hasActiveFreeOffer(promotionsObj: JSONObject?, nowMs: Long): Boolean {
        val groups = promotionsObj?.optJSONArray("promotionalOffers") ?: return false
        for (i in 0 until groups.length()) {
            val offers = groups.optJSONObject(i)?.optJSONArray("promotionalOffers") ?: continue
            for (j in 0 until offers.length()) {
                val offer = offers.optJSONObject(j) ?: continue
                val discountPct = offer.optJSONObject("discountSetting")?.optInt("discountPercentage", -1)
                if (discountPct != 0) continue
                val startMs = parseIsoUtcMillis(offer.optString("startDate", "")) ?: continue
                val endMs = parseIsoUtcMillis(offer.optString("endDate", "")) ?: continue
                if (nowMs in startMs..endMs) return true
            }
        }
        return false
    }

    private fun parseIsoUtcMillis(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = sdf.parse(trimmed)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Try next pattern
            }
        }
        return null
    }

    private fun extractEpicSlug(element: JSONObject): String? {
        val mappings = element.optJSONObject("catalogNs")?.optJSONArray("mappings")
        if (mappings != null) {
            for (i in 0 until mappings.length()) {
                val mapping = mappings.optJSONObject(i) ?: continue
                if (mapping.optString("pageType") == "productHome") {
                    val pageSlug = mapping.optString("pageSlug", "").trim().removeSuffix("/home")
                    if (SAFE_SLUG_REGEX.matches(pageSlug)) return pageSlug
                }
            }
        }
        val productSlug = element.optString("productSlug", "").trim().removeSuffix("/home")
        if (SAFE_SLUG_REGEX.matches(productSlug)) return productSlug
        val urlSlug = element.optString("urlSlug", "").trim().removeSuffix("/home")
        if (SAFE_SLUG_REGEX.matches(urlSlug)) return urlSlug
        return null
    }

    fun buildStoreLinks(
        title: String,
        steamDeal: LiveSteamDeal?,
        epicDeal: LiveEpicDeal?,
        estimatedSteamPrice: String,
        estimatedEpicPrice: String,
        estimatedPsPrice: String,
        estimatedXboxPrice: String,
        estimatedNintendoPrice: String,
        platforms: List<String> = emptyList()
    ): List<StoreDeal> {
        val query = URLEncoder.encode(title.trim(), "UTF-8")
        val pathQuery = query.replace("+", "%20")

        val steamUrl = steamDeal?.storeUrl ?: "https://store.steampowered.com/search/?term=$query"
        val epicUrl = epicDeal?.storeUrl ?: "https://store.epicgames.com/en-US/browse?q=$pathQuery"
        val playStationUrl = "https://store.playstation.com/en-us/search/$pathQuery"
        val xboxUrl = "https://www.xbox.com/en-US/Search/Results?q=$query"
        val nintendoUrl = "https://www.nintendo.com/us/search/#q=$pathQuery&p=1&cat=gme&sort=df"

        val platformsLower = platforms.map { it.lowercase() }
        val hasPcPlatform = platformsLower.any {
            it.contains("pc") || it.contains("windows") || it.contains("epic") || it.contains("mac")
        }
        val hasNintendoPlatform = platformsLower.any {
            it.contains("nintendo") || it.contains("switch")
        }

        val epicUnavailable = estimatedEpicPrice.isNotBlank() && isNotAvailableText(estimatedEpicPrice)
        val nintendoUnavailable = estimatedNintendoPrice.isNotBlank() && isNotAvailableText(estimatedNintendoPrice)

        val includeEpic = epicDeal != null || hasPcPlatform || steamDeal != null || !epicUnavailable
        val includeNintendo = hasNintendoPlatform || (estimatedNintendoPrice.isNotBlank() && !nintendoUnavailable)

        val deals = mutableListOf<StoreDeal>()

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
        deals.add(steam)

        if (includeEpic) {
            val epic = if (epicDeal != null) {
                val note = when {
                    epicDeal.isFreePromo -> "Free giveaway · Limited time"
                    epicDeal.priceDisplay.equals("Free to Play", ignoreCase = true) -> "Free to Play · Live store"
                    epicDeal.discountPercent > 0 -> "On sale now"
                    else -> "Live US store price"
                }
                StoreDeal(
                    storeName = "Epic Games Store",
                    platformLabel = "PC",
                    priceText = epicDeal.priceDisplay,
                    originalPrice = epicDeal.originalPrice,
                    discountPercent = epicDeal.discountPercent,
                    isLivePrice = true,
                    dealNote = note,
                    storeUrl = epicUrl
                )
            } else {
                val cleanEst = estimatedEpicPrice.trim()
                val isFreeEst = cleanEst.contains("free", ignoreCase = true)
                val note = when {
                    epicUnavailable -> "Not listed · Tap to check"
                    isFreeEst -> "Free to Play · Tap for store"
                    cleanEst.isNotBlank() -> "Est. price · Tap for live deals"
                    else -> "Tap to check Epic Games Store"
                }
                StoreDeal(
                    storeName = "Epic Games Store",
                    platformLabel = "PC",
                    priceText = cleanEst.ifBlank { "Check store" },
                    originalPrice = null,
                    discountPercent = 0,
                    isLivePrice = false,
                    dealNote = note,
                    storeUrl = epicUrl
                )
            }
            deals.add(epic)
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
        deals.add(ps)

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
        deals.add(xbox)

        if (includeNintendo) {
            val cleanEst = estimatedNintendoPrice.trim()
            val nintendo = StoreDeal(
                storeName = "Nintendo",
                platformLabel = "Switch",
                priceText = cleanEst.ifBlank { "Check store" },
                originalPrice = null,
                discountPercent = 0,
                isLivePrice = false,
                dealNote = if (cleanEst.contains("free", ignoreCase = true)) {
                    "Free to Play · Tap for eShop"
                } else {
                    "Est. price · Tap for live deals"
                },
                storeUrl = nintendoUrl
            )
            deals.add(nintendo)
        }

        return deals
    }

    private fun isNotAvailableText(raw: String): Boolean {
        val normalized = raw.trim().lowercase()
        return normalized == "n/a" ||
            normalized.startsWith("n/a ") ||
            normalized.startsWith("n/a(") ||
            normalized.startsWith("not available") ||
            normalized.startsWith("unavailable") ||
            normalized.contains("console exclusive") ||
            normalized.contains("switch exclusive") ||
            normalized.contains("playstation exclusive") ||
            normalized.contains("ps5 exclusive") ||
            normalized.contains("ps4 exclusive")
    }

    private fun formatUsd(amount: Double): String = String.format(Locale.US, "$%.2f", amount)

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
