package com.example.data.remote

import android.content.Context
import android.text.Html
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private const val TAG = "StudioNewsService"
private const val CACHE_FILE_NAME = "studio_news_cache.json"
private const val MAX_FEED_BYTES = 1_800_000
private const val FEED_TIMEOUT_MS = 7_000
private const val MAX_ARTICLES = 12
private const val AI_SUMMARY_MODEL = "gemini-3.5-flash-lite"
private const val AI_SUMMARY_TIMEOUT_MS = 9_000L

private data class NewsFeedSource(
    val sourceName: String,
    val url: String,
    val defaultStudioKey: String? = null
)

private data class RawRssEntry(
    val title: String,
    val link: String,
    val snippet: String,
    val sourceName: String,
    val imageUrl: String?,
    val publishedAtMillis: Long,
    val defaultStudioKey: String?
)

data class CachedStudioNewsResult(
    val articles: List<StudioNewsArticle>,
    val cachedAtMillis: Long,
    val isFromCache: Boolean
)

class StudioNewsService(private val appContext: Context) {

    private val feedSources = listOf(
        NewsFeedSource(
            sourceName = "IGN",
            url = "https://feeds.feedburner.com/ign/games-all"
        ),
        NewsFeedSource(
            sourceName = "GameSpot",
            url = "https://www.gamespot.com/feeds/news/"
        ),
        NewsFeedSource(
            sourceName = "PlayStation Blog",
            url = "https://blog.playstation.com/feed/",
            defaultStudioKey = "playstation"
        ),
        NewsFeedSource(
            sourceName = "Xbox Wire",
            url = "https://news.xbox.com/en-us/feed/",
            defaultStudioKey = "xbox"
        ),
        NewsFeedSource(
            sourceName = "Nintendo Life",
            url = "https://www.nintendolife.com/feeds/latest",
            defaultStudioKey = "nintendo"
        ),
        NewsFeedSource(
            sourceName = "Eurogamer",
            url = "https://www.eurogamer.net/feed/news"
        )
    )

    private val summarySchema = Schema.obj(
        properties = mapOf(
            "summaries" to Schema.array(
                description = "Crisp 2-sentence factual summaries keyed by article index",
                items = Schema.obj(
                    properties = mapOf(
                        "index" to Schema.integer(description = "0-based article index from input"),
                        "summary" to Schema.string(description = "Exactly 2 crisp, factual sentences summarizing the news item")
                    )
                )
            )
        )
    )

    private val summaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AI_SUMMARY_MODEL,
            systemInstruction = content {
                text(
                    "You are a concise gaming news editor for Ludex. For each article headline and snippet, " +
                        "write exactly 2 crisp, informative sentences strictly based on the provided text. " +
                        "Do not invent dates, quotes, prices, or facts not present in the snippet."
                )
            },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = summarySchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private val readerSchema = Schema.obj(
        properties = mapOf(
            "keyTakeaways" to Schema.array(
                items = Schema.string(),
                description = "Exactly 3 crisp, high-signal bullet takeaways from the article"
            ),
            "paragraphs" to Schema.array(
                items = Schema.string(),
                description = "Clean, ad-free, well-structured readable article paragraphs (4 to 8 paragraphs)"
            )
        )
    )

    private val readerModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AI_SUMMARY_MODEL,
            systemInstruction = content {
                text(
                    "You are the Ludex In-App News Reader editor. Given a gaming article's headline, source, " +
                        "and extracted text (or summary snippet if the full page could not be read), produce: " +
                        "(1) exactly 3 crisp 'keyTakeaways' bullet points (no leading bullet characters), and " +
                        "(2) 4 to 8 clean, clutter-free, readable 'paragraphs' faithfully presenting the news with " +
                        "zero ads, cookie notices, navigation text, or filler. Stay strictly factual to the provided content."
                )
            },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = readerSchema
                maxOutputTokens = 3072
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private val readerCache = mutableMapOf<String, NewsReaderContent>()

    private fun cacheFile(): File = File(appContext.cacheDir, CACHE_FILE_NAME)

    private fun buildFollowSignature(followedKeys: Set<String>): String =
        followedKeys.map { it.trim().lowercase() }.sorted().joinToString("|")

