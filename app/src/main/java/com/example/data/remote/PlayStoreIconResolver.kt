package com.example.data.remote

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Resolves an app's official icon URL from its Google Play Store listing page
 * (`application/ld+json` `image`, with `og:image` / `itemprop="image"` fallbacks),
 * normalized to a crisp square `=s256` asset on `play-lh.googleusercontent.com`.
 *
 * Results are cached in memory and persisted in SharedPreferences with a 30-day TTL,
 * and concurrent lookups for the same package are deduplicated.
 */
object PlayStoreIconResolver {

    private const val PREFS_NAME = "play_store_icon_cache"
    private const val CACHE_TTL_MS = 30L * 24L * 60L * 60L * 1000L
    private const val PLAY_CDN_PREFIX = "https://play-lh.googleusercontent.com/"
    private const val ICON_SIZE_SUFFIX = "=s256"

    private val PACKAGE_REGEX = Regex("^[a-zA-Z0-9._]+$")
    private val LD_JSON_REGEX = Regex(
        """<script[^>]*type=["']application/ld\+json["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val OG_IMAGE_REGEX_1 = Regex(
        """<meta[^>]*property=["']og:image["'][^>]*content=["'](https://play-lh\.googleusercontent\.com/[^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val OG_IMAGE_REGEX_2 = Regex(
        """<meta[^>]*content=["'](https://play-lh\.googleusercontent\.com/[^"']+)["'][^>]*property=["']og:image["']""",
        RegexOption.IGNORE_CASE
    )
    private val ITEMPROP_IMG_REGEX_1 = Regex(
        """<img[^>]*itemprop=["']image["'][^>]*src=["'](https://play-lh\.googleusercontent\.com/[^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val ITEMPROP_IMG_REGEX_2 = Regex(
        """<img[^>]*src=["'](https://play-lh\.googleusercontent\.com/[^"']+)["'][^>]*itemprop=["']image["']""",
        RegexOption.IGNORE_CASE
    )

    private val memoryCache = ConcurrentHashMap<String, String>()
    private val inFlightLocks = ConcurrentHashMap<String, Mutex>()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun getCachedIconUrl(context: Context, packageName: String): String? {
        if (!PACKAGE_REGEX.matches(packageName)) return null
        memoryCache[packageName]?.let { return it }

        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(packageName, null)
            ?: return null

        val sep = raw.indexOf('|')
        if (sep <= 0) return null
        val savedAt = raw.substring(0, sep).toLongOrNull() ?: return null
        val url = raw.substring(sep + 1)
        if (!url.startsWith(PLAY_CDN_PREFIX)) return null
        if (System.currentTimeMillis() - savedAt > CACHE_TTL_MS) return null

        memoryCache[packageName] = url
        return url
    }

    suspend fun resolveIconUrl(context: Context, packageName: String): String? =
        withContext(Dispatchers.IO) {
            if (!PACKAGE_REGEX.matches(packageName)) return@withContext null
            val appContext = context.applicationContext
            getCachedIconUrl(appContext, packageName)?.let { return@withContext it }

            val mutex = inFlightLocks.computeIfAbsent(packageName) { Mutex() }
            mutex.withLock {
                getCachedIconUrl(appContext, packageName)?.let { return@withLock it }
                val fetched = fetchIconUrlFromListing(packageName)
                if (fetched != null) {
                    memoryCache[packageName] = fetched
                    appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(packageName, "${System.currentTimeMillis()}|$fetched")
                        .apply()
                }
                fetched
            }
        }

    private fun fetchIconUrlFromListing(packageName: String): String? = runCatching {
        val url = "https://play.google.com/store/apps/details?id=$packageName&hl=en&gl=US"
        val request = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@runCatching null
            val html = response.body?.string().orEmpty()
            if (html.isBlank()) return@runCatching null
            extractIconUrl(html)
        }
    }.getOrNull()

    private fun extractIconUrl(html: String): String? {
        // 1. Prefer JSON-LD SoftwareApplication.image (official square app icon).
        for (match in LD_JSON_REGEX.findAll(html)) {
            val jsonText = match.groupValues.getOrNull(1)?.trim().orEmpty()
            if (jsonText.isEmpty()) continue
            val imageUrl = runCatching { JSONObject(jsonText).optString("image", "").trim() }.getOrNull()
            if (!imageUrl.isNullOrBlank() && imageUrl.startsWith(PLAY_CDN_PREFIX)) {
                return normalizeIconUrl(imageUrl)
            }
        }

        // 2. Fallback to itemprop="image" <img> tag.
        val itempropMatch = ITEMPROP_IMG_REGEX_1.find(html) ?: ITEMPROP_IMG_REGEX_2.find(html)
        if (itempropMatch != null) {
            val url = itempropMatch.groupValues[1].trim()
            if (url.startsWith(PLAY_CDN_PREFIX)) return normalizeIconUrl(url)
        }

        // 3. Fallback to og:image meta tag.
        val ogMatch = OG_IMAGE_REGEX_1.find(html) ?: OG_IMAGE_REGEX_2.find(html)
        if (ogMatch != null) {
            val url = ogMatch.groupValues[1].trim()
            if (url.startsWith(PLAY_CDN_PREFIX)) return normalizeIconUrl(url)
        }

        return null
    }

    private fun normalizeIconUrl(rawUrl: String): String {
        val clean = rawUrl.replace("&amp;", "&").trim()
        val eqIndex = clean.indexOf('=')
        val base = if (eqIndex > 0) clean.substring(0, eqIndex) else clean
        return "$base$ICON_SIZE_SUFFIX"
    }
}
