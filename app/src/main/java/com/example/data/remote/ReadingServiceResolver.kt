package com.example.data.remote

import com.example.data.model.BookEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class ServiceFormat(val label: String) {
    EBOOK("Ebook"),
    AUDIOBOOK("Audiobook"),
    PRINT("Print")
}

data class ReadingServiceOption(
    val id: String,
    val serviceName: String,
    val format: ServiceFormat,
    val subtitle: String,
    val url: String,
    val isDirectMatch: Boolean = false
)

/**
 * Resolves print, ebook, and audiobook links for a library book using live
 * Google Books volume metadata and Open Library work links, paired with direct
 * deep-link search URLs across popular reading services.
 */
object ReadingServiceResolver {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    suspend fun findOptions(book: BookEntity): List<ReadingServiceOption> = withContext(Dispatchers.IO) {
        val cleanIsbn = book.isbnUid
            .trim()
            .replace("-", "")
            .replace(" ", "")
            .takeIf { (it.length == 10 || it.length == 13) && it.all { ch -> ch.isDigit() || ch == 'X' || ch == 'x' } }
            .orEmpty()
        val author = book.primaryAuthor.takeIf { it.isNotBlank() && it != "Unknown Author" }.orEmpty()
        val textQuery = listOf(book.title, author).filter { it.isNotBlank() }.joinToString(" ").trim()
        val isbnOrQuery = cleanIsbn.ifBlank { textQuery }
        val encodedText = encode(textQuery)
        val encodedIsbnOrText = encode(isbnOrQuery)
        val libbySlug = encode(textQuery).replace("+", "%20")

        val directOptions = fetchGoogleBooksDirectOptions(book, cleanIsbn, textQuery)

        val openLibraryUrl = if (book.openLibraryKey.startsWith("/works/")) {
            "https://openlibrary.org${book.openLibraryKey}"
        } else {
            "https://openlibrary.org/search?q=$encodedText"
        }
        val openLibraryIsDirect = book.openLibraryKey.startsWith("/works/")

        val fallbackDigital = listOf(
            ReadingServiceOption(
                id = "google_play_books_search",
                serviceName = "Google Play Books",
                format = ServiceFormat.EBOOK,
                subtitle = "Search ebooks on Google Play",
                url = "https://play.google.com/store/search?q=$encodedText&c=books"
            ),
            ReadingServiceOption(
                id = "kindle",
                serviceName = "Kindle",
                format = ServiceFormat.EBOOK,
                subtitle = "Open in Kindle Store",
                url = "https://www.amazon.com/s?k=$encodedIsbnOrText&i=digital-text"
            ),
            ReadingServiceOption(
                id = "kobo",
                serviceName = "Kobo",
                format = ServiceFormat.EBOOK,
                subtitle = "Search Kobo ebooks",
                url = "https://www.kobo.com/us/en/search?query=$encodedText"
            ),
            ReadingServiceOption(
                id = "libby_ebook",
                serviceName = "Libby",
                format = ServiceFormat.EBOOK,
                subtitle = "Borrow ebook from your library",
                url = "https://libbyapp.com/search/overdrive/search/query-$libbySlug/page-1"
            ),
            ReadingServiceOption(
                id = "open_library",
                serviceName = "Open Library",
                format = ServiceFormat.EBOOK,
                subtitle = if (openLibraryIsDirect) "Direct edition page on Open Library" else "Search Open Library",
                url = openLibraryUrl,
                isDirectMatch = openLibraryIsDirect
            )
        )

        val encodedAudioQuery = encode("$textQuery audiobook")
        val audioOptions = listOf(
            ReadingServiceOption(
                id = "google_play_books_audio",
                serviceName = "Google Play Books",
                format = ServiceFormat.AUDIOBOOK,
                subtitle = "Search audiobooks on Google Play",
                url = "https://play.google.com/store/search?q=$encodedAudioQuery&c=books"
            ),
            ReadingServiceOption(
                id = "audible",
                serviceName = "Audible",
                format = ServiceFormat.AUDIOBOOK,
                subtitle = "Listen on Audible",
                url = "https://www.audible.com/search?keywords=$encodedText"
            ),
            ReadingServiceOption(
                id = "spotify_audiobooks",
                serviceName = "Spotify",
                format = ServiceFormat.AUDIOBOOK,
                subtitle = "Search Spotify Audiobooks",
                url = "https://open.spotify.com/search/$libbySlug/audiobooks"
            ),
            ReadingServiceOption(
                id = "libby_audio",
                serviceName = "Libby",
                format = ServiceFormat.AUDIOBOOK,
                subtitle = "Borrow audiobook from your library",
                url = "https://libbyapp.com/search/overdrive/search/query-$libbySlug/page-1"
            ),
            ReadingServiceOption(
                id = "libro_fm",
                serviceName = "Libro.fm",
                format = ServiceFormat.AUDIOBOOK,
                subtitle = "Support local bookstores",
                url = "https://libro.fm/search?q=$encodedText"
            )
        )

