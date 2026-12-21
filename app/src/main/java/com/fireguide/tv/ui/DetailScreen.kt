package com.fireguide.tv.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fireguide.tv.data.MovieInfo
import com.fireguide.tv.data.RatingInfo
import com.fireguide.tv.data.SeriesDetail

@Composable
fun DetailScreen(card: Card, vm: AppViewModel) {
    val ctx: Context = LocalContext.current
    val rating by produceState<RatingInfo?>(vm.peekRating(card), card.id, vm.prefs.omdbKey) {
        vm.rating(card)?.let { value = it }
    }
    val movie = if (card.series) null else vm.movies.firstOrNull { it.id == card.id }
    val show = if (card.series) vm.series.firstOrNull { it.id == card.id } else null

    val movieInfo by produceState<MovieInfo?>(null, card.id, card.series) {
        if (!card.series) value = vm.movieInfo(card.id)
    }
    val seriesInfo by produceState<SeriesDetail?>(null, card.id, card.series) {
        if (card.series) value = vm.seriesDetail(card.id)
    }

    val plot = if (card.series) (seriesInfo?.plot?.ifBlank { null } ?: show?.plot.orEmpty())
    else (movieInfo?.plot?.ifBlank { null } ?: movie?.plot.orEmpty())
    val genres = (if (card.series) seriesInfo?.genres ?: show?.genres else movieInfo?.genres ?: movie?.genres).orEmpty()

    Row(Modifier.fillMaxSize().background(Bg).padding(24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(Modifier.width(240.dp)) {
            Box(Modifier.aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(Chip)) {
                AsyncImage(card.image, card.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(card.title, color = TextHi, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (card.year > 0) Sub(card.year.toString())
                if (genres.isNotEmpty()) Sub(genres.joinToString(" • "))
                val network = show?.network.orEmpty()
                if (network.isNotEmpty()) Sub(network)
                if (movie?.oscar == true) Text("OSCAR WINNER", color = ImdbYellow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (vm.prefs.showRatings) RatingBadge(rating)
            }
            if (vm.prefs.showRatings && vm.prefs.omdbKey.isNotBlank() && rating?.rt == null && rating != null) {
                Sub("No Rotten Tomatoes score is available for this title from OMDb.", Modifier.padding(top = 4.dp))
            }
            Text(
                plot.ifBlank { "No description available." },
                Modifier.padding(top = 12.dp).fillMaxWidth(),
                color = TextHi, fontSize = 15.sp, maxLines = 6, overflow = TextOverflow.Ellipsis,
            )
            val cast = movieInfo?.cast.orEmpty()
            if (cast.isNotBlank()) Sub("Cast: $cast", Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(14.dp))

            if (!card.series) {
                Row { Pill("▶  Play", Modifier.autoFocus()) { vm.playMovie(ctx, card.id) } }
            } else {
                EpisodeList(vm, ctx, seriesInfo)
            }
        }
    }
}

@Composable
private fun EpisodeList(vm: AppViewModel, ctx: Context, detail: SeriesDetail?) {
    if (detail == null) {
        Sub("Loading episodes...")
        return
    }
    if (detail.episodes.isEmpty()) {
        Sub("The server didn't list any episodes for this show.")
        return
    }
    val seasons = remember(detail) { detail.episodes.map { it.season }.distinct().sorted() }
    var seasonIdx by remember(detail) { mutableIntStateOf(0) }
    val season = seasons.getOrElse(seasonIdx) { seasons.first() }
    val eps = remember(detail, season) { detail.episodes.filter { it.season == season } }

    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        seasons.forEachIndexed { i, s ->
            Pill(if (s == 0) "Specials" else "Season $s", Modifier.then(if (i == 0) Modifier.autoFocus() else Modifier), selected = i == seasonIdx) { seasonIdx = i }
        }
    }
    Spacer(Modifier.height(8.dp))
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(eps, key = { it.id }) { ep ->
            val label = "S%02dE%02d".format(ep.season, ep.number)
            Row(
                Modifier.fillMaxWidth()
                    .tv { vm.playEpisode(ctx, ep.id, ep.ext, "$label  ${ep.title}") }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(74.dp))
                Column {
                    Text(ep.title, color = TextHi, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (ep.plot.isNotBlank()) Text(ep.plot, color = TextLo, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
