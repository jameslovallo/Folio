package com.example.data.remote

import com.example.data.model.SearchBookResult
import com.example.data.model.SearchFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ResolvedBookMeta(
    val coverUrl: String = "",
    val openLibraryKey: String = "",
    val firstPublishYear: Int? = null,
    val pageCount: Int = 0,
    val series: String = "",
    val seriesId: String = "",
    val seriesOrder: Double? = null
)

/**
 * Multi-source public book cover & metadata resolver (no API keys required).
 * Combines:
 * 1. Open Library Search API (by ISBN, exact title+author, cleaned title+author)
 * 2. Open Library Editions API (/isbn/{isbn}.json)
 * 3. Apple Books / iTunes Lookup & Search API (high-res 600x600bb portrait covers)
 * 4. Google Books Volumes API (gracefully skips for 5 min on HTTP 429)
 * 5. Direct Open Library Covers API (/b/isbn/{isbn}-L.jpg?default=false) verified via HEAD/GET
 * 6. Wikidata Action API (optional fallback for P18 image & P179 series metadata)
 */
object CoverResolver {

    private val client: OkHttpClient by lazy {
        val dispatcher = okhttp3.Dispatcher().apply {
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
            .addNetworkInterceptor(com.example.data.FolioHttpCache.offlineFriendlyApiCacheInterceptor)
            .apply { com.example.data.FolioHttpCache.apiCache?.let { cache(it) } }
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    @Volatile
    private var googleBooksCooldownUntilMs: Long = 0L

    @Volatile
    private var wikidataCooldownUntilMs: Long = 0L

    suspend fun resolve(
        title: String,
        author: String,
        isbnRaw: String,
        openLibraryService: OpenLibraryService,
        existingCoverUrl: String = "",
        existingSeries: String = "",
        existingSeriesOrder: Double? = null,
        existingYear: Int? = null,
        existingPages: Int = 0,
        existingOlKey: String = "",
        allowWikidataFallback: Boolean = false
    ): ResolvedBookMeta {
        val trimmedTitle = title.trim()
        val cleanAuthor = author.trim().takeIf { it.isNotBlank() && !it.equals("Unknown Author", ignoreCase = true) }
        val cleanIsbn = normalizeIsbn(isbnRaw)
        val fullTitle = stripParentheticals(trimmedTitle)
        val cleanedTitle = cleanTitleForSearch(trimmedTitle)
        val targetNorm = normalizeText(fullTitle.ifBlank { trimmedTitle })
        val cleanedNorm = normalizeText(cleanedTitle)

        var coverUrl = existingCoverUrl.trim()
        var olKey = existingOlKey.trim()
        var firstYear = existingYear
        var pageCount = existingPages
        var series = existingSeries.trim()
        var seriesId = ""
        var seriesOrder: Double? = existingSeriesOrder

        // --- 0. Goodreads public autocomplete JSON (highest accuracy for series + #N/#N.5 order + high-res cover) ---
        if (series.isBlank() || seriesOrder == null || coverUrl.isBlank() || pageCount <= 0) {
            val grMatch = runCatching {
                SeriesCatalogClient.resolveFromGoodreads(
                    title = trimmedTitle,
                    author = cleanAuthor.orEmpty(),
                    isbnRaw = isbnRaw
                )
            }.getOrNull()
            if (grMatch != null) {
                if (grMatch.series.isNotBlank() && series.isBlank()) {
                    series = grMatch.series
                }
                if (seriesOrder == null && grMatch.seriesOrder != null) {
                    seriesOrder = grMatch.seriesOrder
                }
                if (coverUrl.isBlank() && grMatch.coverUrl.isNotBlank()) {
                    coverUrl = grMatch.coverUrl
                }
                if (pageCount <= 0 && grMatch.pageCount > 0) {
                    pageCount = grMatch.pageCount
                }
            }
        }

        // --- 0b. Wikipedia chronological franchise novel list (resolves large multi-author series like Halo) ---
        val franchisePrefix = SeriesCatalogClient.extractFranchisePrefix(trimmedTitle)
        if (franchisePrefix != null && (series.isBlank() || seriesOrder == null || firstYear == null || series.startsWith("$franchisePrefix:", ignoreCase = true))) {
            val franchiseEntry = runCatching {
                SeriesCatalogClient.resolveFromFranchiseList(trimmedTitle)
            }.getOrNull()
            if (franchiseEntry != null) {
                if (series.isBlank() || series.startsWith("$franchisePrefix:", ignoreCase = true)) {
                    series = franchiseEntry.series
                }
                if (seriesOrder == null) {
                    seriesOrder = franchiseEntry.order
                }
                if (firstYear == null && franchiseEntry.publishYear != null) {
                    firstYear = franchiseEntry.publishYear
                }
            }
        }

        // --- 1. Open Library Search API (best source for earliest firstPublishYear, pageCount, series) ---
        val olIsbnDocs = if (cleanIsbn != null) {
            runCatching {
                openLibraryService.searchBooks(isbn = cleanIsbn, limit = 5)
                    .docs
                    .map { it.toSearchBookResult() }
            }.getOrDefault(emptyList())
        } else emptyList()

        val olIsbnMatch = olIsbnDocs.firstOrNull { it.coverId != null } ?: olIsbnDocs.firstOrNull()
        if (olIsbnMatch != null) {
            if (coverUrl.isBlank() && olIsbnMatch.coverId != null) {
                coverUrl = "https://covers.openlibrary.org/b/id/${olIsbnMatch.coverId}-L.jpg?default=false"
            }
            if (olKey.isBlank() && olIsbnMatch.key.isNotBlank()) olKey = olIsbnMatch.key
            if (firstYear == null && olIsbnMatch.firstPublishYear != null) firstYear = olIsbnMatch.firstPublishYear
            if (pageCount <= 0 && olIsbnMatch.pageCount > 0) pageCount = olIsbnMatch.pageCount
            if (series.isBlank() && olIsbnMatch.series.isNotBlank()) series = olIsbnMatch.series
        }

        // If cover, year, pages, or series are still missing, search Open Library by title + author
        if (coverUrl.isBlank() || firstYear == null || pageCount <= 0 || series.isBlank()) {
            val titleDocs = runCatching {
                openLibraryService.searchBooks(
                    title = trimmedTitle,
                    author = cleanAuthor,
                    limit = 8
                ).docs.map { it.toSearchBookResult() }
            }.getOrDefault(emptyList())

            val bestTitle = pickBestSearchDoc(titleDocs, targetNorm, cleanAuthor)
            val fallbackDocs = if (bestTitle?.coverId == null && cleanedTitle.isNotBlank() && !cleanedTitle.equals(trimmedTitle, ignoreCase = true)) {
                runCatching {
                    openLibraryService.searchBooks(
                        title = cleanedTitle,
                        author = cleanAuthor,
                        limit = 8
                    ).docs.map { it.toSearchBookResult() }
                }.getOrDefault(emptyList())
            } else emptyList()

            val bestClean = pickBestSearchDoc(fallbackDocs, cleanedNorm, cleanAuthor)
            val chosen = listOfNotNull(bestTitle, bestClean).firstOrNull { it.coverId != null }
                ?: bestTitle ?: bestClean

            if (chosen != null) {
                if (coverUrl.isBlank() && chosen.coverId != null) {
                    coverUrl = "https://covers.openlibrary.org/b/id/${chosen.coverId}-L.jpg?default=false"
                }
                if (olKey.isBlank() && chosen.key.isNotBlank()) olKey = chosen.key
                if (firstYear == null && chosen.firstPublishYear != null) firstYear = chosen.firstPublishYear
                if (pageCount <= 0 && chosen.pageCount > 0) pageCount = chosen.pageCount
                if (series.isBlank() && chosen.series.isNotBlank()) series = chosen.series
            }
        }

        // --- 2. Open Library Editions API (/isbn/{isbn}.json) ---
        if (coverUrl.isBlank() && cleanIsbn != null) {
            val editionMeta = fetchOpenLibraryEditionByIsbn(cleanIsbn)
            if (editionMeta != null) {
                if (editionMeta.coverUrl.isNotBlank()) coverUrl = editionMeta.coverUrl
                if (pageCount <= 0 && editionMeta.pageCount > 0) pageCount = editionMeta.pageCount
                if (firstYear == null && editionMeta.firstPublishYear != null) firstYear = editionMeta.firstPublishYear
            }
        }

        // --- 3. Apple Books / iTunes Search API (ultra-sharp 600x600bb portrait covers) ---
        if (coverUrl.isBlank() || firstYear == null) {
            val appleMatch = fetchFromAppleBooks(
                isbn = cleanIsbn,
                title = cleanedTitle.ifBlank { trimmedTitle },
                author = cleanAuthor,
                targetNorm = cleanedNorm.ifBlank { targetNorm }
            )
            if (appleMatch != null) {
                if (coverUrl.isBlank() && appleMatch.coverUrl.isNotBlank()) {
                    coverUrl = appleMatch.coverUrl
                }
                if (firstYear == null && appleMatch.firstPublishYear != null) {
                    firstYear = appleMatch.firstPublishYear
                }
            }
        }

        // --- 4. Google Books API (skipped briefly if HTTP 429 rate-limited) ---
        if ((coverUrl.isBlank() || firstYear == null || pageCount <= 0) &&
            System.currentTimeMillis() >= googleBooksCooldownUntilMs
        ) {
            val gMatch = fetchFromGoogleBooks(
                isbn = cleanIsbn,
                title = cleanedTitle.ifBlank { trimmedTitle },
                author = cleanAuthor,
                targetNorm = cleanedNorm.ifBlank { targetNorm }
            )
            if (gMatch != null) {
                if (coverUrl.isBlank() && gMatch.coverUrl.isNotBlank()) coverUrl = gMatch.coverUrl
                if (firstYear == null && gMatch.firstPublishYear != null) firstYear = gMatch.firstPublishYear
                if (pageCount <= 0 && gMatch.pageCount > 0) pageCount = gMatch.pageCount
            }
        }

        // --- 5. Verified Open Library direct ISBN cover URL ---
        if (coverUrl.isBlank() && cleanIsbn != null) {
            val directIsbnUrl = "https://covers.openlibrary.org/b/isbn/$cleanIsbn-L.jpg?default=false"
            if (verifyImageUrl(directIsbnUrl)) {
                coverUrl = directIsbnUrl
            }
        }

        // --- 6. Wikipedia Infobox & Wikidata fallback (series metadata or public-domain cover image) ---
        if (series.isBlank()) {
            val wikiSeries = runCatching {
                SeriesCatalogClient.resolveSeriesFromWikipedia(trimmedTitle)
            }.getOrDefault("")
            if (wikiSeries.isNotBlank()) series = wikiSeries
        }

        if (allowWikidataFallback &&
            (coverUrl.isBlank() || series.isBlank()) &&
            System.currentTimeMillis() >= wikidataCooldownUntilMs
        ) {
            val wd = runCatching {
                WikidataSeriesClient.resolveSeries(trimmedTitle, cleanAuthor.orEmpty())
            }.getOrNull()
            if (wd != null) {
                if (series.isBlank() && wd.seriesName.isNotBlank()) series = wd.seriesName
                if (seriesId.isBlank() && wd.seriesId.isNotBlank()) seriesId = wd.seriesId
                if (seriesOrder == null && wd.seriesOrder != null) seriesOrder = wd.seriesOrder
                if (firstYear == null && wd.publishYear != null) firstYear = wd.publishYear
            }
            if (coverUrl.isBlank()) {
                val commonsCover = fetchWikimediaBookCover(cleanedTitle.ifBlank { trimmedTitle }, cleanAuthor)
                if (commonsCover.isNotBlank()) coverUrl = commonsCover
            }
        }

        return ResolvedBookMeta(
            coverUrl = coverUrl,
            openLibraryKey = olKey,
            firstPublishYear = firstYear,
            pageCount = pageCount,
            series = series,
            seriesId = seriesId,
            seriesOrder = seriesOrder
        )
    }

    private fun fetchOpenLibraryEditionByIsbn(cleanIsbn: String): ResolvedBookMeta? {
        val url = "https://openlibrary.org/isbn/$cleanIsbn.json"
        val json = getJson(url) ?: return null
        val covers = json.optJSONArray("covers")
        val firstPositiveCoverId = if (covers != null) {
            (0 until covers.length())
                .map { covers.optInt(it, -1) }
                .firstOrNull { it > 0 }
        } else null

        val coverUrl = firstPositiveCoverId?.let {
            "https://covers.openlibrary.org/b/id/$it-L.jpg?default=false"
        }.orEmpty()
        val pages = json.optInt("number_of_pages", 0)
        val publishYear = extractYear(json.optString("publish_date"))
        return ResolvedBookMeta(
            coverUrl = coverUrl,
            pageCount = pages,
            firstPublishYear = publishYear
        )
    }

    private fun fetchFromAppleBooks(
        isbn: String?,
        title: String,
        author: String?,
        targetNorm: String
    ): ResolvedBookMeta? {
        // Try exact ISBN lookup first
        if (isbn != null) {
            val lookupUrl = "https://itunes.apple.com/lookup".toHttpUrl().newBuilder()
                .addQueryParameter("isbn", isbn)
                .build()
                .toString()
            val lookupJson = getJson(lookupUrl)
            val parsed = parseAppleBooksJson(lookupJson, targetNorm, author, requireStrongMatch = false)
            if (parsed != null && parsed.coverUrl.isNotBlank()) return parsed
        }

        // Fall back to title + author ebook search (portrait book covers)
        val term = listOfNotNull(title.takeIf { it.isNotBlank() }, author).joinToString(" ")
        if (term.isBlank()) return null

        val searchUrl = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", term)
            .addQueryParameter("entity", "ebook")
            .addQueryParameter("limit", "6")
            .build()
            .toString()

        val searchJson = getJson(searchUrl) ?: return null
        return parseAppleBooksJson(searchJson, targetNorm, author, requireStrongMatch = true)
    }

    private fun parseAppleBooksJson(
        json: JSONObject?,
        targetNorm: String,
        authorHint: String?,
        requireStrongMatch: Boolean
    ): ResolvedBookMeta? {
        val results = json?.optJSONArray("results") ?: return null
        val authorLast = authorHint?.extractLastName()
        var bestScore = -1
        var bestMeta: ResolvedBookMeta? = null

        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val trackName = item.optString("trackName")
            val artistName = item.optString("artistName")
            val rawArt = item.optString("artworkUrl100")
            if (rawArt.isBlank()) continue

            val score = scoreCandidate(trackName, artistName, targetNorm, authorLast)
            if (requireStrongMatch && score < 8) continue

            if (score > bestScore) {
                bestScore = score
                val highRes = rawArt
                    .replace("http://", "https://")
                    .replace("100x100bb", "600x600bb")
                val year = extractYear(item.optString("releaseDate"))
                bestMeta = ResolvedBookMeta(
                    coverUrl = highRes,
                    firstPublishYear = year
                )
            }
        }
        return bestMeta
    }

    private fun fetchFromGoogleBooks(
        isbn: String?,
        title: String,
        author: String?,
        targetNorm: String
    ): ResolvedBookMeta? {
        val queries = buildList {
            if (isbn != null) add("isbn:$isbn")
            if (title.isNotBlank()) {
                val authorPart = author?.extractLastName()?.let { "+inauthor:$it" }.orEmpty()
                add("intitle:$title$authorPart")
            }
        }

        val authorLast = author?.extractLastName()
        for (q in queries) {
            val url = "https://www.googleapis.com/books/v1/volumes".toHttpUrl().newBuilder()
                .addQueryParameter("q", q)
                .addQueryParameter("maxResults", "5")
                .addQueryParameter("printType", "books")
                .build()
                .toString()

            val request = Request.Builder().url(url).get().build()
            val response = runCatching { client.newCall(request).execute() }.getOrNull() ?: continue
            response.use { res ->
                if (res.code == 429) {
                    googleBooksCooldownUntilMs = System.currentTimeMillis() + 5 * 60_000L
                    return null
                }
                if (!res.isSuccessful) return@use
                val body = res.body?.string() ?: return@use
                val items = runCatching { JSONObject(body).optJSONArray("items") }.getOrNull() ?: return@use

                var bestScore = -1
                var bestMeta: ResolvedBookMeta? = null
                for (i in 0 until items.length()) {
                    val volumeInfo = items.optJSONObject(i)?.optJSONObject("volumeInfo") ?: continue
                    val volTitle = volumeInfo.optString("title")
                    val authorsArr = volumeInfo.optJSONArray("authors")
                    val volAuthors = if (authorsArr != null) {
                        (0 until authorsArr.length()).joinToString(" ") { authorsArr.optString(it) }
                    } else ""

                    val imageLinks = volumeInfo.optJSONObject("imageLinks")
                    val rawThumb = imageLinks?.optString("thumbnail")?.takeIf { it.isNotBlank() }
                        ?: imageLinks?.optString("smallThumbnail")?.takeIf { it.isNotBlank() }
                        ?: continue

                    val score = if (q.startsWith("isbn:")) 15 else scoreCandidate(volTitle, volAuthors, targetNorm, authorLast)
                    if (!q.startsWith("isbn:") && score < 8) continue

                    if (score > bestScore) {
                        bestScore = score
                        val cleanUrl = rawThumb
                            .replace("http://", "https://")
                            .replace("&edge=curl", "")
                            .replace("zoom=5", "zoom=1")
                        bestMeta = ResolvedBookMeta(
                            coverUrl = cleanUrl,
                            firstPublishYear = extractYear(volumeInfo.optString("publishedDate")),
                            pageCount = volumeInfo.optInt("pageCount", 0)
                        )
                    }
                }
                if (bestMeta != null) return bestMeta
            }
        }
        return null
    }

    private fun fetchWikimediaBookCover(title: String, author: String?): String {
        if (title.isBlank()) return ""
        val url = "https://www.wikidata.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "wbsearchentities")
            .addQueryParameter("search", title)
            .addQueryParameter("language", "en")
            .addQueryParameter("limit", "5")
            .addQueryParameter("format", "json")
            .build()
            .toString()

        val request = Request.Builder().url(url).get().build()
        val searchJson = runCatching {
            client.newCall(request).execute().use { res ->
                if (res.code == 429) {
                    wikidataCooldownUntilMs = System.currentTimeMillis() + 5 * 60_000L
                    return ""
                }
                if (!res.isSuccessful) return@use null
                JSONObject(res.body?.string() ?: return@use null)
            }
        }.getOrNull() ?: return ""

        val searchArr = searchJson.optJSONArray("search") ?: return ""
        val authorLast = author?.extractLastName()
        val ids = mutableListOf<String>()
        for (i in 0 until searchArr.length()) {
            val obj = searchArr.optJSONObject(i) ?: continue
            val desc = obj.optString("description").lowercase(Locale.US)
            val id = obj.optString("id")
            if (id.isBlank()) continue
            val matchesBook = desc.contains("novel") || desc.contains("book") || desc.contains("novella")
            if (matchesBook && (authorLast.isNullOrEmpty() || desc.contains(authorLast))) {
                ids.add(id)
            }
        }
        if (ids.isEmpty()) return ""

        val entitiesUrl = "https://www.wikidata.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "wbgetentities")
            .addQueryParameter("ids", ids.take(3).joinToString("|"))
            .addQueryParameter("props", "claims")
            .addQueryParameter("format", "json")
            .build()
            .toString()
        val entitiesJson = getJson(entitiesUrl) ?: return ""
        val entities = entitiesJson.optJSONObject("entities") ?: return ""
        for (id in ids) {
            val p18 = entities.optJSONObject(id)
                ?.optJSONObject("claims")
                ?.optJSONArray("P18")
                ?.optJSONObject(0)
                ?.optJSONObject("mainsnak")
                ?.optJSONObject("datavalue")
                ?.optString("value")
                ?.takeIf { it.isNotBlank() }
                ?: continue
            val encoded = java.net.URLEncoder.encode(p18.replace(" ", "_"), "UTF-8")
            return "https://commons.wikimedia.org/wiki/Special:FilePath/$encoded?width=400"
        }
        return ""
    }

    private fun JSONObject.text(key: String): String = (opt(key) as? String)?.trim().orEmpty()

    private fun parseIsbnFromGoogle(volumeInfo: JSONObject): String {
        val ids = volumeInfo.optJSONArray("industryIdentifiers") ?: return ""
        var isbn13 = ""
        var isbn10 = ""
        for (j in 0 until ids.length()) {
            val id = ids.optJSONObject(j) ?: continue
            val value = id.text("identifier").replace("-", "").replace(" ", "")
            if (value.isBlank()) continue
            when (id.text("type")) {
                "ISBN_13" -> isbn13 = value
                "ISBN_10" -> isbn10 = value
            }
        }
        return isbn13.ifBlank { isbn10 }
    }

    private fun googleVolumeToResult(volumeInfo: JSONObject): SearchBookResult? {
        val title = volumeInfo.text("title")
        if (title.isBlank()) return null
        val authorsArr = volumeInfo.optJSONArray("authors")
        val authors = if (authorsArr != null) {
            (0 until authorsArr.length()).joinToString(", ") { authorsArr.optString(it).trim() }.trim()
        } else ""
        val imageLinks = volumeInfo.optJSONObject("imageLinks")
        val thumbRaw = imageLinks?.text("thumbnail").orEmpty().ifBlank { imageLinks?.text("smallThumbnail").orEmpty() }
        val cover = if (thumbRaw.isNotBlank()) {
            thumbRaw.replace("http://", "https://")
                .replace("&edge=curl", "")
                .replace("zoom=5", "zoom=1")
        } else ""
        val cats = volumeInfo.optJSONArray("categories")
        val subjects = if (cats != null) {
            (0 until minOf(cats.length(), 6)).map { cats.optString(it).trim() }.filter { it.isNotBlank() }
        } else emptyList()
        return SearchBookResult(
            key = "",
            title = title,
            authors = authors.ifBlank { "Unknown Author" },
            firstPublishYear = extractYear(volumeInfo.text("publishedDate")),
            isbn = parseIsbnFromGoogle(volumeInfo),
            coverId = null,
            pageCount = volumeInfo.optInt("pageCount", 0),
            subjects = subjects,
            description = volumeInfo.text("description"),
            directCoverUrl = cover
        )
    }

    /** Extra search results from Google Books and Apple Books, used with Open Library. */
    suspend fun searchExtraSources(query: String, filter: SearchFilter): List<SearchBookResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val google = fetchGoogleBooksSearch(trimmed, filter)
        val apple = fetchAppleBooksSearch(trimmed, filter)
        google + apple
    }

