package com.marcoh03.projectorlauncher.inputs

import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.os.Handler
import android.os.Looper
import com.marcoh03.projectorlauncher.data.AppInfo
import com.marcoh03.projectorlauncher.data.Apps
import com.marcoh03.projectorlauncher.data.Prefs

/** A video source the projector can show: HDMI 1, HDMI 2, AV… (or a device on one of them, via HDMI-CEC). */
data class SourceInput(
    val id: String,
    val label: String,
    val type: Int,
    /** TvInputManager.INPUT_STATE_* (null if this Android can't tell). */
    val state: Int?,
    /** A device seen through HDMI-CEC (e.g. "PlayStation 5") on the HDMI port with this id. */
    val parentId: String?,
) {
    val connected get() = state == null || state == TvInputManager.INPUT_STATE_CONNECTED
    val typeName get() = when (type) {
        TvInputInfo.TYPE_HDMI -> "HDMI"
        TvInputInfo.TYPE_COMPOSITE -> "AV"
        TvInputInfo.TYPE_COMPONENT -> "Componentes"
        TvInputInfo.TYPE_VGA -> "VGA"
        TvInputInfo.TYPE_DVI -> "DVI"
        TvInputInfo.TYPE_SVIDEO -> "S-Video"
        TvInputInfo.TYPE_SCART -> "SCART"
        TvInputInfo.TYPE_DISPLAY_PORT -> "DisplayPort"
        TvInputInfo.TYPE_TUNER -> "Antena"
        else -> "Entrada"
    }
}

object Inputs {
    fun manager(context: Context): TvInputManager? =
        try { context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager } catch (_: Exception) { null }

    /** HDMI and other physical inputs the system knows about. Empty on projectors that hide them. */
    fun list(context: Context): List<SourceInput> {
        val tim = manager(context) ?: return emptyList()
        val list = try { tim.tvInputList } catch (_: Exception) { return emptyList() }
        return list.filter { it.isPassthroughInput }.map { info ->
            val label = (info.loadCustomLabel(context) ?: info.loadLabel(context))?.toString()?.trim().orEmpty()
            SourceInput(
                id = info.id,
                label = label.ifEmpty { "HDMI" },
                type = info.type,
                state = try { tim.getInputState(info.id) } catch (_: Exception) { null },
                parentId = info.parentId,
            )
        }.sortedWith(compareBy({ it.parentId != null }, { it.label }))
    }

    /** Intent that makes the system's TV app show an input. */
    fun systemIntent(inputId: String): Intent =
        Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(inputId)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun open(context: Context, input: SourceInput, inLauncher: Boolean = Prefs.get(context).hdmiInLauncher) {
        if (inLauncher) {
            context.startActivity(HdmiActivity.intent(context, input.id, input.label).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            Apps.start(context, systemIntent(input.id), "El sistema no pudo abrir ${input.label}")
        }
    }

    // Package names of source pickers and live TV apps seen on Android projectors and TVs.
    private val knownSourceApps = listOf(
        "com.softwinner.awsource", "com.softwinner.awlivetv",
        "com.android.tv", "com.google.android.tv", "com.droidlogic.tvsource", "com.droidlogic.tvinput",
        "com.softwinner.tvdsource", "com.softwinner.tv", "com.mediatek.wwtv.tvcenter", "com.mstar.tv.tvplayer.ui",
        "com.hisilicon.tvui", "com.amlogic.tvsource", "com.android.tv.settings.input",
    )
    private val keywords = listOf("source", "hdmi", "tvinput", "inputs", "signal", "fuente", "entrada", "livetv", "tvplayer", "tvcenter")

    /** Installed apps that look like the projector's own source picker. */
    fun sourceApps(context: Context, apps: List<AppInfo>): List<AppInfo> {
        val chosen = Prefs.get(context).sourceApp
        return apps.filter { a ->
            a.packageName == chosen || a.packageName in knownSourceApps ||
                keywords.any { k -> a.packageName.lowercase().contains(k) || a.label.lowercase().contains(k) }
        }.sortedBy { if (it.packageName == chosen) 0 else knownSourceApps.indexOf(it.packageName).let { i -> if (i < 0) 99 else i + 1 } }
    }

    /** Calls [onChange] when a cable is plugged into or pulled from an input. Returns a function that stops it. */
    fun watch(context: Context, onChange: (inputId: String, state: Int) -> Unit): () -> Unit {
        val tim = manager(context) ?: return {}
        val cb = object : TvInputManager.TvInputCallback() {
            override fun onInputStateChanged(inputId: String, state: Int) = onChange(inputId, state)
            override fun onInputAdded(inputId: String) = onChange(inputId, -1)
            override fun onInputRemoved(inputId: String) = onChange(inputId, -1)
        }
        return try {
            tim.registerCallback(cb, Handler(Looper.getMainLooper()))
            val stop: () -> Unit = { tim.unregisterCallback(cb) }
            stop
        } catch (_: Exception) { {} }
    }
}
