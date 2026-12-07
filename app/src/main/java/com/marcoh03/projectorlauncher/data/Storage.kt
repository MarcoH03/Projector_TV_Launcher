package com.marcoh03.projectorlauncher.data

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import java.io.File

data class Volume(val name: String, val path: String, val removable: Boolean)

/** USB drives, SD cards and the projector's own storage. */
object Storage {
    fun volumes(context: Context): List<Volume> {
        val out = LinkedHashMap<String, Volume>()
        val sm = context.getSystemService(StorageManager::class.java)
        if (Build.VERSION.SDK_INT >= 30) {
            for (v in sm.storageVolumes) {
                val dir = v.directory ?: continue
                if (!dir.canRead() && v.isRemovable) continue
                out[dir.path] = Volume(label(v.getDescription(context), v.isRemovable), dir.path, v.isRemovable)
            }
        } else {
            // Before Android 11 the volume's folder is found from the app's own folder on it.
            val descriptions = sm.storageVolumes.filter { it.isRemovable }.map { it.getDescription(context) }
            var i = 0
            for (d in context.getExternalFilesDirs(null)) {
                d ?: continue
                val root = d.path.substringBefore("/Android/data/")
                val removable = Environment.isExternalStorageRemovable(d)
                out[root] = Volume(if (removable) descriptions.getOrNull(i++) ?: "USB" else "Almacenamiento interno", root, removable)
            }
        }
        // Some projectors mount USB drives where Android doesn't report them.
        for (base in listOf("/storage", "/mnt/usb", "/mnt/usb_storage", "/mnt/media_rw")) {
            File(base).listFiles()?.forEach { f ->
                if (f.isDirectory && f.canRead() && f.name !in listOf("emulated", "self") && out.keys.none { it == f.path } &&
                    (f.listFiles()?.isNotEmpty() == true)) {
                    out[f.path] = Volume("USB (${f.name})", f.path, true)
                }
            }
        }
        if (out.values.none { !it.removable }) {
            val internal = Environment.getExternalStorageDirectory()
            out[internal.path] = Volume("Almacenamiento interno", internal.path, false)
        }
        return out.values.sortedBy { !it.removable }
    }

    private fun label(desc: String?, removable: Boolean) =
        desc?.takeIf { it.isNotBlank() } ?: if (removable) "USB" else "Almacenamiento interno"

    /** Can we read every file on the drives? */
    fun hasAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    /**
     * Ask for access. Returns false when the projector has no screen for it (some TV builds don't);
     * then it can only be given with adb (see [ADB_GRANT]).
     */
    fun requestAccess(activity: Activity): Boolean {
        if (Build.VERSION.SDK_INT < 30) {
            activity.requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), 7)
            return true
        }
        val pkg = Uri.parse("package:${activity.packageName}")
        for (intent in listOf(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkg),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg),
        )) {
            if (Apps.canStart(activity, intent)) { activity.startActivity(intent); return true }
        }
        return false
    }

    const val ADB_GRANT = "adb shell appops set com.marcoh03.projectorlauncher MANAGE_EXTERNAL_STORAGE allow"
}

enum class FileKind { FOLDER, VIDEO, AUDIO, IMAGE, SUBTITLE, APK, OTHER }

object FileTypes {
    private val video = setOf("mkv", "mp4", "m4v", "avi", "mov", "wmv", "ts", "m2ts", "mts", "webm", "flv", "mpg", "mpeg", "vob", "3gp", "divx", "ogv")
    private val audio = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma", "ac3", "dts", "mka")
    private val image = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")
    val subtitle = setOf("srt", "vtt", "ass", "ssa", "ttml")

    fun kind(f: File): FileKind {
        if (f.isDirectory) return FileKind.FOLDER
        val ext = f.extension.lowercase()
        return when (ext) {
            in video -> FileKind.VIDEO
            in audio -> FileKind.AUDIO
            in image -> FileKind.IMAGE
            in subtitle -> FileKind.SUBTITLE
            "apk" -> FileKind.APK
            else -> FileKind.OTHER
        }
    }

