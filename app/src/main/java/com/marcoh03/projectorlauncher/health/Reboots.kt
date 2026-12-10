package com.marcoh03.projectorlauncher.health

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.DropBoxManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import com.marcoh03.projectorlauncher.device.Projector
import java.io.File
import kotlin.math.roundToInt

/** The readings of the last hours, in a file that survives a restart (about 3 600 lines, ~400 KB). */
object HealthLog {
    private const val MAX_BYTES = 400_000L
    private const val KEEP_LINES = 2_000

    private fun file(context: Context) = File(context.filesDir, "health.log")

    @Synchronized
    fun append(context: Context, s: Sample) {
        val f = file(context)
        runCatching {
            f.appendText(s.toLine() + "\n")
            if (f.length() > MAX_BYTES) f.writeText(f.readLines().takeLast(KEEP_LINES).joinToString("\n", postfix = "\n"))
        }
    }

    @Synchronized
    fun read(context: Context): List<Sample> =
        runCatching { file(context).takeIf { it.exists() }?.readLines()?.mapNotNull(Sample::parse) }.getOrNull() ?: emptyList()
}

/** What the system's own crash records say about the last shutdown (needs READ_LOGS, see docs). */
data class Finding(val kind: Kind, val tag: String, val line: String?) {
    enum class Kind { HEAT, PANIC, WATCHDOG, MEMORY, DECODER, POWER, NORMAL }
}

/** A restart the user didn't ask for, with its most likely cause. */
data class RebootReport(
    val time: Long,
    val inUse: Boolean,
    val cause: String,
    val details: String,
    /** The cause comes from the system's records, not from a guess. */
    val confirmed: Boolean,
) {
    fun toLine() = listOf(time, if (inUse) 1 else 0, cause, details, if (confirmed) 1 else 0)
        .joinToString("\t") { it.toString().replace('\t', ' ').replace('\n', ' ') }

    companion object {
        fun parse(line: String): RebootReport? = runCatching {
            val f = line.split('\t')
            RebootReport(f[0].toLong(), f[1] == "1", f[2], f[3], f[4] == "1")
        }.getOrNull()
    }
}

object Reboots {
    const val ADB_LOGS = "adb shell pm grant com.marcoh03.projectorlauncher android.permission.READ_LOGS"
    const val ADB_USAGE = "adb shell appops set com.marcoh03.projectorlauncher GET_USAGE_STATS allow"
    const val ADB_OVERLAY = "adb shell appops set com.marcoh03.projectorlauncher SYSTEM_ALERT_WINDOW allow"

    private fun prefs(context: Context) = context.getSharedPreferences("health", Context.MODE_PRIVATE)
    private fun historyFile(context: Context) = File(context.filesDir, "reboots.log")

    /** Changes each time the projector starts: the kernel's boot id, or Android's boot counter. */
    fun bootId(context: Context): String {
        runCatching { File("/proc/sys/kernel/random/boot_id").readText().trim().take(8) }.getOrNull()
            ?.takeIf { it.length == 8 }?.let { return it }
        val count = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        if (count >= 0) return "c$count"
        return "t" + (System.currentTimeMillis() - SystemClock.elapsedRealtime()) / 600_000
    }

    fun canReadLogs(context: Context) =
        context.checkSelfPermission(Manifest.permission.READ_LOGS) == PackageManager.PERMISSION_GRANTED

    /** Called when Android shuts down normally (menu or remote): the next start is then not "unexpected". */
    fun markCleanShutdown(context: Context) {
        prefs(context).edit(commit = true) { putString("cleanShutdown", bootId(context)) }
    }

    fun history(context: Context): List<RebootReport> =
        runCatching { historyFile(context).takeIf { it.exists() }?.readLines()?.mapNotNull(RebootReport::parse) }
            .getOrNull()?.reversed() ?: emptyList()

    private fun save(context: Context, r: RebootReport) {
        val f = historyFile(context)
        val lines = (runCatching { f.readLines() }.getOrNull() ?: emptyList()) + r.toLine()
        runCatching { f.writeText(lines.takeLast(30).joinToString("\n", postfix = "\n")) }
    }

