package com.marcoh03.projectorlauncher.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsInputHdmi
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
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
import com.marcoh03.projectorlauncher.BuildConfig
import com.marcoh03.projectorlauncher.LauncherState
import com.marcoh03.projectorlauncher.Screen
import com.marcoh03.projectorlauncher.data.AppInfo
import com.marcoh03.projectorlauncher.data.Apps
import com.marcoh03.projectorlauncher.device.Projector
import com.marcoh03.projectorlauncher.home.AppPickerDialog
import com.marcoh03.projectorlauncher.ui.ListPadding
import com.marcoh03.projectorlauncher.ui.ListRow
import com.marcoh03.projectorlauncher.ui.Palette
import com.marcoh03.projectorlauncher.ui.ScreenScaffold
import com.marcoh03.projectorlauncher.ui.SectionTitle
import kotlinx.coroutines.delay

private val projectorKeywords = listOf("keystone", "trapez", "projector", "proyector", "focus", "enfoque", "picture", "imagen", "correction")

@Composable
fun SettingsScreen(state: LauncherState) {
    val context = LocalContext.current
    val p = state.prefs
    p.version
    var picking by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }
    // The P1's own tools first (they may have no launcher entry), then anything that looks like one.
    val vendor = remember {
        listOf(
            Triple(Projector.PICTURE, "Imagen y proyección", "Modo de imagen, dirección de proyección"),
            Triple(Projector.KEYSTONE, "Corrección de trapecio", "Enderezar la imagen"),
            Triple(Projector.AUTOFOCUS, "Enfoque", "Enfoque automático"),
        ).filter { Projector.has(context, it.first) }
    }
    val projectorApps = state.apps.filter { a ->
        vendor.none { it.first == a.packageName } &&
            (a.packageName == p.projectorSettingsApp || projectorKeywords.any { a.packageName.lowercase().contains(it) || a.label.lowercase().contains(it) })
    }

    ScreenScaffold("Ajustes", "Projector Launcher ${BuildConfig.VERSION_NAME}", Icons.Default.Settings, Palette.settings) {
        LazyColumn(contentPadding = ListPadding) {
            item { SectionTitle("Proyector") }
            item {
                ListRow("Estado del proyector", { state.push(Screen.Health) }, Modifier.focusRequester(first),
                    subtitle = "Temperatura, memoria y causa de los reinicios", icon = Icons.Default.Thermostat, chevron = true)
            }
            items(vendor.size) { i ->
                val (pkg, name, about) = vendor[i]
                ListRow(name, { Projector.open(context, pkg, name) }, Modifier,
                    subtitle = about, icon = vendorIcon(pkg))
            }
            items(projectorApps.size) { i ->
                val app = projectorApps[i]
                ListRow(app.label, { Apps.launch(context, app.packageName) }, Modifier,
                    subtitle = "Trapecio, enfoque e imagen", icon = Icons.Default.Tune)
            }
            item {
                ListRow("Elegir la app de ajustes del proyector…", { picking = true },
                    Modifier,
                    subtitle = p.projectorSettingsApp ?: "La que abre el botón de ajustes del mando y el acceso Imagen de Inicio", icon = Icons.Default.Edit)
            }
            if (Apps.canStart(context, Intent(Settings.ACTION_SETTINGS))) item { Spacer(Modifier.height(16.dp)); SectionTitle("Sistema") }
            item { SystemSetting(context, "Wi-Fi", Settings.ACTION_WIFI_SETTINGS, Icons.Default.Wifi) }
            item { SystemSetting(context, "Bluetooth (mandos, altavoces)", Settings.ACTION_BLUETOOTH_SETTINGS, Icons.Default.Bluetooth) }
            item { SystemSetting(context, "Pantalla", Settings.ACTION_DISPLAY_SETTINGS, Icons.Default.DisplaySettings) }
            item { SystemSetting(context, "Sonido", Settings.ACTION_SOUND_SETTINGS, Icons.Default.VolumeUp) }
            item { SystemSetting(context, "Fecha y hora", Settings.ACTION_DATE_SETTINGS, Icons.Default.Schedule) }
            item { SystemSetting(context, "Apps", Settings.ACTION_APPLICATION_SETTINGS, Icons.Default.Apps) }
            item { SystemSetting(context, "Almacenamiento", Settings.ACTION_INTERNAL_STORAGE_SETTINGS, Icons.Default.Storage) }
            item { SystemSetting(context, "Todos los ajustes del sistema", Settings.ACTION_SETTINGS, Icons.Default.Settings) }
            if (Projector.has(context, Projector.TV_SETTINGS)) item {
                ListRow("Ajustes de Android TV", { Projector.open(context, Projector.TV_SETTINGS, "Ajustes de Android TV") },
                    subtitle = "Los ajustes completos del sistema", icon = Icons.Default.Tv)
            }

            item { Spacer(Modifier.height(16.dp)); SectionTitle("Launcher") }
            item {
                ListRow("Home Cinema", { state.push(Screen.CinemaSetup) },
                    subtitle = p.cinemaUrl ?: "Sin configurar", icon = Icons.Default.Theaters, chevron = true)
            }
            item {
                ListRow("Mostrar HDMI", { p.hdmiInLauncher = !p.hdmiInLauncher },
                    subtitle = if (p.hdmiInLauncher) "Dentro del launcher (Atrás vuelve aquí)" else "Con la app de TV del sistema",
                    icon = Icons.Default.SettingsInputHdmi, trailing = if (p.hdmiInLauncher) "Launcher" else "Sistema")
            }
            item {
                ListRow("Cambiar a HDMI al conectar un dispositivo", { p.autoHdmi = !p.autoHdmi },
                    subtitle = "Si el proyector avisa cuando se enchufa un cable", icon = Icons.Default.Cable, trailing = onOff(p.autoHdmi))
            }
            item {
                ListRow("Abrir la memoria USB al conectarla", { p.autoUsb = !p.autoUsb },
                    icon = Icons.Default.Usb, trailing = onOff(p.autoUsb))
            }
            item {
                val homeIntent = Intent(Settings.ACTION_HOME_SETTINGS)
                ListRow("Launcher predeterminado", {
                    if (Apps.canStart(context, homeIntent)) Apps.start(context, homeIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    else state.push(Screen.DeviceInfo)
                }, subtitle = "Para que el botón Inicio abra este launcher (ver README si no aparece)", icon = Icons.Default.Home)
            }
            item {
                ListRow("Información del proyector", { state.push(Screen.DeviceInfo) },
                    subtitle = "Modelo, Android, formatos de vídeo y audio compatibles", icon = Icons.Default.Info, chevron = true)
            }
        }
    }
    if (picking) {
        AppPickerDialog("App de ajustes del proyector", state.apps) { app: AppInfo? ->
            picking = false
            if (app != null) p.projectorSettingsApp = app.packageName
        }
    }
}

private fun vendorIcon(pkg: String) = when (pkg) {
    Projector.KEYSTONE -> Icons.Default.Crop
    Projector.AUTOFOCUS -> Icons.Default.CenterFocusStrong
    else -> Icons.Default.Palette
}

private fun onOff(v: Boolean) = if (v) "Sí" else "No"

@Composable
private fun SystemSetting(context: Context, title: String, action: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (!Apps.canStart(context, intent)) return
    ListRow(title, { Apps.start(context, intent) }, icon = icon, chevron = true)
}
