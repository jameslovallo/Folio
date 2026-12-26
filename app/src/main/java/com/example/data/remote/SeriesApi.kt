package com.example.data.remote

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ResolvedSeries(
    val seriesId: String,
    val seriesName: String,
    val seriesOrder: Double? = null,
    val publishYear: Int? = null
)

data class SeriesWorkPart(
    val wikidataId: String,
    val title: String,
    val openLibraryWorkId: String,
    val order: Double?,
    val publishYear: Int?
)

/**
 * Queries Wikidata's free Action API (no API key) to resolve book series titles
 * and structured reading order (P179 / P527 / P1545) with Open Library work IDs (P648).
 */
object WikidataSeriesClient {
    private const val API_URL = "https://www.wikidata.org/w/api.php"

    @Volatile
    private var cooldownUntilMs: Long = 0L

    private val client: OkHttpClient by lazy {
        val ua = Interceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", "FolioBookApp/1.0 (Android; reading tracker)")
                    .build()
            )
        }
        OkHttpClient.Builder()
            .addInterceptor(ua)
            .addNetworkInterceptor(com.example.data.FolioHttpCache.offlineFriendlyApiCacheInterceptor)
            .apply { com.example.data.FolioHttpCache.apiCache?.let { cache(it) } }
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun resolveSeries(title: String, author: String): ResolvedSeries? {
        if (System.currentTimeMillis() < cooldownUntilMs) return null
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return null

        val searchJson = getJson(
            "action" to "wbsearchentities",
            "search" to cleanTitle,
            "language" to "en",
            "limit" to "6",
            "format" to "json"
        ) ?: return null

        val searchArr = searchJson.optJSONArray("search") ?: return null
        val ids = mutableListOf<String>()
        val descriptions = mutableMapOf<String, String>()
        for (i in 0 until searchArr.length()) {
            val obj = searchArr.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            if (id.isNotBlank()) {
                ids.add(id)
                descriptions[id] = obj.optString("description").lowercase(Locale.US)
            }
        }
        if (ids.isEmpty()) return null

        val entitiesJson = getJson(
            "action" to "wbgetentities",
            "ids" to ids.joinToString("|"),
            "props" to "labels|descriptions|claims",
            "languages" to "en",
            "format" to "json"
        ) ?: return null

        val entities = entitiesJson.optJSONObject("entities") ?: return null
        val authorLast = author.trim().split(" ", ",").lastOrNull { it.length >= 3 }?.lowercase(Locale.US).orEmpty()

        data class SeriesClaim(val id: String, val order: Double?)
        data class CandidateWork(val seriesClaims: List<SeriesClaim>, val publishYear: Int?, val authorMatch: Boolean)

        val candidates = mutableListOf<CandidateWork>()
        for (id in ids) {
            val entity = entities.optJSONObject(id) ?: continue
            val claims = entity.optJSONObject("claims") ?: continue
            val p179 = claims.optJSONArray("P179") ?: continue

            val seriesClaims = mutableListOf<SeriesClaim>()
            for (j in 0 until p179.length()) {
                val stmt = p179.optJSONObject(j) ?: continue
                val sid = extractEntityId(stmt) ?: continue
                if (seriesClaims.none { it.id == sid }) {
                    seriesClaims.add(SeriesClaim(sid, extractOrdinal(stmt)))
                }
            }
            if (seriesClaims.isEmpty()) continue

            val desc = descriptions[id].orEmpty()
            val looksLiterary = desc.contains("novel") || desc.contains("book") ||
                desc.contains("novella") || desc.contains("story") || desc.contains("series") ||
                claims.has("P648") || claims.has("P212")
            if (!looksLiterary) continue

            val pubYear = extractPublicationYear(claims.optJSONArray("P577"))
            val authorMatch = authorLast.isNotEmpty() && desc.contains(authorLast)
            candidates.add(CandidateWork(seriesClaims, pubYear, authorMatch))
        }

        val chosenWork = candidates.firstOrNull { it.authorMatch } ?: candidates.firstOrNull() ?: return null
        val allSeriesIds = chosenWork.seriesClaims.map { it.id }.distinct()
        val seriesJson = getJson(
            "action" to "wbgetentities",
            "ids" to allSeriesIds.joinToString("|"),
            "props" to "labels|descriptions",
            "languages" to "en",
            "format" to "json"
        ) ?: return null
        val seriesEntities = seriesJson.optJSONObject("entities") ?: return null

        // Pick the best labeled series entity — skipping items with blank English labels (e.g. Halo Q1747150)
        // and preferring overarching book/novel series over sub-trilogies.
        data class ScoredSeries(val id: String, val name: String, val order: Double?, val score: Int)
        val bestSeries = chosenWork.seriesClaims.mapNotNull { claim ->
            val ent = seriesEntities.optJSONObject(claim.id) ?: return@mapNotNull null
            val label = ent.optJSONObject("labels")?.optJSONObject("en")?.optString("value")?.trim().orEmpty()
            if (label.isBlank()) return@mapNotNull null
            val desc = ent.optJSONObject("descriptions")?.optJSONObject("en")?.optString("value")?.lowercase(Locale.US).orEmpty()
            var score = 0
            if (desc.contains("book series") || desc.contains("novel series")) score += 6
            else if (desc.contains("series") || desc.contains("franchise")) score += 4
            if (cleanTitle.startsWith("$label:", ignoreCase = true)) score += 8
            if (claim.order != null) score += 2
            ScoredSeries(claim.id, label, claim.order, score)
        }.maxByOrNull { it.score } ?: return null

        return ResolvedSeries(
            seriesId = bestSeries.id,
            seriesName = bestSeries.name,
            seriesOrder = bestSeries.order,
            publishYear = chosenWork.publishYear
        )
    }

    fun fetchSeriesParts(seriesId: String): List<SeriesWorkPart> {
        if (seriesId.isBlank()) return emptyList()

        val seriesJson = getJson(
            "action" to "wbgetentities",
            "ids" to seriesId,
            "props" to "claims",
            "languages" to "en",
            "format" to "json"
        ) ?: return emptyList()

        val p527 = seriesJson.optJSONObject("entities")
            ?.optJSONObject(seriesId)
            ?.optJSONObject("claims")
            ?.optJSONArray("P527")
            ?: return emptyList()

        val partIds = mutableListOf<String>()
        val ordinalFromSeries = mutableMapOf<String, Double>()
        for (i in 0 until p527.length()) {
            val stmt = p527.optJSONObject(i) ?: continue
            val partId = extractEntityId(stmt) ?: continue
            if (!partIds.contains(partId)) {
                partIds.add(partId)
            }
            extractOrdinal(stmt)?.let { ordinalFromSeries[partId] = it }
        }
        if (partIds.isEmpty()) return emptyList()

        val limitedIds = partIds.take(40)
        val partsJson = getJson(
            "action" to "wbgetentities",
            "ids" to limitedIds.joinToString("|"),
            "props" to "labels|claims",
            "languages" to "en",
            "format" to "json"
        ) ?: return emptyList()

        val entities = partsJson.optJSONObject("entities") ?: return emptyList()
        val results = mutableListOf<SeriesWorkPart>()

        for ((index, partId) in limitedIds.withIndex()) {
            val entity = entities.optJSONObject(partId) ?: continue
            val title = entity.optJSONObject("labels")
                ?.optJSONObject("en")
                ?.optString("value")
                ?.takeIf { it.isNotBlank() }
                ?: continue

            val claims = entity.optJSONObject("claims") ?: JSONObject()
            val olWorkId = extractStringClaim(claims.optJSONArray("P648"))
            val pubYear = extractPublicationYear(claims.optJSONArray("P577"))
            val ordinal = ordinalFromSeries[partId]
                ?: extractSeriesOrdinalFromPart(claims.optJSONArray("P179"), seriesId)
                ?: (index + 1).toDouble().takeIf { ordinalFromSeries.isEmpty() && pubYear == null }

            results.add(
                SeriesWorkPart(
                    wikidataId = partId,
                    title = title,
                    openLibraryWorkId = olWorkId,
                    order = ordinal,
                    publishYear = pubYear
                )
            )
        }

        // Sort strictly by explicit series ordinal first, then earliest publication year
        return results.sortedWith(
            compareBy<SeriesWorkPart>(
                { it.order ?: Double.MAX_VALUE },
                { it.publishYear ?: Int.MAX_VALUE },
                { it.title.lowercase(Locale.US) }
            )
        )
    }

    private fun getJson(vararg params: Pair<String, String>): JSONObject? {
        val urlBuilder = API_URL.toHttpUrl().newBuilder()
        params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val request = Request.Builder().url(urlBuilder.build()).get().build()
        return runCatching {
            client.newCall(request).execute().use { res ->
                if (res.code == 429) {
                    cooldownUntilMs = System.currentTimeMillis() + 5 * 60_000L
                    return@use null
                }
                if (!res.isSuccessful) return@use null
                val body = res.body?.string() ?: return@use null
                JSONObject(body)
            }
        }.getOrNull()
    }

    private fun extractEntityId(statement: JSONObject?): String? {
        return statement?.optJSONObject("mainsnak")
            ?.optJSONObject("datavalue")
            ?.optJSONObject("value")
            ?.optString("id")
            ?.takeIf { it.isNotBlank() }
    }

    private fun extractStringClaim(arr: JSONArray?): String {
        val obj = arr?.optJSONObject(0) ?: return ""
        return obj.optJSONObject("mainsnak")
            ?.optJSONObject("datavalue")
            ?.optString("value")
            .orEmpty()
    }

    private fun extractPublicationYear(arr: JSONArray?): Int? {
        val raw = arr?.optJSONObject(0)
            ?.optJSONObject("mainsnak")
            ?.optJSONObject("datavalue")
            ?.optJSONObject("value")
            ?.optString("time")
            ?: return null
        // Format: "+2010-08-31T00:00:00Z"
        return Regex("[+-]?(\\d{4})").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun extractOrdinal(statement: JSONObject?): Double? {
        val raw = statement?.optJSONObject("qualifiers")
            ?.optJSONArray("P1545")
            ?.optJSONObject(0)
            ?.optJSONObject("datavalue")
            ?.optString("value")
            ?: return null
        return raw.trim().toDoubleOrNull()
    }

    private fun extractSeriesOrdinalFromPart(p179: JSONArray?, seriesId: String): Double? {
        if (p179 == null) return null
        for (i in 0 until p179.length()) {
            val stmt = p179.optJSONObject(i) ?: continue
            if (extractEntityId(stmt) == seriesId) {
                return extractOrdinal(stmt)
            }
        }
        return null
    }
}
