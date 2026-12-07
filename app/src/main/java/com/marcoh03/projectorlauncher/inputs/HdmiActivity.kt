package com.marcoh03.projectorlauncher.inputs

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.tv.TvContract
import android.media.tv.TvInputManager
import android.media.tv.TvView
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.marcoh03.projectorlauncher.data.Apps
import com.marcoh03.projectorlauncher.ui.hideSystemBars

/**
 * Shows an HDMI input full screen inside the launcher, so Back always returns here.
 * Keys the launcher doesn't use go to the input, so with HDMI-CEC the remote also controls
 * the connected device. If the projector won't let the launcher show the input, the system's
 * TV app is asked to show it instead.
 */
class HdmiActivity : ComponentActivity() {
    private lateinit var tvView: TvView
    private lateinit var status: TextView
    private var inputId = ""
    private var label = ""
    private var handedOver = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()
        inputId = intent.getStringExtra(EXTRA_INPUT).orEmpty()
        label = intent.getStringExtra(EXTRA_LABEL) ?: "HDMI"

        tvView = TvView(this)
        status = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 28f
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            text = "Conectando con $label…"
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(tvView, FrameLayout.LayoutParams(-1, -1))
            addView(status, FrameLayout.LayoutParams(-1, -1))
        })

        tvView.setCallback(object : TvView.TvInputCallback() {
            override fun onConnectionFailed(inputId: String) = handOver()
            override fun onDisconnected(inputId: String) = handOver()
            override fun onVideoAvailable(inputId: String) { status.visibility = View.GONE }
            override fun onVideoUnavailable(inputId: String, reason: Int) {
                status.visibility = View.VISIBLE
                status.text = when (reason) {
                    TvInputManager.VIDEO_UNAVAILABLE_REASON_TUNING -> "Conectando con $label…"
                    TvInputManager.VIDEO_UNAVAILABLE_REASON_BUFFERING -> "Cargando…"
                    else -> "Sin señal en $label\n\nComprueba que el dispositivo esté encendido y el cable bien conectado.\nPulsa Atrás para volver."
                }
            }
        })
        tvView.isFocusable = true
        tvView.requestFocus()
        if (inputId.isEmpty()) { finish(); return }
        try {
            tvView.tune(inputId, TvContract.buildChannelUriForPassthroughInput(inputId))
        } catch (_: Exception) {
            handOver()
        }
    }

    /** This projector doesn't let other apps show its inputs: let the system's TV app do it. */
    private fun handOver() {
        if (handedOver || isFinishing) return
        handedOver = true
        Apps.start(this, Inputs.systemIntent(inputId), "No se pudo abrir $label")
        finish()
    }

    @SuppressLint("RestrictedApi") // lint false positive on ComponentActivity.dispatchKeyEvent
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Back always returns to the launcher (the input must not swallow it).
        if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (event.action == KeyEvent.ACTION_UP) finish()
            return true
        }
        // Everything else (arrows, OK, play…) goes to the input, and over HDMI-CEC to the device.
        return super.dispatchKeyEvent(event)
    }

    override fun onStop() {
        super.onStop()
        // Leaving the screen: stop showing the input so it doesn't keep playing behind the launcher.
        tvView.reset()
        if (!isChangingConfigurations) finish()
    }

    companion object {
        private const val EXTRA_INPUT = "input"
        private const val EXTRA_LABEL = "label"
        fun intent(context: Context, inputId: String, label: String) =
            Intent(context, HdmiActivity::class.java).putExtra(EXTRA_INPUT, inputId).putExtra(EXTRA_LABEL, label)
    }
}
