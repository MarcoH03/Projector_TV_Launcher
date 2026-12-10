package com.marcoh03.projectorlauncher.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** Everything the launcher remembers. Reading [version] in a composable makes it redraw after any change. */
class Prefs private constructor(context: Context) {
    private val sp = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    var version by mutableIntStateOf(0)
        private set

    private fun changed() { version++ }

    /** Apps pinned to the home screen, in order. */
    var favorites: List<String>
        get() = sp.getString("favorites", null)?.split('|')?.filter { it.isNotEmpty() } ?: emptyList()
        set(v) { sp.edit { putString("favorites", v.distinct().joinToString("|")) }; changed() }

    var hiddenApps: Set<String>
        get() = sp.getStringSet("hidden", emptySet())!!.toSet()
        set(v) { sp.edit { putStringSet("hidden", v) }; changed() }

    /** Home Cinema server, e.g. http://192.168.1.20:8484 (null = not set up yet). */
    var cinemaUrl: String?
        get() = sp.getString("cinemaUrl", null)
        set(v) { sp.edit { putString("cinemaUrl", v) }; changed() }

    /** Show HDMI inside the launcher (true) or hand it to the system's TV app (false). */
    var hdmiInLauncher: Boolean
        get() = sp.getBoolean("hdmiInLauncher", true)
        set(v) { sp.edit { putBoolean("hdmiInLauncher", v) }; changed() }

    /** Switch to an HDMI input as soon as a device is plugged into it. */
    var autoHdmi: Boolean
        get() = sp.getBoolean("autoHdmi", false)
        set(v) { sp.edit { putBoolean("autoHdmi", v) }; changed() }

    /** Open the file browser when a USB drive is plugged in. */
    var autoUsb: Boolean
        get() = sp.getBoolean("autoUsb", true)
        set(v) { sp.edit { putBoolean("autoUsb", v) }; changed() }

    /** The projector maker's own app for picking the source, if the system doesn't list HDMI inputs. */
    var sourceApp: String?
        get() = sp.getString("sourceApp", null)
        set(v) { sp.edit { putString("sourceApp", v) }; changed() }

    /** The projector maker's settings app (keystone, focus, picture). */
    var projectorSettingsApp: String?
        get() = sp.getString("projectorSettingsApp", null)
        set(v) { sp.edit { putString("projectorSettingsApp", v) }; changed() }

    /** Watch temperature and memory in the background and warn on screen (health/HealthService). */
    var healthMonitor: Boolean
        get() = sp.getBoolean("healthMonitor", true)
        set(v) { sp.edit { putBoolean("healthMonitor", v) }; changed() }

    /** The app that receives AirPlay / Miracast. */
    var mirroringApp: String?
        get() = sp.getString("mirroringApp", null)
        set(v) { sp.edit { putString("mirroringApp", v) }; changed() }

    /** Last position (ms) of a video from a USB drive, keyed by path and size. */
    fun resumePosition(key: String): Long = sp.getLong("resume:$key", 0L)
    fun saveResume(key: String, positionMs: Long) {
        sp.edit { if (positionMs > 0) putLong("resume:$key", positionMs) else remove("resume:$key") }
    }

    companion object {
        @Volatile private var instance: Prefs? = null
        fun get(context: Context): Prefs =
            instance ?: synchronized(this) { instance ?: Prefs(context.applicationContext).also { instance = it } }
    }
}
