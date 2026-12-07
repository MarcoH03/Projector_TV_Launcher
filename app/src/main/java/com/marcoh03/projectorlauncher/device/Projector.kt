package com.marcoh03.projectorlauncher.device

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import com.marcoh03.projectorlauncher.data.Apps

/**
 * The P1 projector (Allwinner H716M, firmware by YHK, Android 11 Go, 32-bit).
 * Package names come from `pm list packages` on the real device (docs/PROYECTOR.md).
 * Works on other projectors too: every shortcut checks that its app exists.
 */
object Projector {
    const val PICTURE = "com.yhk.setting"                 // picture mode, projection direction…
    const val KEYSTONE = "com.softwinner.tcorrection"     // keystone / trapezoid correction
    const val AUTOFOCUS = "com.yhk.autofocus"             // may be a background service only
    const val SOURCE = "com.softwinner.awsource"          // HDMI / AV source picker
    const val LIVE_TV = "com.softwinner.awlivetv"         // input viewer
    const val CAST = "com.zeasn.tv.cast"                  // TvCast (screen casting)
    const val MIRACAST = "com.softwinner.miracastReceiver"
    const val DLNA = "com.allwinnertech.platinum.media"   // DLNA renderer
    const val TV_SETTINGS = "com.android.tv.settings"
    val FILE_MANAGERS = listOf("com.softwinner.TvdFileManager", "com.aumi.TvdFileManager")

    /** Factory menus, test tools and the other home screens: never shown among the apps. */
    val HIDDEN = setOf(
        "com.softwinner.tv.factorymenu", "com.softwinner.dragonbox", "com.softwinner.dragonatt",
        "com.softwinner.agingdragonbox", "com.yhk.factestinstaller", "com.softwinner.awlogsettings",
        "com.yhk.developtools", "com.zeasn.launcher", "com.spocky.projengmenu", "com.android.egg",
    )

    /** A system property, e.g. ro.system.version (the firmware reports itself as a Google ADT-3 in Build.MODEL). */
    fun prop(name: String): String? {
        val viaApi = runCatching {
            Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, name) as String
        }.getOrNull()
        if (!viaApi.isNullOrBlank()) return viaApi
        return runCatching {
            Runtime.getRuntime().exec(arrayOf("getprop", name)).inputStream.bufferedReader().readText().trim()
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    /** "P1 · P1_1.0.13_20241113" on the projector, else the usual model name. */
    fun name(): String {
        val product = prop("ro.build.product")
        val version = prop("ro.system.version")
        return if (product?.startsWith("h716") == true || version?.startsWith("P1_") == true)
            listOfNotNull("P1 (H716M)", version).joinToString(" · ")
        else "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}"
    }

    fun has(context: Context, pkg: String) = Apps.isInstalled(context, pkg)

    /**
     * Open a vendor app. Many of them have no "launcher" entry, so if the normal launch intent
     * is missing, the app's first exported screen is opened directly.
     */
    fun open(context: Context, pkg: String, name: String): Boolean {
        Apps.launchIntent(context, pkg)?.let { return Apps.start(context, it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        val activities = runCatching {
            context.packageManager.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES).activities
        }.getOrNull()?.filter { it.exported && it.enabled && it.permission == null }.orEmpty()
        val best = activities.sortedBy { a ->
            val n = a.name.lowercase()
            when { n.contains("main") -> 0; n.contains("setting") || n.contains("home") -> 1; else -> 2 }
        }.firstOrNull()
        if (best != null) {
            val ok = Apps.start(context, Intent().setComponent(ComponentName(pkg, best.name)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "No se pudo abrir $name")
            if (ok) return true
        }
        Toast.makeText(context, if (has(context, pkg)) "$name no tiene pantalla propia en este proyector" else "$name no está instalado", Toast.LENGTH_LONG).show()
        return false
    }
}
