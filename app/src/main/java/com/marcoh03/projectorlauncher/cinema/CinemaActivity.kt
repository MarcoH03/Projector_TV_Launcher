package com.marcoh03.projectorlauncher.cinema

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.marcoh03.projectorlauncher.BuildConfig
import com.marcoh03.projectorlauncher.player.DeviceCaps
import com.marcoh03.projectorlauncher.player.PlayerActivity
import com.marcoh03.projectorlauncher.ui.hideSystemBars
import org.json.JSONObject

/**
 * Home Cinema's own web app, full screen. Until the page says it can be used with a remote
 * (see docs/HOME_CINEMA_INTEGRATION.md), the arrows move a mouse pointer and OK clicks.
 * The page can talk to the launcher through `window.HomeCinemaTV`.
 */
class CinemaActivity : ComponentActivity() {
    private lateinit var web: WebView
    private lateinit var cursor: CursorView
    private lateinit var root: FrameLayout
    private lateinit var errorView: TextView
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var server = ""
    private var pageSaysDpad = false
    private var showingError = false

    private val nativePlayer = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data ?: return@registerForActivityResult
        // Tell the page the native player closed, so it can refresh progress bars.
        val detail = JSONObject()
            .put("fileId", data.getStringExtra(PlayerActivity.RESULT_FILE_ID))
            .put("position", data.getDoubleExtra(PlayerActivity.RESULT_POSITION, 0.0))
            .put("duration", data.getDoubleExtra(PlayerActivity.RESULT_DURATION, 0.0))
        web.evaluateJavascript("window.dispatchEvent(new CustomEvent('homecinematv:playerclosed',{detail:$detail}))", null)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()
        server = intent.getStringExtra(EXTRA_SERVER) ?: run { finish(); return }

