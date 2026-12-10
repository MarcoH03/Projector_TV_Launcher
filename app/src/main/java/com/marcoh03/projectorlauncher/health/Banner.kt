package com.marcoh03.projectorlauncher.health

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.res.ResourcesCompat
import com.marcoh03.projectorlauncher.R

/**
 * A notice in the top-right corner, over whatever is playing, like the notifications of Apple TV.
 * It needs "display over other apps" (granted once with adb on this projector); without it a
 * plain Android toast is shown instead.
 */
object Banner {
    private val main = Handler(Looper.getMainLooper())
    /** The notice on screen (attached to the application context, removed when it hides). */
    @SuppressLint("StaticFieldLeak")
    private var current: View? = null

    fun canOverlay(context: Context) = Settings.canDrawOverlays(context)

    fun show(context: Context, level: Level, title: String, body: String) {
        main.post {
            val app = context.applicationContext
            if (!canOverlay(app) || !runCatching { showOverlay(app, level, title, body) }.isSuccess) {
                Toast.makeText(app, "$title\n$body", Toast.LENGTH_LONG).show()
            }
        }
    }

    @SuppressLint("SetTextI18n")
    private fun showOverlay(context: Context, level: Level, title: String, body: String) {
        val wm = context.getSystemService(WindowManager::class.java)
        current?.let { old -> runCatching { wm.removeView(old) } }
        fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()
        val accent = when (level) {
            Level.DANGER -> Color.rgb(0xFF, 0x5A, 0x4F)
            Level.WARN -> Color.rgb(0xFF, 0xC1, 0x5E)
            else -> Color.rgb(0x4F, 0x9D, 0xFF)
        }
        val semibold = ResourcesCompat.getFont(context, R.font.inter_semibold)
        val regular = ResourcesCompat.getFont(context, R.font.inter_regular)

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(18), dp(16), dp(22), dp(18))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.argb(0xEE, 0x1C, 0x1D, 0x22))
                setStroke(dp(1), Color.argb(0x33, 0xFF, 0xFF, 0xFF))
            }
            elevation = dp(12).toFloat()
        }
        val badge = TextView(context).apply {
            text = "!"
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(0x0B, 0x0C, 0x10))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = semibold
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(accent) }
        }
        card.addView(badge, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(16); topMargin = dp(2) })
        val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(context).apply {
            text = title
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = semibold
        })
        texts.addView(TextView(context).apply {
            text = body
            setTextColor(Color.argb(0xD0, 0xF5, 0xF5, 0xF7))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setLineSpacing(dp(2).toFloat(), 1f)
            typeface = regular
            maxLines = 5
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
        card.addView(texts)

        val params = WindowManager.LayoutParams(
            dp(470), WindowManager.LayoutParams.WRAP_CONTENT,
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            // Never takes the remote's keys away from the film.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(48); y = dp(32)
        }
        card.alpha = 0f
        card.translationX = dp(40).toFloat()
        wm.addView(card, params)
        current = card
        card.animate().alpha(1f).translationX(0f).setDuration(350).start()
        val visibleMs = if (level == Level.DANGER) 30_000L else 15_000L
        main.postDelayed({
            card.animate().alpha(0f).translationX(dp(40).toFloat()).setDuration(400).withEndAction {
                runCatching { wm.removeView(card) }
                if (current === card) current = null
            }.start()
        }, visibleMs)
    }
}
