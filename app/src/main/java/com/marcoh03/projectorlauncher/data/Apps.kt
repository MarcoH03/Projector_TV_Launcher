package com.marcoh03.projectorlauncher.data

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import com.marcoh03.projectorlauncher.device.Projector

data class AppInfo(
    val packageName: String,
    val label: String,
    val component: ComponentName,
    /** Made for TV: has a wide banner and works with the remote. */
    val tv: Boolean,
)

object Apps {
    const val PLAY_STORE = "com.android.vending"

    /** Other stores that work on TV, used when the Play Store isn't installed. */
    val OTHER_STORES = listOf("cm.aptoidetv.pt", "com.aurora.store", "com.uptodown.tv")

    fun load(context: Context): List<AppInfo> {
        val pm = context.packageManager
        val out = LinkedHashMap<String, AppInfo>()
        fun add(category: String, tv: Boolean) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (ri in pm.queryIntentActivities(intent, 0)) {
                val ai = ri.activityInfo ?: continue
                if (ai.packageName == context.packageName || out.containsKey(ai.packageName) || ai.packageName in Projector.HIDDEN) continue
                out[ai.packageName] = AppInfo(
                    packageName = ai.packageName,
                    label = ri.loadLabel(pm).toString().trim(),
                    component = ComponentName(ai.packageName, ai.name),
                    tv = tv,
                )
            }
        }
        add(Intent.CATEGORY_LEANBACK_LAUNCHER, true)
        add(Intent.CATEGORY_LAUNCHER, false)
        return out.values.sortedWith(compareBy({ it.packageName != PLAY_STORE }, { it.label.lowercase() }))
    }

    fun isInstalled(context: Context, pkg: String): Boolean = try {
        context.packageManager.getPackageInfo(pkg, 0); true
    } catch (_: PackageManager.NameNotFoundException) { false }

    fun launchIntent(context: Context, pkg: String): Intent? {
        val pm = context.packageManager
        return pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)
    }

    fun launch(context: Context, pkg: String): Boolean {
        val intent = launchIntent(context, pkg) ?: return false.also {
            Toast.makeText(context, "Esta app no se puede abrir", Toast.LENGTH_SHORT).show()
        }
        return start(context, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Start an activity, showing a short message instead of crashing when nothing can open it. */
    fun start(context: Context, intent: Intent, failMessage: String = "No se pudo abrir"): Boolean = try {
        context.startActivity(intent); true
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, failMessage, Toast.LENGTH_SHORT).show(); false
    } catch (_: SecurityException) {
        Toast.makeText(context, failMessage, Toast.LENGTH_SHORT).show(); false
    }

    fun canStart(context: Context, intent: Intent): Boolean =
        intent.resolveActivity(context.packageManager) != null

    /** The wide banner for TV apps, else the square icon. */
    fun image(context: Context, app: AppInfo): Pair<Drawable?, Boolean> {
        val pm = context.packageManager
        return try {
            val banner = if (app.tv) pm.getActivityBanner(app.component) ?: pm.getApplicationBanner(app.packageName) else null
            if (banner != null) banner to true else pm.getActivityIcon(app.component) to false
        } catch (_: Exception) {
            null to false
        }
    }

    fun openAppInfo(context: Context, pkg: String) {
        start(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun uninstall(context: Context, pkg: String) {
        @Suppress("DEPRECATION")
        start(context, Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Play Store (or another store) at an app's page. */
    fun openStorePage(context: Context, pkg: String) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (canStart(context, market)) start(context, market)
        else start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            "No hay tienda de apps instalada")
    }
}
