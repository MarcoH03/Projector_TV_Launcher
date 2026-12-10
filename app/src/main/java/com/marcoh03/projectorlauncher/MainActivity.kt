package com.marcoh03.projectorlauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.tv.TvInputManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.marcoh03.projectorlauncher.cinema.CinemaSetupScreen
import com.marcoh03.projectorlauncher.data.Images
import com.marcoh03.projectorlauncher.files.FilesScreen
import com.marcoh03.projectorlauncher.health.HealthScreen
import com.marcoh03.projectorlauncher.health.HealthService
import com.marcoh03.projectorlauncher.files.ImageScreen
import com.marcoh03.projectorlauncher.home.AllAppsScreen
import com.marcoh03.projectorlauncher.home.HomeScreen
import com.marcoh03.projectorlauncher.inputs.Inputs
import com.marcoh03.projectorlauncher.inputs.InputsScreen
import com.marcoh03.projectorlauncher.mirroring.MirroringScreen
import com.marcoh03.projectorlauncher.settings.DeviceInfoScreen
import com.marcoh03.projectorlauncher.settings.SettingsScreen
import com.marcoh03.projectorlauncher.ui.LauncherTheme
import com.marcoh03.projectorlauncher.ui.Palette
import com.marcoh03.projectorlauncher.ui.hideSystemBars
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var state: LauncherState
    private var stopWatchingInputs: () -> Unit = {}
    private var resumed = false

    private val packages = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Images.forgetApps()
            lifecycleScope.launch { state.refreshApps() }
        }
    }

    private val drives = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val mounted = intent.action == Intent.ACTION_MEDIA_MOUNTED
            lifecycleScope.launch {
                state.refreshVolumes(announce = mounted)
                val drive = state.newDrive
                if (mounted && drive != null && state.prefs.autoUsb && resumed && state.screen == Screen.Home) {
                    state.push(Screen.Files(drive.path))
                    state.newDrive = null
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemBars()
        state = LauncherState(this)
        setContent {
            LauncherTheme {
                Box(Modifier.fillMaxSize().background(Palette.background)) { Screens(state) }
            }
        }
        ContextCompat.registerReceiver(this, packages, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED); addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(this, drives, IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED); addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_REMOVED); addAction(Intent.ACTION_MEDIA_EJECT)
            addAction(Intent.ACTION_MEDIA_BAD_REMOVAL)
            addDataScheme("file")
        }, ContextCompat.RECEIVER_EXPORTED)
        stopWatchingInputs = Inputs.watch(this) { inputId, inputState ->
            state.refreshInputs()
            // Optional: show a device as soon as it's plugged in (Settings → "Cambiar a HDMI al conectar").
            if (inputState == TvInputManager.INPUT_STATE_CONNECTED && state.prefs.autoHdmi && resumed) {
                state.inputs.firstOrNull { it.id == inputId }?.let { Inputs.open(this, it) }
            }
        }
        lifecycleScope.launch { state.refreshApps(); state.refreshVolumes() }
        HealthService.start(this)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        hideSystemBars()
        state.refreshInputs()
        lifecycleScope.launch { state.refreshVolumes() }
        lifecycleScope.launch { state.refreshCinema() }
    }

    override fun onPause() {
        resumed = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The remote's Home button while the launcher is open: back to the main screen.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) state.home()
    }

    /**
     * Extra buttons of the remote while the launcher is open (codes to confirm with `adb shell getevent -lt`,
     * see docs/PROYECTOR.md): Settings → projector settings, Source → HDMI, HDMI 1/2 → that input, Focus → autofocus.
     */
    @android.annotation.SuppressLint("RestrictedApi") // lint false positive on ComponentActivity.dispatchKeyEvent
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_UP) {
            when (event.keyCode) {
                android.view.KeyEvent.KEYCODE_SETTINGS -> {
                    if (!com.marcoh03.projectorlauncher.device.Projector.has(this, com.marcoh03.projectorlauncher.device.Projector.PICTURE)) state.push(Screen.Settings)
                    else com.marcoh03.projectorlauncher.device.Projector.open(this, com.marcoh03.projectorlauncher.device.Projector.PICTURE, "Ajustes del proyector")
                    return true
                }
                android.view.KeyEvent.KEYCODE_TV_INPUT -> { state.home(); state.push(Screen.Inputs); return true }
                android.view.KeyEvent.KEYCODE_TV_INPUT_HDMI_1, android.view.KeyEvent.KEYCODE_TV_INPUT_HDMI_2 -> {
                    val n = if (event.keyCode == android.view.KeyEvent.KEYCODE_TV_INPUT_HDMI_1) "1" else "2"
                    val hdmi = state.inputs.filter { it.parentId == null }
                    (hdmi.firstOrNull { it.label.contains(n) } ?: hdmi.getOrNull(n.toInt() - 1))?.let { Inputs.open(this, it) }
                    return true
                }
                android.view.KeyEvent.KEYCODE_FOCUS -> {
                    com.marcoh03.projectorlauncher.device.Projector.open(this, com.marcoh03.projectorlauncher.device.Projector.AUTOFOCUS, "Enfoque")
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        unregisterReceiver(packages)
        unregisterReceiver(drives)
        stopWatchingInputs()
        super.onDestroy()
    }
}

@Composable
private fun Screens(state: LauncherState) {
    // Back never leaves the launcher: it only closes the screen on top.
    BackHandler(enabled = true) { state.pop() }
    val s = state.screen
    // Each screen in the stack keeps its own state (folders, focus).
    key(state.stack.size, s) { ScreenContent(state, s) }
}

@Composable
private fun ScreenContent(state: LauncherState, s: Screen) {
    when (s) {
        Screen.Home -> HomeScreen(state)
        Screen.AllApps -> AllAppsScreen(state)
        Screen.Inputs -> InputsScreen(state)
        is Screen.Files -> FilesScreen(state, s.path)
        is Screen.Image -> ImageScreen(s.paths, s.index)
        Screen.Mirroring -> MirroringScreen(state)
        Screen.Settings -> SettingsScreen(state)
        Screen.DeviceInfo -> DeviceInfoScreen()
        Screen.CinemaSetup -> CinemaSetupScreen(state)
        Screen.Health -> HealthScreen(state)
    }
}
