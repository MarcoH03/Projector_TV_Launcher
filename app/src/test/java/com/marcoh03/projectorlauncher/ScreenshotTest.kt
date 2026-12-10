package com.marcoh03.projectorlauncher

import android.content.ComponentName
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.marcoh03.projectorlauncher.cinema.CinemaSetupScreen
import com.marcoh03.projectorlauncher.cinema.ContinueItem
import com.marcoh03.projectorlauncher.data.AppInfo
import com.marcoh03.projectorlauncher.health.HealthScreen
import com.marcoh03.projectorlauncher.health.Sample
import com.marcoh03.projectorlauncher.home.AllAppsScreen
import com.marcoh03.projectorlauncher.home.HomeScreen
import com.marcoh03.projectorlauncher.home.lastFocus
import com.marcoh03.projectorlauncher.inputs.InputsScreen
import com.marcoh03.projectorlauncher.mirroring.MirroringScreen
import com.marcoh03.projectorlauncher.settings.SettingsScreen
import com.marcoh03.projectorlauncher.data.Volume
import com.marcoh03.projectorlauncher.ui.LauncherTheme
import com.marcoh03.projectorlauncher.ui.Palette
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the main screens as the P1 projector shows them (1280×720 px at 160 dpi = 1280×720 dp), without a device. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun state() = LauncherState(ApplicationProvider.getApplicationContext()).apply {
        apps = listOf(AppInfo("com.android.vending", "Play Store", ComponentName("x", "y"), false)) +
            listOf("Netflix", "YouTube", "Disney+", "Prime Video", "Spotify", "VLC", "Kodi", "Plex", "Twitch").map {
                AppInfo("com.example.${it.lowercase().filter(Char::isLetter)}", it, ComponentName("x", "y"), false)
            }
        volumes = listOf(Volume("SanDisk USB", "/storage/1234-ABCD", true), Volume("Almacenamiento interno", "/storage/emulated/0", false))
        cinema = CinemaStatus("http://192.168.1.20:8484", true, "Marcos MacBook", listOf(
            ContinueItem("a", "My Hero Academia", "T1 E4 · Start Line", null, 600.0, 1400.0, false),
            ContinueItem("b", "Spirited Away", null, null, 3000.0, 7500.0, false),
            ContinueItem("c", "The Bear", "T2 E5 · Pop", null, 0.0, 1800.0, true),
        ))
    }

    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        // The selected tile sways forever, so the clock is driven by hand instead of waiting for idle.
        compose.mainClock.autoAdvance = false
        compose.setContent { LauncherTheme { Box(Modifier.fillMaxSize().background(Palette.background)) { content() } } }
        compose.mainClock.advanceTimeBy(1400)
        compose.onRoot().captureRoboImage("../docs/screenshots/$name.png")
    }

    @Test fun home() { lastFocus = "cinema"; val s = state(); shot("home") { HomeScreen(s) } }
    @Test fun homeSettings() { lastFocus = "settings"; val s = state(); shot("home-settings") { HomeScreen(s) } }
    @Test fun homeApp() { lastFocus = "app:com.example.netflix"; val s = state(); shot("home-app") { HomeScreen(s) } }
    @Test fun allApps() { val s = state(); shot("all-apps") { AllAppsScreen(s) } }
    @Test fun inputs() { val s = state(); shot("inputs") { InputsScreen(s) } }
    @Test fun mirroring() { val s = state(); shot("mirroring") { MirroringScreen(s) } }
    @Test fun settings() { val s = state(); shot("settings") { SettingsScreen(s) } }
    @Test fun health() {
        val s = state()
        // A long film: the projector warming up towards its limit.
        val readings = (0..80).map { m ->
            Sample(m * 60_000L, (40 + m) * 60_000L, "b", tempC = 62f + m * 0.38f, tripC = 105f, zone = "cpu_thermal",
                cpuCapPct = if (m > 70) 75 else 100, availMb = 820 - m * 3, totalMb = 1930, swapFreeMb = 610, dataFreeMb = 5200)
        }
        shot("health") { HealthScreen(s, readings) }
    }
    @Test fun cinemaSetup() { val s = state(); shot("cinema-setup") { CinemaSetupScreen(s) } }
}
