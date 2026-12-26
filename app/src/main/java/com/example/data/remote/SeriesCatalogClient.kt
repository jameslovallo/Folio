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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class CatalogBookMatch(
    val title: String = "",
    val author: String = "",
    val series: String = "",
    val seriesOrder: Double? = null,
    val coverUrl: String = "",
    val pageCount: Int = 0
)

data class FranchiseBookEntry(
    val series: String,
    val order: Double,
    val publishYear: Int? = null
)

/**
 * Resolves authoritative book series titles, exact reading order (#N / #N.5),
 * page counts, and high-resolution cover URLs from public zero-key sources:
 * 1. Goodreads public autocomplete JSON (returns `(Series Name, #N)`, `numPages`, `ratingsCount`, cover URL)
 * 2. Wikipedia franchise novel lists (`List of <Franchise> novels / books / media`) for large multi-author series
 * 3. Wikipedia MediaWiki Infobox API (fallback `| series = ...` lookup)
 */
object SeriesCatalogClient {

    private val SERIES_SUFFIX_REGEX = Regex("\\(([^()]+?),?\\s*#(\\d+(?:\\.\\d+)?)\\)\\s*$")
    private val SERIES_ANY_NUMBER_REGEX = Regex("\\(([^()]+?),?\\s*#(\\d+(?:\\.\\d+)?)(?:\\s*[-–—]\\s*\\d+(?:\\.\\d+)?)?\\)")
    private val FRANCHISE_LIST_CACHE = ConcurrentHashMap<String, Map<String, FranchiseBookEntry>>()
    private val IGNORED_FRANCHISE_PREFIXES = setOf(
        "the", "a", "an", "part", "book", "vol", "volume", "chapter", "guide", "study"
    )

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
     * Queries Goodreads public autocomplete (ISBN first, then full title without truncating
     * franchise colon prefixes, then subtitle-stripped fallback) and filters strictly against
     * study guides, dramatized adaptations, excerpts, and unrelated authors.
     */
    fun resolveFromGoodreads(
        title: String,
        author: String,
        isbnRaw: String
    ): CatalogBookMatch? {
        val cleanIsbn = normalizeIsbn(isbnRaw)
        val cleanAuthor = author.trim().takeIf { it.isNotBlank() && !it.equals("Unknown Author", ignoreCase = true) }
        val authorLast = cleanAuthor?.extractLastName()
        val fullTitle = stripParentheticals(title)
        val shortTitle = stripSubtitle(fullTitle)

        // 1. Try clean ISBN first (exact edition match)
        if (cleanIsbn != null) {
            val isbnMatch = queryGoodreads(
                query = cleanIsbn,
                targetTitle = fullTitle.ifBlank { title.trim() },
                authorLast = authorLast,
                isIsbnQuery = true
            )
            if (isbnMatch != null) return isbnMatch
        }

        // 2. Query by full title first so "Halo: First Strike" is NOT truncated to "Halo"
        if (fullTitle.isNotBlank()) {
            val fullMatch = queryGoodreads(
                query = fullTitle,
                targetTitle = fullTitle,
                authorLast = authorLast,
                isIsbnQuery = false
            )
            if (fullMatch != null) return fullMatch
        }

        // 3. Fallback: strip marketing subtitle only when prefix isn't a tiny franchise tag (e.g. "All the Presidents' Wars: Twenty-Five Years...")
        if (shortTitle.isNotBlank() &&
            !shortTitle.equals(fullTitle, ignoreCase = true) &&
            shortTitle.split(" ").size >= 2
        ) {
            return queryGoodreads(
                query = shortTitle,
                targetTitle = shortTitle,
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

            val bareNorm = normalizeText(stripParentheticals(bareTitle))
            val bareShortNorm = normalizeText(stripSubtitle(stripParentheticals(bareTitle)))
            val titleScore = when {
                isIsbnQuery && (bareNorm == targetNorm || bareShortNorm == targetNorm || authorMatched) -> 20
                bareNorm == targetNorm -> 16
                bareShortNorm == targetNorm && targetNorm.isNotEmpty() -> 15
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
     * Resolves a colon-prefixed franchise book (e.g. `"Halo: First Strike"`) against Wikipedia's
     * canonical chronological novel list (`List of <Franchise> novels / books / media`).
     * Cached in memory per franchise prefix so resolving dozens of books hits Wikipedia only once.
     */
    fun resolveFromFranchiseList(title: String): FranchiseBookEntry? {
        val prefix = extractFranchisePrefix(title) ?: return null
        val cacheKey = prefix.lowercase(Locale.US)
        val table = FRANCHISE_LIST_CACHE.getOrPut(cacheKey) {
            fetchFranchiseNovelList(prefix)
        }
        if (table.isEmpty()) return null

        val normFull = normalizeText(stripParentheticals(title))
        table[normFull]?.let { return it }

        // Match shortened anthology titles, e.g. "Halo: Evolutions" -> "Halo: Evolutions – Essential Tales..."
        val normBeforeDash = normalizeText(
            stripParentheticals(title).replace(Regex("\\s+[–—-]\\s+.*$"), "")
        )
        table[normBeforeDash]?.let { return it }

        return table.entries.firstOrNull { (entryNorm, _) ->
            entryNorm.startsWith("$normFull ") && normFull.length >= prefix.length + 4
        }?.value
    }

    private fun fetchFranchiseNovelList(franchise: String): Map<String, FranchiseBookEntry> {
        val candidates = listOf(
            "List of $franchise novels",
            "List of $franchise books",
            "List of $franchise media"
        )
        for (pageTitle in candidates) {
            val wikitext = fetchWikipediaPageWikitext(pageTitle, sectionZeroOnly = false) ?: continue
            val parsed = parseWikipediaNovelTable(wikitext, franchise)
            if (parsed.size >= 3) {
                return parsed
            }
        }
        return emptyMap()
    }

    internal fun parseWikipediaNovelTable(
        wikitext: String,
        franchise: String
    ): Map<String, FranchiseBookEntry> {
        val sectionRegex = Regex("={2,4}\\s*(?:Novels|Books|Fiction|Literature)\\s*={2,4}", RegexOption.IGNORE_CASE)
        val sectionStart = sectionRegex.find(wikitext)?.range?.first ?: 0
        val sub = wikitext.substring(sectionStart)
        val tblStart = sub.indexOf("{|")
        if (tblStart < 0) return emptyMap()
        val tblEnd = sub.indexOf("|}", startIndex = tblStart)
        val table = if (tblEnd > tblStart) sub.substring(tblStart, tblEnd) else sub.substring(tblStart)

        val entries = linkedMapOf<String, FranchiseBookEntry>()
        val franchiseNorm = normalizeText(franchise)
        var order = 1

        for (row in table.split(Regex("\\n\\|-"))) {
            val lines = row.lines()
                .map { it.trim() }
                .filter { it.startsWith("|") && !it.startsWith("|}") }
            if (lines.size < 2) continue
            if (lines.take(2).any { it.contains("colspan", ignoreCase = true) }) continue

            var firstCell = lines[0].removePrefix("|").trim()
            if (firstCell.contains("|") && !firstCell.startsWith("[[")) {
                val parts = firstCell.split("|", limit = 2)
                if (parts[0].contains("=")) {
                    firstCell = parts[1].trim()
                }
            }
            val cleanedTitle = firstCell
                .replace("''", "")
                .replace(Regex("<ref[^>]*>.*?</ref>", RegexOption.DOT_MATCHES_ALL), "")
                .replace(Regex("<ref[^/>]*/>"), "")
                .replace(Regex("\\[\\[[^\\]|]+\\|([^\\]]+)\\]\\]"), "$1")
                .replace(Regex("\\[\\[([^\\]]+)\\]\\]"), "$1")
                .replace(Regex("\\s*\\(novel\\)\\s*$", RegexOption.IGNORE_CASE), "")
                .trim()
            if (cleanedTitle.length < 3 || cleanedTitle.startsWith("!")) continue

            val year = lines.drop(1).take(3)
                .firstNotNullOfOrNull { line ->
                    Regex("\\b(19\\d{2}|20\\d{2})\\b").find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
                } ?: continue

            val normTitle = normalizeText(cleanedTitle)
            if (normTitle.isBlank() || normTitle in entries) continue
            // Require entries in generic tables to look like titles in this franchise when prefix-based
            if (franchiseNorm.isNotEmpty() && !normTitle.startsWith(franchiseNorm)) continue

            val entry = FranchiseBookEntry(
                series = franchise,
                order = order.toDouble(),
                publishYear = year
            )
            entries[normTitle] = entry
            val baseNorm = normalizeText(cleanedTitle.replace(Regex("\\s+[–—-]\\s+.*$"), ""))
            if (baseNorm.isNotBlank() && baseNorm !in entries && baseNorm.length >= franchiseNorm.length + 4) {
                entries[baseNorm] = entry
            }
            order++
        }
        return entries
    }

    /**
     * Fallback lookup against Wikipedia's free MediaWiki API `{{Infobox book}}` `| series =` field.
     * Preserves colon-prefixed titles (e.g. `"Halo: First Strike"`) instead of truncating to `"Halo"`.
     */
    fun resolveSeriesFromWikipedia(title: String): String {
        val fullTitle = stripParentheticals(title)
        if (fullTitle.isBlank()) return ""

        val candidates = buildList {
            add(fullTitle)
            val shortTitle = stripSubtitle(fullTitle)
            if (shortTitle.isNotBlank() &&
                !shortTitle.equals(fullTitle, ignoreCase = true) &&
                shortTitle.split(" ").size >= 2
            ) {
                add(shortTitle)
            }
        }

        for (pageTitle in candidates) {
            val content = fetchWikipediaPageWikitext(pageTitle, sectionZeroOnly = true) ?: continue
            if (!content.contains("Infobox book", ignoreCase = true)) continue

            val rawSeries = Regex("^\\|\\s*series\\s*=\\s*(.+)$", RegexOption.MULTILINE)
                .find(content)
                ?.groupValues
                ?.getOrNull(1)
                ?.trim()
                ?: continue

            if (rawSeries.startsWith("|") || rawSeries.isBlank()) continue

            // Clean wiki markup: [[Dune (franchise)|''Dune'' series]] -> Dune
            val cleaned = rawSeries
                .replace(Regex("<ref[^>]*>.*?</ref>", RegexOption.DOT_MATCHES_ALL), "")
                .replace(Regex("<ref[^/>]*/>"), "")
                .replace(Regex("\\[\\[[^\\]|]+\\|([^\\]]+)\\]\\]"), "$1")
                .replace(Regex("\\[\\[([^\\]]+)\\]\\]"), "$1")
                .replace("''", "")
                .replace(Regex("\\s*\\(novel\\)|\\s*\\(series\\)|\\s*series$", RegexOption.IGNORE_CASE), "")
                .substringBefore(",")
                .substringBefore("<")
                .trim()

            if (cleaned.length >= 2 && !cleaned.startsWith("{{")) {
                return cleaned
            }
        }
        return ""
    }

    private fun fetchWikipediaPageWikitext(pageTitle: String, sectionZeroOnly: Boolean): String? {
        val urlBuilder = "https://en.wikipedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("titles", pageTitle)
            .addQueryParameter("prop", "revisions")
            .addQueryParameter("rvprop", "content")
            .addQueryParameter("redirects", "1")
            .addQueryParameter("format", "json")
        if (sectionZeroOnly) {
            urlBuilder.addQueryParameter("rvsection", "0")
        }

        val request = Request.Builder()
            .url(urlBuilder.build())
            .get()
            .build()
        val json = runCatching {
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return@use null
                JSONObject(res.body?.string() ?: return@use null)
            }
        }.getOrNull() ?: return null

        val pages = json.optJSONObject("query")?.optJSONObject("pages") ?: return null
        val keys = pages.keys()
        if (!keys.hasNext()) return null
        val pageId = keys.next()
        if (pageId == "-1") return null
        val page = pages.optJSONObject(pageId) ?: return null
        return page.optJSONArray("revisions")
            ?.optJSONObject(0)
            ?.optString("*")
            ?.takeIf { it.isNotBlank() }
    }

    internal fun extractFranchisePrefix(title: String): String? {
        val cleaned = stripParentheticals(title)
        val colonIdx = cleaned.indexOf(':')
        if (colonIdx <= 0) return null
        val prefix = cleaned.substring(0, colonIdx).trim()
        val words = prefix.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (prefix.length < 3 || words.isEmpty() || words.size > 3) return null
        if (prefix.lowercase(Locale.US) in IGNORED_FRANCHISE_PREFIXES) return null
        return prefix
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

    private fun stripParentheticals(raw: String): String =
        raw.replace(Regex("\\s*\\(.*?\\)\\s*"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun stripSubtitle(raw: String): String =
        raw.substringBefore(":")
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
