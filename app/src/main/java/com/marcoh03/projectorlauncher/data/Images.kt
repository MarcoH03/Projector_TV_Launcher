package com.marcoh03.projectorlauncher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Small in-memory cache for app banners, posters and thumbnails. */
object Images {
    private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    data class AppImage(val bitmap: ImageBitmap, val banner: Boolean)
    private val appCache = LruCache<String, AppImage>(300)

    fun appImage(context: Context, app: AppInfo): AppImage? {
        appCache.get(app.packageName)?.let { return it }
        val (drawable, banner) = Apps.image(context, app)
        drawable ?: return null
        val w = if (banner) 320 else 160
        val h = if (banner) 180 else 160
        val bmp = try { drawable.toBitmap(w, h) } catch (_: Exception) { return null }
        return AppImage(bmp.asImageBitmap(), banner).also { appCache.put(app.packageName, it) }
    }

    fun forgetApps() = appCache.evictAll()

    /** Download a picture from the internet (TMDB posters…), shrunk to about [maxWidth] pixels wide. */
    fun remote(url: String, maxWidth: Int = 480): ImageBitmap? {
        cache.get(url)?.let { return it }
        return try {
            val bytes = (URL(url).openConnection() as HttpURLConnection).run {
                connectTimeout = 5000; readTimeout = 10000
                try { inputStream.use { it.readBytes() } } finally { disconnect() }
            }
            decode(bytes, maxWidth)?.also { cache.put(url, it) }
        } catch (_: Exception) { null }
    }

    /** A picture from a USB drive. */
    fun local(file: File, maxWidth: Int): ImageBitmap? {
        val key = "${file.path}:$maxWidth"
        cache.get(key)?.let { return it }
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val opts = BitmapFactory.Options().apply { inSampleSize = sample(bounds.outWidth, maxWidth); inPreferredConfig = Bitmap.Config.RGB_565 }
            BitmapFactory.decodeFile(file.path, opts)?.asImageBitmap()?.also { cache.put(key, it) }
        } catch (_: Throwable) { null }
    }

    private fun decode(bytes: ByteArray, maxWidth: Int): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val opts = BitmapFactory.Options().apply { inSampleSize = sample(bounds.outWidth, maxWidth) }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
    }

    private fun sample(width: Int, maxWidth: Int): Int {
        var s = 1
        while (width / (s * 2) >= maxWidth) s *= 2
        return s
    }
}

@Composable
fun rememberAppImage(app: AppInfo): State<Images.AppImage?> {
    val context = LocalContext.current
    return produceState<Images.AppImage?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) { Images.appImage(context, app) }
    }
}

@Composable
fun rememberRemoteImage(url: String?, maxWidth: Int = 480): State<ImageBitmap?> =
    produceState<ImageBitmap?>(null, url) {
        value = if (url == null) null else withContext(Dispatchers.IO) { Images.remote(url, maxWidth) }
    }

@Composable
fun rememberLocalImage(file: File, maxWidth: Int): State<ImageBitmap?> =
    produceState<ImageBitmap?>(null, file.path, maxWidth) {
        value = withContext(Dispatchers.IO) { Images.local(file, maxWidth) }
    }
