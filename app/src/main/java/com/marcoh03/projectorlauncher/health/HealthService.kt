package com.marcoh03.projectorlauncher.health

import android.app.Activity
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.marcoh03.projectorlauncher.R
import com.marcoh03.projectorlauncher.cinema.CinemaActivity
import com.marcoh03.projectorlauncher.data.Prefs
import com.marcoh03.projectorlauncher.inputs.HdmiActivity
import com.marcoh03.projectorlauncher.player.PlayerActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Watches the projector while it is on: every 30 s (10 s when something is wrong) it reads temperature,
 * memory and storage, keeps them in [HealthLog] and puts a notice on screen before they cause a
 * shutdown. After an unexpected restart it says what most likely caused it.
 * Light on purpose: a few small files read twice a minute, nothing kept in memory but the last half hour.
 */
class HealthService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recent = ArrayDeque<Sample>()
    private val alerted = HashMap<Cause, Pair<Level, Long>>()
    private val labels = HashMap<String, String>()
    @Volatile private var ownScreen: String? = null
    private var lastForeground: String? = null

    private val shutdown = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = Reboots.markCleanShutdown(context)
    }

    private val screens = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) {
            ownScreen = when (activity) {
                is PlayerActivity -> "reproductor del launcher"
                is CinemaActivity -> "Home Cinema"
                is HdmiActivity -> "HDMI"
                else -> "launcher"
            }
        }
        override fun onActivityPaused(activity: Activity) { ownScreen = null }
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
        override fun onActivityStarted(activity: Activity) {}
        override fun onActivityStopped(activity: Activity) {}
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
        override fun onActivityDestroyed(activity: Activity) {}
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startInForeground()
        // ACTION_SHUTDOWN is a protected broadcast: only the system can send it.
        ContextCompat.registerReceiver(this, shutdown, IntentFilter(Intent.ACTION_SHUTDOWN), ContextCompat.RECEIVER_EXPORTED)
        application.registerActivityLifecycleCallbacks(screens)
        scope.launch {
            // Android writes its crash records while booting: give it time before reading them.
            delay(45_000)
            val report = runCatching { Reboots.checkBoot(this@HealthService) }.getOrNull()
            if (report != null && report.inUse) {
                Banner.show(this@HealthService, Level.WARN, "El proyector se reinició solo", report.cause + ". " + report.details.take(220))
            }
        }
        scope.launch { watch() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        scope.cancel()
        runCatching { unregisterReceiver(shutdown) }
        application.unregisterActivityLifecycleCallbacks(screens)
        super.onDestroy()
    }

    private suspend fun watch() {
        while (scope.isActive) {
            val s = runCatching { Sensors.sample(this, Reboots.bootId(this), topApp()) }.getOrNull()
            var worst = Level.OK
            if (s != null) {
                HealthLog.append(this, s)
                val risks = Risks.assess(s, recent.toList())
                recent.addLast(s)
                while (recent.size > 200) recent.removeFirst()
                worst = Risks.worst(risks)
                if (s.interactive) alert(risks)
            }
            delay(if (worst >= Level.WARN) 10_000 else 30_000)
        }
    }

    /** A notice when a risk reaches WARN, again if it gets worse, and as a reminder every 5–15 minutes. */
    private fun alert(risks: List<Risk>) {
        val now = System.currentTimeMillis()
        Cause.entries.filter { c -> risks.none { it.cause == c } }.forEach { alerted.remove(it) }
        for (r in risks) {
            if (r.level < Level.WARN) continue
            val prev = alerted[r.cause]
            val repeatMs = if (r.level == Level.DANGER) 5 * 60_000L else 15 * 60_000L
            if (prev == null || r.level > prev.first || now - prev.second > repeatMs) {
                alerted[r.cause] = r.level to now
                Banner.show(this, r.level, r.title, r.advice)
            }
        }
    }

    /** The app on screen: from usage access if granted, else only the launcher's own screens. */
    private fun topApp(): String? {
        ownScreen?.let { return it }
        Sensors.foregroundPackage(this)?.let { lastForeground = it }
        val pkg = lastForeground ?: return null
        if (pkg == packageName) return null
        return labels.getOrPut(pkg) {
            runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
        }
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Vigilancia del proyector", NotificationManager.IMPORTANCE_MIN))
        }
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_logo)
            .setContentTitle("Vigilando la temperatura y la memoria")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 7, n, type)
    }

    companion object {
        private const val CHANNEL = "health"

        fun start(context: Context) {
            if (!Prefs.get(context).healthMonitor) return
            runCatching { ContextCompat.startForegroundService(context, Intent(context, HealthService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, HealthService::class.java))
        }
    }
}

/** Starts the watch when the projector is switched on, even before the launcher is shown. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) HealthService.start(context)
    }
}
