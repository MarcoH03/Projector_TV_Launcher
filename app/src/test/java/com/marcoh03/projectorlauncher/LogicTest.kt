package com.marcoh03.projectorlauncher

import com.marcoh03.projectorlauncher.cinema.CinemaApi
import com.marcoh03.projectorlauncher.data.FileTypes
import com.marcoh03.projectorlauncher.health.Finding
import com.marcoh03.projectorlauncher.health.Level
import com.marcoh03.projectorlauncher.health.Reboots
import com.marcoh03.projectorlauncher.health.Risks
import com.marcoh03.projectorlauncher.health.Sample
import com.marcoh03.projectorlauncher.player.Lang
import com.marcoh03.projectorlauncher.player.Vtt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LogicTest {
    @Test fun serverAddress() {
        assertEquals("http://192.168.1.20:8484", CinemaApi.normalize("192.168.1.20"))
        assertEquals("http://mac.local:9000", CinemaApi.normalize("http://mac.local:9000/"))
        assertEquals("http://mac.local:8484", CinemaApi.normalize(" mac.local "))
    }

    @Test fun subtitlesMoveWithTheStream() {
        val vtt = "WEBVTT\n\n00:10:05.000 --> 00:10:07.500\nHola\n\n01:02.000 --> 01:03.000\nAntes"
        val shifted = Vtt.shift(vtt, -600.0)
        assertTrue(shifted.contains("00:00:05.000 --> 00:00:07.500"))
        assertTrue(shifted.contains("00:00:00.000 --> 00:00:00.000")) // before the stream start: clamped
        assertTrue(shifted.contains("Hola"))
    }

    @Test fun languages() {
        assertTrue(Lang.same("spa", "es"))
        assertTrue(Lang.same("en-US", "eng"))
        assertEquals(null, Lang.normalize("und"))
    }

    @Test fun naturalOrder() {
        val names = listOf("Episode 10.mkv", "Episode 2.mkv", "Episode 1.mkv").sortedWith { a, b -> FileTypes.naturalCompare(a, b) }
        assertEquals(listOf("Episode 1.mkv", "Episode 2.mkv", "Episode 10.mkv"), names)
    }

    @Test fun subtitleLanguageFromName() {
        val v = File("/x/Movie (2001).mkv")
        assertEquals("es", FileTypes.subtitleLanguage(v, File("/x/Movie (2001).es.srt")))
        assertEquals("es", FileTypes.subtitleLanguage(v, File("/x/Movie (2001).Spanish.forced.srt")))
        assertEquals("en", FileTypes.subtitleLanguage(v, File("/x/Movie (2001).eng.srt")))
        assertEquals(null, FileTypes.subtitleLanguage(v, File("/x/Movie (2001).srt")))
    }

    // --- Projector health (health/) ---

    private fun sample(min: Int, temp: Float? = 60f, trip: Float? = 105f, avail: Int = 700, on: Boolean = true) =
        Sample(time = 1_000_000L + min * 60_000L, uptime = min * 60_000L, boot = "b1", tempC = temp, tripC = trip,
            availMb = avail, totalMb = 1900, dataFreeMb = 4000, interactive = on, topApp = "Chrome")

    @Test fun healthLogLineRoundTrip() {
        val s = sample(42).copy(zone = "cpu_thermal", headroom = 0.5f, cpuCapPct = 80, swapFreeMb = 300)
        assertEquals(s, Sample.parse(s.toLine()))
        assertEquals(null, Sample.parse("garbage"))
    }

    @Test fun heatLevels() {
        assertEquals(null, Risks.heat(sample(0, temp = 70f)))
        assertEquals(Level.WATCH, Risks.heat(sample(0, temp = 86f))?.level)   // 19 °C from the limit
        assertEquals(Level.WARN, Risks.heat(sample(0, temp = 94f))?.level)
        assertEquals(Level.DANGER, Risks.heat(sample(0, temp = 101f))?.level)
        // Without a known limit: fixed thresholds.
        assertEquals(Level.WARN, Risks.heat(sample(0, temp = 93f, trip = null))?.level)
        // Android's own thermal status counts even without a temperature.
        assertEquals(Level.DANGER, Risks.heat(sample(0, temp = null).copy(thermal = 4))?.level)
        // Rising fast near the limit is a warning, not just "watching".
        val before = listOf(sample(0, temp = 76f))
        assertEquals(Level.WARN, Risks.heat(sample(10, temp = 86f), before)?.level)
    }

    @Test fun memoryLevels() {
        assertEquals(null, Risks.memory(sample(0, avail = 800)))
        assertEquals(Level.WARN, Risks.memory(sample(0, avail = 180))?.level)
        assertEquals(Level.DANGER, Risks.memory(sample(0, avail = 90))?.level)
        val leak = Risks.memory(sample(40, avail = 400), listOf(sample(0, avail = 900)))
        assertEquals(Level.WATCH, leak?.level)
        assertTrue(leak!!.advice.contains("Chrome"))
    }

    @Test fun restartCauses() {
        // Normal shutdown: nothing to report.
        assertEquals(null, Reboots.classify(listOf(sample(5)), true, emptyList(), null, 0))
        // Hot before the restart, no system records: probably heat.
        val hot = (0..90).map { sample(it, temp = 70f + it * 0.3f) }
        val r1 = Reboots.classify(hot, false, emptyList(), null, 0)!!
        assertEquals("Probablemente calor", r1.cause)
        assertTrue(r1.inUse && !r1.confirmed && r1.details.contains("1 h 30 min"))
        // Memory running out.
        val r2 = Reboots.classify((0..20).map { sample(it, avail = 150) }, false, emptyList(), null, 0)!!
        assertEquals("Probablemente falta de memoria", r2.cause)
        // Nothing wrong while watching: points at power or firmware.
        val r3 = Reboots.classify((0..20).map { sample(it) }, false, emptyList(), null, 0)!!
        assertEquals("Sin señales de calor ni de falta de memoria", r3.cause)
        assertTrue(r3.details.contains("alimentación"))
        // In standby.
        assertTrue(Reboots.classify(listOf(sample(5, on = false)), false, emptyList(), null, 0)!!.cause.contains("reposo"))
        // The kernel log of the previous boot is the strongest evidence.
        val panic = Reboots.classifyEntry("SYSTEM_LAST_KMSG", "[ 100.0] foo\n[ 6612.3] Kernel panic - not syncing: Fatal exception")!!
        assertEquals(Finding.Kind.PANIC, panic.kind)
        assertEquals("Fallo del sistema (kernel panic)", Reboots.classify((0..20).map { sample(it) }, false, listOf(panic), null, 0)!!.cause)
        val heat = Reboots.classifyEntry("SYSTEM_LAST_KMSG", "thermal thermal_zone0: critical temperature reached (110 C), shutting down")!!
        assertEquals(Finding.Kind.HEAT, heat.kind)
        assertEquals(Finding.Kind.HEAT, Reboots.bootReasonKind("shutdown,thermal"))
        // A restart asked for from adb or the menu is not reported.
        assertEquals(null, Reboots.classify(listOf(sample(5)), false, emptyList(), "reboot,shell", 0))
    }
}
