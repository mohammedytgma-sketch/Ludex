package com.example.data

import com.example.model.GameDossier
import com.example.model.GameReview
import com.example.model.GameSentiment
import com.example.model.ReviewType
import com.example.model.normalizeGameId
import org.json.JSONArray
import org.json.JSONObject

object GameJsonCodec {
    fun dossierToJson(dossier: GameDossier): String {
        val root = JSONObject()
        root.put("title", dossier.title)
        root.put("tagline", dossier.tagline)
        root.put("overview", dossier.overview)
        if (dossier.criticScore != null) root.put("criticScore", dossier.criticScore)
        if (dossier.userScore != null) root.put("userScore", dossier.userScore)
        root.put("releaseDate", dossier.releaseDate)
        root.put("releaseYear", dossier.releaseYear)
        root.put("developer", dossier.developer)
        root.put("publisher", dossier.publisher)
        root.put("genres", JSONArray(dossier.genres))
        root.put("platforms", JSONArray(dossier.platforms))
        root.put("modes", JSONArray(dossier.modes))
        root.put("ageRating", dossier.ageRating)
        root.put("playtimeHours", dossier.playtimeHours)
        root.put("seriesOrEngine", dossier.seriesOrEngine)
        root.put("highlights", JSONArray(dossier.highlights))
        root.put("drawbacks", JSONArray(dossier.drawbacks))
        root.put(
            "sentiment",
            JSONObject()
                .put("positivePercent", dossier.sentiment.positivePercent)
                .put("mixedPercent", dossier.sentiment.mixedPercent)
                .put("negativePercent", dossier.sentiment.negativePercent)
                .put("consensusLabel", dossier.sentiment.consensusLabel)
        )
        val reviewsArr = JSONArray()
        dossier.reviews.forEach { review ->
            reviewsArr.put(
                JSONObject()
                    .put("source", review.source)
                    .put("author", review.author)
                    .put("type", review.type.name)
                    .put("score", review.score)
                    .put("numericScore", review.numericScore)
                    .put("headline", review.headline)
                    .put("excerpt", review.excerpt)
                    .put("date", review.date)
            )
        }
        root.put("reviews", reviewsArr)
        root.put("similarGames", JSONArray(dossier.similarGames))
        return root.toString()
    }

    fun dossierFromJson(
        jsonString: String,
        fetchedAtMillis: Long = System.currentTimeMillis(),
        isFromCache: Boolean = false
    ): GameDossier {
        val json = JSONObject(jsonString)
        val title = json.optString("title", "Unknown Game").trim()
        val releaseDate = json.optString("releaseDate", "TBA").trim()
        val releaseYear = json.optString("releaseYear", "").trim().ifBlank {
            Regex("\\b(19|20)\\d{2}\\b").find(releaseDate)?.value ?: "TBA"
        }

        val criticScore = if (json.has("criticScore") && !json.isNull("criticScore")) {
            val score = json.optInt("criticScore", -1)
            if (score in 1..100) score else null
        } else {
            null
        }

        val userScore = if (json.has("userScore") && !json.isNull("userScore")) {
            val raw = json.optDouble("userScore", -1.0)
            if (raw > 0.0 && raw <= 10.0) raw else null
        } else {
            null
        }

        val sentimentObj = json.optJSONObject("sentiment")
        val rawPos = sentimentObj?.optInt("positivePercent", 0)?.coerceIn(0, 100) ?: 0
        val rawMix = sentimentObj?.optInt("mixedPercent", 0)?.coerceIn(0, 100) ?: 0
        val rawNeg = sentimentObj?.optInt("negativePercent", 0)?.coerceIn(0, 100) ?: 0
        val total = rawPos + rawMix + rawNeg
        val (pos, mix, neg) = if (total == 0) {
            Triple(0, 0, 0)
        } else if (total == 100) {
            Triple(rawPos, rawMix, rawNeg)
        } else {
            val nPos = ((rawPos * 100.0) / total).toInt()
            val nMix = ((rawMix * 100.0) / total).toInt()
            Triple(nPos, nMix, (100 - nPos - nMix).coerceAtLeast(0))
        }

        val sentiment = GameSentiment(
            positivePercent = pos,
            mixedPercent = mix,
            negativePercent = neg,
            consensusLabel = sentimentObj?.optString("consensusLabel", "Reception Pending")
                ?.takeIf { it.isNotBlank() } ?: "Reception Pending"
        )

        val reviewsArr = json.optJSONArray("reviews") ?: JSONArray()
        val reviews = (0 until reviewsArr.length()).mapNotNull { idx ->
            val obj = reviewsArr.optJSONObject(idx) ?: return@mapNotNull null
            val typeStr = obj.optString("type", "CRITIC").uppercase()
            val type = if (typeStr.contains("PLAYER") || typeStr.contains("USER")) {
                ReviewType.PLAYER
            } else {
                ReviewType.CRITIC
            }
            GameReview(
                source = obj.optString("source", "Reviewer"),
                author = obj.optString("author", ""),
                type = type,
                score = obj.optString("score", "—"),
                numericScore = obj.optInt("numericScore", 0).coerceIn(0, 100),
                headline = obj.optString("headline", ""),
                excerpt = obj.optString("excerpt", ""),
                date = obj.optString("date", releaseYear)
            )
        }

        return GameDossier(
            id = normalizeGameId(title),
            title = title,
            tagline = json.optString("tagline", ""),
            overview = json.optString("overview", ""),
            criticScore = criticScore,
            userScore = userScore,
            releaseDate = releaseDate,
            releaseYear = releaseYear,
            developer = json.optString("developer", "Unknown"),
            publisher = json.optString("publisher", "Unknown"),
            genres = readStringList(json.optJSONArray("genres")),
            platforms = readStringList(json.optJSONArray("platforms")),
            modes = readStringList(json.optJSONArray("modes")),
            ageRating = json.optString("ageRating", "Not Rated"),
            playtimeHours = json.optString("playtimeHours", "Varies"),
            seriesOrEngine = json.optString("seriesOrEngine", "Standalone"),
            highlights = readStringList(json.optJSONArray("highlights")),
            drawbacks = readStringList(json.optJSONArray("drawbacks")),
            sentiment = sentiment,
            reviews = reviews,
            similarGames = readStringList(json.optJSONArray("similarGames")),
            fetchedAtMillis = fetchedAtMillis,
            isFromCache = isFromCache
        )
    }

    private fun readStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length())
            .map { array.optString(it, "").trim() }
            .filter { it.isNotEmpty() }
    }
}
