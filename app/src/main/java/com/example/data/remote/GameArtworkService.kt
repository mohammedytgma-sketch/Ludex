package com.example.data.remote

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.math.abs

private const val TAG = "GameArtworkService"
private const val USER_AGENT = "LudexGameEncyclopedia/1.0 (Android; contact@ludex.app)"
private const val CONNECT_TIMEOUT_MS = 4_000
private const val READ_TIMEOUT_MS = 6_000

private val WIKIMEDIA_THUMB_SIZE_REGEX = Regex("""/(\d{2,4})px-""")
private val PLAY_SIZE_SUFFIX_REGEX = Regex("""=(?:w\d+(?:-h\d+)?|s\d+)(?:-[a-zA-Z0-9]+)*$""")
private val ITUNES_SIZE_REGEX = Regex("""\d+x\d+bb""")

/**
 * Rewrites high-resolution CDN URLs (Wikimedia, Google Play, iTunes) into lightweight
 * ~400px thumbnails for feed cards, carousels, and search lists.
 */
fun toThumbnailUrl(rawUrl: String): String {
    val clean = rawUrl.trim()
    if (clean.isEmpty()) return clean
    return when {
        "upload.wikimedia.org" in clean ->
            if (WIKIMEDIA_THUMB_SIZE_REGEX.containsMatchIn(clean)) {
                clean.replace(WIKIMEDIA_THUMB_SIZE_REGEX, "/400px-")
            } else {
                clean
            }

        "play-lh.googleusercontent.com" in clean ->
            when {
                "=w" in clean -> clean.replace(PLAY_SIZE_SUFFIX_REGEX, "=w400")
                "=s" in clean -> clean.replace(PLAY_SIZE_SUFFIX_REGEX, "=s400")
                "=" !in clean -> "$clean=w400"
                else -> clean
            }

        "mzstatic.com" in clean ->
            clean.replace(ITUNES_SIZE_REGEX, "400x400bb")

        else -> clean
    }
}

/**
 * Upgrades thumbnail CDN URLs to crisp full-resolution artwork exclusively for the
 * Game Details hero banner.
 */
fun toHeroUrl(rawUrl: String): String {
    val clean = rawUrl.trim()
    if (clean.isEmpty()) return clean
    return when {
        "upload.wikimedia.org" in clean ->
            if (WIKIMEDIA_THUMB_SIZE_REGEX.containsMatchIn(clean)) {
                clean.replace(WIKIMEDIA_THUMB_SIZE_REGEX, "/960px-")
            } else {
                clean
            }

        "play-lh.googleusercontent.com" in clean ->
            when {
                "=w" in clean -> clean.replace(PLAY_SIZE_SUFFIX_REGEX, "=w1024")
                "=s" in clean -> clean.replace(PLAY_SIZE_SUFFIX_REGEX, "=s1024")
                "=" !in clean -> "$clean=w1024"
                else -> clean
            }

        "mzstatic.com" in clean ->
            clean.replace(ITUNES_SIZE_REGEX, "1024x1024bb")

        else -> clean
    }
}

data class ResolvedArtwork(
    val imageUrl: String,
    val source: String
)

/**
 * Resolves accurate official game cover/key art URLs with multi-source fallbacks and zero API keys.
 *
 * Strategy:
 * 1. Canonicalize shorthand/aliases (e.g. "GTA 6" -> "Grand Theft Auto VI") and Roman/Arabic numerals.
 * 2. Steam Store Search API (returns header, capsule, hashed tiny_image, and optional appdetails screenshot fallback).
 * 3. Wikipedia Exact-Title MediaWiki API (`prop=pageimages&pithumbsize=600` — authoritative box/key art
 *    for Xbox/PlayStation/Nintendo/upcoming games like Forza Horizon and Grand Theft Auto VI).
 * 4. iTunes App Store Search API (512px key art + first official screenshot fallback for mobile games).
 * 5. Wikipedia Search API (strict game matching, returns thumbnail + original image fallbacks).
 * 6. Wikipedia REST Summary API (thumbnail + originalimage fallback).
 * 7. Relaxed Wikipedia Exact-Title API (catches titles with unusual short descriptions).
 */
class GameArtworkService {

    suspend fun fetchCoverArt(title: String): ResolvedArtwork? =
        fetchCoverArtCandidates(title).firstOrNull()

    private data class RankedArtwork(
        val imageUrl: String,
        val source: String,
        val width: Int = 0,
        val height: Int = 0,
        val priority: Int = 0
    ) {
        val aspectRatio: Float?
            get() = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else null

        val isLandscape: Boolean
            get() = aspectRatio?.let { it >= 1.2f }
                ?: (
                    source.startsWith("steam") ||
                        source == "googleplay_banner" ||
                        source == "wikimedia_article_landscape" ||
                        source == "wikimedia_article_keyart" ||
                        source == "itunes_ipad_banner"
                    )
    }