        val printOptions = listOf(
            ReadingServiceOption(
                id = "bookshop",
                serviceName = "Bookshop.org",
                format = ServiceFormat.PRINT,
                subtitle = "Print edition from independent bookstores",
                url = "https://bookshop.org/search?keywords=$encodedIsbnOrText"
            ),
            ReadingServiceOption(
                id = "barnes_noble",
                serviceName = "Barnes & Noble",
                format = ServiceFormat.PRINT,
                subtitle = "Search print editions",
                url = "https://www.barnesandnoble.com/s/$encodedIsbnOrText"
            ),
            ReadingServiceOption(
                id = "amazon_print",
                serviceName = "Amazon Books",
                format = ServiceFormat.PRINT,
                subtitle = "Hardcover & paperback editions",
                url = "https://www.amazon.com/s?k=$encodedIsbnOrText&i=stripbooks"
            ),
            ReadingServiceOption(
                id = "worldcat",
                serviceName = "Local Library",
                format = ServiceFormat.PRINT,
                subtitle = "Find print copies near you on WorldCat",
                url = "https://search.worldcat.org/search?q=$encodedIsbnOrText"
            )
        )

        // Prefer live direct Google Books matches over generic Google Play search.
        val hasDirectPlay = directOptions.any { it.serviceName == "Google Play Books" && it.format == ServiceFormat.EBOOK }
        val digital = (directOptions + fallbackDigital.filterNot {
            hasDirectPlay && it.id == "google_play_books_search"
        }).distinctBy { "${it.serviceName}_${it.format}_${it.url}" }

        digital + audioOptions + printOptions
    }

    private fun fetchGoogleBooksDirectOptions(
        book: BookEntity,
        cleanIsbn: String,
        textQuery: String
    ): List<ReadingServiceOption> = runCatching {
        val q = if (cleanIsbn.isNotEmpty()) {
            "isbn:$cleanIsbn"
        } else {
            val author = book.primaryAuthor.takeIf { it.isNotBlank() && it != "Unknown Author" }.orEmpty()
            if (author.isNotEmpty()) "intitle:${book.title} inauthor:$author" else book.title
        }
        val url = "https://www.googleapis.com/books/v1/volumes?q=${encode(q)}&maxResults=5"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "FolioReaderAndroid/1.0")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@runCatching emptyList()
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) return@runCatching emptyList()
            val items = JSONObject(body).optJSONArray("items") ?: return@runCatching emptyList()
            val targetNorm = book.title.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
            val results = mutableListOf<ReadingServiceOption>()
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val info = item.optJSONObject("volumeInfo") ?: continue
                val volumeTitle = info.optString("title", "").trim()
                val volumeNorm = volumeTitle.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
                if (targetNorm.isNotEmpty() && volumeNorm.isNotEmpty() &&
                    !volumeNorm.contains(targetNorm) && !targetNorm.contains(volumeNorm)
                ) {
                    continue
                }
                val saleInfo = item.optJSONObject("saleInfo")
                val accessInfo = item.optJSONObject("accessInfo")
                val isEbook = saleInfo?.optBoolean("isEbook", false) == true ||
                    accessInfo?.optJSONObject("epub")?.optBoolean("isAvailable", false) == true ||
                    accessInfo?.optJSONObject("pdf")?.optBoolean("isAvailable", false) == true

                val webReaderLink = accessInfo?.optString("webReaderLink", "").orEmpty()
                val buyLink = saleInfo?.optString("buyLink", "").orEmpty()
                val infoLink = info.optString("infoLink", "").orEmpty()
                val chosenUrl = when {
                    isEbook && buyLink.isNotBlank() -> buyLink
                    webReaderLink.isNotBlank() -> webReaderLink
                    infoLink.isNotBlank() -> infoLink
                    else -> ""
                }
                if (chosenUrl.isBlank()) continue

                val format = if (isEbook) ServiceFormat.EBOOK else ServiceFormat.PRINT
                val serviceName = if (isEbook) "Google Play Books" else "Google Books"
                val subtitle = buildList {
                    add(volumeTitle.take(40))
                    val year = info.optString("publishedDate", "").take(4)
                    if (year.length == 4 && year.all { it.isDigit() }) add(year)
                    if (isEbook) add("Ebook available")
                }.joinToString(" · ")

                results.add(
                    ReadingServiceOption(
                        id = "gb_${item.optString("id", i.toString())}",
                        serviceName = serviceName,
                        format = format,
                        subtitle = subtitle.ifBlank { "Direct match on Google Books" },
                        url = chosenUrl.replace("http://", "https://"),
                        isDirectMatch = true
                    )
                )
                if (results.size >= 2) break
            }
            results
        }
    }.getOrDefault(emptyList())

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8")
}
