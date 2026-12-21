package com.fireguide.tv.data

import android.content.Context
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.File

/**
 * Looks up scores through OMDb (omdbapi.com). OMDb includes a Rotten Tomatoes percentage for many
 * movies but generally not for TV series, so the badge falls back to the IMDb score.
 * Results (including "nothing found") are cached on disk to stay inside OMDb's free daily limit.
 */
class RatingsRepo(private val ctx: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val file get() = File(ctx.filesDir, "ratings.json")
    private val serializer = MapSerializer(String.serializer(), RatingInfo.serializer())
    private val cache = HashMap<String, RatingInfo>()
    private var loaded = false
    private var blockedUntil = 0L

    companion object {
        private const val DAY = 24L * 60 * 60 * 1000
        fun key(title: String, year: Int, series: Boolean) =
            (if (series) "s|" else "m|") + OscarList.norm(title) + "|" + year
    }

    @Synchronized
    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        runCatching {
            if (file.exists()) cache.putAll(json.decodeFromString(serializer, file.readText()))
        }
    }

    @Synchronized
    fun peek(key: String): RatingInfo? { ensureLoaded(); return cache[key] }

    @Synchronized
    private fun store(key: String, info: RatingInfo) {
        cache[key] = info
        runCatching { file.writeText(json.encodeToString(serializer, cache)) }
    }

    /** Network call; run off the main thread. Returns null if skipped or the quota is used up. */
    fun fetch(title: String, year: Int, series: Boolean, apiKey: String): RatingInfo? {
        if (apiKey.isBlank()) return null
        val k = key(title, year, series)
        val existing = peek(k)
        val now = System.currentTimeMillis()
        if (existing != null) {
            val ttl = if (existing.rt != null || existing.imdb != null) 30 * DAY else 7 * DAY
            if (now - existing.checked < ttl) return existing
        }
        if (now < blockedUntil) return existing

        val url = "https://www.omdbapi.com/".toHttpUrl().newBuilder()
            .addQueryParameter("apikey", apiKey.trim())
            .addQueryParameter("t", title)
            .addQueryParameter("type", if (series) "series" else "movie")
            .apply { if (year > 0) addQueryParameter("y", year.toString()) }
            .build()
        return try {
            val resp = XtreamApi.http.newCall(Request.Builder().url(url).build()).execute()
            val text = try { resp.body?.string() ?: "" } finally { resp.close() }
            val o = Json.parseToJsonElement(text).jsonObject
            val ok = o["Response"]?.jsonPrimitive?.content.equals("True", ignoreCase = true)
            if (!ok) {
                val err = o["Error"]?.jsonPrimitive?.content ?: ""
                if (err.contains("limit", ignoreCase = true)) {
                    blockedUntil = now + 12 * 60 * 60 * 1000
                    return existing
                }
                val none = RatingInfo(checked = now)
                store(k, none)
                none
            } else {
                var rt: String? = null
                o["Ratings"]?.jsonArray?.forEach { r ->
                    val ro = r.jsonObject
                    if (ro["Source"]?.jsonPrimitive?.content == "Rotten Tomatoes") rt = ro["Value"]?.jsonPrimitive?.content
                }
                val imdb = o["imdbRating"]?.jsonPrimitive?.content?.takeIf { it != "N/A" }
                val info = RatingInfo(rt = rt?.takeIf { it != "N/A" }, imdb = imdb, checked = now)
                store(k, info)
                info
            }
        } catch (e: Exception) {
            existing
        }
    }
}