    /**
     * Collects an ordered list of distinct, verified cover art URLs prioritizing official
     * promotional key art and store banners (Steam, Google Play, Wikipedia promotional art,
     * iTunes high-res key art) while strictly rejecting plain SVG/PNG text logos, wordmarks,
     * and skipping URLs already known to have failed in Coil ([excludeUrls]).
     */
    suspend fun fetchCoverArtCandidates(
        title: String,
        excludeUrls: Set<String> = emptySet()
    ): List<ResolvedArtwork> = withContext(Dispatchers.IO) {
        val rawTitle = title.trim()
        if (rawTitle.isEmpty()) return@withContext emptyList()

        val canonicalTitle = canonicalizeTitleForArt(rawTitle)
        val lookupTitles = listOf(canonicalTitle, rawTitle).distinctBy { normalizeForMatch(it) }
        val results = LinkedHashMap<String, RankedArtwork>()
        val isFallbackPass = excludeUrls.isNotEmpty()

        fun addAll(items: List<RankedArtwork>) {
            for (item in items) {
                val clean = item.imageUrl.trim()
                if (!clean.startsWith("https://") || clean in excludeUrls) continue
                val existing = results[clean]
                if (existing == null || item.priority > existing.priority) {
                    results[clean] = item.copy(imageUrl = clean)
                }
            }
        }

        fun hasHighPriorityKeyArt(): Boolean = results.values.any { it.priority >= 94 }
        fun hasStrongOfficialArt(): Boolean = results.values.any { it.priority >= 82 }

        for (candidateTitle in lookupTitles) {
            // 1. Steam Store API (official high-res capsule_616x353 & header key art)
            addAll(tryFetchAllFromSteam(candidateTitle, includeAppDetails = isFallbackPass))
            if (!isFallbackPass && results.values.any { it.priority >= 98 }) break

            // 2. Google Play Store official feature graphic / high-res key art (crucial for mobile games
            //    like PUBG Mobile and Garena Free Fire where Wikipedia often only stores a text logo)
            addAll(tryFetchAllFromGooglePlay(candidateTitle))
            if (!isFallbackPass && hasHighPriorityKeyArt()) break

            // 3. Exact Wikipedia page title (strictly skips SVG/PNG logos & wordmarks via pageimage check)
            addAll(tryFetchAllFromWikipediaExactTitle(candidateTitle, relaxed = false))

            // 4. Wikipedia article embedded promotional / key art (preferring key art over raw screenshots)
            if (!hasHighPriorityKeyArt()) {
                addAll(tryFetchWikipediaArticleLandscapeArt(candidateTitle))
            }

            // 5. iTunes App Store API (official high-res 1024px key art ranked above raw mobile screenshots)
            addAll(tryFetchAllFromItunesAppStore(candidateTitle))

            if (!isFallbackPass && hasStrongOfficialArt()) break

            // 6. Wikipedia Search API (strict game matching, skipping logos/wordmarks)
            addAll(tryFetchAllFromWikipediaSearch(candidateTitle))

            // 7. Wikipedia REST Summary API (thumbnail + originalimage fallback)
            addAll(tryFetchAllFromWikipediaSummary(candidateTitle))

            if (!isFallbackPass && hasStrongOfficialArt()) break
        }

        // 8. When searching for a specific season/edition (e.g. "eFootball 2024", "eFootball 2025",
        //    "eFootball 2026") and no unique season-specific image was found yet, try the base
        //    franchise title while strictly excluding already-claimed URLs and boosting images
        //    whose filename mentions this entry's exact season year.
        if (results.isEmpty()) {
            val baseFranchiseTitle = stripTrailingSeasonYear(canonicalTitle)
            if (baseFranchiseTitle != null && !baseFranchiseTitle.equals(canonicalTitle, ignoreCase = true)) {
                val targetYear = extractEditionNumber(normalizeForMatch(canonicalTitle))
                if (targetYear != null) {
                    addAll(tryFetchWikipediaArticleLandscapeArt(baseFranchiseTitle, preferredYear = targetYear))
                }
                addAll(tryFetchAllFromWikipediaExactTitle(baseFranchiseTitle, relaxed = true))
                if (isFallbackPass || results.isEmpty()) {
                    addAll(tryFetchAllFromSteam(baseFranchiseTitle, includeAppDetails = true))
                }
                if (results.isEmpty()) {
                    addAll(tryFetchAllFromGooglePlay(baseFranchiseTitle))
                }
                if (results.isEmpty()) {
                    addAll(tryFetchAllFromItunesAppStore(baseFranchiseTitle))
                }
            }
        }

        // 9. Final relaxed Wikipedia exact-title fallback so obscure/older games never stay blank
        if (results.isEmpty()) {
            for (candidateTitle in lookupTitles) {
                addAll(tryFetchAllFromWikipediaExactTitle(candidateTitle, relaxed = true))
                if (results.isNotEmpty()) break
            }
        }

        results.values
            .sortedByDescending { it.priority }
            .map { ResolvedArtwork(imageUrl = it.imageUrl, source = it.source) }
    }

    private fun canonicalizeTitleForArt(raw: String): String {
        val key = normalizeForMatch(raw)
        TITLE_ALIASES[key]?.let { return it }

        if (key.startsWith("gta ")) {
            val rest = raw.trim().substringAfter(' ').trim()
            val roman = ARABIC_TO_ROMAN[rest.lowercase()] ?: rest.uppercase()
            if (roman in setOf("I", "II", "III", "IV", "V", "VI", "VII")) {
                return "Grand Theft Auto $roman"
            }
        }
        return raw.trim()
    }

    private fun tryFetchAllFromSteam(
        title: String,
        includeAppDetails: Boolean
    ): List<RankedArtwork> {
        return try {
            val encoded = URLEncoder.encode(title, "UTF-8")
            val url = "https://store.steampowered.com/api/storesearch/?term=$encoded&l=english&cc=US"
            val body = httpGet(url) ?: return emptyList()
            val root = JSONObject(body)
            val items = root.optJSONArray("items") ?: return emptyList()
            val normalizedQuery = normalizeForMatch(title)

            var bestAppId = -1
            var bestTinyImage: String? = null
            var bestScore = -1

            for (i in 0 until minOf(items.length(), 10)) {
                val item = items.optJSONObject(i) ?: continue
                val type = item.optString("type", "")
                if (type.isNotEmpty() && !type.equals("app", ignoreCase = true)) continue
                val itemName = item.optString("name", "").trim()
                val lowerItem = itemName.lowercase()
                if (STEAM_NOISE_WORDS.any { word -> word in lowerItem && word !in normalizedQuery }) {
                    continue
                }

                val score = titleMatchScore(normalizedQuery, normalizeForMatch(itemName))
                if (score < 82) continue

                val appId = item.optInt("id", -1)
                val tinyImage = item.optString("tiny_image", "").trim()
                    .takeIf { it.startsWith("https://") }
                if ((appId > 0 || tinyImage != null) && score > bestScore) {
                    bestScore = score
                    bestAppId = appId
                    bestTinyImage = tinyImage
                }
            }

            if (bestAppId <= 0 && bestTinyImage == null) return emptyList()

            val out = mutableListOf<RankedArtwork>()
            if (bestAppId > 0) {
                out.add(
                    RankedArtwork(
                        imageUrl = "https://cdn.akamai.steamstatic.com/steam/apps/$bestAppId/capsule_616x353.jpg",
                        source = "steam_capsule",
                        width = 616,
                        height = 353,
                        priority = 100
                    )
                )
                out.add(
                    RankedArtwork(
                        imageUrl = "https://cdn.akamai.steamstatic.com/steam/apps/$bestAppId/header.jpg",
                        source = "steam",
                        width = 460,
                        height = 215,
                        priority = 98
                    )
                )
            }
            if (!bestTinyImage.isNullOrBlank()) {
                out.add(
                    RankedArtwork(
                        imageUrl = bestTinyImage,
                        source = "steam_tiny",
                        priority = 90
                    )
                )
            }
            if (includeAppDetails && bestAppId > 0) {
                out.addAll(tryFetchSteamAppDetailsArt(bestAppId))
            }
            out
        } catch (e: Exception) {
            Log.w(TAG, "Steam artwork lookup failed for '$title': ${e.message}")
            emptyList()
        }
    }

