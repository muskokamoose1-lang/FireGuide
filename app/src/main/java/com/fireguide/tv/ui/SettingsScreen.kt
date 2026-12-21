package com.fireguide.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fireguide.tv.data.Channel
import com.fireguide.tv.data.LiveTree

@Composable
private fun SettingRow(title: String, sub: String? = null, value: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().tv(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextHi, fontSize = 17.sp)
            if (sub != null) Text(sub, color = TextLo, fontSize = 13.sp)
        }
        if (value != null) Text(value, color = Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun <T> ChoiceRow(title: String, sub: String? = null, options: List<Pair<T, String>>, value: T, onChange: (T) -> Unit) {
    val found = options.indexOfFirst { it.first == value }
    val idx = if (found < 0) 0 else found
    SettingRow(title, sub, options[idx].second) { onChange(options[(idx + 1) % options.size].first) }
}

@Composable
private fun ToggleRow(title: String, sub: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(title, sub, if (checked) "ON" else "OFF") { onChange(!checked) }
}

@Composable
private fun InfoRow(label: String, value: String, warn: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(label, Modifier.weight(0.45f), color = TextLo, fontSize = 14.sp)
        Text(value, Modifier.weight(0.55f), color = if (warn) Warm else TextHi, fontSize = 14.sp)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, Modifier.padding(start = 6.dp, top = 18.dp, bottom = 2.dp), color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextHi, unfocusedTextColor = TextHi,
            focusedBorderColor = Accent, unfocusedBorderColor = TextLo,
            focusedLabelColor = Accent, unfocusedLabelColor = TextLo,
            cursorColor = Accent,
        ),
    )
}

private val PLAYLIST_CHOICES = listOf(-1 to "On app open", 6 to "Every 6 hours", 12 to "Every 12 hours", 24 to "Every 24 hours", 48 to "Every 2 days", 168 to "Every week", 0 to "Manual only")
private val GUIDE_CHOICES = listOf(-1 to "On app open", 3 to "Every 3 hours", 6 to "Every 6 hours", 12 to "Every 12 hours", 24 to "Every 24 hours", 48 to "Every 2 days", 0 to "Manual only")

