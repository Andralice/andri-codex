package com.codexserver.mobile

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.Image
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import java.util.concurrent.Semaphore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val MAX_READER_HEIGHT_DP = 12_000
private val markdownImageRequests = Semaphore(3)
internal val LocalMarkdownLayoutCorrection = staticCompositionLocalOf<(Float) -> Unit> { {} }
internal val LocalMarkdownFollowBottom = staticCompositionLocalOf { false }
internal val LocalMarkdownOnAnchorNavigation = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
internal fun MarkdownMessage(value: String, onOpenLink: (String) -> Unit, selectable: Boolean = true,
    textSize: TextUnit = 16.sp, lineSpacing: Float = 1.65f, textColor: Color = Color.Unspecified,
    vm: MobileViewModel? = null, baseDirectory: String = activeWorkspaceRoot, streaming: Boolean = false) {
    val source = remember(value) { repairMarkdownProseSpacing(visualizationPreviewLinks(value)) }
    if (LocalProgressNarration.current) {
        // Ordinary narration needs no browser startup. Keep rich content (images, math,
        // tables, code controls, etc.) on the full reader, even after a transient text edit.
        // This choice follows syntax, never whether a browser has finished painting.
        var rich by rememberSaveable { mutableStateOf(progressNeedsWebReader(source)) }
        val useWebReader = rich || progressNeedsWebReader(source)
        SideEffect { if (useWebReader) rich = true }
        if (!useWebReader) {
            val theme = LocalMarkdownChatTheme.current ?: rememberMarkdownTheme(dark = false)
            NativeMarkdownMessage(source, onOpenLink, selectable, textSize, lineSpacing,
                if (textColor == Color.Unspecified) theme.text else textColor,
                parseCache = LocalMarkdownReaderStore.current?.progressText)
            return
        }
    }
    // Other messages keep a stable web renderer from their first streamed character.
    MarkdownReader(source, onOpenLink, selectable, textSize, lineSpacing, textColor, vm, baseDirectory, streaming)
}

private class MarkdownHost(private val dispatch: (String) -> Unit) {
    @JavascriptInterface fun post(payload: String) {
        if (payload.length <= 2_000_000) dispatch(payload)
    }
}

