package com.marcoh03.projectorlauncher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Small in-memory caches for app banners, posters and thumbnails. The projector runs Android Go
 * with a 128 MB limit per app, so pictures are kept small and in 16-bit colour where possible.
 */
object Images {
    private val cache = object : LruCache<String, ImageBitmap>(14 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 2
    }

    /** [color]: the icon's average colour, used for the tile's background. */
    data class AppImage(val bitmap: ImageBitmap, val banner: Boolean, val color: Color)
    private val appCache = object : LruCache<String, AppImage>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: AppImage) = value.bitmap.width * value.bitmap.height * if (value.banner) 2 else 4
    }

    fun appImage(context: Context, app: AppInfo): AppImage? {
        appCache.get(app.packageName)?.let { return it }
        val (drawable, banner) = Apps.image(context, app)
        drawable ?: return null
        val bmp = try {
            if (banner) drawable.toBitmap(240, 135, Bitmap.Config.RGB_565) else drawable.toBitmap(96, 96)
        } catch (_: Exception) { return null }
        val color = runCatching {
            val px = Bitmap.createScaledBitmap(bmp, 1, 1, true).getPixel(0, 0)
            Color(px).copy(alpha = 1f)
        }.getOrDefault(Color(0xFF3A3F48))
        return AppImage(bmp.asImageBitmap(), banner, color).also { appCache.put(app.packageName, it) }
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
        val opts = BitmapFactory.Options().apply { inSampleSize = sample(bounds.outWidth, maxWidth); inPreferredConfig = Bitmap.Config.RGB_565 }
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