    suspend fun loadCachedIfFresh(
        followedKeys: Set<String>,
        maxAgeMs: Long = STUDIO_NEWS_CACHE_TTL_MS
    ): CachedStudioNewsResult? = withContext(Dispatchers.IO) {
        val file = cacheFile()
        if (!file.exists()) return@withContext null
        val signature = buildFollowSignature(followedKeys)
        runCatching {
            val root = JSONObject(file.readText())
            if (root.optString("signature") != signature) return@runCatching null
            val cachedAt = root.optLong("cachedAtMillis", 0L)
            if (cachedAt <= 0L) return@runCatching null
            val age = System.currentTimeMillis() - cachedAt
            if (age > maxAgeMs || age < 0L) return@runCatching null
            val arr = root.optJSONArray("articles") ?: return@runCatching null
            val items = (0 until arr.length()).mapNotNull { idx ->
                arr.optJSONObject(idx)?.toArticleOrNull()
            }
            CachedStudioNewsResult(
                articles = items,
                cachedAtMillis = cachedAt,
                isFromCache = true
            )
        }.getOrNull()
    }

    suspend fun fetchNewsForFollowed(
        followedItems: List<StudioFollowItem>,
        forceRefresh: Boolean
    ): Result<CachedStudioNewsResult> = withContext(Dispatchers.IO) {
        val followedKeys = followedItems.map { it.key }.toSet()
        if (followedItems.isEmpty()) {
            return@withContext Result.success(
                CachedStudioNewsResult(
                    articles = emptyList(),
                    cachedAtMillis = System.currentTimeMillis(),
                    isFromCache = false
                )
            )
        }

        if (!forceRefresh) {
            loadCachedIfFresh(followedKeys)?.let { cached ->
                return@withContext Result.success(cached)
            }
        }

        try {
            // Fetch all public gaming RSS feeds in parallel
            val feedResults = coroutineScope {
                feedSources.map { source ->
                    async { fetchAndParseFeed(source) }
                }.awaitAll()
            }
            val allEntries = feedResults.flatten()
            if (allEntries.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Could not reach gaming news feeds right now. Check your connection and try again.")
                )
            }

            // Filter entries strictly matching user's followed studios & games
            val matched = mutableListOf<StudioNewsArticle>()
            val seenTitles = mutableSetOf<String>()
            val seenUrls = mutableSetOf<String>()

            val sortedEntries = allEntries.sortedByDescending { it.publishedAtMillis }
            for (entry in sortedEntries) {
                val matchedStudio = findBestMatchingFollow(entry, followedItems) ?: continue
                val normTitle = entry.title.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
                if (normTitle.length < 8) continue
                if (!seenTitles.add(normTitle) || !seenUrls.add(entry.link)) continue

                matched.add(
                    StudioNewsArticle(
                        id = sha1Short(entry.link),
                        title = entry.title,
                        summary = trimToTwoSentences(entry.snippet, fallback = entry.title),
                        sourceName = entry.sourceName,
                        studioBadge = matchedStudio.name,
                        studioKey = matchedStudio.key,
                        articleUrl = entry.link,
                        imageUrl = entry.imageUrl,
                        publishedAtMillis = entry.publishedAtMillis,
                        isAiSummarized = false
                    )
                )
                if (matched.size >= MAX_ARTICLES) break
            }

            // Single batched Gemini call for crisp 2-sentence AI summaries
            val finalArticles = if (matched.isNotEmpty()) {
                enrichWithAiSummaries(matched, sortedEntries)
            } else {
                emptyList()
            }

            val now = System.currentTimeMillis()
            saveCache(
                signature = buildFollowSignature(followedKeys),
                cachedAtMillis = now,
                articles = finalArticles
            )
            Result.success(
                CachedStudioNewsResult(
                    articles = finalArticles,
                    cachedAtMillis = now,
                    isFromCache = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Studio news fetch failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    private suspend fun enrichWithAiSummaries(
        articles: List<StudioNewsArticle>,
        allEntries: List<RawRssEntry>
    ): List<StudioNewsArticle> {
        val entriesByUrl = allEntries.associateBy { it.link }
        val promptBuilder = StringBuilder("Summarize each gaming news item in exactly 2 crisp sentences:\n\n")
        articles.forEachIndexed { idx, article ->
            val rawSnippet = entriesByUrl[article.articleUrl]?.snippet.orEmpty().take(360)
            promptBuilder.append("$idx. [${article.sourceName} | ${article.studioBadge}] ${article.title}\n")
            if (rawSnippet.isNotBlank()) {
                promptBuilder.append("Snippet: $rawSnippet\n")
            }
            promptBuilder.append('\n')
        }

        val aiMap = withTimeoutOrNull(AI_SUMMARY_TIMEOUT_MS) {
            runCatching {
                val rawJson = summaryModel.generateContent(promptBuilder.toString()).text.orEmpty()
                if (rawJson.isBlank()) return@runCatching emptyMap()
                val cleaned = rawJson
                    .trim()
                    .removePrefix("```json")
                    .removePrefix("```")
                    .removeSuffix("```")
                    .trim()
                val root = JSONObject(cleaned)
                val arr = root.optJSONArray("summaries") ?: return@runCatching emptyMap()
                val map = mutableMapOf<Int, String>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val idx = obj.optInt("index", -1)
                    val summary = obj.optString("summary", "").trim()
                    if (idx in articles.indices && summary.length >= 20) {
                        map[idx] = summary
                    }
                }
                map
            }.onFailure { err ->
                Log.d(TAG, "AI news summarization skipped (${err.message}); using RSS snippets.")
            }.getOrDefault(emptyMap())
        }.orEmpty()

        if (aiMap.isEmpty()) return articles
        return articles.mapIndexed { idx, article ->
            val aiSummary = aiMap[idx]
            if (!aiSummary.isNullOrBlank()) {
                article.copy(summary = aiSummary, isAiSummarized = true)
            } else {
                article
            }
        }
    }

    private fun findBestMatchingFollow(
        entry: RawRssEntry,
        followedItems: List<StudioFollowItem>
    ): StudioFollowItem? {
        val lowerTitle = entry.title.lowercase()
        val lowerSnippet = entry.snippet.lowercase()

        var bestItem: StudioFollowItem? = null
        var bestScore = 0

        for (item in followedItems) {
            var score = 0
            // Official blog affinity (e.g., PlayStation Blog -> PlayStation)
            if (entry.defaultStudioKey != null && entry.defaultStudioKey == item.key) {
                score += 6
            }
            for (keyword in item.keywords) {
                if (keyword.isBlank()) continue
                if (containsKeyword(lowerTitle, keyword)) {
                    score += 5
                } else if (containsKeyword(lowerSnippet, keyword)) {
                    score += 2
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestItem = item
            }
        }
        return if (bestScore >= 2) bestItem else null
    }

    private fun containsKeyword(haystack: String, keyword: String): Boolean {
        val idx = haystack.indexOf(keyword)
        if (idx < 0) return false
        if (keyword.length <= 4 && keyword.all { it.isLetterOrDigit() }) {
            val beforeOk = idx == 0 || !haystack[idx - 1].isLetterOrDigit()
            val afterIdx = idx + keyword.length
            val afterOk = afterIdx >= haystack.length || !haystack[afterIdx].isLetterOrDigit()
            return beforeOk && afterOk
        }
        return true
    }

    private fun fetchAndParseFeed(source: NewsFeedSource): List<RawRssEntry> {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(source.url)
            connection = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = FEED_TIMEOUT_MS
                readTimeout = FEED_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android 14; Mobile) LudexNews/1.0")
                setRequestProperty("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml")
            }
            if (connection.responseCode !in 200..299) {
                Log.d(TAG, "Feed ${source.sourceName} returned HTTP ${connection.responseCode}")
                return emptyList()
            }
            val xml = connection.inputStream.use { stream ->
                readStreamBounded(stream, MAX_FEED_BYTES)
            }
            parseRssOrAtom(xml, source)
        } catch (e: Exception) {
            Log.d(TAG, "Failed fetching ${source.sourceName}: ${e.message}")
            emptyList()
        } finally {
            connection?.disconnect()
        }
    }