    private fun fetchGoogleBooksSearch(query: String, filter: SearchFilter): List<SearchBookResult> {
        if (System.currentTimeMillis() < googleBooksCooldownUntilMs) return emptyList()
        val q = when (filter) {
            SearchFilter.ALL -> query
            SearchFilter.TITLE -> "intitle:$query"
            SearchFilter.AUTHOR -> "inauthor:$query"
            SearchFilter.ISBN -> "isbn:${query.replace("-", "").replace(" ", "")}"
        }
        val url = "https://www.googleapis.com/books/v1/volumes".toHttpUrl().newBuilder()
            .addQueryParameter("q", q)
            .addQueryParameter("maxResults", "25")
            .addQueryParameter("printType", "books")
            .build()
            .toString()
        val request = Request.Builder().url(url).get().build()
        val response = runCatching { client.newCall(request).execute() }.getOrNull() ?: return emptyList()
        val out = mutableListOf<SearchBookResult>()
        response.use { res ->
            if (res.code == 429) {
                googleBooksCooldownUntilMs = System.currentTimeMillis() + 5 * 60_000L
                return emptyList()
            }
            if (!res.isSuccessful) return emptyList()
            val items = runCatching {
                JSONObject(res.body?.string().orEmpty()).optJSONArray("items")
            }.getOrNull() ?: return emptyList()
            for (i in 0 until items.length()) {
                val volumeInfo = items.optJSONObject(i)?.optJSONObject("volumeInfo") ?: continue
                googleVolumeToResult(volumeInfo)?.let { out.add(it) }
            }
        }
        return out
    }

