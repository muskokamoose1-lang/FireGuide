package com.fireguide.tv.data

import android.util.JsonReader
import android.util.JsonToken
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Minimal Xtream Codes client. Large lists are streamed with JsonReader so a provider with
 * tens of thousands of titles does not exhaust memory on a Fire TV.
 */
class XtreamApi(server: String, val user: String, val pass: String) {
    val base: String = normalizeBase(server)

    companion object {
        val http: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        fun normalizeBase(input: String): String {
            var s = input.trim()
            if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) s = "http://$s"
            s = s.substringBefore("/player_api.php").substringBefore("/get.php").trimEnd('/')
            return s
        }
    }

    private fun apiUrl(action: String?, extra: Map<String, String> = emptyMap()): HttpUrl {
        val b = ("$base/player_api.php").toHttpUrlOrNull()
            ?: throw IOException("The server address doesn't look right: $base")
        val nb = b.newBuilder().addQueryParameter("username", user).addQueryParameter("password", pass)
        if (action != null) nb.addQueryParameter("action", action)
        extra.forEach { (k, v) -> nb.addQueryParameter(k, v) }
        return nb.build()
    }

    fun liveUrl(id: Int, ext: String) = "$base/live/$user/$pass/$id.$ext"
    fun movieUrl(id: Int, ext: String) = "$base/movie/$user/$pass/$id.$ext"
    fun episodeUrl(id: String, ext: String) = "$base/series/$user/$pass/$id.$ext"
    fun xmltvUrl(): String = "$base/xmltv.php?username=$user&password=$pass"

    // ---- JSON helpers ---------------------------------------------------------------------

    /** Reads one JSON object into a flat string map; nested objects are skipped, scalar arrays are joined. */
    private fun readScalarMap(r: JsonReader, nested: MutableMap<String, Map<String, String>>? = null): Map<String, String> {
        val m = HashMap<String, String>(16)
        r.beginObject()
        while (r.hasNext()) {
            val k = r.nextName()
            when (r.peek()) {
                JsonToken.STRING, JsonToken.NUMBER -> m[k] = r.nextString()
                JsonToken.BOOLEAN -> m[k] = r.nextBoolean().toString()
                JsonToken.BEGIN_ARRAY -> {
                    r.beginArray()
                    val parts = ArrayList<String>()
                    while (r.hasNext()) {
                        val t = r.peek()
                        if (t == JsonToken.STRING || t == JsonToken.NUMBER) parts.add(r.nextString()) else r.skipValue()
                    }
                    r.endArray()
                    if (parts.isNotEmpty()) m[k] = parts.joinToString(", ")
                }
                JsonToken.BEGIN_OBJECT ->
                    if (nested != null) nested[k] = readScalarMap(r) else r.skipValue()
                else -> r.skipValue()
            }
        }
        r.endObject()
        return m
    }

    private fun <T> call(url: HttpUrl, block: (JsonReader) -> T): T {
        val req = Request.Builder().url(url).header("User-Agent", "FireGuide/1.0").build()
        val resp = http.newCall(req).execute()
        try {
            if (!resp.isSuccessful) throw IOException("The server answered HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("The server sent an empty reply")
            val reader = JsonReader(InputStreamReader(body.byteStream(), Charsets.UTF_8).buffered())
            reader.isLenient = true
            return block(reader)
        } finally {
            resp.close()
        }
    }

    private fun streamList(action: String, extra: Map<String, String> = emptyMap(), onItem: (Map<String, String>) -> Unit) {
        call(apiUrl(action, extra)) { r ->
            if (r.peek() != JsonToken.BEGIN_ARRAY) {
                r.skipValue()
            } else {
                r.beginArray()
                while (r.hasNext()) {
                    if (r.peek() == JsonToken.BEGIN_OBJECT) onItem(readScalarMap(r)) else r.skipValue()
                }
                r.endArray()
            }
        }
    }

    private fun categories(action: String): Map<String, String> {
        val out = HashMap<String, String>()
        streamList(action) { m ->
            val id = m["category_id"]
            if (id != null) out[id] = m["category_name"] ?: ""
        }
        return out
    }

    // ---- Endpoints --------------------------------------------------------------------------

    fun authenticate(): AccountInfo {
        return call(apiUrl(null)) { r ->
            var info: Map<String, String> = emptyMap()
            if (r.peek() != JsonToken.BEGIN_OBJECT) throw IOException("Unexpected reply from the server")
            r.beginObject()
            while (r.hasNext()) {
                val name = r.nextName()
                if (name == "user_info" && r.peek() == JsonToken.BEGIN_OBJECT) info = readScalarMap(r) else r.skipValue()
            }
            r.endObject()
            if (info.isEmpty() || info["auth"] == "0") throw IOException("Sign-in failed. Check the server, username and password.")
            AccountInfo(
                status = info["status"] ?: "Unknown",
                expires = (info["exp_date"]?.toLongOrNull() ?: 0L) * 1000L,
                maxConnections = info["max_connections"] ?: "",
                activeConnections = info["active_cons"] ?: "",
                trial = info["is_trial"] == "1",
            )
        }
    }

    fun liveCategories() = categories("get_live_categories")
    fun vodCategories() = categories("get_vod_categories")
    fun seriesCategories() = categories("get_series_categories")

    fun liveStreams(onItem: (Map<String, String>) -> Unit) = streamList("get_live_streams", onItem = onItem)
    fun vodStreams(onItem: (Map<String, String>) -> Unit) = streamList("get_vod_streams", onItem = onItem)
    fun seriesList(onItem: (Map<String, String>) -> Unit) = streamList("get_series", onItem = onItem)

    fun vodInfo(id: Int): MovieInfo {
        return call(apiUrl("get_vod_info", mapOf("vod_id" to id.toString()))) { r ->
            var info: Map<String, String> = emptyMap()
            if (r.peek() == JsonToken.BEGIN_OBJECT) {
                r.beginObject()
                while (r.hasNext()) {
                    val n = r.nextName()
                    if (n == "info" && r.peek() == JsonToken.BEGIN_OBJECT) info = readScalarMap(r) else r.skipValue()
                }
                r.endObject()
            } else r.skipValue()
            val year = Regex("""(19|20)\d{2}""").find(info["releasedate"] ?: info["release_date"] ?: info["year"] ?: "")?.value?.toIntOrNull() ?: 0
            MovieInfo(
                plot = info["plot"] ?: info["description"] ?: "",
                genres = VodClassifier.genresFrom(info["genre"] ?: ""),
                year = year,
                cast = info["cast"] ?: info["actors"] ?: "",
                director = info["director"] ?: "",
            )
        }
    }

    fun seriesInfo(id: Int): SeriesDetail {
        return call(apiUrl("get_series_info", mapOf("series_id" to id.toString()))) { r ->
            var info: Map<String, String> = emptyMap()
            val episodes = ArrayList<Episode>()
            if (r.peek() != JsonToken.BEGIN_OBJECT) {
                r.skipValue()
            } else {
                r.beginObject()
                while (r.hasNext()) {
                    when (r.nextName()) {
                        "info" -> if (r.peek() == JsonToken.BEGIN_OBJECT) info = readScalarMap(r) else r.skipValue()
                        "episodes" -> readEpisodes(r, episodes)
                        else -> r.skipValue()
                    }
                }
                r.endObject()
            }
            val sorted = episodes.distinctBy { it.id }.sortedWith(compareBy({ it.season }, { it.number }))
            SeriesDetail(
                plot = info["plot"] ?: "",
                genres = VodClassifier.genresFrom(info["genre"] ?: ""),
                episodes = sorted,
            )
        }
    }

    private fun readEpisodes(r: JsonReader, out: MutableList<Episode>) {
        when (r.peek()) {
            JsonToken.BEGIN_OBJECT -> {
                r.beginObject()
                while (r.hasNext()) {
                    val seasonKey = r.nextName()
                    if (r.peek() == JsonToken.BEGIN_ARRAY) readEpisodeArray(r, seasonKey.toIntOrNull() ?: 0, out) else r.skipValue()
                }
                r.endObject()
            }
            JsonToken.BEGIN_ARRAY -> {
                r.beginArray()
                while (r.hasNext()) {
                    if (r.peek() == JsonToken.BEGIN_ARRAY) readEpisodeArray(r, 0, out) else r.skipValue()
                }
                r.endArray()
            }
            else -> r.skipValue()
        }
    }

    private fun readEpisodeArray(r: JsonReader, season: Int, out: MutableList<Episode>) {
        r.beginArray()
        while (r.hasNext()) {
            if (r.peek() != JsonToken.BEGIN_OBJECT) { r.skipValue(); continue }
            val nested = HashMap<String, Map<String, String>>()
            val m = readScalarMap(r, nested)
            val info = nested["info"] ?: emptyMap()
            val id = m["id"] ?: continue
            val s = m["season"]?.toIntOrNull() ?: season
            out.add(
                Episode(
                    id = id,
                    season = s,
                    number = m["episode_num"]?.toIntOrNull() ?: 0,
                    title = m["title"] ?: "Episode ${m["episode_num"] ?: ""}",
                    ext = m["container_extension"] ?: "mp4",
                    plot = info["plot"] ?: "",
                    image = info["movie_image"]?.takeIf { it.startsWith("http") },
                ),
            )
        }
        r.endArray()
    }

    /** Downloads the XMLTV guide into [dest]. Returns bytes written. */
    fun downloadXmltv(dest: File): Long {
        val req = Request.Builder().url(xmltvUrl()).header("User-Agent", "FireGuide/1.0").build()
        val resp = http.newCall(req).execute()
        try {
            if (!resp.isSuccessful) throw IOException("Guide download failed (HTTP ${resp.code})")
            val body = resp.body ?: throw IOException("The guide download was empty")
            var total = 0L
            dest.outputStream().use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        total += n
                    }
                }
            }
            return total
        } finally {
            resp.close()
        }
    }
}