        web = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#141414"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.userAgentString = settings.userAgentString + " " + CinemaApi.USER_AGENT
            isFocusable = true
            isFocusableInTouchMode = true
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    pageSaysDpad = false
                    updateCursor()
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) showError("No se pudo conectar con Home Cinema en\n$server\n\n¿Está el portátil encendido, con el servidor abierto y en la misma Wi-Fi?\n\nOK: reintentar · Atrás: volver")
                }
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    // Links to other sites (TMDB, IMDb…) aren't followed: there's no browser bar to come back.
                    return !request.url.toString().startsWith(server)
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    fullscreenView = view
                    fullscreenCallback = callback
                    root.addView(view, FrameLayout.LayoutParams(-1, -1))
                    cursor.bringToFront()
                }
                override fun onHideCustomView() = exitFullscreen()
            }
            addJavascriptInterface(Bridge(), "HomeCinemaTV")
        }
        cursor = CursorView(this, web)
        errorView = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 22f
            gravity = Gravity.CENTER
            setPadding(80, 40, 80, 40)
            setBackgroundColor(Color.parseColor("#141414"))
            visibility = View.GONE
        }
        root = FrameLayout(this).apply {
            addView(web, FrameLayout.LayoutParams(-1, -1))
            addView(cursor, FrameLayout.LayoutParams(-1, -1))
            addView(errorView, FrameLayout.LayoutParams(-1, -1))
        }
        setContentView(root)
        web.requestFocus()
        web.loadUrl(server)
    }

    private fun updateCursor() {
        cursor.visibility = if (pageSaysDpad || showingError) View.GONE else View.VISIBLE
    }

    private fun showError(text: String) {
        showingError = true
        errorView.text = text
        errorView.visibility = View.VISIBLE
        updateCursor()
    }

    private fun exitFullscreen() {
        fullscreenView?.let { (it.parent as? ViewGroup)?.removeView(it) }
        fullscreenView = null
        fullscreenCallback?.onCustomViewHidden()
        fullscreenCallback = null
    }

    @SuppressLint("RestrictedApi") // lint false positive on ComponentActivity.dispatchKeyEvent
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val ok = event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER
        if (showingError) {
            if (ok && event.action == KeyEvent.ACTION_UP) {
                showingError = false
                errorView.visibility = View.GONE
                updateCursor()
                web.reload()
            }
            if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) finish()
            return ok || event.keyCode == KeyEvent.KEYCODE_BACK || super.dispatchKeyEvent(event)
        }
        // Menu switches between pointer and arrows by hand.
        if (event.keyCode == KeyEvent.KEYCODE_MENU) {
            if (event.action == KeyEvent.ACTION_UP) { pageSaysDpad = !pageSaysDpad; updateCursor() }
            return true
        }
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) goBack()
            return true
        }
        if (cursor.visibility == View.VISIBLE && cursor.onKey(event)) return true
        return super.dispatchKeyEvent(event)
    }

    /** Back: leave full screen, then let the page go back (it closes its player and dialogs), then exit. */
    private fun goBack() {
        if (fullscreenView != null) { exitFullscreen(); return }
        if (pageSaysDpad) {
            // A remote-ready page decides itself; it calls HomeCinemaTV.exit() when it's on its first screen.
            web.evaluateJavascript(
                "(function(){var e=new Event('homecinematv:back',{cancelable:true});return window.dispatchEvent(e)?'unhandled':'handled'})()",
            ) { r -> if (r.contains("unhandled")) { if (web.canGoBack()) web.goBack() else finish() } }
            return
        }
        if (web.canGoBack()) web.goBack() else finish()
    }

    override fun onPause() {
        super.onPause()
        web.onPause()
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
    }

    override fun onDestroy() {
        if (::web.isInitialized) { web.removeJavascriptInterface("HomeCinemaTV"); web.destroy() }
        super.onDestroy()
    }

    /** `window.HomeCinemaTV` in the page. Called on a background thread. */
    private inner class Bridge {
        /** What the launcher and the projector can do (JSON). */
        @JavascriptInterface
        fun info(): String = JSONObject()
            .put("launcher", "projector-launcher")
            .put("version", BuildConfig.VERSION_NAME)
            .put("bridge", 1)
            .put("nativePlayer", true)
            .put("device", JSONObject().put("manufacturer", Build.MANUFACTURER).put("model", Build.MODEL).put("android", Build.VERSION.RELEASE).put("sdk", Build.VERSION.SDK_INT))
            .put("caps", DeviceCaps.get(this@CinemaActivity).toJson())
            .toString()

        /** 'dpad': the page handles the arrows itself (the pointer hides). 'pointer': show the pointer. */
        @JavascriptInterface
        fun setNavigation(mode: String) = runOnUiThread {
            pageSaysDpad = mode == "dpad"
            updateCursor()
        }

        /**
         * Play with the projector's own player instead of the browser's:
         * {"fileId": "...", "start": 123.4, "audioIndex": 1, "subtitleId": "x0"} (only fileId is required).
         * When it closes, the page receives a 'homecinematv:playerclosed' event.
         */
        @JavascriptInterface
        fun play(json: String) = runOnUiThread {
            val o = runCatching { JSONObject(json) }.getOrNull() ?: return@runOnUiThread
            nativePlayer.launch(PlayerActivity.cinema(
                this@CinemaActivity, server, o.getString("fileId"), o.optDouble("start", 0.0).let { if (it.isNaN()) 0.0 else it },
                o.optInt("audioIndex", -1).takeIf { it >= 0 && o.has("audioIndex") && !o.isNull("audioIndex") },
                o.optString("subtitleId").takeIf { o.has("subtitleId") && !o.isNull("subtitleId") && it.isNotEmpty() },
            ))
        }

        /** Leave Home Cinema and return to the launcher. */
        @JavascriptInterface
        fun exit() = runOnUiThread { finish() }
    }

    companion object {
        private const val EXTRA_SERVER = "server"
        fun intent(context: Context, server: String) = Intent(context, CinemaActivity::class.java).putExtra(EXTRA_SERVER, server)
    }
}
