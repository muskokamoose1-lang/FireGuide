package com.fireguide.tv.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fireguide.tv.data.AccountInfo
import com.fireguide.tv.data.Channel
import com.fireguide.tv.data.LiveTree
import com.fireguide.tv.data.Meta
import com.fireguide.tv.data.Movie
import com.fireguide.tv.data.MovieInfo
import com.fireguide.tv.data.Prefs
import com.fireguide.tv.data.PrefsStore
import com.fireguide.tv.data.Programme
import com.fireguide.tv.data.RatingInfo
import com.fireguide.tv.data.RatingsRepo
import com.fireguide.tv.data.Repository
import com.fireguide.tv.data.Series
import com.fireguide.tv.data.SeriesDetail
import com.fireguide.tv.data.UserData
import com.fireguide.tv.data.XtreamApi
import com.fireguide.tv.player.PlayerLauncher
import com.fireguide.tv.sync.Scheduler
import com.fireguide.tv.sync.Updates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** A poster tile in On Demand (movie or series). */
data class Card(
    val id: Int,
    val title: String,
    val year: Int,
    val image: String?,
    val series: Boolean,
    val added: Long,
)

data class Shelf(val title: String, val items: List<Card>)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Context = app.applicationContext
    private val repo = Repository(ctx)
    private val ratingsRepo = RatingsRepo(ctx)
    private val ratingGate = Semaphore(3)

    var prefs by mutableStateOf(PrefsStore.load(ctx)); private set
    var channels by mutableStateOf<List<Channel>>(emptyList()); private set
    var epg by mutableStateOf<Map<String, List<Programme>>>(emptyMap()); private set
    var movies by mutableStateOf<List<Movie>>(emptyList()); private set
    var series by mutableStateOf<List<Series>>(emptyList()); private set
    var meta by mutableStateOf(Meta()); private set
    var user by mutableStateOf(UserData()); private set
    var busy by mutableStateOf(false); private set
    var status by mutableStateOf(""); private set
    var loaded by mutableStateOf(false); private set
    var toast by mutableStateOf<String?>(null)

    private class Snapshot(
        val channels: List<Channel>,
        val epg: Map<String, List<Programme>>,
        val movies: List<Movie>,
        val series: List<Series>,
        val meta: Meta,
        val user: UserData,
    )

    init {
        viewModelScope.launch {
            reloadAll()
            loaded = true
            autoUpdateOnOpen()
        }
    }

    private suspend fun reloadAll() {
        val s = withContext(Dispatchers.IO) {
            Snapshot(repo.loadChannels(), repo.loadEpg(), repo.loadMovies(), repo.loadSeries(), repo.loadMeta(), repo.loadUser())
        }
        channels = s.channels
        epg = s.epg
        movies = s.movies
        series = s.series
        meta = s.meta
        user = s.user
    }

    /** "Update when the app opens" and "older than N hours" both land here. */
    private fun autoUpdateOnOpen() {
        val p = prefs
        if (!p.hasAccount) return
        val now = System.currentTimeMillis()
        val playlist = channels.isEmpty() || Updates.due(p.playlistEveryHours, meta.playlistUpdated, now, true)
        val guide = Updates.due(p.epgEveryHours, meta.epgUpdated, now, true) || (playlist && meta.epgUpdated == 0L)
        if (playlist || guide) refresh(playlist, guide || playlist && p.epgEveryHours != 0)
    }

    // ---- Settings -----------------------------------------------------------------------------

    fun savePrefs(p: Prefs) {
        prefs = p
        PrefsStore.save(ctx, p)
        Scheduler.schedule(ctx, p)
    }

    fun update(change: (Prefs) -> Prefs) = savePrefs(change(prefs))

    fun signIn(server: String, username: String, password: String) {
        if (busy) return
        if (server.isBlank() || username.isBlank() || password.isBlank()) {
            toast = "Fill in the server, username and password."
            return
        }
        busy = true
        status = "Checking login..."
        viewModelScope.launch {
            try {
                val info: AccountInfo = withContext(Dispatchers.IO) {
                    XtreamApi(server, username.trim(), password.trim()).authenticate()
                }
                savePrefs(prefs.copy(server = XtreamApi.normalizeBase(server), user = username.trim(), pass = password.trim()))
                busy = false
                status = ""
                toast = "Signed in (${info.status}). Loading channels, guide and movies..."
                refresh(playlist = true, guide = true)
            } catch (e: Exception) {
                busy = false
                status = ""
                toast = e.message ?: "Couldn't sign in."
            }
        }
    }

    fun refresh(playlist: Boolean, guide: Boolean) {
        if (busy) return
        val p = prefs
        if (!p.hasAccount) {
            toast = "Sign in first (Settings > Account)."
            return
        }
        busy = true
        viewModelScope.launch {
            try {
                val m = repo.sync(p, playlist, guide) { status = it }
                reloadAll()
                val errors = listOfNotNull(
                    m.playlistError.takeIf { playlist && it.isNotEmpty() }?.let { "Channels/movies: $it" },
                    m.epgError.takeIf { guide && it.isNotEmpty() }?.let { "TV guide: $it" },
                )
                toast = if (errors.isEmpty()) "Update finished." else errors.joinToString("\n")
            } catch (e: Exception) {
                toast = "Update failed: ${e.message ?: e}"
            } finally {
                busy = false
                status = ""
            }
        }
    }

    fun refreshOscars() {
        if (busy) return
        busy = true
        status = "Updating Oscar winners..."
        viewModelScope.launch {
            try {
                repo.refreshOscars()
                reloadAll()
                toast = "Oscar list updated."
            } catch (e: Exception) {
                toast = "Oscar update failed: ${e.message ?: e}"
            } finally {
                busy = false
                status = ""
            }
        }
    }

    fun scanGenres() {
        if (busy || !prefs.hasAccount) return
        busy = true
        status = "Reading movie details..."
        viewModelScope.launch {
            try {
                val n = repo.scanMovieGenres(prefs, 300)
                reloadAll()
                toast = "Added genres to $n more movies."
            } catch (e: Exception) {
                toast = "Failed: ${e.message ?: e}"
            } finally {
                busy = false
                status = ""
            }
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.clearCache() }
            reloadAll()
            toast = "Cached data cleared. Run an update to reload."
        }
    }

    // ---- Channels -----------------------------------------------------------------------------

    fun nodeOf(c: Channel): String = user.overrides[c.id] ?: c.node

    fun isVisible(c: Channel): Boolean {
        val n = nodeOf(c)
        if (n == LiveTree.ADULT && !prefs.showAdult) return false
        return n != LiveTree.EXCLUDED && n != LiveTree.HIDDEN
    }

    private fun saveUser() {
        val snapshot = user
        viewModelScope.launch(Dispatchers.IO) { repo.saveUser(snapshot) }
    }

    fun toggleFavorite(c: Channel) {
        val f = user.favorites.toMutableSet()
        if (!f.add(c.id)) f.remove(c.id)
        user = user.copy(favorites = f)
        saveUser()
    }

    /** node == null puts the channel back to its automatic category. */
    fun moveChannel(c: Channel, node: String?) {
        val ov = user.overrides.toMutableMap()
        if (node == null || node == c.node) ov.remove(c.id) else ov[c.id] = node
        user = user.copy(overrides = ov)
        saveUser()
        val needsGuide = node != null && node != LiveTree.HIDDEN && node != LiveTree.EXCLUDED &&
            !c.epgId.isNullOrBlank() && epg[c.epgId] == null
        if (needsGuide && !busy) refresh(playlist = false, guide = true)
    }

    // ---- Playback -----------------------------------------------------------------------------

    private fun api() = XtreamApi(prefs.server, prefs.user, prefs.pass)

    fun playChannel(c: Context, ch: Channel) =
        PlayerLauncher.play(c, prefs, api().liveUrl(ch.id, prefs.streamFormat), ch.name)

    fun playMovie(c: Context, id: Int) {
        val m = movies.firstOrNull { it.id == id } ?: return
        PlayerLauncher.play(c, prefs, api().movieUrl(m.id, m.ext), m.title)
    }

    fun playEpisode(c: Context, episodeId: String, ext: String, title: String) =
        PlayerLauncher.play(c, prefs, api().episodeUrl(episodeId, ext), title)

    // ---- On Demand details & ratings ----------------------------------------------------------

    suspend fun movieInfo(id: Int): MovieInfo? =
        withContext(Dispatchers.IO) { runCatching { api().vodInfo(id) }.getOrNull() }

    suspend fun seriesDetail(id: Int): SeriesDetail? =
        withContext(Dispatchers.IO) { runCatching { api().seriesInfo(id) }.getOrNull() }

    fun peekRating(c: Card): RatingInfo? = ratingsRepo.peek(RatingsRepo.key(c.title, c.year, c.series))

    suspend fun rating(c: Card): RatingInfo? {
        val p = prefs
        if (!p.showRatings || p.omdbKey.isBlank()) return null
        return withContext(Dispatchers.IO) {
            ratingGate.withPermit { ratingsRepo.fetch(c.title, c.year, c.series, p.omdbKey) }
        }
    }
}
