package com.marcoh03.projectorlauncher.ui

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

object Palette {
    val background = Color(0xFF0E1116)
    val surface = Color(0xFF1A1F27)
    val surfaceHigh = Color(0xFF252C37)
    val text = Color(0xFFF4F6FA)
    val textDim = Color(0xFFB3BCCB)
    val accent = Color(0xFF4F9DFF)
    val focus = Color.White
    val ok = Color(0xFF5BD08A)
    val warn = Color(0xFFFFC15E)

    // One colour per main tile, so each is recognisable from the sofa.
    val cinema = Color(0xFFE5484D)
    val hdmi = Color(0xFF3E8BFF)
    val usb = Color(0xFFF2A33A)
    val store = Color(0xFF2FB67C)
    val mirror = Color(0xFF9B6DFF)
    val settings = Color(0xFF6B7789)
}

@Composable
fun LauncherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.accent,
            background = Palette.background,
            surface = Palette.surface,
            onSurface = Palette.text,
            onBackground = Palette.text,
            surfaceVariant = Palette.surfaceHigh,
            onSurfaceVariant = Palette.textDim,
        ),
        content = { CompositionLocalProvider(LocalContentColor provides Palette.text, content = content) },
    )
}

/** Full screen: no status or navigation bar over the picture. */
fun Activity.hideSystemBars() {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    WindowInsetsControllerCompat(window, window.decorView).apply {
        hide(WindowInsetsCompat.Type.systemBars())
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}
