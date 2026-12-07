package com.marcoh03.projectorlauncher.ui

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import com.marcoh03.projectorlauncher.R

/** Inter (SIL Open Font License, see third_party/Inter-OFL.txt): clean like Apple's San Francisco. */
val Inter = FontFamily(
    Font(R.font.inter_light, FontWeight.Light),
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/** Dark, quiet colours in the style of Apple TV: near-black, translucent white surfaces, one accent per section. */
object Palette {
    val background = Color(0xFF0B0C10)
    val surface = Color(0x1FFFFFFF)          // white at 12 %
    val surfaceHigh = Color(0x33FFFFFF)
    val text = Color(0xFFF5F5F7)
    val textDim = Color(0xFF9A9FA8)
    val focusBg = Color(0xFFF5F5F7)          // a selected row turns white…
    val focusText = Color(0xFF0B0C10)        // …with dark text
    val accent = Color(0xFF4F9DFF)
    val ok = Color(0xFF5BD08A)
    val warn = Color(0xFFFFC15E)

    val cinema = Color(0xFFD2493F)
    val hdmi = Color(0xFF3F7BD9)
    val usb = Color(0xFFD9963A)
    val mirror = Color(0xFF8B68DE)
    val projector = Color(0xFF2E9E86)
    val settings = Color(0xFF6E7684)
    val store = Color(0xFF2FB67C)
}

@Composable
fun LauncherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.accent,
            background = Palette.background,
            surface = Palette.background,
            onSurface = Palette.text,
            onBackground = Palette.text,
            surfaceVariant = Palette.surface,
            onSurfaceVariant = Palette.textDim,
        ),
        // tv-material's list rows and buttons use the theme's typography, so it gets Inter too.
        typography = Typography().let { t ->
            Typography(
                displayLarge = t.displayLarge.copy(fontFamily = Inter), displayMedium = t.displayMedium.copy(fontFamily = Inter),
                displaySmall = t.displaySmall.copy(fontFamily = Inter), headlineLarge = t.headlineLarge.copy(fontFamily = Inter),
                headlineMedium = t.headlineMedium.copy(fontFamily = Inter), headlineSmall = t.headlineSmall.copy(fontFamily = Inter),
                titleLarge = t.titleLarge.copy(fontFamily = Inter), titleMedium = t.titleMedium.copy(fontFamily = Inter),
                titleSmall = t.titleSmall.copy(fontFamily = Inter), bodyLarge = t.bodyLarge.copy(fontFamily = Inter),
                bodyMedium = t.bodyMedium.copy(fontFamily = Inter), bodySmall = t.bodySmall.copy(fontFamily = Inter),
                labelLarge = t.labelLarge.copy(fontFamily = Inter), labelMedium = t.labelMedium.copy(fontFamily = Inter),
                labelSmall = t.labelSmall.copy(fontFamily = Inter),
            )
        },
    ) {
        CompositionLocalProvider(
            LocalContentColor provides Palette.text,
            LocalTextStyle provides TextStyle(fontFamily = Inter),
            content = content,
        )
    }
}

/** Full screen: no status or navigation bar over the picture. */
fun Activity.hideSystemBars() {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    WindowInsetsControllerCompat(window, window.decorView).apply {
        hide(WindowInsetsCompat.Type.systemBars())
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}
