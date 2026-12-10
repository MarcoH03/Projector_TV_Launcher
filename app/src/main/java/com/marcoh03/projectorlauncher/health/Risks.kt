package com.marcoh03.projectorlauncher.health

import kotlin.math.roundToInt

enum class Level { OK, WATCH, WARN, DANGER }

enum class Cause { HEAT, MEMORY, STORAGE }

/** Something that could make the projector shut down or restart, and what to do about it. */
data class Risk(val cause: Cause, val level: Level, val title: String, val advice: String)

/**
 * Turns a reading into warnings. WATCH is only shown in "Estado del proyector"; WARN and DANGER
 * also put a notice on screen, over whatever is playing.
 */
object Risks {
    fun assess(s: Sample, before: List<Sample> = emptyList()): List<Risk> =
        listOfNotNull(heat(s, before), memory(s, before), storage(s)).filter { it.level > Level.OK }

    fun worst(risks: List<Risk>): Level = risks.maxOfOrNull { it.level } ?: Level.OK

    /** [before]: earlier readings of the same power-on, oldest first. */
    fun heat(s: Sample, before: List<Sample> = emptyList()): Risk? {
        var level = Level.OK
        val t = s.tempC
        val trip = s.tripC
        if (t != null) {
            level = if (trip != null) {
                val margin = trip - t
                when {
                    margin <= 5 -> Level.DANGER
                    margin <= 12 -> Level.WARN
                    margin <= 20 -> Level.WATCH
                    else -> Level.OK
                }
            } else when {
                t >= 100 -> Level.DANGER
                t >= 92 -> Level.WARN
                t >= 85 -> Level.WATCH
                else -> Level.OK
            }
        }
        // Android's own view (only some firmwares fill it in): 2 moderate, 3 severe, 4 critical, 5 emergency, 6 shutdown.
        level = maxOf(level, when {
            s.thermal >= 4 -> Level.DANGER
            s.thermal == 3 -> Level.WARN
            s.thermal == 2 -> Level.WATCH
            else -> Level.OK
        })
        s.headroom?.let { h ->
            level = maxOf(level, when {
                h >= 1.1f -> Level.DANGER
                h >= 0.95f -> Level.WARN
                h >= 0.85f -> Level.WATCH
                else -> Level.OK
            })
        }
        val throttled = s.cpuCapPct != null && s.cpuCapPct < 70
        if (throttled && level >= Level.WATCH) level = maxOf(level, Level.WARN)
        val tenMinAgo = before.lastOrNull { s.uptime - it.uptime >= 9 * 60_000 }?.tempC
        val rise = if (t != null && tenMinAgo != null) t - tenMinAgo else 0f
        if (rise >= 8f && level == Level.WATCH) level = Level.WARN
        if (level == Level.OK) return null

        val temp = t?.let { "${it.roundToInt()} °C" }
        val limit = trip?.let { " (se apaga a ${it.roundToInt()} °C)" } ?: ""
        val extra = buildList {
            if (rise >= 4f) add("Ha subido ${rise.roundToInt()} °C en 10 minutos.")
            if (throttled) add("El procesador ya va al ${s.cpuCapPct} % para enfriarse.")
        }.joinToString(" ")
        val title = when (level) {
            Level.DANGER -> "Temperatura crítica" + (temp?.let { ": $it" } ?: "")
            Level.WARN -> "El proyector se está calentando" + (temp?.let { ": $it" } ?: "")
            else -> "Temperatura alta" + (temp?.let { ": $it" } ?: "")
        } + limit
        val advice = when (level) {
            Level.DANGER -> "Puede apagarse o reiniciarse en cualquier momento. Pausa unos minutos para que se enfríe y deja libres las rejillas del ventilador."
            Level.WARN -> "Deja espacio alrededor de las rejillas, baja el brillo (Imagen → modo Eco/ahorro) o haz una pausa."
            else -> "Vigilando. Si sigue subiendo, aparecerá un aviso en pantalla."
        }
        return Risk(Cause.HEAT, level, title, listOf(extra, advice).filter { it.isNotEmpty() }.joinToString(" "))
    }

    fun memory(s: Sample, before: List<Sample> = emptyList()): Risk? {
        if (s.availMb <= 0) return null
        var level = when {
            s.availMb < 120 -> Level.DANGER
            s.lowMemory || s.availMb < 200 -> Level.WARN
            s.availMb < 320 -> Level.WATCH
            else -> Level.OK
        }
        val swapFull = s.swapFreeMb != null && s.swapFreeMb < 40
        if (swapFull && level >= Level.WATCH) level = maxOf(level, Level.WARN)
        // Free memory that keeps going down during one film is the sign of a leak (often a web page).
        val halfHourAgo = before.lastOrNull { s.uptime - it.uptime >= 28 * 60_000 }
        val drop = halfHourAgo?.let { it.availMb - s.availMb } ?: 0
        val leaking = drop >= 350 && s.availMb < 500
        if (leaking) level = maxOf(level, Level.WATCH)
        if (level == Level.OK) return null

        val app = s.topApp?.let { " en $it" } ?: ""
        val title = when (level) {
            Level.DANGER -> "Memoria casi agotada: quedan ${s.availMb} MB"
            Level.WARN -> "Poca memoria libre: ${s.availMb} MB"
            else -> "Memoria libre bajando: ${s.availMb} MB"
        }
        val advice = buildList {
            if (leaking) add("Bajó $drop MB en 30 minutos$app: posible fuga de memoria.")
            if (swapFull) add("La memoria de intercambio también está llena.")
            add(when (level) {
                Level.DANGER -> "Android puede cerrar la reproducción o reiniciarse. Al terminar, reinicia el proyector; si pasa a menudo, recarga la página o la app cada pocas horas."
                Level.WARN -> "Android empezará a cerrar apps. No abras otras apps mientras ves la película."
                else -> "Vigilando."
            })
        }.joinToString(" ")
        return Risk(Cause.MEMORY, level, title, advice)
    }

    fun storage(s: Sample): Risk? {
        if (s.dataFreeMb < 0) return null
        val level = when {
            s.dataFreeMb < 200 -> Level.DANGER
            s.dataFreeMb < 500 -> Level.WARN
            else -> return null
        }
        return Risk(
            Cause.STORAGE, level, "Casi sin espacio interno: ${formatMb(s.dataFreeMb)}",
            "Con el almacenamiento lleno Android falla y puede reiniciarse. Borra apps o datos (Ajustes → Almacenamiento).",
        )
    }
}
