package com.marcoh03.projectorlauncher.cinema

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** The Home Cinema server's JSON API (the same one its web app uses). */
class CinemaApi(baseUrl: String) {
    val base = normalize(baseUrl)

    suspend fun status(timeoutMs: Int = 3000): JSONObject = get("/api/status", timeoutMs)
    suspend fun library(): JSONObject = get("/api/library")
    suspend fun media(fileId: String): JSONObject = get("/api/media/$fileId")
    suspend fun settings(): JSONObject = get("/api/settings")

    /** Ask the server how to send a file: { mode, url, offset, sessionId }. */
    suspend fun play(body: JSONObject): JSONObject = send("POST", "/api/play", body)

    suspend fun progress(fileId: String, position: Double, duration: Double, sessionId: String?) {
        runCatching {
            send("POST", "/api/progress", JSONObject().put("fileId", fileId).put("position", position).put("duration", duration)
                .apply { if (sessionId != null) put("sessionId", sessionId) })
        }
    }

    suspend fun stopSession(id: String) { runCatching { send("DELETE", "/api/sessions/$id", null) } }

    suspend fun text(path: String): String = withContext(Dispatchers.IO) {
        val c = open(path, 15000)
        try { check(c.responseCode in 200..299) { "Error ${c.responseCode}" }; c.inputStream.bufferedReader().readText() }
        finally { c.disconnect() }
    }

    /**
     * Connection speed to the server in bits/s, by downloading /api/speedtest for about a second
     * (the web app measures the same way). Null if it couldn't be measured.
     */
    suspend fun speed(): Double? = withContext(Dispatchers.IO) {
        runCatching {
            val c = open("/api/speedtest?t=${System.currentTimeMillis()}", 4000)
            try {
                val input = c.inputStream
                val buf = ByteArray(64 * 1024)
                var t0 = 0L; var bytes = 0L; var t1 = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    val now = System.nanoTime()
                    if (t0 == 0L) { t0 = now; continue } // the first piece includes the server's start-up time
                    bytes += n; t1 = now
                    val ms = (now - t0) / 1_000_000
                    if ((ms > 700 && bytes > 512 * 1024) || ms > 2000 || bytes > 12_000_000) break
                }
                if (bytes < 32 * 1024) null else bytes * 8 / (maxOf(t1 - t0, 5_000_000L) / 1e9)
            } finally { c.disconnect() }
        }.getOrNull()
    }

    fun url(path: String): String = if (path.startsWith("http")) path else base + path

    private fun open(path: String, timeoutMs: Int) = (URL(url(path)).openConnection() as HttpURLConnection).apply {
        connectTimeout = timeoutMs; readTimeout = maxOf(timeoutMs, 15000)
        setRequestProperty("Accept", "application/json")
        setRequestProperty("User-Agent", USER_AGENT)
    }

    private suspend fun get(path: String, timeoutMs: Int = 8000): JSONObject = withContext(Dispatchers.IO) {
        val c = open(path, timeoutMs)
        try { read(c) } finally { c.disconnect() }
    }

    private suspend fun send(method: String, path: String, body: JSONObject?): JSONObject = withContext(Dispatchers.IO) {
        val c = open(path, 8000)
        c.requestMethod = method
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
        }
        try { read(c) } finally { c.disconnect() }
    }

    private fun read(c: HttpURLConnection): JSONObject {
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
        val json = runCatching { JSONObject(text) }.getOrElse { JSONObject() }
        if (code !in 200..299) throw CinemaException(json.optString("error").ifEmpty { "El servidor respondió $code" })
        return json
    }

    companion object {
        const val PORT = 8484
        const val USER_AGENT = "HomeCinemaTV/0.1 (ProjectorLauncher; Android)"

        /** "192.168.1.20" → "http://192.168.1.20:8484". */
        fun normalize(input: String): String {
            var s = input.trim().trimEnd('/')
            if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://$s"
            val hostPart = s.substringAfter("://").substringBefore('/')
            if (!hostPart.contains(':')) s = s.replaceFirst(hostPart, "$hostPart:$PORT")
            return s
        }

        /** Does this JSON look like Home Cinema's /api/status? */
        fun isCinemaStatus(json: JSONObject) = json.has("version") && json.has("libraries") && json.has("scan")
    }
}

class CinemaException(message: String) : Exception(message)

/** One entry of "Continue Watching" from /api/library. */
data class ContinueItem(
    val fileId: String,
    val title: String,
    val episode: String?,
    val image: String?,
    val position: Double,
    val duration: Double,
    val upNext: Boolean,
) {
    companion object {
        fun parse(arr: JSONArray?): List<ContinueItem> {
            arr ?: return emptyList()
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val ep = o.optJSONObject("episode")
                ContinueItem(
                    fileId = o.getString("fileId"),
                    title = o.optString("title"),
                    episode = ep?.let { e ->
                        val code = "T${e.optInt("season")} E${e.optInt("number")}"
                        val t = e.optString("title").takeIf { it.isNotBlank() && it != "null" }
                        if (t != null) "$code · $t" else code
                    },
                    image = o.optString("image").takeIf { it.isNotBlank() && it != "null" },
                    position = o.optDouble("position", 0.0).let { if (it.isNaN()) 0.0 else it },
                    duration = o.optDouble("duration", 0.0).let { if (it.isNaN()) 0.0 else it },
                    upNext = o.optBoolean("upNext"),
                )
            }
        }
    }
}
