package com.marcoh03.projectorlauncher.player

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaCodecList
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioCapabilities
import org.json.JSONObject

/** What this projector can decode itself (or pass to the sound system over HDMI). */
data class DeviceCaps(
    val h264: Boolean,
    val h264High10: Boolean,
    val hevc: Boolean,
    val hevcMain10: Boolean,
    val mpeg2: Boolean,
    val mpeg4: Boolean,
    val vp9: Boolean,
    val av1: Boolean,
    val aac: Boolean,
    val ac3: Boolean,
    val eac3: Boolean,
    val dts: Boolean,
    val truehd: Boolean,
    val maxHeight: Int,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("h264", h264).put("h264High10", h264High10).put("hevc", hevc).put("hevcMain10", hevcMain10)
        .put("mpeg2", mpeg2).put("mpeg4", mpeg4).put("vp9", vp9).put("av1", av1)
        .put("aac", aac).put("ac3", ac3).put("eac3", eac3).put("dts", dts).put("truehd", truehd)
        .put("maxHeight", maxHeight)

    /** Can a video stream with this ffprobe codec name be played as it is? */
    fun video(codec: String?): Boolean = when (codec) {
        null, "" -> true
        "h264" -> h264
        "hevc" -> hevc
        "mpeg2video" -> mpeg2
        "mpeg4" -> mpeg4
        "vp9" -> vp9
        "av1" -> av1
        else -> false
    }

    fun audio(codec: String?): Boolean = when (codec) {
        null, "" -> true
        "aac", "mp3", "mp2", "flac", "vorbis", "opus" -> true
        "ac3" -> ac3
        "eac3" -> eac3
        "dts" -> dts
        "truehd" -> truehd
        else -> codec.startsWith("pcm_")
    }

    companion object {
        @Volatile private var cached: DeviceCaps? = null

        @OptIn(UnstableApi::class)
        fun get(context: Context): DeviceCaps = cached ?: run {
            val decoders = try {
                MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { !it.isEncoder }
            } catch (_: Exception) { emptyList() }
            fun has(mime: String) = decoders.any { d -> d.supportedTypes.any { it.equals(mime, ignoreCase = true) } }
            fun profile(mime: String, p: Int) = decoders.any { d ->
                d.supportedTypes.any { it.equals(mime, true) } &&
                    runCatching { d.getCapabilitiesForType(mime).profileLevels.any { it.profile == p } }.getOrDefault(false)
            }
            val maxHeight = decoders.flatMap { d ->
                d.supportedTypes.filter { it.startsWith("video/") }.mapNotNull { t ->
                    runCatching { d.getCapabilitiesForType(t).videoCapabilities?.supportedHeights?.upper }.getOrNull()
                }
            }.maxOrNull() ?: 1080
            // Surround formats can also be sent untouched to an amplifier over HDMI.
            val passthrough = runCatching { AudioCapabilities.getCapabilities(context) }.getOrNull()
            fun pass(enc: Int) = passthrough?.supportsEncoding(enc) == true
            DeviceCaps(
                h264 = has("video/avc"),
                h264High10 = profile("video/avc", CodecProfileLevel.AVCProfileHigh10),
                hevc = has("video/hevc"),
                hevcMain10 = profile("video/hevc", CodecProfileLevel.HEVCProfileMain10),
                mpeg2 = has("video/mpeg2"),
                mpeg4 = has("video/mp4v-es"),
                vp9 = has("video/x-vnd.on2.vp9"),
                av1 = has("video/av01"),
                aac = has("audio/mp4a-latm"),
                ac3 = has("audio/ac3") || pass(AudioFormat.ENCODING_AC3),
                eac3 = has("audio/eac3") || pass(AudioFormat.ENCODING_E_AC3),
                dts = has("audio/vnd.dts") || pass(AudioFormat.ENCODING_DTS),
                truehd = has("audio/true-hd") || (android.os.Build.VERSION.SDK_INT >= 25 && pass(AudioFormat.ENCODING_DOLBY_TRUEHD)),
                maxHeight = maxHeight,
            ).also { cached = it }
        }
    }
}
