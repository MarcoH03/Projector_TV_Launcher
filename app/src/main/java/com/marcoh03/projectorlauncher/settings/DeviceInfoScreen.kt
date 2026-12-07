package com.marcoh03.projectorlauncher.settings

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.marcoh03.projectorlauncher.data.Apps
import com.marcoh03.projectorlauncher.inputs.Inputs
import com.marcoh03.projectorlauncher.player.DeviceCaps
import com.marcoh03.projectorlauncher.ui.ListPadding
import com.marcoh03.projectorlauncher.ui.ListRow
import com.marcoh03.projectorlauncher.ui.Notice
import com.marcoh03.projectorlauncher.ui.ScreenScaffold
import kotlinx.coroutines.delay

/** What the launcher found out about the projector (useful to compare with what the maker says). */
@Composable
fun DeviceInfoScreen() {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val metrics = context.resources.displayMetrics
    val caps = remember { DeviceCaps.get(context) }
    val pm = context.packageManager
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }
    fun yes(b: Boolean) = if (b) "Sí" else "No"
    val rows = listOf(
        "Modelo" to "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})",
        "Chip" to listOf(Build.HARDWARE, Build.BOARD, if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else null).filterNotNull().distinct().joinToString(" · "),
        "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        "Arquitectura" to Build.SUPPORTED_ABIS.joinToString(", "),
        "Pantalla" to "${metrics.widthPixels}×${metrics.heightPixels} px · ${metrics.densityDpi} dpi · ${config.screenWidthDp}×${config.screenHeightDp} dp",
        "Android TV (leanback)" to yes(pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)),
        "Entradas de TV del sistema" to yes(pm.hasSystemFeature(PackageManager.FEATURE_LIVE_TV)) + " · ${Inputs.list(context).size} entradas",
        "Play Store" to yes(Apps.isInstalled(context, Apps.PLAY_STORE)),
        "Vídeo H.264 / HEVC / HEVC 10-bit" to "${yes(caps.h264)} / ${yes(caps.hevc)} / ${yes(caps.hevcMain10)}",
        "Vídeo H.264 10-bit / MPEG-2 / VP9 / AV1" to "${yes(caps.h264High10)} / ${yes(caps.mpeg2)} / ${yes(caps.vp9)} / ${yes(caps.av1)}",
        "Altura máxima de vídeo" to "${caps.maxHeight} px",
        "Audio AC-3 / E-AC-3 / DTS / TrueHD" to "${yes(caps.ac3)} / ${yes(caps.eac3)} / ${yes(caps.dts)} / ${yes(caps.truehd)}",
    )
    ScreenScaffold("Información del proyector") {
        LazyColumn(contentPadding = ListPadding) {
            items(rows.size) { i ->
                ListRow(rows[i].first, {}, if (i == 0) Modifier.focusRequester(first) else Modifier, subtitle = rows[i].second)
            }
            item {
                Spacer(Modifier.height(16.dp))
                Notice(
                    "Hacer este launcher el predeterminado",
                    "Si al pulsar Inicio no te pregunta qué launcher usar, desde un ordenador con adb:\n" +
                        "adb shell cmd package set-home-activity com.marcoh03.projectorlauncher/.MainActivity\n" +
                        "(Más opciones en el README del proyecto.)",
                )
            }
        }
    }
}
