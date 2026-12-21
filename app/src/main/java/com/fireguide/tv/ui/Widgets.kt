package com.fireguide.tv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fireguide.tv.data.RatingInfo

/**
 * Remote-friendly clickable surface: highlights with a blue ring when focused.
 * OK = onClick. Press-and-hold OK, or the Menu (≡) button, = onLongClick.
 * Must come before padding/content modifiers that should sit inside the surface.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.tv(
    shape: Shape = RoundedCornerShape(10.dp),
    base: Color = Chip,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> ChipHi
        selected -> SelBg
        else -> base
    }
    return this
        .onKeyEvent { e ->
            if (onLongClick != null && e.key == Key.Menu && e.type == KeyEventType.KeyUp) {
                onLongClick()
                true
            } else false
        }
        .onFocusChanged { focused = it.isFocused }
        .clip(shape)
        .background(bg)
        .then(if (focused) Modifier.border(3.dp, Accent, shape) else Modifier)
        .combinedClickable(onLongClick = onLongClick, onClick = onClick)
}

/** Asks for focus once when first shown. Place before .tv(...). */
@Composable
fun Modifier.autoFocus(): Modifier {
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    return this.focusRequester(fr)
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, selected: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.tv(shape = RoundedCornerShape(50), selected = selected, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = TextHi,
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
fun RatingBadge(info: RatingInfo?, modifier: Modifier = Modifier) {
    val label: String
    val bg: Color
    val fg: Color
    when {
        info?.rt != null -> { label = "RT ${info.rt}"; bg = RtRed; fg = Color.White }
        info?.imdb != null -> { label = "IMDb ${info.imdb}"; bg = ImdbYellow; fg = Color.Black }
        else -> return
    }
    Text(
        label,
        modifier = modifier.clip(RoundedCornerShape(4.dp)).background(bg).padding(horizontal = 6.dp, vertical = 2.dp),
        color = fg,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
fun DialogCard(onDismiss: () -> Unit, width: Int = 560, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.width(width.dp).clip(RoundedCornerShape(16.dp)).background(Panel).padding(22.dp),
        ) { content() }
    }
}

@Composable
fun Header(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = TextHi, fontSize = 22.sp, fontWeight = FontWeight.Bold)
}

@Composable
fun Sub(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = TextLo, fontSize = 14.sp)
}
