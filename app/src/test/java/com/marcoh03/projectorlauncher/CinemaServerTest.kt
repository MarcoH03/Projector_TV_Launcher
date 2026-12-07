package com.marcoh03.projectorlauncher

import com.marcoh03.projectorlauncher.cinema.CinemaApi
import com.marcoh03.projectorlauncher.cinema.ContinueItem
import com.marcoh03.projectorlauncher.player.Vtt
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Talks to a real Home Cinema server, the way the launcher does. Runs only when HC_TEST_SERVER is set
 * (e.g. HC_TEST_SERVER=http://localhost:8484) and the server has a show with an episode that has
 * AC-3 sound and a Spanish .srt file next to it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CinemaServerTest {
    private val server: String? = System.getenv("HC_TEST_SERVER")

    @Test fun launcherFlow() = runBlocking {
        assumeTrue("HC_TEST_SERVER not set", server != null)
        val api = CinemaApi(server!!)
        assertTrue(CinemaApi.isCinemaStatus(api.status()))

        val show = api.library().getJSONArray("items").getJSONObject(0)
        val detail = JSONObject(api.text("/api/shows/${show.getString("id")}"))
        val episodes = detail.getJSONArray("seasons").let { s -> (0 until s.length()).flatMap { i -> s.getJSONObject(i).getJSONArray("episodes").let { e -> (0 until e.length()).map { e.getJSONObject(it) } } } }
        val fileId = episodes.first { it.optString("fileId").isNotEmpty() && it.optString("fileId") != "null" }.getString("fileId")

        val media = api.media(fileId)
        val duration = media.getDouble("duration")
        assertEquals("ac3", media.getJSONArray("audio").getJSONObject(0).getString("codec"))
        val sub = media.getJSONArray("subtitles").getJSONObject(0)
        assertEquals("x0", sub.getString("id"))

        assertNotNull("speed test", api.speed())

        // A projector without AC-3: the server must repackage with AAC sound, starting near 20 s.
        val play = api.play(JSONObject().put("fileId", fileId).put("start", 20.0).put("quality", "auto")
            .put("caps", JSONObject().put("hevc", false).put("ac3", false).put("eac3", false).put("appleHls", false)))
        assertEquals("remux", play.getString("mode"))
        val offset = play.getDouble("offset")
        assertTrue("offset $offset", offset in 0.0..20.0)
        val sessionId = play.getString("sessionId")
        var playlist = ""
        repeat(40) { if (!playlist.contains("#EXTINF")) { delay(500); playlist = runCatching { api.text(play.getString("url")) }.getOrDefault("") } }
        assertTrue("playlist has segments", playlist.contains("#EXTINF"))
        assertTrue("starts at the beginning", playlist.contains("#EXT-X-START:TIME-OFFSET=0"))

        val vtt = api.text("/api/subs/$fileId/x0.vtt")
        assertTrue(vtt.startsWith("WEBVTT"))
        val shifted = Vtt.shift(vtt, -offset)
        assertTrue(shifted, shifted.contains("Adiós"))

        api.progress(fileId, 30.0, duration, sessionId)
        val cw = ContinueItem.parse(api.library().optJSONArray("continueWatching"))
        assertTrue(cw.toString(), cw.any { it.fileId == fileId && it.position == 30.0 })
        api.stopSession(sessionId)
    }
}
