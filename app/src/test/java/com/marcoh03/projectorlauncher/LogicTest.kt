package com.marcoh03.projectorlauncher

import com.marcoh03.projectorlauncher.cinema.CinemaApi
import com.marcoh03.projectorlauncher.data.FileTypes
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
}