    /**
     * Once per power-on: if the previous one ended without a normal shutdown, works out why
     * and keeps a report. Returns it, or null if the last shutdown was normal.
     */
    fun checkBoot(context: Context): RebootReport? {
        val sp = prefs(context)
        val boot = bootId(context)
        val seen = sp.getString("boot", null)
        if (seen == boot) return null
        sp.edit { putString("boot", boot) }
        val now = System.currentTimeMillis()
        if (seen == null) { sp.edit { putLong("dropboxCursor", now) }; return null } // first run ever

        val previous = HealthLog.read(context).filter { it.boot == seen }
        val clean = sp.getString("cleanShutdown", null) == seen
        val cursor = sp.getLong("dropboxCursor", 0L)
        val since = if (cursor > 0) cursor else (previous.lastOrNull()?.time ?: now) - 5 * 60_000
        val (findings, newest) = systemFindings(context, since)
        if (newest > cursor) sp.edit { putLong("dropboxCursor", newest) }
        val reason = listOf("sys.boot.reason", "persist.sys.boot.reason", "ro.boot.bootreason")
            .firstNotNullOfOrNull { Projector.prop(it) }
        val report = classify(previous, clean, findings, reason, now) ?: return null
        save(context, report)
        return report
    }

    /** Reads Android's crash records (DropBox) written since [since]. Empty without READ_LOGS. */
    private fun systemFindings(context: Context, since: Long): Pair<List<Finding>, Long> {
        if (!canReadLogs(context)) return emptyList<Finding>() to since
        val db = context.getSystemService(DropBoxManager::class.java) ?: return emptyList<Finding>() to since
        val out = mutableListOf<Finding>()
        var t = since
        try {
            var n = 0
            while (n++ < 400) {
                val e = db.getNextEntry(null, t) ?: break
                t = e.timeMillis
                val tag = e.tag
                val text = if (tag in TEXT_TAGS) e.getText(96 * 1024) else null
                e.close()
                classifyEntry(tag, text)?.let(out::add)
            }
        } catch (_: SecurityException) {
            return emptyList<Finding>() to since
        }
        return out to t
    }

    private val TEXT_TAGS = setOf(
        "SYSTEM_LAST_KMSG", "SYSTEM_RECOVERY_KMSG", "SYSTEM_RESTART", "system_server_watchdog",
        "system_server_crash", "system_server_native_crash", "SYSTEM_TOMBSTONE",
    )

    /** What one DropBox record says, if it explains a restart. */
    fun classifyEntry(tag: String, text: String?): Finding? {
        val tail = text?.lines()?.takeLast(250)?.joinToString("\n")?.lowercase() ?: ""
        fun line(vararg keys: String) = text?.lines()?.lastOrNull { l -> keys.any { l.lowercase().contains(it) } }?.trim()?.take(160)
        return when (tag) {
            "SYSTEM_LAST_KMSG", "SYSTEM_RECOVERY_KMSG" -> kernelLog(tail)?.let { (kind, keys) -> Finding(kind, tag, line(*keys)) }
            "SYSTEM_RESTART", "system_server_watchdog" ->
                if (tail.contains("low on memory") || tail.contains("lowmemory")) Finding(Finding.Kind.MEMORY, tag, line("memory"))
                else Finding(Finding.Kind.WATCHDOG, tag, line("watchdog", "blocked", "subject"))
            "system_server_crash", "system_server_native_crash" ->
                if (tail.contains("outofmemoryerror")) Finding(Finding.Kind.MEMORY, tag, line("outofmemory"))
                else Finding(Finding.Kind.WATCHDOG, tag, line("exception", "signal", "abort"))
            "SYSTEM_TOMBSTONE" ->
                if (DECODER_KEYS.any { tail.contains(it) }) Finding(Finding.Kind.DECODER, tag, line(*DECODER_KEYS.toTypedArray())) else null
            else -> null
        }
    }

    private val DECODER_KEYS = listOf("media.codec", "mediaserver", "media.swcodec", "omx", "cedar", "vdec", "awcodec")

    /** The kernel log of the previous power-on, last lines first in importance. */
    private fun kernelLog(tail: String): Pair<Finding.Kind, Array<String>>? {
        val heat = arrayOf("critical temperature", "thermal shutdown", "overheat", "over temperature", "over-temperature", "temperature too high")
        val oom = arrayOf("out of memory", "oom-kill")
        val panic = arrayOf("kernel panic", "internal error: oops", "unable to handle kernel")
        val dog = arrayOf("watchdog", "soft lockup", "hard lockup", "hung_task")
        val power = arrayOf("under-voltage", "undervoltage", "brownout", "low voltage")
        return when {
            heat.any { tail.contains(it) } -> Finding.Kind.HEAT to heat
            panic.any { tail.contains(it) } && oom.any { tail.contains(it) } -> Finding.Kind.MEMORY to oom
            panic.any { tail.contains(it) } -> Finding.Kind.PANIC to panic
            dog.any { tail.contains(it) } -> Finding.Kind.WATCHDOG to dog
            power.any { tail.contains(it) } -> Finding.Kind.POWER to power
            else -> null
        }
    }