    private fun readStreamBounded(stream: java.io.InputStream, maxBytes: Int): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun parseRssOrAtom(xml: String, source: NewsFeedSource): List<RawRssEntry> {
        val results = mutableListOf<RawRssEntry>()
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newPullParser().apply {
            setInput(StringReader(xml))
        }

        var inItem = false
        var currentTag = ""
        var title = ""
        var link = ""
        var snippet = ""
        var pubDateRaw = ""
        var imageUrl: String? = null

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT && results.size < 40) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name?.lowercase().orEmpty()
                    if (name == "item" || name == "entry") {
                        inItem = true
                        title = ""
                        link = ""
                        snippet = ""
                        pubDateRaw = ""
                        imageUrl = null
                    } else if (inItem) {
                        currentTag = name
                        when (name) {
                            "link" -> {
                                val href = parser.getAttributeValue(null, "href")?.trim()
                                if (!href.isNullOrBlank() && link.isBlank() && isSafeHttpsUrl(href)) {
                                    link = href
                                }
                            }
                            "media:content", "media:thumbnail", "enclosure" -> {
                                val mediaUrl = parser.getAttributeValue(null, "url")?.trim()
                                val mediaType = parser.getAttributeValue(null, "type")?.lowercase().orEmpty()
                                val looksLikeImage = mediaType.startsWith("image/") ||
                                    (mediaUrl != null && Regex("\\.(jpg|jpeg|png|webp)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(mediaUrl)) ||
                                    name == "media:thumbnail"
                                if (imageUrl == null && looksLikeImage && isSafeHttpsUrl(mediaUrl)) {
                                    imageUrl = mediaUrl
                                }
                            }
                        }
                    }
                }

                XmlPullParser.TEXT -> {
                    if (inItem) {
                        val text = parser.text.orEmpty()
                        when (currentTag) {
                            "title" -> title += text
                            "link" -> if (link.isBlank()) link += text
                            "description", "summary" -> if (snippet.length < 2000) snippet += text
                            "content:encoded", "content" -> {
                                if (imageUrl == null) {
                                    imageUrl = extractFirstHttpsImgUrl(text)
                                }
                                if (snippet.length < 80) {
                                    snippet += text
                                }
                            }
                            "pubdate", "published", "updated", "dc:date" -> pubDateRaw += text
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    val name = parser.name?.lowercase().orEmpty()
                    if (inItem && (name == "item" || name == "entry")) {
                        val cleanTitle = cleanHtmlText(title)
                        val cleanLink = link.trim()
                        val rawHtmlSnippet = snippet
                        if (imageUrl == null) {
                            imageUrl = extractFirstHttpsImgUrl(rawHtmlSnippet)
                        }
                        val cleanSnippet = cleanHtmlText(rawHtmlSnippet)
                        if (cleanTitle.isNotBlank() && isSafeHttpsUrl(cleanLink)) {
                            results.add(
                                RawRssEntry(
                                    title = cleanTitle,
                                    link = cleanLink,
                                    snippet = cleanSnippet,
                                    sourceName = source.sourceName,
                                    imageUrl = imageUrl,
                                    publishedAtMillis = parseFeedDateMillis(pubDateRaw.trim()),
                                    defaultStudioKey = source.defaultStudioKey
                                )
                            )
                        }
                        inItem = false
                        currentTag = ""
                    } else if (inItem && name == currentTag) {
                        currentTag = ""
                    }
                }
            }
            eventType = parser.next()
        }
        return results
    }

