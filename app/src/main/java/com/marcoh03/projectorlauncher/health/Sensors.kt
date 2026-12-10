package com.marcoh03.projectorlauncher.health

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import java.io.File

/**
 * Reads what an app may read without root: the kernel's temperature sensors (/sys/class/thermal),
 * Android's thermal status, the CPU speed limit, memory and storage. Anything the firmware hides is null.
 */
object Sensors {
    private const val MB = 1024 * 1024

    data class Zone(val type: String, val tempC: Float, val criticalC: Float?)

    fun zones(root: File = File("/sys/class/thermal")): List<Zone> {
        val dirs = runCatching { root.listFiles { f -> f.name.startsWith("thermal_zone") } }.getOrNull() ?: return emptyList()
        return dirs.mapNotNull { d ->
            val t = readLong(File(d, "temp"))?.let(::toCelsius) ?: return@mapNotNull null
            if (t <= 0f || t > 150f) return@mapNotNull null
            var critical: Float? = null
            var hot: Float? = null
            for (i in 0 until 12) {
                val type = read(File(d, "trip_point_${i}_type")) ?: break
                val v = readLong(File(d, "trip_point_${i}_temp"))?.let(::toCelsius) ?: continue
                if (v <= 20f || v > 200f) continue
                when (type) {
                    "critical" -> critical = minOf(critical ?: v, v)
                    "hot" -> hot = minOf(hot ?: v, v)
                }
            }
            Zone(read(File(d, "type")) ?: d.name, t, critical ?: hot)
        }
    }

    /** Kernels give millidegrees (65000); a few give degrees (65). */
    fun toCelsius(v: Long): Float = if (v >= 1000 || v <= -1000) v / 1000f else v.toFloat()

    /** The lowest CPU speed limit among the CPU clusters, in % of the maximum (null if unreadable). */
    fun cpuCapPct(): Int? {
        val policies = runCatching { File("/sys/devices/system/cpu/cpufreq").listFiles { f -> f.name.startsWith("policy") } }.getOrNull()
            ?.takeIf { it.isNotEmpty() }?.toList()
            ?: listOf(File("/sys/devices/system/cpu/cpu0/cpufreq"))
        return policies.mapNotNull { d ->
            val max = readLong(File(d, "cpuinfo_max_freq")) ?: return@mapNotNull null
            val cap = readLong(File(d, "scaling_max_freq")) ?: return@mapNotNull null
            if (max > 0) (cap * 100 / max).toInt().coerceIn(0, 100) else null
        }.minOrNull()
    }

    fun swapFreeMb(): Int? = runCatching {
        val lines = File("/proc/meminfo").readLines()
        fun kb(key: String) = lines.firstOrNull { it.startsWith("$key:") }?.split(Regex("\\s+"))?.getOrNull(1)?.toLongOrNull()
        val total = kb("SwapTotal") ?: return null
        if (total == 0L) null else ((kb("SwapFree") ?: 0) / 1024).toInt()
    }.getOrNull()

    fun sample(context: Context, boot: String, topApp: String?): Sample {
        val zones = zones()
        val hottest = zones.maxByOrNull { it.tempC }
        val pm = context.getSystemService(PowerManager::class.java)
        val thermal = if (Build.VERSION.SDK_INT >= 29) runCatching { pm.currentThermalStatus }.getOrDefault(-1) else -1
        val headroom = if (Build.VERSION.SDK_INT >= 30) runCatching { pm.getThermalHeadroom(30) }.getOrNull()?.takeIf { !it.isNaN() } else null
        val mi = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        val dataFree = runCatching { StatFs(Environment.getDataDirectory().path).takeIf { it.totalBytes > 0 }?.let { it.availableBytes / MB } }.getOrNull() ?: -1L
        return Sample(
            time = System.currentTimeMillis(),
            uptime = SystemClock.elapsedRealtime(),
            boot = boot,
            tempC = hottest?.tempC,
            tripC = hottest?.criticalC ?: zones.mapNotNull { it.criticalC }.minOrNull(),
            zone = hottest?.type,
            thermal = thermal,
            headroom = headroom,
            cpuCapPct = cpuCapPct(),
            availMb = (mi.availMem / MB).toInt(),
            totalMb = (mi.totalMem / MB).toInt(),
            lowMemory = mi.lowMemory,
            swapFreeMb = swapFreeMb(),
            dataFreeMb = dataFree.toInt(),
            interactive = pm.isInteractive,
            topApp = topApp,
        )
    }

    /** "Usage access" (granted once with adb, see docs/PROYECTOR.md) tells which app is on screen. */
    fun hasUsageAccess(context: Context): Boolean = runCatching {
        val ops = context.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        else ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    /** Package of the app brought to the front in the last [windowMs], if usage access was granted. */
    fun foregroundPackage(context: Context, windowMs: Long = 2 * 60_000L): String? {
        if (!hasUsageAccess(context)) return null
        return runCatching {
            val usm = context.getSystemService(UsageStatsManager::class.java)
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - windowMs, now)
            val e = UsageEvents.Event()
            var last: String? = null
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                @Suppress("DEPRECATION")
                if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) last = e.packageName
            }
            last
        }.getOrNull()
    }

    private fun read(f: File): String? = runCatching { f.readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
    private fun readLong(f: File): Long? = read(f)?.toLongOrNull()
}
