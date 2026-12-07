package com.marcoh03.projectorlauncher.inputs

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.SettingsInputHdmi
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
import com.marcoh03.projectorlauncher.data.Apps
import com.marcoh03.projectorlauncher.device.Projector
import com.marcoh03.projectorlauncher.home.AppPickerDialog
import com.marcoh03.projectorlauncher.ui.ListPadding
import com.marcoh03.projectorlauncher.ui.ListRow
import com.marcoh03.projectorlauncher.ui.Notice
import com.marcoh03.projectorlauncher.ui.Palette
import com.marcoh03.projectorlauncher.ui.ScreenScaffold
import com.marcoh03.projectorlauncher.ui.SectionTitle
import kotlinx.coroutines.delay

@Composable
fun InputsScreen(state: LauncherState) {
    val context = LocalContext.current
    state.prefs.version
    var picking by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { state.refreshInputs(); delay(50); runCatching { first.requestFocus() } }
    val sourceApps = Inputs.sourceApps(context, state.apps)
    val chosen = state.prefs.sourceApp
    // The P1's own source apps may have no launcher entry, so they are listed even when absent from the apps.
    val vendor = remember {
        listOf(Projector.SOURCE to "Fuente HDMI / AV", Projector.LIVE_TV to "Ver la entrada")
            .filter { (pkg, _) -> Projector.has(context, pkg) && sourceApps.none { it.packageName == pkg } }
    }
    val vendorSource = vendor.isNotEmpty() || sourceApps.any { it.packageName == Projector.SOURCE }

    ScreenScaffold("Entradas HDMI", "Elige qué mostrar. Pulsa Atrás para volver aquí desde la entrada.", Icons.Default.SettingsInputHdmi, Palette.hdmi) {
        LazyColumn(contentPadding = ListPadding) {
            if (state.inputs.isEmpty()) {
                item {
                    Notice(
                        "El sistema no muestra las entradas HDMI",
                        if (vendorSource) "El P1 cambia de fuente con su propia app (Fuente HDMI, abajo). También funciona el " +
                            "botón de fuente (⇄ / SOURCE) del control remoto."
                        else "Este proyector cambia de fuente con su propia app. Elígela abajo (suele llamarse \"Fuente\", " +
                            "\"Source\", \"Input\" o \"HDMI\") y la abriremos desde aquí. También suele funcionar el botón " +
                            "de fuente (⇄ / SOURCE) del control remoto.",
                    )
                    Spacer(Modifier.height(16.dp))
                }
            } else {
                items(state.inputs.size) { i ->
                    val input = state.inputs[i]
                    ListRow(
                        title = input.label,
                        subtitle = listOfNotNull(
                            if (input.parentId != null) "Dispositivo HDMI-CEC" else input.typeName,
                            when (input.state) {
                                null -> null
                                android.media.tv.TvInputManager.INPUT_STATE_CONNECTED -> "con señal"
                                android.media.tv.TvInputManager.INPUT_STATE_CONNECTED_STANDBY -> "en reposo"
                                else -> "sin cable"
                            },
                        ).joinToString(" · "),
                        icon = if (input.parentId != null) Icons.Default.Devices else Icons.Default.Cable,
                        status = if (input.connected) Palette.ok else Palette.textDim,
                        onClick = { Inputs.open(context, input) },
                        // Long press: let the projector's own TV app show it instead.
                        onLongClick = { Inputs.open(context, input, inLauncher = false) },
                        modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                    )
                }
                item { Spacer(Modifier.height(20.dp)) }
            }

            item { SectionTitle("App de fuentes del proyector") }
            items(vendor.size) { i ->
                val (pkg, name) = vendor[i]
                ListRow(
                    name, onClick = { Projector.open(context, pkg, name) }, subtitle = "Del proyector · $pkg", icon = Icons.Default.LiveTv,
                    modifier = if (i == 0 && state.inputs.isEmpty()) Modifier.focusRequester(first) else Modifier,
                )
            }
            items(sourceApps.size) { i ->
                val app = sourceApps[i]
                ListRow(
                    app.label,
                    onClick = { Apps.launch(context, app.packageName) },
                    subtitle = if (app.packageName == chosen) "Elegida por ti · ${app.packageName}" else app.packageName,
                    icon = Icons.Default.LiveTv,
                    modifier = if (i == 0 && vendor.isEmpty() && state.inputs.isEmpty()) Modifier.focusRequester(first) else Modifier,
                )
            }
            item {
                ListRow(
                    "Elegir otra app de fuentes…",
                    onClick = { picking = true },
                    subtitle = "Si la del fabricante no aparece arriba",
                    icon = Icons.Default.Edit,
                    modifier = if (sourceApps.isEmpty() && vendor.isEmpty() && state.inputs.isEmpty()) Modifier.focusRequester(first) else Modifier,
                )
            }
        }
    }
    if (picking) {
        AppPickerDialog("App de fuentes del proyector", state.apps) { app ->
            picking = false
            if (app != null) state.prefs.sourceApp = app.packageName
        }
    }
}
