package com.codexserver.mobile

import android.webkit.WebView
import androidx.compose.runtime.*
import org.json.JSONObject

/** A reader keeps its DOM and committed frame while its lazy row is off screen.
 * Only idle readers count toward the bound; visible readers are never evicted. */
internal class MarkdownReaderStore(private val maxIdle: Int = 6) {
    val progressText = MarkdownParseCache()
    private val idle = LinkedHashMap<String, MarkdownReaderSession>()
    private val active = mutableSetOf<MarkdownReaderSession>()
    private var closed = false

    fun acquire(key: String, create: () -> MarkdownReaderSession): MarkdownReaderSession {
        check(!closed)
        return (idle.remove(key) ?: create()).also { active += it }
    }

    fun release(key: String, reader: MarkdownReaderSession) {
        active -= reader
        reader.onEvent = null
        reader.navigate = null
        reader.horizontal = false
        reader.view?.parent?.requestDisallowInterceptTouchEvent(false)
        reader.view?.onPause()
        if (closed) { reader.destroy(); return }
        idle.put(key, reader)?.takeIf { it !== reader }?.destroy()
        while (idle.size > maxIdle) {
            val oldest = idle.entries.first()
            idle.remove(oldest.key)
            oldest.value.destroy()
        }
    }

    fun close() {
        closed = true
        (idle.values + active).forEach { it.destroy() }
        progressText.clear()
        idle.clear()
        active.clear()
    }
}

internal class MarkdownReaderSession(initialHeight: Float, initialScrollable: Boolean) {
    var height by mutableFloatStateOf(initialHeight)
    var scrollable by mutableStateOf(initialScrollable)
    var ready by mutableStateOf(false)
    var contentVisible by mutableStateOf(false)
    var horizontal = false
    var deliveredSource = ""
    var deliveredOptions = ""
    var frameKey: String? = null
    var restoreScrollY = 0
    var view: WebView? = null
    var destroyed = false
        private set
    var onEvent: ((JSONObject) -> Unit)? = null
    var navigate: ((Float, Float, Float) -> (() -> Unit)?)? = null

    fun destroy() {
        if (destroyed) return
        destroyed = true
        onEvent = null
        navigate = null
        view?.apply {
            removeJavascriptInterface("MarkdownHost")
            stopLoading()
            destroy()
        }
        view = null
    }
}

internal val LocalMarkdownReaderStore = staticCompositionLocalOf<MarkdownReaderStore?> { null }
