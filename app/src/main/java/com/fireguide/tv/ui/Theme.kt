package com.fireguide.tv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

val Bg = Color(0xFF0D1117)
val Panel = Color(0xFF151B23)
val Chip = Color(0xFF1E2733)
val ChipHi = Color(0xFF2B3748)
val SelBg = Color(0xFF1F3A5F)
val Airing = Color(0xFF223049)
val Accent = Color(0xFF2D7FF9)
val Warm = Color(0xFFFF6A3D)
val TextHi = Color(0xFFE6EDF3)
val TextLo = Color(0xFF8B98A9)
val RtRed = Color(0xFFFA320A)
val ImdbYellow = Color(0xFFF5C518)

/**
 * Fire TV screens report different densities depending on the device and its resolution setting.
 * Normalising to a 1280 dp wide canvas makes every size below behave the same everywhere.
 */
@Composable
fun FireGuideTheme(content: @Composable () -> Unit) {
    val dm = LocalContext.current.resources.displayMetrics
    val widthPx = maxOf(dm.widthPixels, dm.heightPixels)
    val density = Density(density = widthPx / 1280f, fontScale = 1f)
    CompositionLocalProvider(LocalDensity provides density) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = Accent,
                background = Bg,
                surface = Panel,
                onBackground = TextHi,
                onSurface = TextHi,
            ),
            content = content,
        )
    }
}
