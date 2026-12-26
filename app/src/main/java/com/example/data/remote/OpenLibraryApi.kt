package com.example.data.remote

import com.example.data.model.SearchBookResult
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class OpenLibrarySearchResponse(
    @param:Json(name = "numFound") val numFound: Int = 0,
    @param:Json(name = "docs") val docs: List<OpenLibraryDoc> = emptyList()
)

@JsonClass(generateAdapter = true)
data class OpenLibraryDoc(
    @param:Json(name = "key") val key: String = "",
    @param:Json(name = "title") val title: String = "",
    @param:Json(name = "author_name") val authorName: List<String>? = null,
    @param:Json(name = "first_publish_year") val firstPublishYear: Int? = null,
    @param:Json(name = "isbn") val isbn: List<String>? = null,
    @param:Json(name = "cover_i") val coverId: Int? = null,
    @param:Json(name = "number_of_pages_median") val pageCountMedian: Int? = null,
    @param:Json(name = "subject") val subjects: List<String>? = null,
    @param:Json(name = "series") val series: List<String>? = null
) {
    fun toSearchBookResult(): SearchBookResult {
        val preferredIsbn = isbn.orEmpty()
            .firstOrNull { it.length == 13 && it.all(Char::isDigit) }
            ?: isbn.orEmpty().firstOrNull().orEmpty()

        val rawSeries = series.orEmpty().firstOrNull { it.isNotBlank() }
            ?: subjects.orEmpty()
                .firstOrNull { it.startsWith("series:", ignoreCase = true) }
                ?.substringAfter(":")
                ?.replace('_', ' ')
                .orEmpty()

        val cleanedSeries = OpenLibraryClient.cleanSeriesName(rawSeries)

        return SearchBookResult(
            key = key,
            title = title.ifBlank { "Untitled" },
            authors = authorName.orEmpty().joinToString(", ").ifBlank { "Unknown Author" },
            firstPublishYear = firstPublishYear,
            isbn = preferredIsbn,
            coverId = coverId,
            pageCount = pageCountMedian ?: 0,
            subjects = subjects.orEmpty().take(6),
            series = cleanedSeries
        )
    }
}

interface OpenLibraryService {
    @GET("search.json")
    suspend fun searchBooks(
        @Query("q") query: String? = null,
        @Query("title") title: String? = null,
        @Query("author") author: String? = null,
        @Query("isbn") isbn: String? = null,
        @Query("fields") fields: String = "key,title,author_name,first_publish_year,isbn,cover_i,number_of_pages_median,subject,series",
        @Query("limit") limit: Int = 25
    ): OpenLibrarySearchResponse

    @GET("works/{workId}.json")
    suspend fun getWorkDetails(
        @Path("workId") workId: String
    ): Map<String, Any?>
}

object OpenLibraryClient {
    private const val BASE_URL = "https://openlibrary.org/"

    private val userAgentInterceptor = Interceptor { chain ->
        val request = chain.request().newBuilder()
            .header("User-Agent", "FolioStoryGraphCompanion/1.0 (Android)")
            .build()
        chain.proceed(request)
    }

    private val okHttpClient: OkHttpClient by lazy {
        val dispatcher = okhttp3.Dispatcher().apply {
            maxRequests = 16
            maxRequestsPerHost = 6
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .addInterceptor(userAgentInterceptor)
            .addNetworkInterceptor(com.example.data.FolioHttpCache.offlineFriendlyApiCacheInterceptor)
            .apply { com.example.data.FolioHttpCache.apiCache?.let { cache(it) } }
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .build()
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    val service: OpenLibraryService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OpenLibraryService::class.java)
    }

    fun cleanSeriesName(raw: String): String {
        return raw
            .replace(Regex("\\s*[;,(]?\\s*(book|vol\\.?|volume|#)\\s*\\d+.*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*;.*$"), "")
            .trim()
            .trim('(', ')', ',', ';', '-')
            .trim()
    }

    fun extractDescription(workPayload: Map<String, Any?>): String {
        val raw = workPayload["description"] ?: return ""
        return when (raw) {
            is String -> raw.trim()
            is Map<*, *> -> (raw["value"] as? String)?.trim().orEmpty()
            else -> ""
        }
    }
}
