package org.smartiscan.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.math.max

/** Decodes wallpapers to the size a view needs (ImageDecoder, software bitmaps), off the main thread, with a small cache. */
object Images {
    private val main = Handler(Looper.getMainLooper())
    private val pool = Executors.newFixedThreadPool(3)
    private val cache = object : LruCache<String, Bitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun decode(ctx: Context, uri: String, w: Int, h: Int): Bitmap? {
        val key = "$uri@${w}x$h"
        cache.get(key)?.let { return it }
        val bytes = try {
            Store.open(ctx, uri)?.use { it.readBytes() }
        } catch (e: Exception) {
            null
        } ?: return null
        val bmp = decodeBytes(bytes, w, h) ?: return null
        cache.put(key, bmp)
        return bmp
    }

    fun decodeBytes(bytes: ByteArray, w: Int, h: Int): Bitmap? = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            sample(d, info.size.width, info.size.height, w, h)
        }
    } catch (e: Exception) {
        null
    }

    /** Shrinks so the picture still covers w x h (centerCrop). */
    fun sample(d: ImageDecoder, iw: Int, ih: Int, w: Int, h: Int) {
        val s = max(w.toFloat() / iw, h.toFloat() / ih)
        if (s < 1f) d.setTargetSize(max(1, (iw * s).toInt()), max(1, (ih * s).toInt()))
    }

    /** Loads [uri] into [view] (sized for [w] x [h]); a view reused for another uri meanwhile is left alone. */
    fun load(ctx: Context, view: ImageView, uri: String?, w: Int, h: Int, done: ((Bitmap) -> Unit)? = null) {
        view.tag = uri
        if (uri == null) {
            view.setImageDrawable(null)
            return
        }
        cache.get("$uri@${w}x$h")?.let {
            view.setImageBitmap(it)
            done?.invoke(it)
            return
        }
        view.setImageDrawable(null)
        pool.execute {
            val b = decode(ctx, uri, w, h) ?: return@execute
            main.post {
                if (view.tag == uri) {
                    view.setImageBitmap(b)
                    done?.invoke(b)
                }
            }
        }
    }

    fun async(block: () -> Unit) = pool.execute(block)

    /** A11 BitmapGaussianBlur.getWallpaperBlurTheme: mean of 0.21R+0.72G+0.07B below 256*0.75 is dark. */
    fun isDark(b: Bitmap): Boolean {
        val s = Bitmap.createScaledBitmap(b, 24, 48, true)
        var sum = 0.0
        val px = IntArray(24 * 48)
        s.getPixels(px, 0, 24, 0, 0, 24, 48)
        for (p in px) sum += 0.21 * ((p shr 16) and 255) + 0.72 * ((p shr 8) and 255) + 0.07 * (p and 255)
        if (s !== b) s.recycle()
        return sum / px.size < 256 * 0.75
    }
}
