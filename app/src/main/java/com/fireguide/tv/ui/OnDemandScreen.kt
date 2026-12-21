package com.fireguide.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fireguide.tv.data.Movie
import com.fireguide.tv.data.RatingInfo
import com.fireguide.tv.data.Series
import com.fireguide.tv.data.VodClassifier
import java.util.Calendar

private const val SHELF_PREVIEW = 40

private fun Movie.card() = Card(id, title, year, icon, false, added)
private fun Series.card() = Card(id, title, year, cover, true, added)

private fun movieShelves(movies: List<Movie>, yearRows: Int): List<Shelf> {
    val out = ArrayList<Shelf>()
    val byNew = movies.sortedByDescending { it.added }
    out += Shelf("Recently Added", byNew.take(60).map { it.card() })

    val thisYear = Calendar.getInstance().get(Calendar.YEAR)
    for (y in thisYear downTo thisYear - yearRows + 1) {
        val l = byNew.filter { it.year == y }
        if (l.isNotEmpty()) out += Shelf("Released in $y", l.map { it.card() })
    }
    val oscars = movies.filter { it.oscar }.sortedWith(compareByDescending<Movie> { it.year }.thenBy { it.title })
    if (oscars.isNotEmpty()) out += Shelf("Oscar Winners", oscars.map { it.card() })

    for (g in VodClassifier.genreOrder) {
        val l = movies.filter { g in it.genres }.sortedWith(compareByDescending<Movie> { it.year }.thenByDescending { it.added })
        if (l.isNotEmpty()) out += Shelf(g, l.map { it.card() })
    }
    val none = byNew.filter { it.genres.isEmpty() }
    if (none.isNotEmpty()) out += Shelf("More Movies", none.map { it.card() })
    return out
}

private fun seriesShelves(series: List<Series>): List<Shelf> {
    val out = ArrayList<Shelf>()
    val byNew = series.sortedByDescending { it.added }
    out += Shelf("Recently Updated", byNew.take(60).map { it.card() })

    for (n in VodClassifier.networkOrder) {
        val l = byNew.filter { it.network == n }
        if (l.isNotEmpty()) out += Shelf("On $n", l.map { it.card() })
    }
    for (g in VodClassifier.genreOrder) {
        val l = series.filter { g in it.genres }.sortedByDescending { it.added }
        if (l.isNotEmpty()) out += Shelf("$g Series", l.map { it.card() })
    }
    val none = byNew.filter { it.genres.isEmpty() && it.network.isEmpty() }
    if (none.isNotEmpty()) out += Shelf("More Shows", none.map { it.card() })
    return out
}

@Composable
fun OnDemandScreen(vm: AppViewModel, onOpen: (Card) -> Unit, onSeeAll: (Shelf) -> Unit) {
    var mode by remember { mutableIntStateOf(0) }
    val movieRows = remember(vm.movies, vm.prefs.yearRows) { movieShelves(vm.movies, vm.prefs.yearRows) }
    val seriesRows = remember(vm.series) { seriesShelves(vm.series) }
    val rows = if (mode == 0) movieRows else seriesRows

    Column(Modifier.fillMaxSize().padding(start = 16.dp, top = 6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill("Movies (${vm.movies.size})", selected = mode == 0) { mode = 0 }
            Pill("TV Shows & Series (${vm.series.size})", selected = mode == 1) { mode = 1 }
            if (vm.prefs.showRatings && vm.prefs.omdbKey.isBlank()) {
                Sub("  Add a free OMDb key in Settings > On Demand to show Rotten Tomatoes scores", Modifier.padding(start = 8.dp))
            }
        }
        if (rows.isEmpty() || rows.all { it.items.isEmpty() }) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Header("Nothing here yet")
                    Sub(if (vm.busy) vm.status.ifEmpty { "Loading..." } else "Sign in and update the playlist in Settings.")
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(rows, key = { (if (mode == 0) "m:" else "s:") + it.title }) { shelf ->
                    ShelfRow(shelf, vm, onOpen, onSeeAll)
                }
            }
        }
    }
}

@Composable
private fun ShelfRow(shelf: Shelf, vm: AppViewModel, onOpen: (Card) -> Unit, onSeeAll: (Shelf) -> Unit) {
    Column {
        Row(
            Modifier.tv(shape = RoundedCornerShape(8.dp), base = Bg) { onSeeAll(shelf) }
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(shelf.title, color = TextHi, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("   ${shelf.items.size} titles  ›  see all", color = TextLo, fontSize = 13.sp)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)) {
            items(shelf.items.take(SHELF_PREVIEW), key = { (if (it.series) "s" else "m") + it.id }) { card ->
                PosterCard(card, vm) { onOpen(card) }
            }
        }
    }
}

@Composable
fun PosterCard(card: Card, vm: AppViewModel, onClick: () -> Unit) {
    val rating by produceState<RatingInfo?>(vm.peekRating(card), card.id, card.series, vm.prefs.omdbKey, vm.prefs.showRatings) {
        vm.rating(card)?.let { value = it }
    }
    Column(
        Modifier.width(132.dp).tv(base = Panel, onClick = onClick).padding(5.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(Chip), contentAlignment = Alignment.Center) {
                Text(card.title.take(1), color = TextLo, fontSize = 36.sp)
            }
            AsyncImage(
                model = card.image,
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)),
            )
            if (vm.prefs.showRatings) RatingBadge(rating, Modifier.align(Alignment.BottomStart).padding(4.dp))
        }
        Text(card.title, Modifier.padding(top = 4.dp), color = TextHi, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(if (card.year > 0) card.year.toString() else " ", color = TextLo, fontSize = 11.sp)
    }
}


/** Full list for one shelf ("see all"). */
@Composable
fun ShelfGridScreen(shelf: Shelf, vm: AppViewModel, onOpen: (Card) -> Unit) {
    Column(Modifier.fillMaxSize().background(Bg).padding(16.dp)) {
        Header("${shelf.title}  (${shelf.items.size})")
        Sub("Press Back to return")
        LazyVerticalGrid(
            GridCells.Adaptive(132.dp),
            Modifier.fillMaxSize().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(shelf.items, key = { (if (it.series) "s" else "m") + it.id }) { card ->
                PosterCard(card, vm) { onOpen(card) }
            }
        }
    }
}
