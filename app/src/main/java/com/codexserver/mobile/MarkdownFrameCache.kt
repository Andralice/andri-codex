package com.codexserver.mobile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.webkit.WebView
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

internal data class MarkdownFrame(val bitmap: Bitmap, val height: Float, val scrollable: Boolean, val scrollY: Int)

/** Cache pixels from the SAME renderer, never an alternate Markdown implementation.
 * Compressed bytes outlive a chat's WebViews, without retaining a View/Activity. */
internal object MarkdownFrameCache {
    private data class Encoded(val bytes: ByteArray, val height: Float, val scrollable: Boolean, val scrollY: Int)
    private val frames = LinkedHashMap<String, Encoded>(16, .75f, true)
    private val worker = Executors.newSingleThreadExecutor { task -> Thread(task, "markdown-frame-cache").apply { isDaemon = true } }
    private val encoding = AtomicBoolean(false)
    private var bytes = 0
    private var generation = 0
    private const val MAX_BYTES = 24 * 1024 * 1024
    private const val MAX_ENTRIES = 128
    internal const val MAX_PIXELS = 2_000_000

    fun key(scope: String, source: String, options: String, width: Int): String =
        MessageDigest.getInstance("SHA-256").digest("$scope\u0000$width\u0000$options\u0000$source".toByteArray())
            .joinToString("") { "%02x".format(it) }

    @Synchronized
    fun get(key: String): MarkdownFrame? {
        val entry = frames[key] ?: return null
        val bitmap = try { BitmapFactory.decodeByteArray(entry.bytes, 0, entry.bytes.size) }
            catch (_: OutOfMemoryError) { null } ?: return null
        return MarkdownFrame(bitmap, entry.height, entry.scrollable, entry.scrollY)
    }

    fun capture(key: String, view: WebView, height: Float, scrollable: Boolean) {
        if (view.width <= 0 || view.height <= 0 || !encoding.compareAndSet(false, true)) return
        val epoch = synchronized(this) { generation }
        val scrollY = view.scrollY
        val scale = minOf(1.0, 720.0 / view.width, sqrt(MAX_PIXELS.toDouble() / view.width / view.height)).toFloat()
        var allocated: Bitmap? = null
        val bitmap = try {
            Bitmap.createBitmap(maxOf(1, (view.width * scale).toInt()), maxOf(1, (view.height * scale).toInt()), Bitmap.Config.ARGB_8888).also { image ->
                allocated = image
                val canvas = Canvas(image)
                canvas.scale(scale, scale)
                view.draw(canvas)
                // Some WebView providers omit a detached view's display list. Ask
                // that same provider for its document picture as a fallback.
                if (!hasPixels(image)) {
                    @Suppress("DEPRECATION") val picture = view.capturePicture()
                    if (picture.width > 0 && picture.height > 0) {
                        canvas.translate(0f, -scrollY.toFloat())
                        canvas.scale(view.width.toFloat() / picture.width, view.width.toFloat() / picture.width)
                        picture.draw(canvas)
                    }
                }
            }
        } catch (_: RuntimeException) { allocated?.recycle(); encoding.set(false); return }
          catch (_: OutOfMemoryError) { allocated?.recycle(); encoding.set(false); return }
        if (!hasPixels(bitmap)) { bitmap.recycle(); encoding.set(false); return }
        worker.execute {
            try {
                val output = ByteArrayOutputStream()
                if (bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    val entry = Encoded(output.toByteArray(), height, scrollable, scrollY)
                    synchronized(this) {
                        if (epoch == generation && entry.bytes.size <= MAX_BYTES) {
                            frames.put(key, entry)?.let { bytes -= it.bytes.size }
                            bytes += entry.bytes.size
                            while (bytes > MAX_BYTES || frames.size > MAX_ENTRIES) {
                                val oldest = frames.entries.first()
                                bytes -= oldest.value.bytes.size
                                frames.remove(oldest.key)
                            }
                        }
                    }
                }
            } catch (_: RuntimeException) { /* A cache failure must not fail the reader. */ }
              catch (_: OutOfMemoryError) { /* Keep the live DOM; skip this optional frame. */ }
            finally { bitmap.recycle(); encoding.set(false) }
        }
    }

    private fun hasPixels(bitmap: Bitmap): Boolean {
        val row = IntArray(bitmap.width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, row.size, 0, y, row.size, 1)
            if (row.any { it ushr 24 != 0 }) return true
        }
        return false
    }

    @Synchronized fun clear() { frames.clear(); bytes = 0; generation++ }
    @Synchronized internal fun size(): Int = frames.size
}