    /**
     * Fetches verified header_image and first official screenshot from Steam appdetails
     * when static CDN URLs fail or return 404.
     */
    private fun tryFetchSteamAppDetailsArt(appId: Int): List<RankedArtwork> {
        return try {
            val url = "https://store.steampowered.com/api/appdetails?appids=$appId&l=english&cc=US"
            val body = httpGet(url) ?: return emptyList()
            val entry = JSONObject(body).optJSONObject(appId.toString()) ?: return emptyList()
            if (!entry.optBoolean("success", false)) return emptyList()
            val data = entry.optJSONObject("data") ?: return emptyList()

            val out = mutableListOf<RankedArtwork>()
            data.optString("header_image", "").trim()
                .takeIf { it.startsWith("https://") }
                ?.let {
                    out.add(
                        RankedArtwork(
                            imageUrl = it,
                            source = "steam_header_live",
                            width = 460,
                            height = 215,
                            priority = 98
                        )
                    )
                }

            val screenshots = data.optJSONArray("screenshots")
            if (screenshots != null && screenshots.length() > 0) {
                val first = screenshots.optJSONObject(0)
                val thumb = first?.optString("path_thumbnail", "")?.trim()
                val full = first?.optString("path_full", "")?.trim()
                if (!thumb.isNullOrBlank() && thumb.startsWith("https://")) {
                    out.add(
                        RankedArtwork(
                            imageUrl = thumb,
                            source = "steam_screenshot",
                            width = 600,
                            height = 338,
                            priority = 92
                        )
                    )
                }
                if (!full.isNullOrBlank() && full.startsWith("https://")) {
                    out.add(
                        RankedArtwork(
                            imageUrl = full,
                            source = "steam_screenshot_full",
                            width = 1920,
                            height = 1080,
                            priority = 72
                        )
                    )
                }
            }
            out
        } catch (e: Exception) {
            Log.w(TAG, "Steam appdetails fallback failed for appId=$appId: ${e.message}")
            emptyList()
        }
    }

    /**
     * Queries the Google Play Store web listing (no API key needed) to pull official high-res
     * promotional feature graphics / store banner artwork and official store key art for mobile
     * titles such as PUBG Mobile and Garena Free Fire.
     */
    private fun tryFetchAllFromGooglePlay(title: String): List<RankedArtwork> {
        return try {
            val encoded = URLEncoder.encode(title, "UTF-8")
            val searchUrl = "https://play.google.com/store/search?q=$encoded&c=apps&hl=en&gl=US"
            val searchHtml = httpGet(
                urlString = searchUrl,
                acceptHeader = "text/html,application/xhtml+xml",
                userAgent = BROWSER_USER_AGENT
            ) ?: return emptyList()

            val packageIds = PLAY_PACKAGE_REGEX.findAll(searchHtml)
                .map { it.groupValues[1] }
                .filter { pkg -> pkg.isNotBlank() && '.' in pkg }
                .distinct()
                .take(3)
                .toList()
            if (packageIds.isEmpty()) return emptyList()

            val normalizedQuery = normalizeForMatch(title)
            val queryHasColon = ':' in title
            val out = mutableListOf<RankedArtwork>()

            for (pkg in packageIds) {
                val detailUrl = "https://play.google.com/store/apps/details?id=$pkg&hl=en&gl=US"
                val html = httpGet(
                    urlString = detailUrl,
                    acceptHeader = "text/html,application/xhtml+xml",
                    userAgent = BROWSER_USER_AGENT
                ) ?: continue

                val rawOgTitle = PLAY_OG_TITLE_REGEX.find(html)?.groupValues?.get(1)
                    ?.let(::decodeHtmlEntities)
                    ?.substringBefore(" - Apps on Google Play")
                    ?.trim()
                    .orEmpty()
                if (rawOgTitle.isEmpty()) continue

                val lowerTitle = rawOgTitle.lowercase()
                if (APPSTORE_NOISE_WORDS.any { it in lowerTitle && it !in normalizedQuery }) continue

                val cleanDashTitle = rawOgTitle
                    .substringBefore(" - ")
                    .substringBefore(" – ")
                    .trim()
                val fullScore = titleMatchScore(normalizedQuery, normalizeForMatch(rawOgTitle))
                val dashScore = titleMatchScore(normalizedQuery, normalizeForMatch(cleanDashTitle))
                val colonScore = if (!queryHasColon && ':' in rawOgTitle) {
                    val beforeColon = rawOgTitle.substringBefore(':').trim()
                    val s = titleMatchScore(normalizedQuery, normalizeForMatch(beforeColon))
                    if (s >= 94) s - 2 else 0
                } else 0
                val bestScore = maxOf(fullScore, dashScore, colonScore)
                if (bestScore < 82) continue

                // Prefer official Play Store landscape feature graphic / trailer banner (w > h)
                val wideBannerCandidates = LinkedHashSet<String>()
                for (match in PLAY_WIDE_BANNER_REGEX.findAll(html)) {
                    val base = match.groupValues[1]
                    val w = match.groupValues[2].toIntOrNull() ?: continue
                    val h = match.groupValues[3].toIntOrNull() ?: continue
                    val aspect = if (h > 0) w.toFloat() / h.toFloat() else 0f
                    if (w >= 480 && aspect in 1.45f..2.25f) {
                        wideBannerCandidates.add("https://play-lh.googleusercontent.com/$base=w1024")
                    }
                }
                wideBannerCandidates.take(2).forEachIndexed { idx, bannerUrl ->
                    out.add(
                        RankedArtwork(
                            imageUrl = bannerUrl,
                            source = "googleplay_banner",
                            width = 1024,
                            height = 500,
                            priority = if (idx == 0) 94 else 88
                        )
                    )
                }

                // Official Play Store og:image high-res key art / icon (much cleaner than text logos)
                val ogImage = PLAY_OG_IMAGE_REGEX.find(html)?.groupValues?.get(1)
                    ?.let(::decodeHtmlEntities)
                    ?.trim()
                if (!ogImage.isNullOrBlank() && ogImage.startsWith("https://play-lh.googleusercontent.com/")) {
                    val base = ogImage.substringBefore('=')
                    val highResIcon = "$base=s1024"
                    out.add(
                        RankedArtwork(
                            imageUrl = highResIcon,
                            source = "googleplay_keyart",
                            width = 1024,
                            height = 1024,
                            priority = 81
                        )
                    )
                }

                if (out.isNotEmpty()) break
            }
            out
        } catch (e: Exception) {
            Log.w(TAG, "Google Play artwork lookup failed for '$title': ${e.message}")
            emptyList()
        }
    }

