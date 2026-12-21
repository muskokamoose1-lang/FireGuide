package com.fireguide.tv

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fireguide.tv.ui.AppViewModel
import com.fireguide.tv.ui.Bg
import com.fireguide.tv.ui.Card
import com.fireguide.tv.ui.ChannelManagerScreen
import com.fireguide.tv.ui.DetailScreen
import com.fireguide.tv.ui.FireGuideTheme
import com.fireguide.tv.ui.LiveScreen
import com.fireguide.tv.ui.OnDemandScreen
import com.fireguide.tv.ui.Pill
import com.fireguide.tv.ui.SettingsScreen
import com.fireguide.tv.ui.Shelf
import com.fireguide.tv.ui.ShelfGridScreen
import com.fireguide.tv.ui.TextLo
import com.fireguide.tv.ui.TextHi
import com.fireguide.tv.ui.Warm
import com.fireguide.tv.ui.ago
import com.fireguide.tv.ui.autoFocus

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FireGuideTheme { App() } }
    }
}

@Composable
private fun App(vm: AppViewModel = viewModel()) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(-1) }       // 0 Live TV, 1 On Demand, 2 Settings
    var detail by remember { mutableStateOf<Card?>(null) }
    var grid by remember { mutableStateOf<Shelf?>(null) }
    var channelManager by remember { mutableStateOf(false) }

    LaunchedEffect(vm.loaded) {
        if (vm.loaded && tab < 0) tab = if (!vm.prefs.hasAccount) 2 else vm.prefs.startTab
    }
    LaunchedEffect(vm.toast) {
        vm.toast?.let {
            Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
            vm.toast = null
        }
    }

    // Back closes the top-most layer first.
    BackHandler(enabled = detail != null) { detail = null }
    BackHandler(enabled = detail == null && grid != null) { grid = null }

    val overlay = detail != null || grid != null || channelManager

    Box(Modifier.fillMaxSize().background(Bg)) {
        // Main layers stay composed (keeps scroll positions) but can't steal focus while an overlay is open.
        Column(Modifier.fillMaxSize().focusProperties { canFocus = !overlay }) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("FireGuide", color = Warm, fontSize = 22.sp, modifier = Modifier.padding(end = 12.dp))
                Pill("Live TV", Modifier.then(if (tab == 0) Modifier.autoFocus() else Modifier), selected = tab == 0) { tab = 0 }
                Pill("On Demand", selected = tab == 1) { tab = 1 }
                Pill("Settings", Modifier.then(if (tab == 2) Modifier.autoFocus() else Modifier), selected = tab == 2) { tab = 2 }
                Box(Modifier.weight(1f))
                Text(
                    if (vm.busy) "⟳  ${vm.status.ifEmpty { "Updating..." }}"
                    else if (vm.meta.epgUpdated > 0) "Guide updated ${ago(vm.meta.epgUpdated)}" else "",
                    color = TextLo,
                    fontSize = 13.sp,
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    0 -> LiveScreen(vm) { ch -> vm.playChannel(ctx, ch) }
                    1 -> OnDemandScreen(vm, onOpen = { detail = it }, onSeeAll = { grid = it })
                    2 -> SettingsScreen(vm, onChannelManager = { channelManager = true })
                }
            }
        }

        if (grid != null) Box(Modifier.fillMaxSize().background(Bg)) {
            ShelfGridScreen(grid!!, vm) { detail = it }
        }
        if (detail != null) Box(Modifier.fillMaxSize().background(Bg)) {
            DetailScreen(detail!!, vm)
        }
        if (channelManager) Box(Modifier.fillMaxSize().background(Bg)) {
            ChannelManagerScreen(vm) { channelManager = false }
        }
    }
}