/** The only document on this origin is our bundled shell. All untrusted HTML is sanitized there;
 * requests can read bundled assets or bounded image bytes, never arbitrary files or scripts.
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MarkdownReader(source: String, onOpenLink: (String) -> Unit, selectable: Boolean,
    textSize: TextUnit, lineSpacing: Float, textColor: Color, vm: MobileViewModel?, baseDirectory: String,
    streaming: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        MarkdownReaderBody(source, onOpenLink, selectable, textSize, lineSpacing, textColor, vm,
            baseDirectory, streaming, constraints.maxWidth)
    }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MarkdownReaderBody(source: String, onOpenLink: (String) -> Unit, selectable: Boolean,
    textSize: TextUnit, lineSpacing: Float, textColor: Color, vm: MobileViewModel?, baseDirectory: String,
    streaming: Boolean, availableWidth: Int) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val bringIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val currentOpenLink by rememberUpdatedState(onOpenLink)
    val navigate by rememberUpdatedState(LocalMessageNavigation.current)
    val layoutCorrection by rememberUpdatedState(LocalMarkdownLayoutCorrection.current)
    val followBottom by rememberUpdatedState(LocalMarkdownFollowBottom.current)
    val onAnchorNavigation by rememberUpdatedState(LocalMarkdownOnAnchorNavigation.current)
    val theme = LocalMarkdownChatTheme.current ?: rememberMarkdownTheme(dark = false)
    // LazyColumn disposes off-screen WebViews. Restore their measured geometry instead of
    // shrinking a long answer to one line whenever it enters the viewport again.
    var savedHeight by rememberSaveable(baseDirectory, textSize.value, density.fontScale) { mutableFloatStateOf(24f) }
    var savedScrollable by rememberSaveable(baseDirectory, textSize.value, density.fontScale) { mutableStateOf(false) }
    val readerId = rememberSaveable { java.util.UUID.randomUUID().toString() }
    val store = LocalMarkdownReaderStore.current
    val cacheKey = "$readerId:$baseDirectory"
    val reader = remember(context, baseDirectory, vm, store, readerId) {
        val create = { MarkdownReaderSession(savedHeight, savedScrollable) }
        store?.acquire(cacheKey, create) ?: create()
    }
    LaunchedEffect(reader.height, reader.scrollable) {
        savedHeight = reader.height
        savedScrollable = reader.scrollable
    }
    val options = JSONObject().put("fontSize", with(density) { textSize.toPx() / density.density })
        .put("fontScale", density.fontScale).put("density", density.density).put("lineSpacing", lineSpacing).put("selectable", selectable)
        .put("theme", if (theme.dark) "dark" else "light").put("streaming", streaming)
        .put("colors", JSONObject(theme.tokens.toString()).apply {
            if (textColor != Color.Unspecified) put("text", markdownCssColor(textColor))
        })
    val latestSource by rememberUpdatedState(source)
    val latestStreaming by rememberUpdatedState(streaming)
    val latestOptions by rememberUpdatedState(options.toString())
    val frameKey = remember(source, latestOptions, availableWidth, baseDirectory, vm?.authUser?.id, vm?.host, vm?.port, vm?.username) {
        MarkdownFrameCache.key("${vm?.authUser?.id}:${vm?.host}:${vm?.port}:${vm?.username}:$baseDirectory",
            source, latestOptions, availableWidth)
    }
    val latestFrameKey by rememberUpdatedState(frameKey)
    var cachedFrame by remember(reader, frameKey) {
        mutableStateOf(if (!reader.contentVisible && !streaming) MarkdownFrameCache.get(frameKey) else null)
    }
    SideEffect {
        if (reader.contentVisible) cachedFrame = null
        else cachedFrame?.let {
            reader.height = it.height
            reader.scrollable = it.scrollable
            reader.restoreScrollY = it.scrollY
        }
    }
    val view = remember(reader) {
        reader.view ?: WebView(context).apply {
            setBackgroundColor(AndroidColor.TRANSPARENT)
            visibility = android.view.View.INVISIBLE
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.safeBrowsingEnabled = true
            settings.defaultTextEncodingName = "UTF-8"
            settings.textZoom = 100
            settings.setSupportZoom(false)
            isHorizontalScrollBarEnabled = false
            isVerticalScrollBarEnabled = false
            val navigation = MessageNavigationTouch { start, width, delta ->
                if (reader.horizontal) null else reader.navigate?.invoke(start, width, delta)
            }
            var previousY = 0f
            setOnTouchListener { touched, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> previousY = event.y
                    MotionEvent.ACTION_MOVE -> {
                        val direction = if (event.y < previousY) 1 else -1
                        // Very long documents scroll inside the reader rather than hitting Android's
                        // maximum layout dimension. Their entire source is still present.
                        if (reader.horizontal || (reader.scrollable && canScrollVertically(direction)))
                            touched.parent?.requestDisallowInterceptTouchEvent(true)
                        previousY = event.y
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> touched.parent?.requestDisallowInterceptTouchEvent(false)
                }
                if (reader.horizontal) false else navigation.onTouch(touched, event)
            }
            addJavascriptInterface(MarkdownHost { payload ->
                post {
                    if (reader.destroyed || url?.startsWith("$MARKDOWN_ORIGIN/reader") != true) return@post
                    val data = runCatching { JSONObject(payload) }.getOrNull() ?: return@post
                    when (data.optString("type")) {
                        "ready" -> reader.ready = true
                        "painted" -> if (!reader.contentVisible) {
                            val committedKey = latestFrameKey
                            postVisualStateCallback(0L, object : WebView.VisualStateCallback() {
                                override fun onComplete(requestId: Long) {
                                    if (!reader.destroyed) {
                                        if (reader.restoreScrollY > 0) scrollTo(0, reader.restoreScrollY)
                                        reader.restoreScrollY = 0
                                        reader.contentVisible = true
                                        // Even a quick scroll away may now capture this
                                        // committed frame before the idle debounce fires.
                                        if (!latestStreaming && latestFrameKey == committedKey) reader.frameKey = committedKey
                                    }
                                }
                            })
                        }
                        "height" -> data.optDouble("value").toFloat().takeIf { it.isFinite() && it >= 0f }?.let {
                            reader.scrollable = it > MAX_READER_HEIGHT_DP
                            val measuredHeight = if (reader.scrollable) 640f else it.coerceAtLeast(1f)
                            if (reader.height != measuredHeight) {
                                reader.height = measuredHeight
                                reader.onEvent?.invoke(JSONObject().put("type", "layout").put("value", 0))
                            }
                            isVerticalScrollBarEnabled = reader.scrollable
                        }
                        "horizontal" -> {
                            reader.horizontal = data.optBoolean("value")
                            parent?.requestDisallowInterceptTouchEvent(reader.horizontal)
                        }
                        else -> reader.onEvent?.invoke(data)
                    }
                }
            }, "MarkdownHost")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true

                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                    fun blocked(status: Int = 403) = WebResourceResponse("text/plain", "UTF-8", status,
                        if (status == 403) "Forbidden" else "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                    if (request.method != "GET" || request.url.scheme != "https" ||
                        request.url.encodedAuthority != "andri-markdown.invalid") return blocked()
                    val path = request.url.path.orEmpty()
                    if (request.isForMainFrame) {
                        if (path != "/reader") return blocked()
                        return WebResourceResponse("text/html", "UTF-8", 200, "OK", mapOf(
                            "Content-Security-Policy" to MARKDOWN_CSP, "Referrer-Policy" to "no-referrer"),
                            context.assets.open("markdown/index.html"))
                    }
                    markdownAssetPath(path)?.let { asset ->
                        val mime = when (asset.substringAfterLast('.')) {
                            "js" -> "application/javascript"
                            "css" -> "text/css"
                            "woff2" -> "font/woff2"
                            "woff" -> "font/woff"
                            "ttf" -> "font/ttf"
                            else -> return blocked()
                        }
                        return runCatching { WebResourceResponse(mime, null, context.assets.open(asset)) }.getOrElse { blocked(404) }
                    }
                    if (path == "/font/body") return WebResourceResponse("font/ttf", null,
                        context.resources.openRawResource(R.font.chat_sans_regular))
                    if (path != "/image") return blocked()
                    val target = markdownImageTarget(request.url.getQueryParameter("ref").orEmpty(), baseDirectory) ?: return blocked()
                    return runCatching {
                        markdownImageRequests.acquire()
                        try {
                            val bytes = when {
                                target.startsWith("https://", true) -> loadCachedRemoteImage(target, context.cacheDir)
                                target.startsWith("data:image/", true) -> {
                                    val data = target.substringAfter(',')
                                    if (target.substringBefore(',').endsWith(";base64", true)) android.util.Base64.decode(data, android.util.Base64.DEFAULT)
                                    else Uri.decode(data).toByteArray(Charsets.UTF_8)
                                }
                                vm != null -> {
                                    val file = runBlocking(Dispatchers.IO) { File(URI(vm.cacheWorkspaceImage(target, baseDirectory))) }
                                    check(file.length() in 1..(10L * 1024 * 1024))
                                    file.readBytes()
                                }
                                else -> error("Workspace image reader unavailable")
                            }
                            // Rasterize SVG/HEIC and enforce the existing decoded pixel budget. Remote
                            // markup cannot execute scripts or initiate further resource requests.
                            val bitmap = decodeChatBitmap(bytes) ?: error("Unsupported image")
                            val png = ByteArrayOutputStream()
                            try { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, png) }
                            finally { bitmap.recycle() }
                            WebResourceResponse("image/png", null, ByteArrayInputStream(png.toByteArray()))
                        } finally { markdownImageRequests.release() }
                    }.getOrElse { blocked(404) }
                }
            }
            loadUrl("$MARKDOWN_ORIGIN/reader")
        }.also { reader.view = it }
    }
    SideEffect {
        reader.navigate = { start, width, delta -> navigate?.invoke(start, width, delta) }
        reader.onEvent = { data ->
            when (data.optString("type")) {
                "layout" -> data.optDouble("value").toFloat().takeIf { it.isFinite() && kotlin.math.abs(it) < 100_000f }
                    ?.let(layoutCorrection)
                "anchor" -> data.optDouble("value").takeIf { it.isFinite() && it >= 0 }?.let { y ->
                    onAnchorNavigation()
                    val top = ((y * view.resources.displayMetrics.density).toFloat() - view.scrollY).coerceAtLeast(0f)
                    scope.launch { bringIntoView.bringIntoView(Rect(0f, top, view.width.toFloat(), top + 64 * view.resources.displayMetrics.density)) }
                }
                "link" -> data.optString("value").takeIf { it.isNotBlank() && it.length <= 32_000 }?.let(currentOpenLink)
                "copy" -> data.optString("value").takeIf { it.length <= 1_000_000 }?.let {
                    (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager)
                        .setPrimaryClip(ClipData.newPlainText("代码", it))
                }
            }
        }
    }
    // Coalesce frame-by-frame streaming into at most ten parses per second; always deliver the
    // final update. Large documents are transferred in chunks without cutting source or syntax.
    LaunchedEffect(view) {
        snapshotFlow { Triple(reader.ready, latestSource, latestOptions) }.conflate().collect { (loaded, _, _) ->
            if (!loaded) return@collect
            if (reader.deliveredOptions.isNotEmpty() && streaming) delay(90)
            val text = latestSource
            val config = latestOptions
            if (reader.deliveredSource == text && reader.deliveredOptions == config) return@collect
            val prefix = markdownSharedPrefix(reader.deliveredSource, text)
            view.evaluateJavascript("window.AndriMarkdown.begin($config,$prefix)", null)
            for (chunk in markdownTransferChunks(text.substring(prefix))) {
                view.evaluateJavascript("window.AndriMarkdown.append(${JSONObject.quote(chunk)})", null)
            }
            view.evaluateJavascript("window.AndriMarkdown.finish()", null)
            reader.deliveredSource = text
            reader.deliveredOptions = config
        }
    }
    // Keep the last committed pixels beyond the six-view DOM cache. A cold WebView
    // can warm up behind this exact frame without replacing text with a spinner.
    LaunchedEffect(view, source, latestOptions, reader.contentVisible, reader.height, streaming) {
        if (streaming || !reader.contentVisible || !reader.ready) return@LaunchedEffect
        delay(180)
        val committedKey = frameKey
        view.postVisualStateCallback(1L, object : WebView.VisualStateCallback() {
            override fun onComplete(requestId: Long) {
                if (!reader.destroyed && reader.onEvent != null && latestFrameKey == committedKey) {
                    reader.frameKey = committedKey
                    MarkdownFrameCache.capture(committedKey, view, reader.height, reader.scrollable)
                }
            }
        })
    }
    DisposableEffect(view, lifecycle) {
        var lastViewport = ""
        val visibleRect = android.graphics.Rect()
        val viewportObserver = android.view.ViewTreeObserver.OnPreDrawListener {
            if (reader.ready && view.getLocalVisibleRect(visibleRect)) {
                val scale = view.resources.displayMetrics.density
                val next = "${visibleRect.top / scale},${visibleRect.bottom / scale},$followBottom,${reader.scrollable}"
                if (next != lastViewport) {
                    lastViewport = next
                    view.evaluateJavascript("window.AndriMarkdown.setViewport($next)", null)
                }
            }
            true
        }
        view.viewTreeObserver.addOnPreDrawListener(viewportObserver)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnPreDrawListener(viewportObserver)
            if (!latestStreaming && reader.contentVisible && reader.frameKey == latestFrameKey) {
                MarkdownFrameCache.capture(latestFrameKey, view, reader.height, reader.scrollable)
            }
            if (store != null) store.release(cacheKey, reader) else reader.destroy()
        }
    }
    Column(Modifier.fillMaxWidth()) {
        if (reader.scrollable) Text("长文 · 可在正文内继续滚动", fontSize = 11.sp, color = theme.secondary)
        Box(Modifier.fillMaxWidth().bringIntoViewRequester(bringIntoView)) {
            // Only the web reader draws text. The invisible native view supplies cold-start
            // geometry, so multiline rows are not clipped while the first frame is prepared.
            key(reader) {
                AndroidView(factory = {
                    (view.parent as? android.view.ViewGroup)?.removeView(view)
                    view
                }, modifier = if (reader.contentVisible) Modifier.fillMaxWidth().height(reader.height.dp)
                    else Modifier.matchParentSize(),
                    update = { it.visibility = if (reader.contentVisible) android.view.View.VISIBLE else android.view.View.INVISIBLE })
            }
            if (!reader.contentVisible) {
                val frame = cachedFrame
                if (frame != null) {
                    Image(frame.bitmap.asImageBitmap(), contentDescription = "已缓存的正文",
                        modifier = Modifier.fillMaxWidth().height(frame.height.dp), contentScale = ContentScale.FillBounds)
                } else {
                    NativeMarkdownMessage(source, currentOpenLink, false, textSize, lineSpacing,
                        if (textColor == Color.Unspecified) theme.text else textColor, measurementOnly = true)
                    CircularProgressIndicator(Modifier.align(Alignment.TopStart).padding(top = 4.dp).size(12.dp)
                        .semantics { contentDescription = "正在加载正文" }, color = theme.secondary, strokeWidth = 1.5.dp)
                }
            }
        }
    }
}

private fun markdownCssColor(color: Color): String = String.format("#%06X", color.toArgb() and 0xFFFFFF)
