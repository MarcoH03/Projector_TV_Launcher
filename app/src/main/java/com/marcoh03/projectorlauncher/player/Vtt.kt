package com.marcoh03.projectorlauncher.player

import java.util.Locale

object Vtt {
    private val time = Regex("""(?:(\d+):)?(\d{2}):(\d{2})[.,](\d{3})""")

    /**
     * Move every cue by [deltaSec]. The server's streams can start mid-file (at "offset" seconds), while
     * subtitle files count from the start of the episode, so they are shifted to match the stream.
     */
    fun shift(text: String, deltaSec: Double): String {
        if (deltaSec == 0.0) return text
        return text.lineSequence().joinToString("\n") { line ->
            if (!line.contains("-->")) line
            else time.replace(line) { m ->
                val (h, mi, s, ms) = m.destructured
                val t = (h.ifEmpty { "0" }.toLong() * 3600 + mi.toLong() * 60 + s.toLong()) + ms.toLong() / 1000.0 + deltaSec
                format(maxOf(0.0, t))
            }
        }
    }

    fun format(sec: Double): String {
        val totalMs = Math.round(sec * 1000)
        val h = totalMs / 3_600_000
        val m = (totalMs / 60_000) % 60
        val s = (totalMs / 1000) % 60
        val ms = totalMs % 1000
        return String.format(Locale.ROOT, "%02d:%02d:%02d.%03d", h, m, s, ms)
    }
}

object Lang {
    private val three = mapOf(
        "spa" to "es", "eng" to "en", "jpn" to "ja", "fre" to "fr", "fra" to "fr", "ger" to "de", "deu" to "de",
        "ita" to "it", "por" to "pt", "chi" to "zh", "zho" to "zh", "kor" to "ko", "rus" to "ru", "cat" to "ca",
        "dut" to "nl", "nld" to "nl", "pol" to "pl", "swe" to "sv", "tur" to "tr", "ara" to "ar", "hin" to "hi",
    )

    fun normalize(code: String?): String? {
        val c = code?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_') ?: return null
        if (c.isEmpty() || c == "und" || c == "null") return null
        return three[c] ?: c
    }

    fun same(a: String?, b: String?): Boolean {
        val x = normalize(a); val y = normalize(b)
        return x != null && x == y
    }

    fun name(code: String?): String {
        val c = normalize(code) ?: return "Desconocido"
        return Locale(c).getDisplayLanguage(Locale("es")).replaceFirstChar { it.titlecase(Locale("es")) }
    }
}
