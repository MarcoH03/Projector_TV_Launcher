package com.marcoh03.projectorlauncher.mirroring

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.marcoh03.projectorlauncher.LauncherState
import com.marcoh03.projectorlauncher.data.AppInfo
import com.marcoh03.projectorlauncher.data.Apps
import com.marcoh03.projectorlauncher.home.AppPickerDialog
import com.marcoh03.projectorlauncher.ui.ListPadding
import com.marcoh03.projectorlauncher.ui.ListRow
import com.marcoh03.projectorlauncher.ui.Notice
import com.marcoh03.projectorlauncher.ui.Palette
import com.marcoh03.projectorlauncher.ui.ScreenScaffold
import com.marcoh03.projectorlauncher.ui.SectionTitle
import kotlinx.coroutines.delay

/**
 * Screen mirroring. An iPhone mirrors with AirPlay, which Android doesn't receive by itself:
 * a receiver app (AirScreen, or the projector's own EShare/LeLink…) does it. This screen finds it and opens it.
 */
object Mirroring {
    /** AirScreen: free on the Play Store for Android TV; receives AirPlay, Google Cast and Miracast. */
    const val AIRSCREEN = "com.ionitech.airscreen"

    private val known = listOf(
        AIRSCREEN, "com.ecloud.eshare.server", "com.eshare.server", "com.hpplay.happyplay.aw", "com.hpplay.happycast",
        "com.waxrain.airplaydmr", "com.waxrain.airplaydmr2", "com.waxrain.airplaydmr3", "com.softwinner.miracastReceiver",
        "com.droidlogic.miracast", "com.mediatek.wfd.sink", "com.android.tv.miracast",
    )
    private val keywords = listOf("airplay", "airscreen", "airpin", "eshare", "hpplay", "lelink", "miracast", "mirror",
        "screencast", "castreceiver", "wfd", "multiscreen", "duplicar", "proyección", "screen share", "screenshare")

    fun receivers(apps: List<AppInfo>, chosen: String?): List<AppInfo> = apps.filter { a ->
        a.packageName == chosen || a.packageName in known ||
            keywords.any { k -> a.packageName.lowercase().contains(k) || a.label.lowercase().contains(k) }
    }.sortedBy { it.packageName != chosen }
}

@Composable
fun MirroringScreen(state: LauncherState) {
    val context = LocalContext.current
    state.prefs.version
    var picking by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }
    val receivers = Mirroring.receivers(state.apps, state.prefs.mirroringApp)
    val hasAirScreen = receivers.any { it.packageName == Mirroring.AIRSCREEN }

    ScreenScaffold("Duplicar pantalla", "Ver la pantalla del iPhone, de un Android o de un PC en el proyector") {
        LazyColumn(contentPadding = ListPadding) {
            if (receivers.isNotEmpty()) {
                item { SectionTitle("Abrir el receptor y luego conectar desde el teléfono") }
                items(receivers.size) { i ->
                    val app = receivers[i]
                    ListRow(
                        app.label, { Apps.launch(context, app.packageName) },
                        if (i == 0) Modifier.focusRequester(first) else Modifier,
                        subtitle = if (app.packageName == Mirroring.AIRSCREEN) "AirPlay (iPhone/Mac), Google Cast y Miracast" else app.packageName,
                        icon = Icons.Default.ScreenShare, iconTint = Palette.mirror,
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
            if (!hasAirScreen) {
                item {
                    ListRow(
                        "Instalar AirScreen (gratis)", { Apps.openStorePage(context, Mirroring.AIRSCREEN) },
                        if (receivers.isEmpty()) Modifier.focusRequester(first) else Modifier,
                        subtitle = "Receptor AirPlay para Android TV: así el iPhone ve el proyector",
                        icon = Icons.Default.Download, iconTint = Palette.store,
                    )
                }
            }
            item {
                ListRow("Elegir otra app receptora…", { picking = true }, subtitle = "Si el proyector trae la suya y no aparece arriba", icon = Icons.Default.Edit)
                Spacer(Modifier.height(20.dp))
            }
            item {
                Notice(
                    "Desde el iPhone (AirPlay)",
                    "1. Abre el receptor (AirScreen) en el proyector.\n" +
                        "2. iPhone y proyector en la misma Wi-Fi.\n" +
                        "3. En el iPhone: Centro de control → Duplicar pantalla → el nombre del proyector.\n" +
                        "Para ver solo un vídeo (YouTube, Fotos) usa el botón AirPlay del vídeo: va más fluido que duplicar.\n" +
                        "Netflix, Disney+ y otras apps con DRM no se pueden duplicar: instala su app en el proyector.",
                )
                Spacer(Modifier.height(12.dp))
                Notice(
                    "Desde Android o Windows",
                    "Android: Ajustes rápidos → Enviar / Smart View / Duplicar pantalla.\n" +
                        "Windows: tecla Windows + K. (Necesita un receptor con Miracast, como AirScreen.)",
                )
            }
        }
    }
    if (picking) {
        AppPickerDialog("App para duplicar pantalla", state.apps) { app ->
            picking = false
            if (app != null) state.prefs.mirroringApp = app.packageName
        }
    }
}
