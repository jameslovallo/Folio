package com.example.data

import android.content.Context
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import okhttp3.Cache
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Shared persistent HTTP disk cache for Open Library, Apple Books, Google Books, and Wikidata API calls.
 */
object FolioHttpCache {
    private const val API_CACHE_BYTES = 24L * 1024L * 1024L // 24 MB
    private const val IMAGE_HTTP_CACHE_BYTES = 64L * 1024L * 1024L // 64 MB

    @Volatile
    private var apiCacheDir: File? = null

    @Volatile
    private var imageHttpCacheDir: File? = null

    @Volatile
    var apiCache: Cache? = null
        private set

    fun install(context: Context) {
        val appContext = context.applicationContext
        if (apiCache == null) {
            synchronized(this) {
                if (apiCache == null) {
                    val dir = File(appContext.cacheDir, "folio_api_cache")
                    apiCacheDir = dir
                    apiCache = Cache(dir, API_CACHE_BYTES)
                    imageHttpCacheDir = File(appContext.cacheDir, "folio_img_http_cache")
                }
            }
        }
    }

    /**
     * Builds an OkHttpClient tuned for fast parallel book-cover downloads and persistent caching.
     */
    fun createImageOkHttpClient(context: Context): OkHttpClient {
        install(context)
        val dispatcher = Dispatcher().apply {
            maxRequests = 24
            maxRequestsPerHost = 8
        }
        val ua = Interceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", "FolioBookApp/1.0 (Android; reading library)")
                    .build()
            )
        }
        val cache = imageHttpCacheDir?.let { Cache(it, IMAGE_HTTP_CACHE_BYTES) }
        return OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .addInterceptor(ua)
            .apply { if (cache != null) cache(cache) }
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /**
     * Interceptor that gently caches GET JSON responses locally even when upstream headers omit max-age,
     * keeping library metadata responsive offline and avoiding redundant network round trips.
     */
    val offlineFriendlyApiCacheInterceptor = Interceptor { chain ->
        val response = chain.proceed(chain.request())
        if (chain.request().method.equals("GET", ignoreCase = true) && response.isSuccessful) {
            val cacheControl = response.header("Cache-Control").orEmpty()
            if (cacheControl.isBlank() || cacheControl.contains("no-cache", ignoreCase = true) ||
                cacheControl.contains("max-age=0", ignoreCase = true)
            ) {
                return@Interceptor response.newBuilder()
                    .header("Cache-Control", "public, max-age=604800") // 7 days
                    .removeHeader("Pragma")
                    .build()
            }
        }
        response
    }
}

/**
 * Installs a persistent, high-capacity Coil ImageLoader (30% RAM + 256 MB disk cache)
 * and ignores short upstream cache headers so covers load instantaneously on repeat visits and offline.
 */
object FolioImageLoader {
    private const val DISK_CACHE_BYTES = 256L * 1024L * 1024L // 256 MB
    private const val MEMORY_CACHE_PERCENT = 0.30
    const val COVER_TARGET_WIDTH_PX = 360
    const val COVER_TARGET_HEIGHT_PX = 540
    const val PLAYER_COVER_TARGET_WIDTH_PX = 720
    const val PLAYER_COVER_TARGET_HEIGHT_PX = 1080

    @Volatile
    private var installed = false

    @Volatile
    private var appContext: Context? = null

    private val prefetchedUrls = LinkedHashSet<String>()

    fun install(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (installed) return
        synchronized(this) {
            if (installed) return
            val imageLoader = ImageLoader.Builder(ctx)
                .okHttpClient { FolioHttpCache.createImageOkHttpClient(ctx) }
                .memoryCache {
                    MemoryCache.Builder(ctx)
                        .maxSizePercent(MEMORY_CACHE_PERCENT)
                        .strongReferencesEnabled(true)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(File(ctx.cacheDir, "folio_cover_cache"))
                        .maxSizeBytes(DISK_CACHE_BYTES)
                        .build()
                }
                .respectCacheHeaders(false)
                .crossfade(false)
                .build()
            Coil.setImageLoader(imageLoader)
            installed = true
        }
    }

    /**
     * Aggressively warms both memory and disk caches for prioritized cover URLs.
     */
    fun prefetchCovers(urls: List<String>, maxCount: Int = 80) {
        val ctx = appContext ?: return
        val imageLoader = Coil.imageLoader(ctx)
        var queued = 0
        for (rawUrl in urls) {
            if (queued >= maxCount) break
            val url = rawUrl.trim()
            if (url.isEmpty()) continue
            val alreadyQueued = synchronized(prefetchedUrls) {
                if (prefetchedUrls.contains(url)) true else {
                    prefetchedUrls.add(url)
                    false
                }
            }
            if (alreadyQueued) continue

            val request = ImageRequest.Builder(ctx)
                .data(url)
                .memoryCacheKey(url)
                .diskCacheKey(url)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .networkCachePolicy(CachePolicy.ENABLED)
                .size(COVER_TARGET_WIDTH_PX, COVER_TARGET_HEIGHT_PX)
                .precision(Precision.INEXACT)
                .build()
            imageLoader.enqueue(request)
            queued++
        }
    }
}