    private fun fetchAppleBooksSearch(query: String, filter: SearchFilter): List<SearchBookResult> {
        val term = if (filter == SearchFilter.ISBN) query.replace("-", "").replace(" ", "") else query
        if (term.isBlank()) return emptyList()
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", term)
            .addQueryParameter("entity", "ebook")
            .addQueryParameter("limit", "25")
            .addQueryParameter("country", "US")
            .build()
            .toString()
        val results = getJson(url)?.optJSONArray("results") ?: return emptyList()
        val out = mutableListOf<SearchBookResult>()
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val title = item.text("trackName")
            if (title.isBlank()) continue
            val description = item.text("description")
            val art = item.text("artworkUrl100")
            if (description.isBlank() && art.isBlank()) continue
            val cover = art.replace("http://", "https://").replace("100x100bb", "600x600bb")
            val genres = item.optJSONArray("genres")
            val subjects = if (genres != null) {
                (0 until minOf(genres.length(), 6))
                    .map { genres.optString(it).trim() }
                    .filter { it.isNotBlank() && it != "Books" }
            } else emptyList()
            out.add(
                SearchBookResult(
                    key = "",
                    title = title,
                    authors = item.text("artistName").ifBlank { "Unknown Author" },
                    firstPublishYear = extractYear(item.text("releaseDate")),
                    isbn = "",
                    coverId = null,
                    pageCount = 0,
                    subjects = subjects,
                    description = description,
                    directCoverUrl = cover
                )
            )
        }
        return out
    }

    /**
     * Finds a description from Google Books, then Apple Books. Used when Open Library
     * has no description, common for new and best-selling books.
     */
    suspend fun fetchDescription(title: String, author: String, isbnRaw: String): String = withContext(Dispatchers.IO) {
        val cleanIsbn = normalizeIsbn(isbnRaw)
        val cleanAuthor = author.trim().takeIf { it.isNotBlank() && !it.equals("Unknown Author", ignoreCase = true) }
        val authorLast = cleanAuthor?.extractLastName()
        val targetNorm = normalizeText(cleanTitleForSearch(title))

        val google = fetchGoogleDescription(cleanIsbn, title, authorLast, targetNorm)
        if (google.isNotBlank()) return@withContext google
        return@withContext fetchAppleDescription(cleanIsbn, title, cleanAuthor, authorLast, targetNorm)
    }

    private fun fetchGoogleDescription(
        isbn: String?,
        title: String,
        authorLast: String?,
        targetNorm: String
    ): String {
        if (System.currentTimeMillis() < googleBooksCooldownUntilMs) return ""
        val queries = buildList {
            if (isbn != null) add("isbn:$isbn")
            if (title.isNotBlank()) {
                val authorPart = authorLast?.let { "+inauthor:$it" }.orEmpty()
                add("intitle:${title.trim()}$authorPart")
            }
        }
        for (q in queries) {
            val url = "https://www.googleapis.com/books/v1/volumes".toHttpUrl().newBuilder()
                .addQueryParameter("q", q)
                .addQueryParameter("maxResults", "5")
                .addQueryParameter("printType", "books")
                .build()
                .toString()
            val request = Request.Builder().url(url).get().build()
            val response = runCatching { client.newCall(request).execute() }.getOrNull() ?: continue
            var rateLimited = false
            val found = response.use { res ->
                if (res.code == 429) {
                    googleBooksCooldownUntilMs = System.currentTimeMillis() + 5 * 60_000L
                    rateLimited = true
                    return@use ""
                }
                if (!res.isSuccessful) return@use ""
                val items = runCatching {
                    JSONObject(res.body?.string().orEmpty()).optJSONArray("items")
                }.getOrNull() ?: return@use ""
                val isIsbnQuery = q.startsWith("isbn:")
                var bestScore = -1
                var bestDescription = ""
                for (i in 0 until items.length()) {
                    val volumeInfo = items.optJSONObject(i)?.optJSONObject("volumeInfo") ?: continue
                    val description = volumeInfo.text("description")
                    if (description.isBlank()) continue
                    val authorsArr = volumeInfo.optJSONArray("authors")
                    val volAuthors = if (authorsArr != null) {
                        (0 until authorsArr.length()).joinToString(" ") { authorsArr.optString(it) }
                    } else ""
                    val score = if (isIsbnQuery) 15 else scoreCandidate(volumeInfo.text("title"), volAuthors, targetNorm, authorLast)
                    if (!isIsbnQuery && score < 8) continue
                    if (score > bestScore) {
                        bestScore = score
                        bestDescription = description
                    }
                }
                bestDescription
            }
            if (found.isNotBlank()) return found
            if (rateLimited) break
        }
        return ""
    }

    private fun fetchAppleDescription(
        isbn: String?,
        title: String,
        author: String?,
        authorLast: String?,
        targetNorm: String
    ): String {
        if (isbn != null) {
            val lookupUrl = "https://itunes.apple.com/lookup".toHttpUrl().newBuilder()
                .addQueryParameter("isbn", isbn)
                .build()
                .toString()
            val fromLookup = parseAppleDescriptionJson(getJson(lookupUrl), targetNorm, authorLast, requireStrongMatch = false)
            if (fromLookup.isNotBlank()) return fromLookup
        }
        val term = listOfNotNull(title.takeIf { it.isNotBlank() }, author).joinToString(" ")
        if (term.isBlank()) return ""
        val searchUrl = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", term)
            .addQueryParameter("entity", "ebook")
            .addQueryParameter("limit", "10")
            .addQueryParameter("country", "US")
            .build()
            .toString()
        return parseAppleDescriptionJson(getJson(searchUrl), targetNorm, authorLast, requireStrongMatch = true)
    }

    private fun parseAppleDescriptionJson(
        json: JSONObject?,
        targetNorm: String,
        authorLast: String?,
        requireStrongMatch: Boolean
    ): String {
        val results = json?.optJSONArray("results") ?: return ""
        var bestScore = -1
        var bestDescription = ""
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val description = item.text("description")
            if (description.isBlank()) continue
            val score = scoreCandidate(item.text("trackName"), item.text("artistName"), targetNorm, authorLast)
            if (requireStrongMatch && score < 8) continue
            if (score > bestScore) {
                bestScore = score
                bestDescription = description
            }
        }
        return bestDescription
    }

    private fun verifyImageUrl(url: String): Boolean {
        val request = Request.Builder().url(url).head().build()
        return runCatching {
            client.newCall(request).execute().use { res ->
                val type = res.header("Content-Type").orEmpty()
                res.isSuccessful && type.startsWith("image/", ignoreCase = true)
            }
        }.getOrDefault(false)
    }

    private fun getJson(url: String): JSONObject? {
        val request = Request.Builder().url(url).get().build()
        return runCatching {
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val body = res.body?.string() ?: return@use null
                JSONObject(body)
            }
        }.getOrNull()
    }

    private fun pickBestSearchDoc(
        docs: List<SearchBookResult>,
        targetNorm: String,
        authorHint: String?
    ): SearchBookResult? {
        if (docs.isEmpty()) return null
        val authorLast = authorHint?.extractLastName()
        return docs
            .map { doc ->
                val matchScore = scoreCandidate(doc.title, doc.authors, targetNorm, authorLast)
                val rank = matchScore + (if (doc.coverId != null) 4 else 0) + (if (doc.firstPublishYear != null) 1 else 0)
                Triple(doc, matchScore, rank)
            }
            .filter { (_, matchScore, _) -> matchScore >= 6 }
            .maxByOrNull { (_, _, rank) -> rank }
            ?.first
    }

    private fun scoreCandidate(
        candTitleRaw: String,
        candAuthorsRaw: String,
        targetNorm: String,
        authorLast: String?
    ): Int {
        val candNorm = normalizeText(cleanTitleForSearch(candTitleRaw))
        var score = 0
        when {
            candNorm == targetNorm && targetNorm.isNotEmpty() -> score += 10
            targetNorm.isNotEmpty() && (candNorm.startsWith(targetNorm) || targetNorm.startsWith(candNorm)) -> score += 6
            targetNorm.isNotEmpty() && (candNorm.contains(targetNorm) || targetNorm.contains(candNorm)) -> score += 3
        }
        if (!authorLast.isNullOrEmpty() && candAuthorsRaw.lowercase(Locale.US).contains(authorLast)) {
            score += 5
        }
        return score
    }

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

    private fun cleanTitleForSearch(raw: String): String {
        val full = stripParentheticals(raw)
        val beforeColon = full.substringBefore(":").trim()
        // Keep franchise colon titles intact (e.g. "Halo: First Strike", "Star Wars: Thrawn")
        return if (beforeColon.isNotBlank() && beforeColon.split(" ").size >= 3) {
            beforeColon
        } else {
            full
        }
    }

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

    private fun extractYear(raw: String): Int? =
        Regex("\\b(1[5-9]\\d{2}|20\\d{2})\\b").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
}