    private fun tryFetchAllFromItunesAppStore(title: String): List<RankedArtwork> {
        return try {
            val encoded = URLEncoder.encode(title, "UTF-8")
            val url = "https://itunes.apple.com/search?term=$encoded&entity=software&limit=8&country=us"
            val body = httpGet(url) ?: return emptyList()
            val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
            val normalizedQuery = normalizeForMatch(title)
            val queryHasColon = ':' in title

            var bestArtUrl: String? = null
            var bestIpadBannerUrl: String? = null
            var bestPhoneScreenshotUrl: String? = null
            var bestScore = -1

            for (i in 0 until minOf(results.length(), 8)) {
                val app = results.optJSONObject(i) ?: continue
                val trackName = app.optString("trackName", "").trim()
                val lowerTrack = trackName.lowercase()
                if (APPSTORE_NOISE_WORDS.any { it in lowerTrack && it !in normalizedQuery }) continue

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
                val colonScore = if (!queryHasColon && ':' in trackName) {
                    val prefix = trackName.substringBefore(':').trim()
                    val s = titleMatchScore(normalizedQuery, normalizeForMatch(prefix))
                    if (s >= 94) s - 2 else 0
                } else 0
                val score = maxOf(fullScore, shortScore, colonScore)
                if (score < 84) continue

                val rawArt = app.optString("artworkUrl512", "").trim()
                    .ifBlank { app.optString("artworkUrl100", "").trim() }
                if (!rawArt.startsWith("https://")) continue
                val highResArt = rawArt.replace(Regex("\\d+x\\d+bb"), "1024x1024bb")

                val ipadShots = app.optJSONArray("ipadScreenshotUrls")
                val firstIpadShot = if (ipadShots != null && ipadShots.length() > 0) {
                    ipadShots.optString(0, "").trim().takeIf { it.startsWith("https://") }
                } else null

                val phoneShots = app.optJSONArray("screenshotUrls")
                val firstPhoneShot = if (phoneShots != null && phoneShots.length() > 0) {
                    phoneShots.optString(0, "").trim().takeIf { it.startsWith("https://") }
                } else null

                if (score > bestScore) {
                    bestScore = score
                    bestArtUrl = highResArt
                    bestIpadBannerUrl = firstIpadShot
                    bestPhoneScreenshotUrl = firstPhoneShot
                }
            }

            // Rank crisp official key art (1024x1024) ABOVE raw mobile screenshots so games like
            // Garena Free Fire never display a random cluttered gameplay screenshot by default.
            buildList {
                bestArtUrl?.let {
                    add(
                        RankedArtwork(
                            imageUrl = it,
                            source = "itunes_keyart",
                            width = 1024,
                            height = 1024,
                            priority = 82
                        )
                    )
                }
                bestIpadBannerUrl?.let {
                    add(
                        RankedArtwork(
                            imageUrl = it,
                            source = "itunes_ipad_banner",
                            priority = 62
                        )
                    )
                }
                bestPhoneScreenshotUrl?.let {
                    add(
                        RankedArtwork(
                            imageUrl = it,
                            source = "itunes_screenshot",
                            priority = 30
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "iTunes App Store artwork lookup failed for '$title': ${e.message}")
            emptyList()
        }
    }

    private fun tryFetchAllFromWikipediaExactTitle(
        title: String,
        relaxed: Boolean
    ): List<RankedArtwork> {
        val candidates = listOf(title, "$title (video game)")
        val normalizedQuery = normalizeForMatch(title)
        val out = mutableListOf<RankedArtwork>()
        for (candidate in candidates) {
            try {
                val encoded = URLEncoder.encode(candidate, "UTF-8")
                val prop = if (relaxed) "pageimages" else "pageimages|description"
                val url = "https://en.wikipedia.org/w/api.php" +
                    "?action=query&titles=$encoded" +
                    "&prop=$prop&piprop=thumbnail|original|name&pithumbsize=400" +
                    "&redirects=1&format=json&origin=*"
                val body = httpGet(url) ?: continue
                val pagesObj = JSONObject(body)
                    .optJSONObject("query")
                    ?.optJSONObject("pages")
                    ?: continue

                val keys = pagesObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key == "-1") continue
                    val page = pagesObj.optJSONObject(key) ?: continue
                    val pageTitle = page.optString("title", "")
                    if (pageTitle.contains("(disambiguation)", ignoreCase = true)) continue

                    val description = page.optString("description", "").lowercase()
                    if ("disambiguation" in description) continue

                    val cleanPageTitle = pageTitle.replace(Regex("\\s*\\([^)]*\\)\\s*"), " ").trim()
                    val matchScore = titleMatchScore(normalizedQuery, normalizeForMatch(cleanPageTitle))
                    if (matchScore < 85) continue

                    if (!relaxed && description.isNotBlank()) {
                        val isVideoGamePage = pageTitle.contains("(video game)", ignoreCase = true) ||
                            GAME_DESCRIPTION_KEYWORDS.any { it in description }
                        if (!isVideoGamePage) continue
                    }

                    val pageImageName = page.optString("pageimage", "")
                    if (isLogoOrWordmarkName(pageImageName)) continue

                    val thumbObj = page.optJSONObject("thumbnail")
                    val thumb = thumbObj?.optString("source", "")?.trim()
                    val tw = thumbObj?.optInt("width", 0) ?: 0
                    val th = thumbObj?.optInt("height", 0) ?: 0
                    if (isValidCoverThumb(thumb, tw, th, pageImageName)) {
                        out.add(
                            RankedArtwork(
                                imageUrl = thumb!!,
                                source = if (relaxed) "wikimedia_relaxed" else "wikimedia_exact",
                                width = tw,
                                height = th,
                                priority = aspectPriority(tw, th, landscape = 86, square = 62, portrait = 36)
                            )
                        )
                    }
                    val origObj = page.optJSONObject("original")
                    val original = origObj?.optString("source", "")?.trim()
                    val ow = origObj?.optInt("width", 0) ?: 0
                    val oh = origObj?.optInt("height", 0) ?: 0
                    if (original != thumb && isValidCoverThumb(original, ow, oh, pageImageName)) {
                        out.add(
                            RankedArtwork(
                                imageUrl = original!!,
                                source = "wikimedia_original",
                                width = ow,
                                height = oh,
                                priority = aspectPriority(ow, oh, landscape = 84, square = 60, portrait = 34)
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Wikipedia exact title lookup failed for '$candidate': ${e.message}")
            }
        }
        return out
    }

    /**
     * Fetches wide landscape promotional art or gameplay screenshots embedded directly in the
     * game's English Wikipedia article. This gives console exclusives like Forza Horizon (2012)
     * crisp widescreen artwork instead of a cropped portrait Xbox 360 box header.
     */
    private fun tryFetchWikipediaArticleLandscapeArt(
        title: String,
        preferredYear: String? = null
    ): List<RankedArtwork> {
        val candidates = listOf("$title (video game)", title)
        val normalizedQuery = normalizeForMatch(title)
        val effectivePreferredYear = preferredYear ?: extractEditionNumber(normalizedQuery)
            ?.takeIf { it.length == 4 }
        val queryTokens = normalizedQuery.split(" ").filter { it.length > 2 || it.all(Char::isDigit) }
        val ranked = mutableListOf<Pair<Int, RankedArtwork>>()

        for (candidate in candidates) {
            try {
                val encoded = URLEncoder.encode(candidate, "UTF-8")
                val url = "https://en.wikipedia.org/w/api.php" +
                    "?action=query&titles=$encoded" +
                    "&generator=images&gimlimit=30" +
                    "&prop=imageinfo&iiprop=url|size|mime&iiurlwidth=480" +
                    "&redirects=1&format=json&origin=*"
                val body = httpGet(url) ?: continue
                val pagesObj = JSONObject(body)
                    .optJSONObject("query")
                    ?.optJSONObject("pages")
                    ?: continue

                val keys = pagesObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val page = pagesObj.optJSONObject(key) ?: continue
                    val rawFileTitle = page.optString("title", "")
                    val fileTitle = rawFileTitle.lowercase()
                    if (!fileTitle.startsWith("file:")) continue
                    if (isLogoOrWordmarkName(rawFileTitle)) continue
                    if (ARTICLE_IMAGE_NOISE_TOKENS.any { it in fileTitle }) continue
                    if (BAD_COVER_TOKENS.any { it in fileTitle }) continue

                    val imageInfo = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                    val mime = imageInfo.optString("mime", "").lowercase()
                    if (mime !in SUPPORTED_IMAGE_MIMES) continue

                    val w = imageInfo.optInt("width", 0)
                    val h = imageInfo.optInt("height", 0)
                    if (w < 360 || h < 180) continue
                    val aspect = w.toFloat() / h.toFloat()
                    // Require genuinely wide landscape official artwork / key art
                    if (aspect < 1.25f || aspect > 2.25f) continue
                    // Skip wide PNGs that are frequently transparent text logos / wordmarks
                    if (mime == "image/png" && aspect > 2.0f) continue

                    val thumbUrl = imageInfo.optString("thumburl", "").trim()
                    val fullUrl = imageInfo.optString("url", "").trim()
                    val chosenUrl = when {
                        thumbUrl.startsWith("https://") -> thumbUrl
                        fullUrl.startsWith("https://") -> fullUrl
                        else -> continue
                    }
                    if (!isValidCoverThumb(chosenUrl, w, h, rawFileTitle)) continue

                    var score = 0
                    val isKeyArt = PROMO_KEY_ART_KEYWORDS.any { it in fileTitle }
                    val isScreenshot = "screenshot" in fileTitle || "gameplay" in fileTitle || "screen" in fileTitle
                    val matchedTokens = queryTokens.count { it in fileTitle }
                    score += matchedTokens * 18
                    if (isKeyArt) {
                        score += 36
                    } else if (LANDSCAPE_ART_KEYWORDS.any { it in fileTitle }) {
                        score += 14
                    }
                    if (aspect in 1.5f..1.9f) {
                        score += 15
                    }
                    if (w >= 640) {
                        score += 10
                    }
                    if ("cover" in fileTitle || "box" in fileTitle) {
                        score -= 8
                    }
                    if (effectivePreferredYear != null) {
                        val yearsInFile = YEAR_TOKEN_REGEX.findAll(fileTitle)
                            .map { it.value }
                            .toSet()
                        if (effectivePreferredYear in yearsInFile) {
                            score += 55
                        } else if (yearsInFile.isNotEmpty()) {
                            score -= 45
                        }
                    }
                    if (matchedTokens == 0 && !isKeyArt && LANDSCAPE_ART_KEYWORDS.none { it in fileTitle }) {
                        continue
                    }

                    val artPriority = when {
                        isKeyArt -> 90
                        isScreenshot -> 70
                        else -> 80
                    }
                    ranked.add(
                        score to RankedArtwork(
                            imageUrl = chosenUrl,
                            source = if (isKeyArt) "wikimedia_article_keyart" else "wikimedia_article_landscape",
                            width = w,
                            height = h,
                            priority = artPriority
                        )
                    )
                }
                if (ranked.isNotEmpty()) break
            } catch (e: Exception) {
                Log.w(TAG, "Wikipedia article landscape art lookup failed for '$candidate': ${e.message}")
            }
        }

        return ranked
            .sortedByDescending { it.first }
            .map { it.second }
            .distinctBy { it.imageUrl }
            .take(3)
    }

    private fun tryFetchAllFromWikipediaSearch(title: String): List<RankedArtwork> {
        val searchTerms = listOf("$title video game", "\"$title\" video game")
        val normalizedQuery = normalizeForMatch(title)
        val ranked = mutableListOf<Pair<Int, RankedArtwork>>()

        for (term in searchTerms) {
            try {
                val searchQuery = URLEncoder.encode(term, "UTF-8")
                val url = "https://en.wikipedia.org/w/api.php" +
                    "?action=query&generator=search&gsrsearch=$searchQuery" +
                    "&gsrnamespace=0&gsrlimit=6" +
                    "&prop=pageimages|description&piprop=thumbnail|original|name&pithumbsize=400" +
                    "&format=json&origin=*"
                val body = httpGet(url) ?: continue
                val pagesObj = JSONObject(body)
                    .optJSONObject("query")
                    ?.optJSONObject("pages")
                    ?: continue

                val keys = pagesObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val page = pagesObj.optJSONObject(key) ?: continue
                    val pageTitle = page.optString("title", "")
                    if (pageTitle.contains("(disambiguation)", ignoreCase = true)) continue
                    val description = page.optString("description", "").lowercase()
                    if ("disambiguation" in description) continue

                    val cleanPageTitle = pageTitle.replace(Regex("\\s*\\([^)]*\\)\\s*"), " ").trim()
                    val baseScore = titleMatchScore(normalizedQuery, normalizeForMatch(cleanPageTitle))
                    if (baseScore < 72) continue

                    val pageImageName = page.optString("pageimage", "")
                    if (isLogoOrWordmarkName(pageImageName)) continue

                    var rank = baseScore
                    if (GAME_DESCRIPTION_KEYWORDS.any { it in description }) {
                        rank += 25
                    }
                    if (pageTitle.contains("(video game)", ignoreCase = true)) {
                        rank += 20
                    }

                    val thumbObj = page.optJSONObject("thumbnail")
                    val thumb = thumbObj?.optString("source", "")?.trim()
                    val tw = thumbObj?.optInt("width", 0) ?: 0
                    val th = thumbObj?.optInt("height", 0) ?: 0
                    if (isValidCoverThumb(thumb, tw, th, pageImageName)) {
                        val lowerThumb = thumb!!.lowercase()
                        var thumbRank = rank + aspectScoreAdjustment(tw, th)
                        if (tw > th && LANDSCAPE_ART_KEYWORDS.any { it in lowerThumb }) {
                            thumbRank += 15
                        }
                        ranked.add(
                            thumbRank to RankedArtwork(
                                imageUrl = thumb,
                                source = "wikimedia",
                                width = tw,
                                height = th,
                                priority = aspectPriority(tw, th, landscape = 75, square = 48, portrait = 20)
                            )
                        )
                    }
                    val origObj = page.optJSONObject("original")
                    val original = origObj?.optString("source", "")?.trim()
                    val ow = origObj?.optInt("width", 0) ?: 0
                    val oh = origObj?.optInt("height", 0) ?: 0
                    if (original != thumb && isValidCoverThumb(original, ow, oh, pageImageName)) {
                        val lowerOrig = original!!.lowercase()
                        var origRank = rank - 5 + aspectScoreAdjustment(ow, oh)
                        if (ow > oh && LANDSCAPE_ART_KEYWORDS.any { it in lowerOrig }) {
                            origRank += 15
                        }
                        ranked.add(
                            origRank to RankedArtwork(
                                imageUrl = original!!,
                                source = "wikimedia_search_orig",
                                width = ow,
                                height = oh,
                                priority = aspectPriority(ow, oh, landscape = 73, square = 46, portrait = 18)
                            )
                        )
                    }
                }
                if (ranked.isNotEmpty()) break
            } catch (e: Exception) {
                Log.w(TAG, "Wikipedia search artwork lookup failed for '$term': ${e.message}")
            }
        }

        return ranked
            .sortedByDescending { it.first }
            .map { it.second }
            .distinctBy { it.imageUrl }
            .take(4)
    }

    private fun tryFetchAllFromWikipediaSummary(title: String): List<RankedArtwork> {
        val candidates = listOf("${title}_(video_game)", title)
        val normalizedQuery = normalizeForMatch(title)
        val out = mutableListOf<RankedArtwork>()
        for (candidate in candidates) {
            try {
                val slug = URLEncoder.encode(candidate.replace(' ', '_'), "UTF-8")
                    .replace("%28", "(")
                    .replace("%29", ")")
                    .replace("%3A", ":")
                val url = "https://en.wikipedia.org/api/rest_v1/page/summary/$slug"
                val body = httpGet(url) ?: continue
                val root = JSONObject(body)
                if (root.optString("type", "") == "disambiguation") continue
                val pageTitle = root.optString("title", "").replace(Regex("\\s*\\([^)]*\\)\\s*"), " ").trim()
                if (titleMatchScore(normalizedQuery, normalizeForMatch(pageTitle)) < 80) continue
                val description = root.optString("description", "").lowercase()
                if (candidate == title && description.isNotBlank() && GAME_DESCRIPTION_KEYWORDS.none { it in description }) {
                    continue
                }
                val thumbObj = root.optJSONObject("thumbnail")
                val thumb = thumbObj?.optString("source", "")?.trim()
                val tw = thumbObj?.optInt("width", 0) ?: 0
                val th = thumbObj?.optInt("height", 0) ?: 0
                if (isValidCoverThumb(thumb, tw, th)) {
                    out.add(
                        RankedArtwork(
                            imageUrl = thumb!!,
                            source = "wikimedia_summary",
                            width = tw,
                            height = th,
                            priority = aspectPriority(tw, th, landscape = 72, square = 40, portrait = 14)
                        )
                    )
                }
                val origObj = root.optJSONObject("originalimage")
                val orig = origObj?.optString("source", "")?.trim()
                val ow = origObj?.optInt("width", 0) ?: 0
                val oh = origObj?.optInt("height", 0) ?: 0
                if (orig != thumb && isValidCoverThumb(orig, ow, oh)) {
                    out.add(
                        RankedArtwork(
                            imageUrl = orig!!,
                            source = "wikimedia_summary_orig",
                            width = ow,
                            height = oh,
                            priority = aspectPriority(ow, oh, landscape = 70, square = 38, portrait = 12)
                        )
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Wikipedia summary lookup failed for '$candidate': ${e.message}")
            }
        }
        return out
    }

    private fun aspectPriority(
        width: Int,
        height: Int,
        landscape: Int,
        square: Int,
        portrait: Int
    ): Int {
        if (width <= 0 || height <= 0) return square
        val aspect = width.toFloat() / height.toFloat()
        return when {
            aspect >= 1.2f -> landscape
            aspect >= 0.95f -> square
            else -> portrait
        }
    }

    private fun aspectScoreAdjustment(width: Int, height: Int): Int {
        if (width <= 0 || height <= 0) return 0
        val aspect = width.toFloat() / height.toFloat()
        return when {
            aspect in 1.2f..2.2f -> 45
            aspect >= 0.95f -> 5
            else -> -30
        }
    }

    private fun isLogoOrWordmarkName(rawName: String?): Boolean {
        if (rawName.isNullOrBlank()) return false
        val decoded = safeUrlDecode(rawName)
        val lower = decoded.lowercase()
        if (BAD_COVER_TOKENS.any { it in lower }) return true
        val fileBase = decoded.substringAfterLast('/').substringBefore('?')
        val baseLower = fileBase.lowercase()
        if (LOGO_WORD_REGEX.containsMatchIn(baseLower)) return true
        if (LOGO_CAMEL_REGEX.containsMatchIn(fileBase)) return true
        return false
    }

    private fun isValidCoverThumb(
        thumb: String?,
        width: Int = 0,
        height: Int = 0,
        pageImageName: String? = null
    ): Boolean {
        if (thumb.isNullOrBlank() || !thumb.startsWith("https://")) return false
        if (isLogoOrWordmarkName(pageImageName)) return false
        val decoded = safeUrlDecode(thumb)
        val lower = decoded.lowercase()
        if (BAD_COVER_TOKENS.any { it in lower }) return false
        val fileBase = decoded.substringAfterLast('/').substringBefore('?')
        if (LOGO_WORD_REGEX.containsMatchIn(fileBase.lowercase())) return false
        if (LOGO_CAMEL_REGEX.containsMatchIn(fileBase)) return false
        if (width > 0 && height > 0) {
            if (maxOf(width, height) < 120) return false
            val aspect = width.toFloat() / height.toFloat()
            // Reject ultra-wide wordmark banners or ultra-tall strips
            if (aspect > 2.25f || aspect < 0.45f) return false
            // Wide PNGs on Wikipedia articles are overwhelmingly plain text logos / wordmarks
            val isWikimediaPng = ("upload.wikimedia.org" in lower) &&
                (lower.endsWith(".png") || ".png?" in lower)
            if (isWikimediaPng && aspect > 2.0f) return false
        }
        return true
    }

    private fun safeUrlDecode(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (_: Exception) {
        value
    }

    private fun decodeHtmlEntities(input: String): String = input
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")

    private fun httpGet(
        urlString: String,
        acceptHeader: String = "application/json",
        userAgent: String = USER_AGENT
    ): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", acceptHeader)
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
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

    private fun normalizeForMatch(raw: String): String {
        val base = raw.lowercase()
            .replace("'", "")
            .replace("’", "")
            .replace(":", "")
            .replace("ö", "o")
            .replace("é", "e")
            .replace("á", "a")
            .replace(Regex("[^a-z0-9 ]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return base.split(" ")
            .joinToString(" ") { token -> ROMAN_TO_ARABIC[token] ?: token }
    }

    private fun stripTrailingSeasonYear(title: String): String? {
        val stripped = title.trim()
            .replace(Regex("\\s+(199\\d|20[0-3]\\d)$"), "")
            .trim()
        return stripped.takeIf { it.isNotEmpty() && !it.equals(title.trim(), ignoreCase = true) }
    }

    private fun extractEditionNumber(normalized: String): String? {
        val tokens = normalized.split(" ")
        // 1. Explicit 4-digit year (e.g., eFootball 2026 -> 2026, PES 2021 -> 2021, FIFA 23 -> 2023)
        tokens.lastOrNull { it.length == 4 && it.all(Char::isDigit) && it.toIntOrNull() in 1990..2035 }
            ?.let { return it }
        // 2. 2K sports season token (e.g., nba 2k26 -> 2026, wwe 2k25 -> 2025)
        tokens.firstNotNullOfOrNull { token ->
            Regex("^2k(\\d{2})$").find(token)?.groupValues?.get(1)?.toIntOrNull()
                ?.takeIf { it in 15..35 }
                ?.let { (2000 + it).toString() }
        }?.let { return it }
        // 3. Modern 2-digit sports edition numbers (e.g., ea sports fc 26 -> 2026, f1 25 -> 2025)
        val isSportsEdition = SPORTS_SHORT_YEAR_KEYS.any { it in normalized }
        if (isSportsEdition) {
            tokens.lastOrNull { it.all(Char::isDigit) && it.toIntOrNull() in 15..35 }
                ?.toIntOrNull()
                ?.let { return (2000 + it).toString() }
        }
        // 4. Standard sequel numbers (e.g., GTA 6 -> 6, Forza Horizon 5 -> 5)
        return tokens.lastOrNull { token -> token.all { it.isDigit() } && token.toIntOrNull() in 1..20 }
    }

    private fun titleMatchScore(query: String, candidate: String): Int {
        if (query.isEmpty() || candidate.isEmpty()) return 0
        if (query == candidate) return 100

        // Reject mismatched sequel or season numbers (e.g. GTA 6 != GTA 5, eFootball 2026 != 2024, FC 26 != FC 25)
        val qNum = extractEditionNumber(query)
        val cNum = extractEditionNumber(candidate)
        if (qNum != null && cNum != null && qNum != cNum) {
            return 0
        }
        val qBase = if (qNum != null) query.removeSuffix(" $qNum").removeSuffix(" ${qNum.takeLast(2)}").trim() else query
        val cBase = if (cNum != null) candidate.removeSuffix(" $cNum").removeSuffix(" ${cNum.takeLast(2)}").trim() else candidate
        if (qNum != null && cNum == null && qBase == candidate) {
            return 0
        }
        if (qNum == null && cNum != null && cBase == query) {
            return 0
        }

        if (candidate.startsWith("$query ") || query.startsWith("$candidate ")) {
            val lenDiff = abs(candidate.length - query.length)
            return (92 - lenDiff).coerceAtLeast(65)
        }
        if (candidate.startsWith(query) || query.startsWith(candidate)) {
            val lenDiff = abs(candidate.length - query.length)
            return (88 - (lenDiff * 2)).coerceAtLeast(50)
        }
        val queryTokens = query.split(" ").filter { it.length > 1 || it.all(Char::isDigit) }.toSet()
        val candidateTokens = candidate.split(" ").filter { it.length > 1 || it.all(Char::isDigit) }.toSet()
        if (queryTokens.isEmpty() || candidateTokens.isEmpty()) return 0
        val overlap = queryTokens.intersect(candidateTokens).size
        val ratio = overlap.toDouble() / queryTokens.size.toDouble()
        if (ratio >= 0.9 && candidateTokens.size <= queryTokens.size + 2) {
            return (ratio * 86).toInt()
        }
        return (ratio * 55).toInt()
    }

    companion object {
        private val ROMAN_TO_ARABIC = mapOf(
            "i" to "1",
            "ii" to "2",
            "iii" to "3",
            "iv" to "4",
            "v" to "5",
            "vi" to "6",
            "vii" to "7",
            "viii" to "8",
            "ix" to "9",
            "x" to "10",
            "xi" to "11",
            "xii" to "12",
            "xiii" to "13",
            "xiv" to "14",
            "xv" to "15",
            "xvi" to "16"
        )

        private val ARABIC_TO_ROMAN = mapOf(
            "1" to "I",
            "2" to "II",
            "3" to "III",
            "4" to "IV",
            "5" to "V",
            "6" to "VI",
            "7" to "VII"
        )

        private val TITLE_ALIASES = mapOf(
            "gta 6" to "Grand Theft Auto VI",
            "gta vi" to "Grand Theft Auto VI",
            "grand theft auto 6" to "Grand Theft Auto VI",
            "gta 5" to "Grand Theft Auto V",
            "gta v" to "Grand Theft Auto V",
            "grand theft auto 5" to "Grand Theft Auto V",
            "gta 4" to "Grand Theft Auto IV",
            "gta iv" to "Grand Theft Auto IV",
            "rdr 2" to "Red Dead Redemption 2",
            "rdr2" to "Red Dead Redemption 2",
            "rdr" to "Red Dead Redemption",
            "cod mobile" to "Call of Duty: Mobile",
            "cod bo6" to "Call of Duty: Black Ops 6",
            "bo6" to "Call of Duty: Black Ops 6",
            "mw3" to "Call of Duty: Modern Warfare III",
            "gow ragnarok" to "God of War Ragnarök",
            "gow" to "God of War",
            "totk" to "The Legend of Zelda: Tears of the Kingdom",
            "botw" to "The Legend of Zelda: Breath of the Wild",
            "bg3" to "Baldur's Gate 3",
            "tlou" to "The Last of Us",
            "tlou 2" to "The Last of Us Part II",
            "tlou2" to "The Last of Us Part II",
            "re4" to "Resident Evil 4",
            "ff7 rebirth" to "Final Fantasy VII Rebirth",
            "ff16" to "Final Fantasy XVI",
            "ac shadows" to "Assassin's Creed Shadows",
            "silksong" to "Hollow Knight: Silksong",
            "witcher 3" to "The Witcher 3: Wild Hunt",
            "witcher 4" to "The Witcher IV",
            "tes 6" to "The Elder Scrolls VI",
            "tes6" to "The Elder Scrolls VI",
            "elder scrolls 6" to "The Elder Scrolls VI",
            "hsr" to "Honkai: Star Rail",
            "mlbb" to "Mobile Legends: Bang Bang",
            "pubg" to "PUBG: Battlegrounds",
            "free fire" to "Garena Free Fire",
            "lol wild rift" to "League of Legends: Wild Rift",
            "cyberpunk" to "Cyberpunk 2077",
            "fh1" to "Forza Horizon",
            "fh2" to "Forza Horizon 2",
            "fh3" to "Forza Horizon 3",
            "fh4" to "Forza Horizon 4",
            "fh5" to "Forza Horizon 5",
            "fh6" to "Forza Horizon 6"
        )

        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        private val YEAR_TOKEN_REGEX = Regex("""\b(199\d|20[0-3]\d)\b""")
        private val SPORTS_SHORT_YEAR_KEYS = listOf(
            "ea sports fc",
            "fc ",
            "fifa",
            "pes",
            "efootball",
            "f1",
            "madden",
            "nhl",
            "mlb the show",
            "motogp",
            "wrc",
            "pga tour"
        )

        private val PLAY_PACKAGE_REGEX = Regex("""href="/store/apps/details\?id=([a-zA-Z0-9._]+)""")
        private val PLAY_OG_TITLE_REGEX = Regex("""<meta\s+property="og:title"\s+content="([^"]+)"""")
        private val PLAY_OG_IMAGE_REGEX = Regex("""<meta\s+property="og:image"\s+content="([^"]+)"""")
        private val PLAY_WIDE_BANNER_REGEX = Regex("""https://play-lh\.googleusercontent\.com/([A-Za-z0-9_-]+)=w(\d{3,4})-h(\d{3,4})""")
        private val LOGO_WORD_REGEX = Regex("""(^|[^a-z])logo([^a-z]|$)""")
        private val LOGO_CAMEL_REGEX = Regex("""[a-z0-9]Logo([A-Z0-9._-]|$)""")

        private val STEAM_NOISE_WORDS = listOf(
            "soundtrack",
            " ost",
            "demo",
            "prologue",
            "wallpaper",
            "artbook",
            "season pass",
            "playtest",
            "upgrade pack",
            "starter pack",
            "expansion pass",
            "dlc"
        )

        private val APPSTORE_NOISE_WORDS = listOf(
            "guide for",
            "wiki for",
            "wallpaper",
            "companion",
            "cheats",
            "tracker for",
            "soundboard",
            "manual for",
            "walkthrough for",
            "gangster",
            "auto theft",
            "quiz for",
            "mods for"
        )

        private val SUPPORTED_IMAGE_MIMES = setOf(
            "image/jpeg",
            "image/png",
            "image/webp"
        )

        private val PROMO_KEY_ART_KEYWORDS = listOf(
            "key_art",
            "keyart",
            "key art",
            "promo",
            "promotional",
            "poster",
            "splash",
            "artwork",
            "wallpaper",
            "hero"
        )

        private val LANDSCAPE_ART_KEYWORDS = listOf(
            "gameplay",
            "screenshot",
            "key_art",
            "keyart",
            "promo",
            "promotional",
            "wallpaper",
            "screen",
            "art",
            "hero",
            "poster",
            "splash"
        )

        private val ARTICLE_IMAGE_NOISE_TOKENS = listOf(
            "lock-",
            "oojs",
            "symbol_",
            "edit-clear",
            "ambox",
            "padlock",
            "esrb",
            "pegi",
            "rating",
            "award",
            "signature",
            "portrait",
            "headshot",
            "studio",
            "building",
            "booth",
            "gamescom",
            "e3_",
            "box_art",
            "boxart",
            "case_art",
            "packshot",
            "xbox_360",
            "playstation",
            "dvd",
            "cartridge",
            "disc",
            "rating_board",
            "green_arrow",
            "red_arrow",
            "star_",
            "esports",
            "tournament",
            "championship",
            "pmgc",
            "pmpl",
            "ffws",
            "world_series",
            "trophy",
            "arena",
            "crowd",
            "cosplay",
            "merch",
            "hud_",
            "_hud",
            "lobby",
            "inventory",
            "settings_menu"
        )

        private val BAD_COVER_TOKENS = listOf(
            ".svg",
            "svg.png",
            ".gif",
            "disambig",
            "commons-logo",
            "question_book",
            "wikimedia-logo",
            "wordmark",
            "word_mark",
            "logotype",
            "text_logo",
            "textlogo",
            "title_logo",
            "game_logo",
            "official_logo",
            "new_logo",
            "logo_of",
            "logo_",
            "_logo",
            "-logo",
            "logo.",
            "(logo",
            "logo)",
            "/logo/",
            "logos/",
            "monogram",
            "brandmark",
            "emblem",
            "vector",
            "banner_text",
            "_icon",
            "flag_of_",
            "map_of_",
            "controller",
            "console"
        )

        private val GAME_DESCRIPTION_KEYWORDS = listOf(
            "video game",
            "racing game",
            "sports game",
            "fighting game",
            "puzzle game",
            "horror game",
            "survival game",
            "adventure game",
            "strategy game",
            "simulation game",
            "indie game",
            "platform game",
            "rhythm game",
            "card game",
            "stealth game",
            "tactical",
            "arcade",
            "action-adventure",
            "action role-playing",
            "role-playing",
            "first-person shooter",
            "third-person shooter",
            "shooter",
            "battle royale",
            "roguelike",
            "metroidvania",
            "visual novel",
            "platformer",
            "open world",
            "open-world",
            "sandbox",
            "multiplayer",
            "racing",
            "driving",
            "upcoming",
            "game by",
            "rockstar games",
            "nintendo",
            "playstation",
            "xbox",
            "ubisoft",
            "capcom",
            "sega",
            "square enix",
            "electronic arts",
            "activision",
            "bandai namco"
        )
    }
}