    fun mime(f: File): String = when (kind(f)) {
        FileKind.VIDEO -> "video/*"
        FileKind.AUDIO -> "audio/*"
        FileKind.IMAGE -> "image/*"
        FileKind.APK -> "application/vnd.android.package-archive"
        else -> android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
    }

    /** Folders first, then files, by name with numbers in order (Episode 2 before Episode 10). */
    fun list(dir: File, showHidden: Boolean = false): List<File> =
        (dir.listFiles() ?: emptyArray())
            .filter { showHidden || (!it.name.startsWith(".") && !it.name.startsWith("._")) }
            .sortedWith(compareBy<File> { !it.isDirectory }.thenComparator { a, b -> naturalCompare(a.name, b.name) })

    fun naturalCompare(a: String, b: String): Int {
        val re = Regex("(\\d+)|(\\D+)")
        val pa = re.findAll(a.lowercase()).map { it.value }.toList()
        val pb = re.findAll(b.lowercase()).map { it.value }.toList()
        for (i in 0 until minOf(pa.size, pb.size)) {
            val x = pa[i]; val y = pb[i]
            val c = if (x[0].isDigit() && y[0].isDigit()) (x.toBigInteger().compareTo(y.toBigInteger())) else x.compareTo(y)
            if (c != 0) return c
        }
        return pa.size - pb.size
    }

    fun size(bytes: Long): String = when {
        bytes >= 1L shl 30 -> String.format(java.util.Locale.ROOT, "%.1f GB", bytes / (1L shl 30).toDouble())
        bytes >= 1L shl 20 -> String.format(java.util.Locale.ROOT, "%.0f MB", bytes / (1L shl 20).toDouble())
        bytes >= 1L shl 10 -> String.format(java.util.Locale.ROOT, "%.0f KB", bytes / (1L shl 10).toDouble())
        else -> "$bytes B"
    }

    /** Subtitle files that belong to a video: "Movie.srt", "Movie.es.srt", "Movie.Spanish.forced.srt". */
    fun subtitlesFor(video: File): List<File> {
        val base = video.nameWithoutExtension.lowercase()
        val siblings = video.parentFile?.listFiles() ?: return emptyList()
        val subs = siblings.filter { it.extension.lowercase() in subtitle }
        val own = subs.filter { it.name.lowercase().startsWith(base) }
        // A folder with a single video: every subtitle file in it belongs to that video.
        if (own.isEmpty() && siblings.count { kind(it) == FileKind.VIDEO } == 1) return subs
        return own
    }

    private val langNames = mapOf(
        "spanish" to "es", "español" to "es", "espanol" to "es", "spa" to "es", "esp" to "es", "castellano" to "es", "latino" to "es",
        "english" to "en", "eng" to "en", "ingles" to "en", "inglés" to "en", "japanese" to "ja", "jpn" to "ja",
        "french" to "fr", "fre" to "fr", "fra" to "fr", "german" to "de", "ger" to "de", "deu" to "de",
        "italian" to "it", "ita" to "it", "portuguese" to "pt", "por" to "pt",
    )

    /** Language code written in a subtitle file name after the video's name, if any. */
    fun subtitleLanguage(video: File, sub: File): String? {
        val tags = sub.nameWithoutExtension.lowercase().removePrefix(video.nameWithoutExtension.lowercase())
            .split('.', '_', '-', ' ', '[', ']', '(', ')').filter { it.isNotBlank() }
        for (t in tags) {
            langNames[t]?.let { return it }
            if (t.length == 2 && t.all { it.isLetter() } && t !in setOf("hi", "cc")) return t
        }
        return null
    }

    fun isForced(sub: File) = sub.name.lowercase().contains("forced")
}