    private fun extractFirstHttpsImgUrl(html: String): String? {
        val match = Regex("<img[^>]+src=[\"'](https://[^\"'\\s>]+)[\"']", RegexOption.IGNORE_CASE)
            .find(html)
            ?: return null
        val candidate = match.groupValues.getOrNull(1)?.trim() ?: return null
        return if (isSafeHttpsUrl(candidate) && !candidate.endsWith(".gif", ignoreCase = true)) {
            candidate
        } else {
            null
        }
    }

    private fun cleanHtmlText(raw: String): String {
        if (raw.isBlank()) return ""
        val decoded = Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString()
        return decoded.replace(Regex("\\s+"), " ").trim()
    }

    private fun trimToTwoSentences(text: String, fallback: String): String {
        val cleaned = text.trim().ifBlank { fallback.trim() }
        if (cleaned.length <= 210) return cleaned
        val sentenceRegex = Regex("[^.!?]+[.!?]+")
        val matches = sentenceRegex.findAll(cleaned).take(2).toList()
        if (matches.isNotEmpty()) {
            val joined = matches.joinToString(" ") { it.value.trim() }.trim()
            if (joined.length in 30..280) return joined
        }
        return cleaned.take(200).substringBeforeLast(' ') + "…"
    }

    private fun parseFeedDateMillis(raw: String): Long {
        if (raw.isBlank()) return 0L
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"
        )
        for (pattern in patterns) {
            runCatching {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    if (pattern.endsWith("'Z'")) {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                }
                val parsed = fmt.parse(raw)
                if (parsed != null) return parsed.time
            }
        }
        return 0L
    }

    private fun isSafeHttpsUrl(raw: String?): Boolean {
        val clean = raw?.trim().orEmpty()
        return clean.startsWith("https://", ignoreCase = true) && clean.length <= 600
    }

    private fun sha1Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    private fun saveCache(
        signature: String,
        cachedAtMillis: Long,
        articles: List<StudioNewsArticle>
    ) {
        runCatching {
            val arr = JSONArray()
            articles.forEach { a ->
                arr.put(
                    JSONObject().apply {
                        put("id", a.id)
                        put("title", a.title)
                        put("summary", a.summary)
                        put("sourceName", a.sourceName)
                        put("studioBadge", a.studioBadge)
                        put("studioKey", a.studioKey)
                        put("articleUrl", a.articleUrl)
                        if (!a.imageUrl.isNullOrBlank()) put("imageUrl", a.imageUrl)
                        put("publishedAtMillis", a.publishedAtMillis)
                        put("isAiSummarized", a.isAiSummarized)
                    }
                )
            }
            val root = JSONObject().apply {
                put("signature", signature)
                put("cachedAtMillis", cachedAtMillis)
                put("articles", arr)
            }
            cacheFile().writeText(root.toString())
        }.onFailure { err ->
            Log.w(TAG, "Failed saving studio news cache: ${err.message}")
        }
    }

    private fun JSONObject.toArticleOrNull(): StudioNewsArticle? {
        val title = optString("title").trim()
        val url = optString("articleUrl").trim()
        if (title.isBlank() || !isSafeHttpsUrl(url)) return null
        return StudioNewsArticle(
            id = optString("id").ifBlank { sha1Short(url) },
            title = title,
            summary = optString("summary").trim(),
            sourceName = optString("sourceName").ifBlank { "Gaming News" },
            studioBadge = optString("studioBadge").ifBlank { "NEWS" },
            studioKey = optString("studioKey"),
            articleUrl = url,
            imageUrl = optString("imageUrl").takeIf { isSafeHttpsUrl(it) },
            publishedAtMillis = optLong("publishedAtMillis", 0L),
            isAiSummarized = optBoolean("isAiSummarized", false)
        )
    }

    suspend fun fetchArticleReaderContent(
        article: StudioNewsArticle
    ): Result<NewsReaderContent> = withContext(Dispatchers.IO) {
        synchronized(readerCache) {
            readerCache[article.id]?.let { cached ->
                return@withContext Result.success(cached)
            }
        }

        try {
            // 1. Attempt to fetch and extract clean body paragraphs from the public HTTPS page
            val scrapedParagraphs = fetchCleanArticleParagraphs(article.articleUrl)
            val scrapedText = scrapedParagraphs.joinToString("\n\n").take(6_500)

            // 2. Ask Gemini to distill 3 crisp Key Takeaways + clean readable paragraphs
            val prompt = buildString {
                append("Title: ").append(article.title).append('\n')
                append("Source: ").append(article.sourceName).append('\n')
                append("Studio/Topic: ").append(article.studioBadge).append('\n')
                if (article.summary.isNotBlank()) {
                    append("Summary: ").append(article.summary).append('\n')
                }
                if (scrapedText.isNotBlank()) {
                    append("\nExtracted Article Text:\n").append(scrapedText)
                } else {
                    append("\n(Full webpage text was unavailable due to site restrictions. Produce 3 crisp factual takeaways and 4 clean briefing paragraphs expanding clearly on the context from the title and summary without inventing fake quotes or unconfirmed specs.)")
                }
            }

            val aiContent = withTimeoutOrNull(14_000L) {
                runCatching {
                    val rawJson = readerModel.generateContent(prompt).text.orEmpty()
                    val cleaned = rawJson
                        .trim()
                        .removePrefix("```json")
                        .removePrefix("```")
                        .removeSuffix("```")
                        .trim()
                    val root = JSONObject(cleaned)
                    val takeawaysArr = root.optJSONArray("keyTakeaways") ?: JSONArray()
                    val takeaways = (0 until takeawaysArr.length())
                        .map { takeawaysArr.optString(it, "").trim().removePrefix("•").removePrefix("-").trim() }
                        .filter { it.length >= 10 }
                        .take(3)
                    val parasArr = root.optJSONArray("paragraphs") ?: JSONArray()
                    val paragraphs = (0 until parasArr.length())
                        .map { parasArr.optString(it, "").trim() }
                        .filter { it.length >= 25 }
                    if (paragraphs.isNotEmpty()) {
                        val words = paragraphs.sumOf { it.split(Regex("\\s+")).size }
                        NewsReaderContent(
                            keyTakeaways = takeaways,
                            paragraphs = paragraphs,
                            readTimeMinutes = (words / 180).coerceAtLeast(1),
                            isAiEnhanced = true
                        )
                    } else null
                }.onFailure { err ->
                    Log.w(TAG, "AI reader formatting failed: ${err.message}")
                }.getOrNull()
            }

            val finalContent = aiContent ?: run {
                // Resilient fallback: display cleanly scraped paragraphs (or article summary) without fake AI text
                val fallbackParas = if (scrapedParagraphs.isNotEmpty()) {
                    scrapedParagraphs.take(16)
                } else {
                    listOf(article.summary.ifBlank { article.title })
                }
                val words = fallbackParas.sumOf { it.split(Regex("\\s+")).size }
                NewsReaderContent(
                    keyTakeaways = emptyList(),
                    paragraphs = fallbackParas,
                    readTimeMinutes = (words / 180).coerceAtLeast(1),
                    isAiEnhanced = false
                )
            }

            synchronized(readerCache) {
                readerCache[article.id] = finalContent
            }
            Result.success(finalContent)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Reader fetch failed for ${article.articleUrl}: ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun fetchCleanArticleParagraphs(rawUrl: String): List<String> {
        if (!isSafeHttpsUrl(rawUrl)) return emptyList()
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(rawUrl)
            connection = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 7_500
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
            }
            if (connection.responseCode !in 200..299) return emptyList()
            val html = connection.inputStream.use { stream ->
                readStreamBounded(stream, 1_200_000)
            }
            extractReadableParagraphs(html)
        } catch (e: Exception) {
            Log.d(TAG, "Direct article scrape skipped for $rawUrl: ${e.message}")
            emptyList()
        } finally {
            connection?.disconnect()
        }
    }

    private fun extractReadableParagraphs(html: String): List<String> {
        // Strip noisy/non-article blocks safely before extracting <p> elements
        val stripped = html
            .replace(Regex("<(script|style|noscript|nav|header|footer|aside|form|svg|iframe)[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<!--[\\s\\S]*?-->"), " ")

        val pRegex = Regex("<p[^>]*>([\\s\\S]*?)</p>", RegexOption.IGNORE_CASE)
        val boilerplateTokens = listOf(
            "cookie", "privacy policy", "terms of service", "subscribe", "newsletter",
            "sign up", "all rights reserved", "advertisement", "affiliate", "follow us on",
            "accept all", "manage preferences", "copyright ©", "have a tip?"
        )
        val seen = mutableSetOf<String>()
        val result = mutableListOf<String>()

        for (match in pRegex.findAll(stripped)) {
            val rawInner = match.groupValues.getOrNull(1).orEmpty()
            val text = cleanHtmlText(rawInner)
            if (text.length < 48) continue
            val lower = text.lowercase()
            if (boilerplateTokens.any { it in lower }) continue
            if (!seen.add(lower)) continue
            result.add(text)
            if (result.size >= 24) break
        }
        return result
    }
}
