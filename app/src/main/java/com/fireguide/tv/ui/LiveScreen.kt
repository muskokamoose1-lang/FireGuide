package com.fireguide.tv.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fireguide.tv.data.Channel
import com.fireguide.tv.data.LiveClassifier
import com.fireguide.tv.data.LiveTree
import com.fireguide.tv.data.Programme
import com.fireguide.tv.data.TreeNode
import kotlinx.coroutines.delay

private const val DP_PER_MIN = 4f
private const val HALF_HOUR = 30L * 60 * 1000
private const val HOUR = 60L * 60 * 1000
private val CHANNEL_W = 190.dp
private val ROW_H = 60.dp

private fun span(ms: Long): Dp = (ms / 60000f * DP_PER_MIN).dp

@Composable
fun LiveScreen(vm: AppViewModel, onPlay: (Channel) -> Unit) {
    val prefs = vm.prefs
    var selected by remember { mutableStateOf(if (prefs.lastNode == LiveTree.ADULT) "us" else prefs.lastNode) }
    var adultUnlocked by remember { mutableStateOf(false) }
    var pinPrompt by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(setOf("us", "ca", "us.sports")) }
    var menuFor by remember { mutableStateOf<Channel?>(null) }
    var info by remember { mutableStateOf<Pair<Channel, Programme>?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = System.currentTimeMillis()
        }
    }

    if (vm.channels.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Header("No channels yet")
                Sub(
                    if (vm.busy) vm.status.ifEmpty { "Loading..." }
                    else "Open Settings, sign in with your IPTV login, and the guide will fill in.",
                )
            }
        }
        return
    }

    val counts = remember(vm.channels, vm.user, prefs.showAdult) {
        val m = HashMap<String, Int>()
        var all = 0
        var fav = 0
        for (c in vm.channels) {
            if (!vm.isVisible(c)) continue
            val isAdult = vm.nodeOf(c) == LiveTree.ADULT
            if (!isAdult) {
                all++
                if (c.id in vm.user.favorites) fav++
            }
            var id = vm.nodeOf(c)
            while (true) {
                m[id] = (m[id] ?: 0) + 1
                val i = id.lastIndexOf('.')
                if (i < 0) break
                id = id.substring(0, i)
            }
        }
        m[LiveTree.ALL] = all
        m[LiveTree.FAV] = fav
        m
    }

    val list = remember(vm.channels, vm.user, selected, prefs.showAdult) {
        val base = when (selected) {
            LiveTree.FAV -> vm.channels.filter { vm.isVisible(it) && vm.nodeOf(it) != LiveTree.ADULT && it.id in vm.user.favorites }
            LiveTree.ALL -> vm.channels.filter { vm.isVisible(it) && vm.nodeOf(it) != LiveTree.ADULT }
            else -> {
                val ids = LiveTree.withDescendants(selected)
                vm.channels.filter { vm.nodeOf(it) in ids }
            }
        }
        base.sortedWith(
            compareBy<Channel>({ LiveTree.order[vm.nodeOf(it)] ?: 999 }, { LiveClassifier.naturalKey(it.name) }),
        )
    }

    val treeRows = remember(expanded, prefs.showAdult) {
        val out = ArrayList<Pair<TreeNode, Int>>()
        fun walk(n: TreeNode, depth: Int) {
            out.add(n to depth)
            if (n.id in expanded) n.children.forEach { walk(it, depth + 1) }
        }
        LiveTree.roots.forEach { if (it.id != LiveTree.ADULT || prefs.showAdult) walk(it, 0) }
        out
    }

    val winStart = now - now % HALF_HOUR
    val winEnd = winStart + prefs.guideHours * HOUR
    val totalWidth = span(winEnd - winStart)
    val hScroll = rememberScrollState()
    val shift = prefs.epgShiftHours * HOUR

    Row(Modifier.fillMaxSize()) {
        // ---- Category tree ----
        LazyColumn(
            Modifier.width(250.dp).fillMaxHeight().background(Panel).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(treeRows, key = { it.first.id }) { (node, depth) ->
                val hasKids = node.children.isNotEmpty()
                val open = node.id in expanded
                Row(
                    Modifier.fillMaxWidth().padding(start = (depth * 14).dp)
                        .tv(selected = node.id == selected) {
                            if (node.id == LiveTree.ADULT && prefs.adultPin.isNotBlank() && !adultUnlocked) {
                                pinPrompt = true
                            } else {
                                selected = node.id
                                if (node.id != LiveTree.ADULT) vm.update { it.copy(lastNode = node.id) }
                                if (hasKids) expanded = if (open) expanded - node.id else expanded + node.id
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        node.label + if (hasKids) (if (open) "  ▾" else "  ▸") else "",
                        Modifier.weight(1f),
                        color = TextHi,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = if (depth == 0) FontWeight.Bold else FontWeight.Normal,
                    )
                    Text("${counts[node.id] ?: 0}", color = TextLo, fontSize = 12.sp)
                }
            }
        }

        // ---- Guide ----
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 10.dp, top = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Header(LiveTree.path(selected).substringAfterLast(" > "), Modifier.padding(end = 12.dp))
                Sub("${dayLabel(now)}  •  hold OK or press ≡ on a channel to favorite / move it")
            }
            Spacer(Modifier.height(4.dp))
            Row {
                Spacer(Modifier.width(CHANNEL_W))
                Row(Modifier.weight(1f).horizontalScroll(hScroll)) {
                    var t = winStart
                    while (t < winEnd) {
                        Box(Modifier.width(span(HALF_HOUR))) {
                            Text(timeLabel(t), color = TextLo, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp))
                        }
                        t += HALF_HOUR
                    }
                }
            }
            Spacer(Modifier.height(2.dp))

            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Sub("Nothing here yet. Open any channel's menu and use \"Move to\" to put channels in this category.")
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(list, key = { it.id }) { ch ->
                        val raw = if (ch.epgId != null) vm.epg[ch.epgId] else null
                        val progs = remember(raw, shift, winStart, winEnd) {
                            (raw ?: emptyList())
                                .map { Programme(it.s + shift, it.e + shift, it.t, it.d) }
                                .filter { it.e > winStart && it.s < winEnd }
                        }
                        Row(Modifier.fillMaxWidth().height(ROW_H), verticalAlignment = Alignment.CenterVertically) {
                            ChannelCell(ch, ch.id in vm.user.favorites, onPlay = { onPlay(ch) }, onMenu = { menuFor = ch })
                            Row(Modifier.weight(1f).fillMaxHeight().horizontalScroll(hScroll)) {
                                GuideBlocks(
                                    progs, winStart, winEnd, totalWidth, now,
                                    onPlayChannel = { onPlay(ch) },
                                    onMenu = { menuFor = ch },
                                    onProgram = { p -> if (now >= p.s && now < p.e) onPlay(ch) else info = ch to p },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    menuFor?.let { ChannelMenuDialog(vm, it) { menuFor = null } }
    if (pinPrompt) {
        PinDialog(prefs.adultPin, onDismiss = { pinPrompt = false }) {
            adultUnlocked = true
            pinPrompt = false
            selected = LiveTree.ADULT
        }
    }
    info?.let { (ch, p) ->
        DialogCard(onDismiss = { info = null }) {
            Header(p.t)
            Sub("${ch.name}  •  ${timeLabel(p.s)} – ${timeLabel(p.e)}")
            if (p.d.isNotBlank()) Text(p.d, Modifier.padding(top = 10.dp), color = TextHi, fontSize = 15.sp)
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Watch channel now", Modifier.autoFocus()) { info = null; onPlay(ch) }
                Pill(if (ch.id in vm.user.favorites) "Remove favorite" else "Add favorite") { vm.toggleFavorite(ch) }
                Pill("Close") { info = null }
            }
        }
    }
}

@Composable
private fun ChannelCell(ch: Channel, fav: Boolean, onPlay: () -> Unit, onMenu: () -> Unit) {
    Row(
        Modifier.width(CHANNEL_W).fillMaxHeight().padding(end = 4.dp, top = 2.dp, bottom = 2.dp)
            .tv(onLongClick = onMenu, onClick = onPlay)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(ch.logo, contentDescription = null, modifier = Modifier.size(34.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            (if (fav) "★ " else "") + ch.name,
            color = TextHi,
            fontSize = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GuideBlocks(
    progs: List<Programme>,
    winStart: Long,
    winEnd: Long,
    totalWidth: Dp,
    now: Long,
    onPlayChannel: () -> Unit,
    onMenu: () -> Unit,
    onProgram: (Programme) -> Unit,
) {
    if (progs.isEmpty()) {
        Box(
            Modifier.width(totalWidth).fillMaxHeight().padding(end = 2.dp, top = 2.dp, bottom = 2.dp)
                .tv(onLongClick = onMenu, onClick = onPlayChannel)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) { Text("No guide data  •  press OK to watch", color = TextLo, fontSize = 14.sp, maxLines = 1) }
        return
    }
    var cursor = winStart
    for (p in progs) {
        val s = maxOf(p.s, winStart, cursor)
        val e = minOf(p.e, winEnd)
        if (e <= s) continue
        if (s > cursor) Spacer(Modifier.width(span(s - cursor)))
        val airing = now >= p.s && now < p.e
        Column(
            Modifier.width(span(e - s)).fillMaxHeight().padding(end = 2.dp, top = 2.dp, bottom = 2.dp)
                .tv(base = if (airing) Airing else Chip, onLongClick = onMenu) { onProgram(p) }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(p.t, color = TextHi, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            Text("${timeLabel(p.s)} – ${timeLabel(p.e)}", color = TextLo, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Clip)
        }
        cursor = e
    }
    if (cursor < winEnd) Spacer(Modifier.width(span(winEnd - cursor)))
}

/** Favorite / move / hide menu for one channel. Used from the guide and the Channel Manager. */
@Composable
fun ChannelMenuDialog(vm: AppViewModel, ch: Channel, onDismiss: () -> Unit) {
    val fav = ch.id in vm.user.favorites
    val hasOverride = vm.user.overrides.containsKey(ch.id)
    DialogCard(onDismiss, width = 620) {
        Header(ch.name)
        Sub("Currently in: ${LiveTree.path(vm.nodeOf(ch))}")
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item {
                MenuRow(if (fav) "★ Remove from Favorites" else "☆ Add to Favorites", Modifier.autoFocus()) {
                    vm.toggleFavorite(ch); onDismiss()
                }
            }
            if (hasOverride) item { MenuRow("↺ Put back in its automatic category") { vm.moveChannel(ch, null); onDismiss() } }
            if (vm.nodeOf(ch) != LiveTree.HIDDEN) item { MenuRow("✕ Hide this channel") { vm.moveChannel(ch, LiveTree.HIDDEN); onDismiss() } }
            item { Sub("Move to:", Modifier.padding(top = 8.dp, start = 4.dp)) }
            items(LiveTree.assignable.filter { it != LiveTree.ADULT || vm.prefs.showAdult }) { node ->
                MenuRow(LiveTree.path(node), selected = node == vm.nodeOf(ch)) { vm.moveChannel(ch, node); onDismiss() }
            }
        }
        Row(Modifier.padding(top = 12.dp)) { Pill("Close") { onDismiss() } }
    }
}

@Composable
private fun MenuRow(text: String, modifier: Modifier = Modifier, selected: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth().tv(selected = selected, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) { Text(text, color = TextHi, fontSize = 16.sp) }
}

/** Numeric PIN pad that works with the remote's D-pad. Auto-checks once enough digits are entered. */
@Composable
fun PinDialog(pin: String, onDismiss: () -> Unit, onSuccess: () -> Unit) {
    var entered by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    DialogCard(onDismiss, width = 520) {
        Header("Enter PIN")
        Sub(if (wrong) "Wrong PIN, try again" else "Use the number buttons")
        Text(
            "●".repeat(entered.length).ifEmpty { "—" },
            Modifier.padding(vertical = 12.dp),
            color = TextHi,
            fontSize = 26.sp,
        )
        val digits = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            digits.forEachIndexed { i, d ->
                Pill(d, if (i == 0) Modifier.autoFocus() else Modifier) {
                    val next = entered + d
                    if (next.length >= pin.length) {
                        if (next == pin) onSuccess() else { entered = ""; wrong = true }
                    } else {
                        entered = next
                        wrong = false
                    }
                }
            }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("Clear") { entered = ""; wrong = false }
            Pill("Cancel") { onDismiss() }
        }
    }
}
