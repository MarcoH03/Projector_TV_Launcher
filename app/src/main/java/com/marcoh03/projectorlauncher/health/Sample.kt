package com.marcoh03.projectorlauncher.health

/**
 * One reading of the projector's health. Each one is written as a line of a log file, so that after
 * an unexpected restart the launcher can tell what the projector was doing just before.
 */
data class Sample(
    /** Wall clock (ms). After a power cut the clock can be wrong until the Wi-Fi syncs it. */
    val time: Long,
    /** Time since the projector was switched on (ms). */
    val uptime: Long,
    /** Identifies one power-on of the projector (see [Reboots.bootId]). */
    val boot: String,
    /** Hottest temperature sensor (°C), if the firmware lets apps read it. */
    val tempC: Float? = null,
    /** Temperature at which that sensor shuts the projector down (°C), if known. */
    val tripC: Float? = null,
    val zone: String? = null,
    /** Android's thermal status (0 none … 6 shutdown), -1 if unknown. */
    val thermal: Int = -1,
    /** Android's thermal headroom: 1.0 = heavy throttling. Null if not supported. */
    val headroom: Float? = null,
    /** How fast the CPU is allowed to run, in % of its maximum (below 100 = slowed down to cool). */
    val cpuCapPct: Int? = null,
    val availMb: Int = 0,
    val totalMb: Int = 0,
    /** Android itself considers memory low (it is closing apps). */
    val lowMemory: Boolean = false,
    val swapFreeMb: Int? = null,
    /** Free internal storage (MB), -1 if unknown. */
    val dataFreeMb: Int = -1,
    /** The picture is on (false = standby). */
    val interactive: Boolean = true,
    /** The app on screen, if known. */
    val topApp: String? = null,
) {
    fun toLine(): String = listOf(
        time, uptime, boot, tempC ?: "", tripC ?: "", zone ?: "", thermal, headroom ?: "", cpuCapPct ?: "",
        availMb, totalMb, if (lowMemory) 1 else 0, swapFreeMb ?: "", dataFreeMb, if (interactive) 1 else 0, topApp ?: "",
    ).joinToString("\t") { it.toString().replace('\t', ' ').replace('\n', ' ') }

    companion object {
        fun parse(line: String): Sample? = runCatching {
            val f = line.split('\t')
            if (f.size < 16) return null
            Sample(
                f[0].toLong(), f[1].toLong(), f[2], f[3].toFloatOrNull(), f[4].toFloatOrNull(), f[5].ifEmpty { null },
                f[6].toInt(), f[7].toFloatOrNull(), f[8].toIntOrNull(), f[9].toInt(), f[10].toInt(), f[11] == "1",
                f[12].toIntOrNull(), f[13].toInt(), f[14] == "1", f[15].ifEmpty { null },
            )
        }.getOrNull()
    }
}

/** "1 h 52 min", "8 min". */
fun formatDuration(ms: Long): String {
    val min = ms / 60_000
    return if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"
}

fun formatMb(mb: Int): String = if (mb >= 1024) String.format(java.util.Locale.ROOT, "%.1f GB", mb / 1024f) else "$mb MB"
