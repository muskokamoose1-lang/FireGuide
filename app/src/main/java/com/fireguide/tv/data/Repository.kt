package com.fireguide.tv.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** Disk cache + synchronisation with the Xtream Codes provider. */
class Repository(private val ctx: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    companion object {
        private val lock = Mutex()
        private const val HOUR = 60L * 60 * 1000
        private const val OSCAR_REFRESH_AFTER_DAYS = 7
        private val YEAR_IN_TEXT = Regex("""(?<!\d)(19|20)\d{2}(?!\d)""")
    }

    private fun file(name: String) = File(ctx.filesDir, name)

    private fun <T> readOr(name: String, fallback: T, decode: (String) -> T): T {
        val f = file(name)
        if (!f.exists()) return fallback
        return try { decode(f.readText()) } catch (e: Exception) { fallback }
    }

    // ---- Cached data ------------------------------------------------------------------------

    fun loadChannels(): List<Channel> =
        readOr("channels.json", emptyList()) { json.decodeFromString(ListSerializer(Channel.serializer()), it) }

    fun loadMovies(): List<Movie> =
        readOr("movies.json", emptyList()) { json.decodeFromString(ListSerializer(Movie.serializer()), it) }

    fun loadSeries(): List<Series> =
        readOr("series.json", emptyList()) { json.decodeFromString(ListSerializer(Series.serializer()), it) }

    private val epgSerializer = MapSerializer(String.serializer(), ListSerializer(Programme.serializer()))

    fun loadEpg(): Map<String, List<Programme>> =
        readOr("epg.json", emptyMap()) { json.decodeFromString(epgSerializer, it) }

    fun loadMeta(): Meta =
        readOr("meta.json", Meta()) { json.decodeFromString(Meta.serializer(), it) }

    fun saveMeta(m: Meta) = file("meta.json").writeText(json.encodeToString(Meta.serializer(), m))

    fun loadUser(): UserData =
        readOr("userdata.json", UserData()) { json.decodeFromString(UserData.serializer(), it) }

    fun saveUser(u: UserData) = file("userdata.json").writeText(json.encodeToString(UserData.serializer(), u))

    private fun saveChannels(l: List<Channel>) = file("channels.json").writeText(json.encodeToString(ListSerializer(Channel.serializer()), l))
    private fun saveMovies(l: List<Movie>) = file("movies.json").writeText(json.encodeToString(ListSerializer(Movie.serializer()), l))
    private fun saveSeries(l: List<Series>) = file("series.json").writeText(json.encodeToString(ListSerializer(Series.serializer()), l))
    private fun saveEpg(m: Map<String, List<Programme>>) = file("epg.json").writeText(json.encodeToString(epgSerializer, m))

    fun clearCache() {
        listOf("channels.json", "movies.json", "series.json", "epg.json", "meta.json", "ratings.json").forEach { file(it).delete() }
    }

    // ---- Sync -------------------------------------------------------------------------------

    /** Runs the requested parts. Errors are stored in Meta (never thrown) so the UI can show them. */
    suspend fun sync(p: Prefs, playlist: Boolean, epg: Boolean, progress: (String) -> Unit): Meta =
        lock.withLock {
            withContext(Dispatchers.IO) {
                var meta = loadMeta()
                if (playlist) {
                    meta = try {
                        syncPlaylist(p, meta, progress)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        meta.copy(playlistError = e.message ?: e.toString())
                    }
                    saveMeta(meta)
                }
                if (epg) {
                    meta = try {
                        syncEpg(p, meta, progress)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        meta.copy(epgError = e.message ?: e.toString())
                    }
                    saveMeta(meta)
                }
                meta
            }
        }

    private fun yearOf(text: String?): Int =
        if (text.isNullOrBlank()) 0 else YEAR_IN_TEXT.find(text)?.value?.toIntOrNull() ?: 0

    private fun syncPlaylist(p: Prefs, start: Meta, progress: (String) -> Unit): Meta {
        val api = XtreamApi(p.server, p.user, p.pass)
        progress("Signing in...")
        val account = api.authenticate()

        // Oscar list first, so movies can be tagged while they load.
        var oscarNote = start.oscarNote
        var oscarUpdated = start.oscarUpdated
        val now = System.currentTimeMillis()
        if (now - oscarUpdated > OSCAR_REFRESH_AFTER_DAYS * 24 * HOUR) {
            progress("Updating Oscar winners list...")
            oscarNote = try {
                val n = Oscars.refreshFromWikidata(ctx)
                oscarUpdated = now
                "Online list loaded ($n films) plus built-in Best Picture list"
            } catch (e: Exception) {
                "Online list unavailable (${e.message ?: "error"}); using built-in Best Picture list"
            }
        }
        val oscar = Oscars.load(ctx)

        // Live channels
        progress("Loading live channels...")
        val liveCats = api.liveCategories()
        val channels = ArrayList<Channel>()
        api.liveStreams { m ->
            val id = m["stream_id"]?.toIntOrNull() ?: return@liveStreams
            val raw = m["name"] ?: return@liveStreams
            val cat = liveCats[m["category_id"]] ?: ""
            val (node, display) = LiveClassifier.classify(raw, cat) ?: return@liveStreams
            channels.add(
                Channel(
                    id = id,
                    name = display,
                    raw = raw,
                    logo = m["stream_icon"]?.takeIf { it.startsWith("http") },
                    epgId = m["epg_channel_id"]?.takeIf { it.isNotBlank() },
                    cat = cat,
                    node = node,
                ),
            )
        }
        val order = LiveTree.order
        channels.sortWith(
            compareBy<Channel>({ order[it.node] ?: Int.MAX_VALUE }, { LiveClassifier.naturalKey(it.name) }),
        )
        val included = channels.count { it.node != LiveTree.EXCLUDED }

        // Movies
        progress("Loading movies...")
        val vodCats = api.vodCategories()
        val movies = ArrayList<Movie>()
        api.vodStreams { m ->
            val id = m["stream_id"]?.toIntOrNull() ?: return@vodStreams
            val raw = m["name"] ?: return@vodStreams
            val cat = vodCats[m["category_id"]] ?: ""
            if (p.hideAdultVod && VodClassifier.isAdult("$cat $raw")) return@vodStreams
            if (p.englishOnlyVod && VodClassifier.isForeignCategory(cat)) return@vodStreams
            val (title, y0) = VodClassifier.titleAndYear(raw)
            val year = if (y0 > 0) y0 else yearOf(m["year"] ?: m["releasedate"] ?: m["release_date"]).takeIf { it > 0 } ?: yearOf(cat)
            val rating = m["rating"]?.toDoubleOrNull() ?: ((m["rating_5based"]?.toDoubleOrNull() ?: 0.0) * 2)
            val isOscar = oscar.matches(title, year) || cat.contains("OSCAR", true) || cat.contains("ACADEMY AWARD", true)
            movies.add(
                Movie(
                    id = id,
                    title = title,
                    year = year,
                    genres = VodClassifier.genresFrom("$cat ${m["genre"] ?: ""}"),
                    icon = m["stream_icon"]?.takeIf { it.startsWith("http") },
                    added = m["added"]?.toLongOrNull() ?: 0L,
                    rating = rating,
                    ext = m["container_extension"] ?: "mp4",
                    oscar = isOscar,
                    cat = cat,
                ),
            )
        }

        // Series
        progress("Loading TV shows and series...")
        val seriesCats = api.seriesCategories()
        val series = ArrayList<Series>()
        api.seriesList { m ->
            val id = m["series_id"]?.toIntOrNull() ?: return@seriesList
            val raw = m["name"] ?: return@seriesList
            val cat = seriesCats[m["category_id"]] ?: ""
            if (p.hideAdultVod && VodClassifier.isAdult("$cat $raw")) return@seriesList
            if (p.englishOnlyVod && VodClassifier.isForeignCategory(cat)) return@seriesList
            val (title, y0) = VodClassifier.titleAndYear(raw)
            val year = if (y0 > 0) y0 else yearOf(m["releaseDate"] ?: m["release_date"] ?: m["year"])
            val rating = m["rating"]?.toDoubleOrNull() ?: ((m["rating_5based"]?.toDoubleOrNull() ?: 0.0) * 2)
            series.add(
                Series(
                    id = id,
                    title = title,
                    year = year,
                    genres = VodClassifier.genresFrom("$cat ${m["genre"] ?: ""}"),
                    cover = (m["cover"] ?: m["stream_icon"])?.takeIf { it.startsWith("http") },
                    added = m["last_modified"]?.toLongOrNull() ?: 0L,
                    rating = rating,
                    network = VodClassifier.networkFrom(cat, raw),
                    plot = m["plot"] ?: "",
                    cat = cat,
                ),
            )
        }

        // Fill in missing genres for a batch of movies (a few hundred per sync).
        progress("Reading details for movies without a genre...")
        val enriched = enrichGenres(api, movies, 200)

        saveChannels(channels.distinctBy { it.id })
        saveMovies(enriched.distinctBy { it.id })
        saveSeries(series.distinctBy { it.id })

        return start.copy(
            playlistUpdated = System.currentTimeMillis(),
            playlistError = "",
            channelCount = included,
            excludedCount = channels.size - included,
            movieCount = enriched.size,
            seriesCount = series.size,
            oscarCount = enriched.count { it.oscar },
            oscarNote = oscarNote,
            oscarUpdated = oscarUpdated,
            account = account,
        )
    }

    private fun enrichGenres(api: XtreamApi, movies: List<Movie>, limit: Int): List<Movie> {
        val missing = movies.filter { it.genres.isEmpty() }.sortedByDescending { it.added }.take(limit)
        if (missing.isEmpty()) return movies
        val updates = HashMap<Int, MovieInfo>()
        for (m in missing) {
            try { updates[m.id] = api.vodInfo(m.id) } catch (e: Exception) { /* skip; try again next sync */ }
        }
        return movies.map { m ->
            val info = updates[m.id] ?: return@map m
            m.copy(
                genres = info.genres,
                year = if (m.year == 0) info.year else m.year,
                plot = info.plot,
            )
        }
    }

    /** Manual action from Settings: read details for up to [limit] more movies. Returns how many were filled in. */
    suspend fun scanMovieGenres(p: Prefs, limit: Int): Int = lock.withLock {
        withContext(Dispatchers.IO) {
            val api = XtreamApi(p.server, p.user, p.pass)
            val before = loadMovies()
            val after = enrichGenres(api, before, limit)
            saveMovies(after)
            after.count { it.genres.isNotEmpty() } - before.count { it.genres.isNotEmpty() }
        }
    }

    suspend fun refreshOscars(): Meta = lock.withLock {
        withContext(Dispatchers.IO) {
            var meta = loadMeta()
            val note = try {
                val n = Oscars.refreshFromWikidata(ctx)
                meta = meta.copy(oscarUpdated = System.currentTimeMillis())
                "Online list loaded ($n films) plus built-in Best Picture list"
            } catch (e: Exception) {
                "Online list unavailable (${e.message ?: "error"}); using built-in Best Picture list"
            }
            val oscar = Oscars.load(ctx)
            val movies = loadMovies().map { it.copy(oscar = oscar.matches(it.title, it.year) || it.cat.contains("OSCAR", true)) }
            saveMovies(movies)
            meta = meta.copy(oscarNote = note, oscarCount = movies.count { it.oscar })
            saveMeta(meta)
            meta
        }
    }

    private fun openMaybeGzip(f: File): InputStream {
        val raw = f.inputStream().buffered(64 * 1024)
        raw.mark(2)
        val b0 = raw.read()
        val b1 = raw.read()
        raw.reset()
        return if (b0 == 0x1f && b1 == 0x8b) GZIPInputStream(raw, 64 * 1024) else raw
    }

    private fun syncEpg(p: Prefs, start: Meta, progress: (String) -> Unit): Meta {
        val api = XtreamApi(p.server, p.user, p.pass)
        val overrides = loadUser().overrides
        val wanted = loadChannels()
            .filter {
                val node = overrides[it.id] ?: it.node
                node != LiveTree.EXCLUDED && node != LiveTree.HIDDEN && !it.epgId.isNullOrBlank()
            }
            .mapNotNull { it.epgId }
            .toHashSet()
        if (wanted.isEmpty()) throw IOException("No channels with guide data yet. Update the playlist first.")

        progress("Downloading TV guide...")
        val tmp = File(ctx.cacheDir, "xmltv.xml")
        try {
            api.downloadXmltv(tmp)
            progress("Reading TV guide...")
            val now = System.currentTimeMillis()
            val result = openMaybeGzip(tmp).use { XmltvParser.parse(it, wanted, now - 4 * HOUR, now + 50 * HOUR) }
            if (result.isEmpty()) throw IOException("The guide had no listings for your channels")
            saveEpg(result)
            return start.copy(epgUpdated = now, epgError = "", epgChannels = result.size)
        } finally {
            tmp.delete()
        }
    }
}
