package com.example.data.remote

import com.example.data.FolioHttpCache
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

data class CatalogBookMatch(
    val title: String = "",
    val author: String = "",
    val series: String = "",
    val seriesOrder: Double? = null,
    val coverUrl: String = "",
    val pageCount: Int = 0
)

/**
 * Resolves authoritative book series titles, exact reading order (#N / #N.5),
 * page counts, and high-resolution cover URLs from public zero-key sources:
 * 1. Goodreads public autocomplete JSON (returns `(Series Name, #N)`, `numPages`, `ratingsCount`, cover URL)
 * 2. Wikipedia MediaWiki Infobox API (fallback `| series = ...` lookup)
 */
object SeriesCatalogClient {

    private val SERIES_SUFFIX_REGEX = Regex("\\(([^()]+?),?\\s*#(\\d+(?:\\.\\d+)?)\\)\\s*$")
    private val SERIES_ANY_NUMBER_REGEX = Regex("\\(([^()]+?),?\\s*#(\\d+(?:\\.\\d+)?)(?:\\s*[-–—]\\s*\\d+(?:\\.\\d+)?)?\\)")

    private val client: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 16
            maxRequestsPerHost = 6
        }
        val ua = Interceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", "FolioBookApp/1.0 (Android; reading library)")
                    .build()
            )
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .addInterceptor(ua)
            .addNetworkInterceptor(FolioHttpCache.offlineFriendlyApiCacheInterceptor)
            .apply { FolioHttpCache.apiCache?.let { cache(it) } }
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /**
     * Queries Goodreads public autocomplete (ISBN first, then cleaned title) and filters strictly
     * against study guides, dramatized adaptations, excerpts, and unrelated authors.
     */
    fun resolveFromGoodreads(
        title: String,
        author: String,
        isbnRaw: String
    ): CatalogBookMatch? {
        val cleanIsbn = normalizeIsbn(isbnRaw)
        val cleanAuthor = author.trim().takeIf { it.isNotBlank() && !it.equals("Unknown Author", ignoreCase = true) }
        val authorLast = cleanAuthor?.extractLastName()
        val trimmedTitle = title.trim()
        val cleanedTitle = cleanTitleForSearch(trimmedTitle)

        // 1. Try clean ISBN first (exact edition match)
        if (cleanIsbn != null) {
            val isbnMatch = queryGoodreads(
                query = cleanIsbn,
                targetTitle = cleanedTitle.ifBlank { trimmedTitle },
                authorLast = authorLast,
                isIsbnQuery = true
            )
            if (isbnMatch != null) return isbnMatch
        }

        // 2. Query by cleaned title alone (avoids "Study Guide: X by Y" polluting rank #1)
        if (cleanedTitle.isNotBlank()) {
            val titleMatch = queryGoodreads(
                query = cleanedTitle,
                targetTitle = cleanedTitle,
                authorLast = authorLast,
                isIsbnQuery = false
            )
            if (titleMatch != null) return titleMatch
        }

        // 3. Fallback: full title if different from cleaned title
        if (trimmedTitle.isNotBlank() && !trimmedTitle.equals(cleanedTitle, ignoreCase = true)) {
            return queryGoodreads(
                query = trimmedTitle,
                targetTitle = trimmedTitle,
                authorLast = authorLast,
                isIsbnQuery = false
            )
        }

        return null
    }

    /**
     * Returns multiple Goodreads candidate matches for an interactive "Find a better match" picker,
     * preserving series name, #N/#N.5 ordinal, page count, and high-res cover URL.
     */
    fun searchGoodreadsCandidates(query: String, limit: Int = 12): List<CatalogBookMatch> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        val url = "https://www.goodreads.com/book/auto_complete".toHttpUrl().newBuilder()
            .addQueryParameter("format", "json")
            .addQueryParameter("q", trimmed)
            .build()
            .toString()

        val request = Request.Builder().url(url).get().build()
        val arr = runCatching {
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val body = res.body?.string() ?: return@use null
                JSONArray(body)
            }
        }.getOrNull() ?: return emptyList()

        val results = mutableListOf<CatalogBookMatch>()
        for (i in 0 until arr.length()) {
            if (results.size >= limit) break
            val item = arr.optJSONObject(i) ?: continue
            val rawTitle = item.optString("title").trim()
            if (rawTitle.isBlank()) continue
            val bareTitle = item.optString("bookTitleBare").trim().ifBlank { rawTitle }
            val candAuthor = item.optJSONObject("author")?.optString("name")?.trim().orEmpty()
            val pages = item.optInt("numPages", 0).coerceAtLeast(0)
            val rawImg = item.optString("imageUrl").trim()
            val (seriesName, seriesOrder) = parseSeriesFromTitle(rawTitle)

            results.add(
                CatalogBookMatch(
                    title = bareTitle,
                    author = candAuthor,
                    series = seriesName,
                    seriesOrder = seriesOrder,
                    coverUrl = upgradeGoodreadsCoverUrl(rawImg),
                    pageCount = pages
                )
            )
        }
        return results
    }

    private fun queryGoodreads(
        query: String,
        targetTitle: String,
        authorLast: String?,
        isIsbnQuery: Boolean
    ): CatalogBookMatch? {
        val url = "https://www.goodreads.com/book/auto_complete".toHttpUrl().newBuilder()
            .addQueryParameter("format", "json")
            .addQueryParameter("q", query)
            .build()
            .toString()

        val request = Request.Builder().url(url).get().build()
        val arr = runCatching {
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val body = res.body?.string() ?: return@use null
                JSONArray(body)
            }
        }.getOrNull() ?: return null

        val targetNorm = normalizeText(targetTitle)
        val targetWantsJunk = containsDerivativeKeyword(targetNorm)

        data class Scored(val match: CatalogBookMatch, val score: Int, val ratings: Long)

        val candidates = mutableListOf<Scored>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val rawTitle = item.optString("title").trim()
            val bareTitle = item.optString("bookTitleBare").trim().ifBlank { rawTitle }
            val candAuthor = item.optJSONObject("author")?.optString("name")?.trim().orEmpty()
            val ratings = item.optLong("ratingsCount", 0L)
            val pages = item.optInt("numPages", 0).coerceAtLeast(0)
            val rawImg = item.optString("imageUrl").trim()

            if (rawTitle.isBlank()) continue

            val lowerTitle = rawTitle.lowercase(Locale.US)
            if (!targetWantsJunk && isDerivativeOrSplitEdition(lowerTitle)) continue

            val authorMatched = authorLast.isNullOrEmpty() ||
                candAuthor.lowercase(Locale.US).contains(authorLast) ||
                lowerTitle.contains(authorLast)

            if (!isIsbnQuery && !authorMatched) continue

            val bareNorm = normalizeText(cleanTitleForSearch(bareTitle))
            val titleScore = when {
                isIsbnQuery && (bareNorm == targetNorm || authorMatched) -> 20
                bareNorm == targetNorm -> 16
                // Handle "Mistborn: The Final Empire" vs "The Final Empire"
                bareNorm.endsWith(": $targetNorm") || bareTitle.substringAfter(":").trim().let { normalizeText(it) == targetNorm } -> 14
                bareNorm.contains(targetNorm) && targetNorm.length >= 4 -> 10
                targetNorm.contains(bareNorm) && bareNorm.length >= 4 -> 8
                else -> 0
            }

            if (!isIsbnQuery && titleScore < 8) continue

            val (seriesName, seriesOrder) = parseSeriesFromTitle(rawTitle)
            val highResCover = upgradeGoodreadsCoverUrl(rawImg)

            val match = CatalogBookMatch(
                title = bareTitle,
                author = candAuthor,
                series = seriesName,
                seriesOrder = seriesOrder,
                coverUrl = highResCover,
                pageCount = pages
            )
            val bonus = (if (seriesName.isNotBlank()) 3 else 0) + (if (highResCover.isNotBlank()) 2 else 0)
            candidates.add(Scored(match, titleScore + bonus, ratings))
        }

        return candidates
            .sortedWith(compareByDescending<Scored> { it.score }.thenByDescending { it.ratings })
            .firstOrNull()
            ?.match
    }

    /**
     * Fallback lookup against Wikipedia's free MediaWiki API `{{Infobox book}}` `| series =` field.
     */
    fun resolveSeriesFromWikipedia(title: String): String {
        val cleanTitle = cleanTitleForSearch(title)
        if (cleanTitle.isBlank()) return ""

        val url = "https://en.wikipedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("titles", cleanTitle)
            .addQueryParameter("prop", "revisions")
            .addQueryParameter("rvprop", "content")
            .addQueryParameter("rvsection", "0")
            .addQueryParameter("redirects", "1")
            .addQueryParameter("format", "json")
            .build()
            .toString()

        val request = Request.Builder().url(url).get().build()
        val json = runCatching {
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return@use null
                JSONObject(res.body?.string() ?: return@use null)
            }
        }.getOrNull() ?: return ""

        val pages = json.optJSONObject("query")?.optJSONObject("pages") ?: return ""
        val keys = pages.keys()
        if (!keys.hasNext()) return ""
        val page = pages.optJSONObject(keys.next()) ?: return ""
        val content = page.optJSONArray("revisions")
            ?.optJSONObject(0)
            ?.optString("*")
            .orEmpty()
        if (content.isBlank() || !content.contains("Infobox book", ignoreCase = true)) return ""

        val rawSeries = Regex("^\\|\\s*series\\s*=\\s*(.+)$", RegexOption.MULTILINE)
            .find(content)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
            ?: return ""

        if (rawSeries.startsWith("|") || rawSeries.isBlank()) return ""

        // Clean wiki markup: [[Dune (franchise)|''Dune'' series]] -> Dune
        var cleaned = rawSeries
            .replace(Regex("<ref[^>]*>.*?</ref>", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("<ref[^/>]*/>"), "")
            .replace(Regex("\\[\\[[^\\]|]+\\|([^\\]]+)\\]\\]"), "$1")
            .replace(Regex("\\[\\[([^\\]]+)\\]\\]"), "$1")
            .replace("''", "")
            .replace(Regex("\\s*\\(novel\\)|\\s*\\(series\\)|\\s*series$", RegexOption.IGNORE_CASE), "")
            .substringBefore(",")
            .substringBefore("<")
            .trim()

        // Guard against stray empty markers
        if (cleaned.length < 2 || cleaned.startsWith("{{")) cleaned = ""
        return cleaned
    }

    internal fun parseSeriesFromTitle(rawTitle: String): Pair<String, Double?> {
        val m = SERIES_SUFFIX_REGEX.find(rawTitle) ?: SERIES_ANY_NUMBER_REGEX.find(rawTitle) ?: return "" to null
        val rawSeries = m.groupValues[1]
            .replace(Regex("\\s*,\\s*$"), "")
            .trim()
        val ordinal = m.groupValues[2].toDoubleOrNull()
        if (rawSeries.isBlank() || rawSeries.equals("Part", ignoreCase = true)) return "" to null
        return rawSeries to ordinal
    }

    private fun upgradeGoodreadsCoverUrl(rawUrl: String): String {
        if (rawUrl.isBlank() || rawUrl.contains("/nophoto/", ignoreCase = true)) return ""
        return rawUrl
            .replace("http://", "https://")
            .replace(Regex("\\._[A-Z]{2}\\d+_\\."), ".")
    }

    private fun containsDerivativeKeyword(text: String): Boolean =
        text.contains("study guide") || text.contains("summary") ||
            text.contains("workbook") || text.contains("trilogy") ||
            text.contains("box set") || text.contains("omnibus") ||
            text.contains("collection") || text.contains("adaptation") ||
            text.contains("excerpt")

    private fun isDerivativeOrSplitEdition(lowerTitle: String): Boolean =
        lowerTitle.contains("study guide") ||
            lowerTitle.contains("supersummary") ||
            lowerTitle.contains("sparknotes") ||
            lowerTitle.contains("cliffnotes") ||
            lowerTitle.contains("summary of") ||
            lowerTitle.contains("workbook") ||
            lowerTitle.contains("dramatized adaptation") ||
            lowerTitle.contains("graphic audio") ||
            lowerTitle.contains("excerpt:") ||
            lowerTitle.contains("box set") ||
            lowerTitle.contains("omnibus") ||
            lowerTitle.contains("trilogy:") ||
            lowerTitle.contains("part 1 of 2") ||
            lowerTitle.contains("part 2 of 2") ||
            lowerTitle.contains("part one (") ||
            lowerTitle.contains("part two (") ||
            lowerTitle.contains(", part 1") ||
            lowerTitle.contains(", part 2") ||
            Regex("\\(\\d+ of \\d+\\)").containsMatchIn(lowerTitle)

    private fun normalizeIsbn(raw: String): String? {
        val cleaned = raw.trim().replace("-", "").replace(" ", "")
        return if ((cleaned.length == 10 || cleaned.length == 13) &&
            cleaned.all { it.isDigit() || it == 'X' || it == 'x' }
        ) cleaned else null
    }

    private fun cleanTitleForSearch(raw: String): String =
        raw.replace(Regex("\\s*\\(.*?\\)\\s*"), " ")
            .substringBefore(":")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun normalizeText(raw: String): String =
        raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9\\s]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun String.extractLastName(): String? =
        trim().split(" ", ",")
            .map { it.trim() }
            .lastOrNull { it.length >= 2 }
            ?.lowercase(Locale.US)
}