    /** The boot reason some firmwares record (sys.boot.reason): "thermal", "watchdog", "kernel_panic"… */
    fun bootReasonKind(reason: String?): Finding.Kind? {
        val r = reason?.lowercase() ?: return null
        return when {
            r.contains("thermal") || r.contains("overheat") -> Finding.Kind.HEAT
            r.contains("panic") -> Finding.Kind.PANIC
            r.contains("watchdog") || r.contains("wdt") -> Finding.Kind.WATCHDOG
            r.contains("userrequested") || r.contains("shell") || r.startsWith("reboot,") || r.contains("recovery") -> Finding.Kind.NORMAL
            r.contains("power") || r.contains("brownout") || r.contains("cold") -> Finding.Kind.POWER
            else -> null
        }
    }

    /**
     * Puts together the readings before the restart, the system's records and the boot reason.
     * [previous]: readings of the power-on that ended, oldest first.
     */
    fun classify(previous: List<Sample>, cleanShutdown: Boolean, findings: List<Finding>, bootReason: String?, now: Long): RebootReport? {
        if (cleanShutdown) return null
        val fromReason = bootReasonKind(bootReason)
        if (fromReason == Finding.Kind.NORMAL && findings.isEmpty()) return null
        val last = previous.lastOrNull()
        val window = if (last == null) emptyList() else previous.filter { last.uptime - it.uptime <= 10 * 60_000 }
        val heat = window.mapIndexedNotNull { i, s -> Risks.heat(s, window.take(i)) }.maxByOrNull { it.level }
        val memory = window.mapIndexedNotNull { i, s -> Risks.memory(s, window.take(i)) }.maxByOrNull { it.level }
        val maxTemp = window.mapNotNull { it.tempC }.maxOrNull()
        val minAvail = window.map { it.availMb }.filter { it > 0 }.minOrNull()
        val inUse = last?.interactive == true

        val kinds = findings.map { it.kind } + listOfNotNull(fromReason)
        fun has(k: Finding.Kind) = k in kinds
        val (cause, confirmed) = when {
            has(Finding.Kind.HEAT) -> "Sobrecalentamiento" to true
            has(Finding.Kind.MEMORY) -> "Falta de memoria" to true
            has(Finding.Kind.DECODER) && has(Finding.Kind.PANIC) -> "Fallo del decodificador de vídeo (kernel panic)" to true
            has(Finding.Kind.PANIC) -> "Fallo del sistema (kernel panic)" to true
            has(Finding.Kind.WATCHDOG) -> "Android se bloqueó y se reinició solo (watchdog)" to true
            has(Finding.Kind.POWER) -> "Caída de la alimentación" to true
            heat != null && heat.level >= Level.WARN -> "Probablemente calor" to false
            memory != null && memory.level >= Level.WARN -> "Probablemente falta de memoria" to false
            last == null -> "Causa desconocida (no hay datos de antes del reinicio)" to false
            !inUse -> "Se apagó mientras estaba en reposo (¿corte de corriente?)" to false
            else -> "Sin señales de calor ni de falta de memoria" to false
        }
        val details = buildList {
            if (last != null) {
                add("Llevaba encendido ${formatDuration(last.uptime)}" + (last.topApp?.let { " · en pantalla: $it" } ?: "") + ".")
                if (maxTemp != null) add(
                    "Temperatura en los últimos 10 min: hasta ${maxTemp.roundToInt()} °C" +
                        (last.tripC?.let { " (se apaga a ${it.roundToInt()} °C)" } ?: "") + ".",
                )
                if (minAvail != null) add("Memoria libre mínima: $minAvail MB de ${formatMb(last.totalMb)}.")
            }
            findings.firstOrNull { it.kind != Finding.Kind.NORMAL }?.let { f -> add("Registro del sistema (${f.tag})" + (f.line?.let { ": $it" } ?: "") + ".") }
            if (bootReason != null) add("Motivo de arranque del sistema: $bootReason.")
            if (!confirmed && inUse && (heat == null || heat.level < Level.WARN) && (memory == null || memory.level < Level.WARN)) {
                add("Si se repite, apunta a la alimentación (fuente, cable, regleta) o a un fallo del firmware al reproducir vídeo.")
            }
        }.joinToString(" ")
        return RebootReport(now, inUse, cause, details, confirmed)
    }
}
