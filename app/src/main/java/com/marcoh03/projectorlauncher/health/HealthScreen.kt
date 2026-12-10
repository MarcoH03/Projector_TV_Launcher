package com.marcoh03.projectorlauncher.health

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.marcoh03.projectorlauncher.LauncherState
import com.marcoh03.projectorlauncher.ui.ListPadding
import com.marcoh03.projectorlauncher.ui.ListRow
import com.marcoh03.projectorlauncher.ui.Notice
import com.marcoh03.projectorlauncher.ui.Palette
import com.marcoh03.projectorlauncher.ui.ScreenScaffold
import com.marcoh03.projectorlauncher.ui.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

fun levelColor(level: Level): Color = when (level) {
    Level.DANGER -> Color(0xFFFF5A4F)
    Level.WARN -> Palette.warn
    Level.WATCH -> Color(0xFFFFE08A)
    Level.OK -> Palette.ok
}

private data class Snapshot(val sample: Sample, val risks: List<Risk>, val history: List<Sample>, val reboots: List<RebootReport>)

/** Temperature, memory and storage now, the last hours, and the restarts with their likely cause. */
@Composable
fun HealthScreen(state: LauncherState, preview: List<Sample>? = null) {
    val context = LocalContext.current
    val p = state.prefs
    p.version
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }
    val snap by produceState<Snapshot?>(null) {
        while (true) {
            value = if (preview != null) {
                val s = preview.last()
                Snapshot(s, Risks.assess(s, preview.dropLast(1)), preview, Reboots.history(context))
            } else withContext(Dispatchers.IO) {
                val boot = Reboots.bootId(context)
                val history = HealthLog.read(context).filter { it.boot == boot }
                val s = Sensors.sample(context, boot, null)
                Snapshot(s, Risks.assess(s, history.takeLast(200)), history, Reboots.history(context))
            }
            delay(4_000)
        }
    }
    val worst = snap?.let { Risks.worst(it.risks) } ?: Level.OK
    val summary = when (worst) {
        Level.OK -> "Todo bien"
        Level.WATCH -> "Vigilando: algo está alto"
        Level.WARN -> "Atención: riesgo de apagado"
        Level.DANGER -> "Peligro: puede apagarse ya"
    }
    ScreenScaffold("Estado del proyector", summary + "\nTemperatura, memoria y reinicios", Icons.Default.Thermostat, if (worst == Level.OK) Palette.projector else levelColor(worst)) {
        val s = snap?.sample
        LazyColumn(contentPadding = ListPadding) {
            item { SectionTitle("Ahora") }
            if (s != null) {
                item {
                    val heat = snap!!.risks.firstOrNull { it.cause == Cause.HEAT }
                    ListRow(
                        "Temperatura", {}, Modifier.focusRequester(first),
                        subtitle = when {
                            s.tempC == null -> "Este firmware no deja leer los sensores de temperatura"
                            else -> listOfNotNull(
                                s.zone?.let { "sensor $it" },
                                s.tripC?.let { "se apaga a ${it.roundToInt()} °C" },
                                thermalText(s.thermal),
                            ).joinToString(" · ")
                        },
                        icon = Icons.Default.Thermostat,
                        status = if (s.tempC == null) null else levelColor(heat?.level ?: Level.OK),
                        trailing = s.tempC?.let { "${it.roundToInt()} °C" } ?: "—",
                    )
                }
                s.cpuCapPct?.let { cap ->
                    item {
                        ListRow(
                            "Velocidad del procesador", {},
                            subtitle = if (cap < 100) "Limitada para no calentarse (o por el modo de energía)" else "Sin límite",
                            icon = Icons.Default.Speed, trailing = "$cap %",
                        )
                    }
                }
                item {
                    val mem = snap!!.risks.firstOrNull { it.cause == Cause.MEMORY }
                    ListRow(
                        "Memoria libre", {},
                        subtitle = "de ${formatMb(s.totalMb)}" + (s.swapFreeMb?.let { " · intercambio libre ${formatMb(it)}" } ?: "") +
                            (if (s.lowMemory) " · Android está cerrando apps" else ""),
                        icon = Icons.Default.Memory, status = levelColor(mem?.level ?: Level.OK), trailing = formatMb(s.availMb),
                    )
                }
                if (s.dataFreeMb >= 0) item {
                    val st = snap!!.risks.firstOrNull { it.cause == Cause.STORAGE }
                    ListRow("Espacio interno libre", {}, icon = Icons.Default.SdStorage, status = levelColor(st?.level ?: Level.OK), trailing = formatMb(s.dataFreeMb))
                }
                item { ListRow("Encendido desde hace", {}, icon = Icons.Default.Power, trailing = formatDuration(s.uptime)) }
                snap!!.risks.forEach { r ->
                    item { ListRow(r.title, {}, subtitle = r.advice, icon = Icons.Default.Warning, status = levelColor(r.level)) }
                }
                item { Spacer(Modifier.height(14.dp)); SectionTitle("Desde que se encendió") }
                item {
                    val h = snap!!.history
                    val maxT = h.mapNotNull { it.tempC }.maxOrNull()
                    val minM = h.map { it.availMb }.filter { it > 0 }.minOrNull()
                    ListRow(
                        "Máximos registrados", {},
                        subtitle = if (h.isEmpty()) "Aún no hay datos: se guardan cada 30 segundos mientras la vigilancia está activa"
                        else listOfNotNull(
                            maxT?.let { "temperatura máxima ${it.roundToInt()} °C" },
                            minM?.let { "memoria libre mínima $it MB" },
                            "${h.size} lecturas",
                        ).joinToString(" · "),
                        icon = Icons.Default.History,
                    )
                }
            }

            item { Spacer(Modifier.height(14.dp)); SectionTitle("Reinicios inesperados") }
            val reboots = snap?.reboots.orEmpty()
            if (reboots.isEmpty()) item {
                ListRow("Ninguno registrado", {}, subtitle = "Si el proyector se reinicia solo, aquí aparecerá la causa más probable", icon = Icons.Default.History)
            }
            reboots.take(10).forEach { r ->
                item {
                    ListRow(
                        r.cause, {},
                        subtitle = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(r.time)) +
                            (if (r.inUse) " · estaba en uso" else " · en reposo") + " · " + r.details,
                        icon = if (r.confirmed) Icons.AutoMirrored.Filled.ReceiptLong else Icons.Default.History,
                        status = if (r.inUse) Color(0xFFFF5A4F) else Palette.textDim,
                    )
                }
            }

            item { Spacer(Modifier.height(14.dp)); SectionTitle("Avisos") }
            item {
                ListRow(
                    "Vigilar temperatura y memoria", {
                        p.healthMonitor = !p.healthMonitor
                        if (p.healthMonitor) HealthService.start(context) else HealthService.stop(context)
                    },
                    subtitle = "Avisa en pantalla, encima de la película, antes de que se apague",
                    icon = Icons.Default.NotificationsActive, trailing = if (p.healthMonitor) "Sí" else "No",
                )
            }
            item {
                ListRow(
                    "Probar el aviso", { Banner.show(context, Level.WARN, "Así se ve un aviso", "Aparece arriba a la derecha, encima de cualquier app, y se va solo.") },
                    icon = Icons.Default.Visibility,
                )
            }
            item {
                val ok = Banner.canOverlay(context)
                ListRow(
                    "Avisos encima de otras apps", { if (!ok) openOrExplain(context, Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Reboots.ADB_OVERLAY) },
                    subtitle = if (ok) "Permitido" else "Sin este permiso se usa un aviso pequeño de Android",
                    icon = Icons.Default.Layers, status = if (ok) Palette.ok else Palette.warn, trailing = if (ok) "Sí" else "No",
                )
            }
            item {
                val ok = Reboots.canReadLogs(context) && Sensors.hasUsageAccess(context)
                ListRow(
                    "Registro del sistema", { if (!ok) explain(context, Reboots.ADB_LOGS + "\n" + Reboots.ADB_USAGE) },
                    subtitle = if (ok) "Permitido: la causa de los reinicios sale del registro de Android" else "Para saber la causa exacta de un reinicio (calor, fallo, memoria)",
                    icon = Icons.AutoMirrored.Filled.ReceiptLong, status = if (ok) Palette.ok else Palette.warn, trailing = if (ok) "Sí" else "No",
                )
            }
            item {
                Spacer(Modifier.height(14.dp))
                Notice(
                    "Permisos que se dan una sola vez desde el Mac",
                    "Este proyector no tiene esas pantallas de permisos. Con adb (docs/PROYECTOR.md, §10):\n" +
                        "${Reboots.ADB_OVERLAY}\n${Reboots.ADB_LOGS}\n${Reboots.ADB_USAGE}\n" +
                        "Lo que no se puede prever: cortes de corriente y fallos del firmware. Para esos, el launcher dice después qué pasó.",
                )
            }
        }
    }
}

private fun thermalText(status: Int): String? = when (status) {
    2 -> "Android: calor moderado"
    3 -> "Android: calor severo"
    4 -> "Android: calor crítico"
    5, 6 -> "Android: a punto de apagarse"
    else -> null
}

private fun openOrExplain(context: Context, action: String, adb: String) {
    val intent = Intent(action, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(intent) }.isFailure) explain(context, adb)
}

private fun explain(context: Context, adb: String) {
    Toast.makeText(context, "Desde el Mac, con adb:\n$adb", Toast.LENGTH_LONG).show()
}