@Composable
fun SettingsScreen(vm: AppViewModel, onChannelManager: () -> Unit) {
    val p = vm.prefs
    val m = vm.meta
    var server by remember { mutableStateOf(p.server) }
    var username by remember { mutableStateOf(p.user) }
    var password by remember { mutableStateOf(p.pass) }
    var omdb by remember { mutableStateOf(p.omdbKey) }
    var pin by remember { mutableStateOf(p.adultPin) }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item { Header("Settings", Modifier.padding(top = 8.dp)) }

        // ---------------- Account ----------------
        item { SectionTitle("ACCOUNT") }
        item { Field("Server address (e.g. http://example.com:8080)", server) { server = it } }
        item { Field("Username", username) { username = it } }
        item { Field("Password", password) { password = it } }
        item {
            SettingRow(
                if (p.hasAccount) "Save login & reload everything" else "Sign in & load everything",
                "Checks the login, then downloads channels, the TV guide, movies and series",
            ) { vm.signIn(server, username, password) }
        }
        m.account?.let { a ->
            item { InfoRow("Account status", a.status) }
            item { InfoRow("Expires", dateLabel(a.expires)) }
            item { InfoRow("Connections in use", "${a.activeConnections} of ${a.maxConnections}") }
        }

        // ---------------- Updates ----------------
        item { SectionTitle("AUTOMATIC UPDATES") }
        item {
            ChoiceRow("Update channels, movies & series", "Playlist refresh (picks up new movies)", PLAYLIST_CHOICES, p.playlistEveryHours) { v ->
                vm.update { it.copy(playlistEveryHours = v) }
            }
        }
        item {
            ChoiceRow("Update TV guide", "Programme listings", GUIDE_CHOICES, p.epgEveryHours) { v ->
                vm.update { it.copy(epgEveryHours = v) }
            }
        }
        item {
            ToggleRow(
                "Also update in the background",
                "Checks about every 6 hours. The device may delay this while asleep, so updates also run when you open the app.",
                p.backgroundUpdates,
            ) { v -> vm.update { it.copy(backgroundUpdates = v) } }
        }
        item {
            SettingRow(if (vm.busy) "Updating...  ${vm.status}" else "Update everything now", "Playlist + TV guide") {
                vm.refresh(playlist = true, guide = true)
            }
        }
        item { SettingRow("Update TV guide only") { vm.refresh(playlist = false, guide = true) } }
        item { InfoRow("Channels & movies updated", if (m.playlistUpdated > 0) "${ago(m.playlistUpdated)}  (${everyLabel(p.playlistEveryHours)})" else "never") }
        if (m.playlistError.isNotBlank()) item { InfoRow("Last playlist problem", m.playlistError, warn = true) }
        item { InfoRow("TV guide updated", if (m.epgUpdated > 0) "${ago(m.epgUpdated)}  (${everyLabel(p.epgEveryHours)})" else "never") }
        if (m.epgError.isNotBlank()) item { InfoRow("Last guide problem", m.epgError, warn = true) }
        item { InfoRow("Live channels kept", "${m.channelCount}   (not sorted into a category: ${m.excludedCount})") }
        item { InfoRow("Movies / series", "${m.movieCount} / ${m.seriesCount}") }
        item { InfoRow("Channels with guide data", "${m.epgChannels}") }

        // ---------------- Playback ----------------
        item { SectionTitle("PLAYBACK") }
        item {
            ChoiceRow("Video player", "VLC must be installed from the Amazon Appstore or sideloaded", listOf("builtin" to "Built-in player", "vlc" to "VLC"), p.player) { v ->
                vm.update { it.copy(player = v) }
            }
        }
        item {
            ChoiceRow("Live stream format", "Try the other one if a channel won't play", listOf("ts" to "MPEG-TS (.ts)", "m3u8" to "HLS (.m3u8)"), p.streamFormat) { v ->
                vm.update { it.copy(streamFormat = v) }
            }
        }

        // ---------------- Guide ----------------
        item { SectionTitle("TV GUIDE") }
        item {
            ChoiceRow("Hours shown", null, listOf(12 to "12 hours", 24 to "24 hours", 36 to "36 hours", 48 to "48 hours"), p.guideHours) { v ->
                vm.update { it.copy(guideHours = v) }
            }
        }
        item {
            ChoiceRow(
                "Guide time correction",
                "Use if programme times look off by whole hours",
                (-12..12).map { it to (if (it > 0) "+$it h" else if (it == 0) "None" else "$it h") },
                p.epgShiftHours,
            ) { v -> vm.update { it.copy(epgShiftHours = v) } }
        }
        item { SettingRow("Channel manager", "Rescue channels that were sorted wrong, or hide ones you don't want", "Open") { onChannelManager() } }

        // ---------------- On Demand ----------------
        item { SectionTitle("ON DEMAND") }
        item {
            ToggleRow("English-language titles only", "Skips provider categories tagged with other languages (applies on next playlist update)", p.englishOnlyVod) { v ->
                vm.update { it.copy(englishOnlyVod = v) }
            }
        }
        item {
            ToggleRow("Hide adult titles", "Applies on next playlist update", p.hideAdultVod) { v -> vm.update { it.copy(hideAdultVod = v) } }
        }
        item {
            ChoiceRow("Release-year shelves", "Counts back from the current year, so 2027 appears automatically next year", (1..8).map { it to "$it years" }, p.yearRows) { v ->
                vm.update { it.copy(yearRows = v) }
            }
        }
        item {
            ToggleRow("Show Rotten Tomatoes scores", "Needs the free OMDb key below", p.showRatings) { v -> vm.update { it.copy(showRatings = v) } }
        }
        item {
            Field("OMDb API key (free at omdbapi.com/apikey.aspx)", omdb) { omdb = it; vm.update { p2 -> p2.copy(omdbKey = it.trim()) } }
        }
        item {
            SettingRow("Update Oscar winners list", "Downloads every Oscar-winning film from Wikidata (also refreshed weekly during playlist updates)") { vm.refreshOscars() }
        }
        if (m.oscarNote.isNotBlank()) item { InfoRow("Oscar list", "${m.oscarNote}.  Matched in your library: ${m.oscarCount}") }
        item {
            SettingRow("Read genres for more movies", "Some providers don't tag genres. This looks up up to 300 untagged movies per press.") { vm.scanGenres() }
        }

        // ---------------- Adult ----------------
        item { SectionTitle("ADULT CHANNELS (18+)") }
        item {
            ToggleRow(
                "Show adult channels",
                "Adds an Adult (18+) category to Live TV. If you just turned this on, run \"Update everything now\" once so they get loaded.",
                p.showAdult,
            ) { v -> vm.update { it.copy(showAdult = v) } }
        }
        item {
            Field("Adult PIN (optional, digits only)", pin) { raw ->
                val v = raw.filter { ch -> ch.isDigit() }.take(8)
                pin = v
                vm.update { p2 -> p2.copy(adultPin = v) }
            }
        }
        item { Sub("The PIN keeps the Adult category locked while browsing Live TV. It stops casual or accidental viewing; it is not strong security.", Modifier.padding(horizontal = 16.dp)) }

        // ---------------- Maintenance ----------------
        item { SectionTitle("MAINTENANCE") }
        item { SettingRow("Clear cached data", "Removes downloaded lists and ratings. Your login and favorites stay.") { vm.clearCache() } }
        item { InfoRow("Version", "FireGuide 1.0.0") }
        item { Box(Modifier.padding(bottom = 40.dp)) }
    }
}

/** Lists channels that need rescuing (not sorted / hidden) or any kept channel, with search. */
@Composable
fun ChannelManagerScreen(vm: AppViewModel, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    var mode by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var target by remember { mutableStateOf<Channel?>(null) }

    val shown = remember(vm.channels, vm.user, mode, query) {
        val q = query.trim().lowercase()
        vm.channels.filter { c ->
            if (c.node == LiveTree.ADULT && (!vm.prefs.showAdult || vm.prefs.adultPin.isNotBlank())) return@filter false
            val n = vm.nodeOf(c)
            val inMode = when (mode) {
                0 -> n == LiveTree.EXCLUDED
                1 -> n == LiveTree.HIDDEN
                else -> n != LiveTree.EXCLUDED && n != LiveTree.HIDDEN
            }
            inMode && (q.isEmpty() || c.name.lowercase().contains(q) || c.cat.lowercase().contains(q))
        }
    }

    Column(Modifier.fillMaxSize().background(Bg).padding(20.dp)) {
        Header("Channel manager")
        Sub("Pick a channel to move it to a category, favorite it or hide it. Press Back to return.")
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("Not sorted", selected = mode == 0) { mode = 0 }
            Pill("Hidden", selected = mode == 1) { mode = 1 }
            Pill("Sorted channels", selected = mode == 2) { mode = 2 }
        }
        Field("Search by name or provider category", query) { query = it }
        Sub("${shown.size} channels", Modifier.padding(vertical = 4.dp))
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(shown, key = { it.id }) { c ->
                Row(
                    Modifier.fillMaxWidth().tv { target = c }.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(c.name, Modifier.weight(0.5f), color = TextHi, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(c.cat, Modifier.weight(0.5f), color = TextLo, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    target?.let { ChannelMenuDialog(vm, it) { target = null } }
}
