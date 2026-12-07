package com.marcoh03.projectorlauncher.player

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.marcoh03.projectorlauncher.cinema.CinemaApi
import com.marcoh03.projectorlauncher.data.FileKind
import com.marcoh03.projectorlauncher.data.FileTypes
import com.marcoh03.projectorlauncher.data.Prefs
import com.marcoh03.projectorlauncher.ui.hideSystemBars
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The video player, for files on a USB drive and for Home Cinema.
 * Remote: OK shows the controls, ◀ ▶ jump 10 s, Back closes. Audio and subtitles are in the controls.
 */
@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {
    private lateinit var player: ExoPlayer
    private lateinit var view: PlayerView
    private lateinit var titleView: TextView
    private lateinit var messageView: TextView
    private val prefs by lazy { Prefs.get(this) }

    /** Local files being played (USB), or null for Home Cinema / a link from another app. */
    private var localFiles: List<File>? = null
    private var externalUri: Uri? = null
    private var cinema: CinemaSession? = null
    private var failed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        player = ExoPlayer.Builder(this, DefaultRenderersFactory(this)
                .setEnableDecoderFallback(true)
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER))
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .build()

        view = PlayerView(this).apply {
            player = this@PlayerActivity.player
            keepScreenOn = true
            controllerShowTimeoutMs = 4000
            setShowSubtitleButton(true)
            setShowNextButton(true)
            setShowPreviousButton(true)
            setShowShuffleButton(false)
            setShowVrButton(false)
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        }
        titleView = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 22f
            setPadding(48, 28, 48, 60)
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xCC000000.toInt(), 0))
        }
        messageView = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 22f
            gravity = Gravity.CENTER
            setPadding(80, 40, 80, 40)
            setBackgroundColor(0xCC000000.toInt())
            visibility = View.GONE
        }
        view.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { titleView.visibility = it })
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(view, FrameLayout.LayoutParams(-1, -1))
            addView(titleView, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
            addView(messageView, FrameLayout.LayoutParams(-1, -1))
        })

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                titleView.text = mediaItem?.mediaMetadata?.title ?: ""
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    // The previous file ended: it no longer needs a resume point.
                    localFiles?.getOrNull(player.previousMediaItemIndex.takeIf { it >= 0 } ?: -1)?.let { prefs.saveResume(resumeKey(it), 0) }
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) hideMessage()
                if (state == Player.STATE_ENDED) {
                    val c = cinema
                    if (c != null) c.ended()
                    else {
                        localFiles?.getOrNull(player.currentMediaItemIndex)?.let { prefs.saveResume(resumeKey(it), 0) }
                        finish()
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val c = cinema
                if (c != null) { c.failed(error); return }
                failed = true
                showMessage("No se pudo reproducir este archivo.\n${reason(error)}\n\nPulsa OK para abrirlo con otra app (VLC, Kodi…), o Atrás para volver.")
            }
        })
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        saveLocalPosition()
        cinema?.close()
        cinema = null
        handle(intent)
    }

    private fun handle(intent: Intent) {
        failed = false
        hideMessage()
        val server = intent.getStringExtra(EXTRA_SERVER)
        val paths = intent.getStringArrayListExtra(EXTRA_FILES)
        when {
            server != null -> {
                localFiles = null
                cinema = CinemaSession(
                    api = CinemaApi(server),
                    fileId = intent.getStringExtra(EXTRA_FILE_ID).orEmpty(),
                    startSec = intent.getDoubleExtra(EXTRA_START, 0.0),
                    audioIndex = intent.getIntExtra(EXTRA_AUDIO, -1).takeIf { it >= 0 },
                    subtitleId = intent.getStringExtra(EXTRA_SUBTITLE),
                ).also { it.start() }
            }
            paths != null -> playLocal(paths.map(::File), intent.getIntExtra(EXTRA_INDEX, 0))
            intent.data != null -> {
                val uri = intent.data!!
                if (uri.scheme == "file" && uri.path != null) playLocal(listOf(File(uri.path!!)), 0)
                else {
                    externalUri = uri
                    player.setMediaItem(MediaItem.Builder().setUri(uri).build())
                    player.prepare(); player.play()
                }
            }
            else -> finish()
        }
    }

    // ---------- USB files ----------

    private fun playLocal(files: List<File>, index: Int) {
        localFiles = files
        val items = files.map { f ->
            MediaItem.Builder()
                .setUri(Uri.fromFile(f))
                .setMediaId(f.path)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(f.nameWithoutExtension).build())
                .setSubtitleConfigurations(if (FileTypes.kind(f) == FileKind.VIDEO) sidecarSubtitles(f) else emptyList())
                .build()
        }
        val start = files.getOrNull(index)?.let { prefs.resumePosition(resumeKey(it)) } ?: 0L
        player.setMediaItems(items, index.coerceIn(0, items.lastIndex), start)
        player.prepare()
        player.play()
        if (start > 0) showToast("Continuando donde lo dejaste")
    }

    private fun sidecarSubtitles(video: File): List<MediaItem.SubtitleConfiguration> =
        FileTypes.subtitlesFor(video).mapNotNull { s ->
            val mime = when (s.extension.lowercase()) {
                "srt" -> MimeTypes.APPLICATION_SUBRIP
                "vtt" -> MimeTypes.TEXT_VTT
                "ass", "ssa" -> MimeTypes.TEXT_SSA
                "ttml" -> MimeTypes.APPLICATION_TTML
                else -> return@mapNotNull null
            }
            val lang = FileTypes.subtitleLanguage(video, s)
            MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(s))
                .setMimeType(mime)
                .setLanguage(lang)
                .setLabel(listOfNotNull(lang?.let(Lang::name) ?: s.name, if (FileTypes.isForced(s)) "forzados" else null).joinToString(" · "))
                .setSelectionFlags(if (FileTypes.isForced(s)) C.SELECTION_FLAG_FORCED else 0)
                .build()
        }

    private fun resumeKey(f: File) = "${f.path}:${f.length()}"

    private fun saveLocalPosition() {
        val files = localFiles ?: return
        val f = files.getOrNull(player.currentMediaItemIndex) ?: return
        val pos = player.currentPosition
        val dur = player.duration
        // Not worth resuming in the first 30 s or the last 2 minutes (credits).
        val keep = pos > 30_000 && (dur <= 0 || dur - pos > 120_000)
        prefs.saveResume(resumeKey(f), if (keep) pos else 0)
    }

    private fun openWithOtherApp() {
        val file = localFiles?.getOrNull(player.currentMediaItemIndex)
        val uri = file?.let { FileProvider.getUriForFile(this, "$packageName.files", it) } ?: externalUri ?: return
        val type = file?.let { FileTypes.mime(it) } ?: "video/*"
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Don't offer ourselves again.
        val others = packageManager.queryIntentActivities(intent, 0).filter { it.activityInfo.packageName != packageName }
        if (others.isEmpty()) { showMessage("No hay otra app de vídeo instalada.\nInstala VLC desde la Play Store."); return }
        startActivity(Intent.createChooser(intent, "Abrir con"))
    }

    // ---------- remote ----------

    @SuppressLint("RestrictedApi") // lint false positive on ComponentActivity.dispatchKeyEvent
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val ok = event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER
        if (failed && ok) {
            if (event.action == KeyEvent.ACTION_UP) openWithOtherApp()
            return true
        }
        if (event.action == KeyEvent.ACTION_DOWN && !view.isControllerFullyVisible) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> { player.seekBack(); view.showController(); return true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { player.seekForward(); view.showController(); return true }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStop() {
        super.onStop()
        saveLocalPosition()
        cinema?.saveProgress()
        player.pause()
    }

    override fun onDestroy() {
        cinema?.close()
        player.release()
        super.onDestroy()
    }

    override fun finish() {
        cinema?.let { c ->
            setResult(RESULT_OK, Intent().putExtra(RESULT_FILE_ID, c.fileId).putExtra(RESULT_POSITION, c.position()).putExtra(RESULT_DURATION, c.duration))
        }
        super.finish()
    }

    private fun showMessage(text: String) { messageView.text = text; messageView.visibility = View.VISIBLE }
    private fun hideMessage() { if (!failed) messageView.visibility = View.GONE }
    private fun showToast(text: String) = android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show()

    private fun reason(e: PlaybackException): String = when (e.errorCode) {
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> "El proyector no puede decodificar este formato de vídeo o audio."
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "El archivo ya no está (¿se desconectó la memoria?)."
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Sin conexión con el servidor."
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> "Formato de archivo no compatible."
        else -> e.errorCodeName
    }

    // ---------- Home Cinema ----------

    /**
     * Plays one Home Cinema file. The file itself is played when the projector can decode it (MKV included,
     * with every audio and subtitle track and instant seeking); otherwise the server sends a converted
     * stream that starts at [startSec] ("offset"), so positions are offset + the player's position.
     */
    private inner class CinemaSession(
        val api: CinemaApi,
        var fileId: String,
        var startSec: Double,
        val audioIndex: Int?,
        val subtitleId: String?,
    ) {
        var duration = 0.0
        private var media: JSONObject? = null
        private var offset = 0.0
        private var sessionId: String? = null
        private var attempt = 0          // 0 = file as is, 1 = server stream, 2 = server's most compatible stream
        private var job: Job? = null
        private var ticker: Job? = null

        fun position(): Double = offset + player.currentPosition / 1000.0

        fun start() {
            job?.cancel()
            job = lifecycleScope.launch {
                try {
                    showMessage("Cargando…")
                    play()
                } catch (e: Exception) {
                    failedWith("No se pudo abrir el vídeo: ${e.message}")
                }
            }
        }

        private suspend fun play() {
            val m = media ?: api.media(fileId).also { media = it }
            duration = m.optDouble("duration", 0.0)
            if (m.optBoolean("offline")) { failedWith("El disco con este archivo no está conectado al ordenador."); return }
            val settings = runCatching { api.settings() }.getOrNull()
            val (audio, sub) = chooseTracks(m, settings)
            val caps = DeviceCaps.get(this@PlayerActivity)
            val video = m.optJSONObject("video")
            val codec = video?.optString("codec")
            // 10-bit pictures need a decoder that supports them (sent by newer servers as pixFmt).
            val tenBit = Regex("(10|12)(le|be)").containsMatchIn(video?.optString("pixFmt").orEmpty())
            val depthOk = !tenBit || (codec == "h264" && caps.h264High10) || (codec == "hevc" && caps.hevcMain10) || codec !in setOf("h264", "hevc")
            // Is the file heavier than the Wi-Fi can carry? (Newer servers send the file size.)
            val size = m.optLong("size", 0L)
            val bitrate = if (size > 0 && duration > 0) size * 8 / duration else 0.0
            val network = if (bitrate > 0) api.speed() else null
            val fits = network == null || bitrate <= network * 0.6
            val asIs = attempt == 0 && caps.video(codec) && depthOk && caps.audio(audio?.optString("codec")) &&
                (video?.optInt("height") ?: 0) <= caps.maxHeight && fits
            val params = player.trackSelectionParameters.buildUpon()
            val subs = mutableListOf<MediaItem.SubtitleConfiguration>()
            val url: String
            var startMs: Long

            if (asIs) {
                offset = 0.0
                url = api.url("/api/files/$fileId/raw")
                startMs = (startSec * 1000).toLong()
                Lang.normalize(audio?.optString("lang"))?.let { params.setPreferredAudioLanguage(it) }
                if (sub != null) {
                    val lang = Lang.normalize(sub.optString("lang"))
                    if (sub.getString("id").startsWith("x")) subs += subtitle(sub, 0.0)
                    else params.setPreferredTextLanguage(lang)
                } else params.setPreferredTextLanguage(null)
            } else {
                val body = JSONObject()
                    .put("fileId", fileId)
                    .put("start", startSec)
                    .put("quality", "auto")
                    .put("caps", JSONObject().put("hevc", caps.hevc).put("ac3", caps.ac3).put("eac3", caps.eac3).put("appleHls", false))
                    .put("compat", attempt >= 2)
                network?.let { body.put("network", it) }
                audio?.let { body.put("audioIndex", it.getInt("index")) }
                sessionId?.let { body.put("previous", it) }
                if (sub != null && !sub.optBoolean("text")) body.put("burnSubtitle", sub.getString("id"))
                val r = api.play(body)
                sessionId = r.optString("sessionId").takeIf { it.isNotEmpty() && it != "null" }
                url = api.url(r.getString("url"))
                if (r.optString("mode") == "direct") {
                    offset = 0.0
                    startMs = (startSec * 1000).toLong()
                } else {
                    offset = r.optDouble("offset", 0.0)
                    startMs = ((startSec - offset) * 1000).toLong().coerceAtLeast(0)
                }
                if (sub != null && sub.optBoolean("text")) subs += subtitle(sub, offset)
                params.setPreferredTextLanguage(null)
            }

            player.trackSelectionParameters = params.build()
            val item = MediaItem.Builder()
                .setUri(url)
                .apply { if (url.contains(".m3u8")) setMimeType(MimeTypes.APPLICATION_M3U8) }
                .setMediaMetadata(MediaMetadata.Builder().setTitle(title(m)).build())
                .setSubtitleConfigurations(subs)
                .build()
            player.setMediaItem(item, startMs)
            player.prepare()
            player.play()
            titleView.text = title(m)
            tick()
        }

        /** A subtitle served by Home Cinema as WebVTT, moved to match a stream starting at [shiftSec]. */
        private suspend fun subtitle(sub: JSONObject, shiftSec: Double): MediaItem.SubtitleConfiguration {
            val text = api.text("/api/subs/$fileId/${sub.getString("id")}.vtt")
            val file = File(cacheDir, "sub-$fileId-${sub.getString("id")}.vtt")
            withContext(kotlinx.coroutines.Dispatchers.IO) { file.writeText(Vtt.shift(text, -shiftSec)) }
            return MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(file))
                .setMimeType(MimeTypes.TEXT_VTT)
                .setLanguage(Lang.normalize(sub.optString("lang")))
                .setLabel(Lang.name(sub.optString("lang")))
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
        }

        /** Save progress on the server every 10 s, as the web app does, so "Continue Watching" works everywhere. */
        private fun tick() {
            ticker?.cancel()
            ticker = lifecycleScope.launch {
                while (isActive) {
                    delay(10_000)
                    if (player.isPlaying) api.progress(fileId, position(), duration, sessionId)
                }
            }
        }

        fun saveProgress() {
            if (duration <= 0 || player.playbackState == Player.STATE_IDLE) return
            val pos = position()
            lifecycleScope.launch(NonCancellable) { api.progress(fileId, pos, duration, sessionId) }
        }

        /** Episode over: mark it and play the next one, like the web app's "Next Episode". */
        fun ended() {
            val next = media?.optJSONObject("next")
            lifecycleScope.launch(NonCancellable) { api.progress(fileId, duration, duration, sessionId) }
            if (next == null) { finish(); return }
            showToast("Siguiente: T${next.optInt("season")} E${next.optInt("number")}")
            sessionId?.let { id -> lifecycleScope.launch(NonCancellable) { api.stopSession(id) } }
            sessionId = null
            fileId = next.getString("fileId")
            startSec = 0.0
            media = null
            attempt = 0
            start()
        }

        fun failed(error: PlaybackException) {
            if (attempt < 2) {
                // Like the web app: if the projector refuses the video, ask the server for an easier version.
                startSec = maxOf(startSec, position())
                attempt++
                showMessage(if (attempt == 1) "Preparando una versión compatible…" else "Probando la versión más compatible…")
                start()
            } else {
                failedWith("No se pudo reproducir este vídeo.\n${reason(error)}")
            }
        }

        private fun failedWith(text: String) {
            showMessage("$text\n\nPulsa Atrás para volver.")
        }

        fun close() {
            job?.cancel(); ticker?.cancel()
            saveProgress()
            sessionId?.let { id -> lifecycleScope.launch(NonCancellable) { api.stopSession(id) } }
        }

        private fun title(m: JSONObject): String {
            val ep = m.optJSONObject("episode") ?: return m.optString("title")
            val t = ep.optString("title").takeIf { it.isNotBlank() && it != "null" }
            return "${m.optString("title")} · T${ep.optInt("season")} E${ep.optInt("number")}" + (t?.let { " · $it" } ?: "")
        }

        /** Same choice as the web app: the show's remembered languages, then the defaults in Settings. */
        private fun chooseTracks(m: JSONObject, settings: JSONObject?): Pair<JSONObject?, JSONObject?> {
            val audios = m.optJSONArray("audio").objects()
            val subtitles = m.optJSONArray("subtitles").objects()
            audioIndex?.let { i -> audios.find { it.optInt("index") == i } }?.let { picked ->
                return picked to subtitleId?.let { id -> subtitles.find { it.optString("id") == id } }
            }
            val prefs = m.optJSONObject("prefs")
            val audioLang = prefs?.optString("audioLang")?.takeIf { prefs.has("audioLang") } ?: settings?.optString("audioLanguage")
            val main = audios.filter { !it.optBoolean("commentary") }
            val audio = audioLang?.takeIf { it.isNotEmpty() }?.let { l -> main.find { Lang.same(it.optString("lang"), l) } }
                ?: audios.find { it.optBoolean("default") } ?: main.firstOrNull() ?: audios.firstOrNull()

            subtitleId?.let { id -> return audio to subtitles.find { it.optString("id") == id } }
            val subLang: String? = when {
                prefs?.has("subtitleLang") == true -> prefs.optString("subtitleLang").takeIf { it.isNotEmpty() }
                settings?.optString("subtitleMode") == "always" -> settings.optString("subtitleLanguage").takeIf { it.isNotEmpty() }
                settings?.optString("subtitleMode") == "foreign" -> settings.optString("subtitleLanguage").takeIf {
                    it.isNotEmpty() && audio != null && Lang.normalize(audio.optString("lang")) != null && !Lang.same(audio.optString("lang"), it)
                }
                else -> null
            }
            val sub = if (subLang != null) {
                val c = subtitles.filter { Lang.same(it.optString("lang"), subLang) }
                c.find { it.optBoolean("text") && !it.optBoolean("forced") } ?: c.find { !it.optBoolean("forced") } ?: c.firstOrNull()
            } else {
                // "Forced" subtitles only translate the parts spoken in another language.
                subtitles.find { it.optBoolean("forced") && it.optBoolean("text") && Lang.same(it.optString("lang"), audio?.optString("lang")) }
            }
            return audio to sub
        }
    }

    companion object {
        private const val EXTRA_FILES = "files"
        private const val EXTRA_INDEX = "index"
        private const val EXTRA_SERVER = "server"
        private const val EXTRA_FILE_ID = "fileId"
        private const val EXTRA_START = "start"
        private const val EXTRA_AUDIO = "audioIndex"
        private const val EXTRA_SUBTITLE = "subtitleId"
        const val RESULT_FILE_ID = "fileId"
        const val RESULT_POSITION = "position"
        const val RESULT_DURATION = "duration"

        /** Play [files] (a folder's videos, for "next"), starting with the one at [index]. */
        fun local(context: Context, files: List<File>, index: Int): Intent =
            Intent(context, PlayerActivity::class.java)
                .putStringArrayListExtra(EXTRA_FILES, ArrayList(files.map { it.path }))
                .putExtra(EXTRA_INDEX, index)

        /** Play a Home Cinema file from [startSec]. Audio and subtitles default to the show's remembered choice. */
        fun cinema(context: Context, server: String, fileId: String, startSec: Double, audioIndex: Int? = null, subtitleId: String? = null): Intent =
            Intent(context, PlayerActivity::class.java)
                .putExtra(EXTRA_SERVER, server)
                .putExtra(EXTRA_FILE_ID, fileId)
                .putExtra(EXTRA_START, startSec)
                .putExtra(EXTRA_AUDIO, audioIndex ?: -1)
                .putExtra(EXTRA_SUBTITLE, subtitleId)
    }
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
