package com.codexserver.mobile

import android.annotation.SuppressLint
import android.graphics.Color
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Image
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.ByteArrayInputStream
import java.net.URLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
internal fun InlineChatPagePreview(target: WorkspacePreviewTarget, vm: MobileViewModel,
    ready: Boolean, onOpenLink: (String) -> Unit) {
    val context = LocalContext.current
    val threadId = vm.activeId
    val documentKey = "${vm.authUser?.id}:${vm.host}:${vm.port}:${vm.username}:$threadId:${target.source}"
    var html by remember(documentKey) { mutableStateOf(InlinePageDocumentCache.get(documentKey)) }
    var error by remember(target.source, threadId) { mutableStateOf(false) }
    var attempt by rememberSaveable(target.source, threadId) { mutableIntStateOf(0) }
    var expanded by rememberSaveable(target.source, threadId) { mutableStateOf(true) }
    var fullPageHeightDp by rememberSaveable(target.source, threadId) { mutableIntStateOf(320) }
    var staged by remember(target.source, threadId) { mutableStateOf(false) }
    LaunchedEffect(target.source, threadId, ready, attempt, vm.connected) {
        if (!ready) { html = null; InlinePageDocumentCache.remove(documentKey); return@LaunchedEffect }
        if (html != null) return@LaunchedEffect
        error = false
        try {
            val file = vm.cacheWorkspaceFile(target.source, target.linkBase)
            html = withContext(Dispatchers.IO) {
                val document = workspaceHtmlDocument(readWorkspaceHtml(file),
                    context.assets.open("preview/visualize.css").bufferedReader().use { it.readText() },
                    context.assets.open("preview/visualize.html").bufferedReader().use { it.readText() })
                inlineChatPageDocument(document)
            }
            InlinePageDocumentCache.put(documentKey, checkNotNull(html))
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = true }
    }
    Surface(shape = RoundedCornerShape(13.dp), color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(), tonalElevation = 1.dp) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(target.name, Modifier.weight(1f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton({
                    InlinePageDocumentCache.remove(documentKey)
                    html = null
                    fullPageHeightDp = 320
                    attempt++
                }, enabled = ready, modifier = Modifier.size(44.dp)) {
                    Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_material_refresh), contentDescription = "刷新内嵌页面")
                }
                TextButton({ expanded = !expanded }, enabled = html != null) {
                    Text(if (expanded) "收起" else "完整显示")
                }
            }
            when {
                !ready -> Text("页面正在生成…", Modifier.padding(16.dp), fontSize = 13.sp)
                error -> Column(Modifier.padding(12.dp)) {
                    Text("页面暂时无法加载", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    TextButton({ attempt++ }) { Text("重试") }
                }
                html == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                else -> key(target.source, threadId, attempt) {
                    InlineChatPageWebView(checkNotNull(html), target, vm, onOpenLink,
                        onPrompt = { prompt ->
                            if (threadId != null && vm.activeId == threadId) {
                                vm.updateDraft(threadId, inlineChatPageDraft(vm.drafts[threadId].orEmpty(), prompt))
                                staged = true
                            }
                        }, onContentHeight = { height -> fullPageHeightDp = height.coerceIn(320, 12_000) },
                        modifier = Modifier.fillMaxWidth().height(if (expanded) fullPageHeightDp.dp else 320.dp),
                        reloadToken = attempt)
                }
            }
            if (staged) Text("已填入输入框，确认后发送", Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InlineChatPageWebView(document: String, target: WorkspacePreviewTarget, vm: MobileViewModel,
    onOpenLink: (String) -> Unit, onPrompt: (String) -> Unit, onContentHeight: (Int) -> Unit,
    modifier: Modifier, reloadToken: Int) {
    BoxWithConstraints(modifier) {
        InlineChatPageReader(document, target,
            "${vm.authUser?.id}:${vm.host}:${vm.port}:${vm.username}",
            { path -> vm.cacheWorkspaceFile(path, target.linkBase) }, onOpenLink, onPrompt, onContentHeight,
            constraints.maxWidth, constraints.maxHeight, reloadToken)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun InlineChatPageReader(document: String, target: WorkspacePreviewTarget,
    accountScope: String, resourceFile: suspend (String) -> java.io.File,
    onOpenLink: (String) -> Unit, onPrompt: (String) -> Unit, onContentHeight: (Int) -> Unit,
    width: Int, height: Int, reloadToken: Int) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOpenLink by rememberUpdatedState(onOpenLink)
    val currentPrompt by rememberUpdatedState(onPrompt)
    val currentContentHeight by rememberUpdatedState(onContentHeight)
    val url = remember(target) { inlineChatPageUrl(target) }
    val scope = "inline:$accountScope:$url"
    val readerKey = remember(scope, document, width, reloadToken) { MarkdownFrameCache.key(scope, document, "$url:$reloadToken", width) }
    val frameKey = "$readerKey:$height"
    val store = LocalMarkdownReaderStore.current
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val reader = remember(context, readerKey, store) {
        val create = { MarkdownReaderSession(height / density, false) }
        store?.acquire(readerKey, create) ?: create()
    }
    var cached by remember(reader, frameKey) { mutableStateOf(if (!reader.contentVisible) MarkdownFrameCache.get(frameKey) else null) }
    val currentFrameKey by rememberUpdatedState(frameKey)
    val view = remember(reader) {
        reader.view ?: WebView(context).apply {
            setBackgroundColor(Color.WHITE)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.safeBrowsingEnabled = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            // All resources go through the allowlist below; no native JavaScript bridge is exposed.
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    view.evaluateJavascript(INLINE_PAGE_HEIGHT_OBSERVER, null)
                    view.postVisualStateCallback(0L, object : WebView.VisualStateCallback() {
                        override fun onComplete(requestId: Long) {
                            if (!reader.destroyed) {
                                reader.contentVisible = true
                                reader.onEvent?.invoke(JSONObject().put("type", "painted"))
                            }
                        }
                    })
                }
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val address = request.url.toString()
                    inlineChatPagePrompt(address, request.hasGesture())?.let {
                        reader.onEvent?.invoke(JSONObject().put("type", "prompt").put("value", it)); return true
                    }
                    if (address.substringBefore('#') == url && request.url.fragment != null) return false
                    if (request.hasGesture()) {
                        val path = inlineChatPageResource(address, target)
                        if (path != null) reader.onEvent?.invoke(JSONObject().put("type", "link").put("value", workspaceFileLink(path)))
                        else if (request.url.scheme in setOf("https", "http") && request.url.host != "andri-inline.invalid") {
                            reader.onEvent?.invoke(JSONObject().put("type", "link").put("value", address))
                        }
                    }
                    return true
                }

                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                    fun blocked() = WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden",
                        emptyMap(), ByteArrayInputStream(ByteArray(0)))
                    if (request.method != "GET") return blocked()
                    if (request.isForMainFrame && request.url.toString() == url) {
                        return WebResourceResponse("text/html", "UTF-8", 200, "OK", mapOf(
                            "Content-Security-Policy" to INLINE_CHAT_CSP, "Cache-Control" to "no-store",
                            "Referrer-Policy" to "no-referrer"), ByteArrayInputStream(document.toByteArray(Charsets.UTF_8)))
                    }
                    val path = inlineChatPageResource(request.url.toString(), target) ?: return blocked()
                    val extension = path.substringAfterLast('.', "").lowercase()
                    if (extension !in setOf("js", "mjs", "css", "svg", "png", "jpg", "jpeg", "gif", "webp", "ico",
                            "woff", "woff2", "ttf", "otf", "mp3", "wav", "ogg", "mp4", "webm")) return blocked()
                    return runCatching {
                        val file = runBlocking { resourceFile(path) }
                        val mime = when (extension) {
                            "js", "mjs" -> "application/javascript"
                            "css" -> "text/css"
                            else -> URLConnection.guessContentTypeFromName(path) ?: "application/octet-stream"
                        }
                        WebResourceResponse(mime, null, 200, "OK", mapOf("Access-Control-Allow-Origin" to "*",
                            "X-Content-Type-Options" to "nosniff"), file.inputStream())
                    }.getOrElse { blocked() }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                    val prefix = "__ANDRI_INLINE_HEIGHT__:"
                    if (message.message().startsWith(prefix)) {
                        message.message().removePrefix(prefix).toIntOrNull()?.let { pixels ->
                            reader.onEvent?.invoke(JSONObject().put("type", "height").put("value", pixels))
                        }
                        return true
                    }
                    return false
                }
            }
            loadUrl(url)
        }.also { reader.view = it }
    }
    SideEffect {
        reader.onEvent = { event ->
            when (event.optString("type")) {
                "painted" -> {
                    reader.frameKey = currentFrameKey
                    MarkdownFrameCache.capture(currentFrameKey, view, height / density, false)
                }
                "prompt" -> currentPrompt(event.optString("value"))
                "link" -> currentOpenLink(event.optString("value"))
                "height" -> {
                    val pixels = event.optInt("value", 0).coerceIn(0, 1_000_000)
                    // DOM scrollHeight is in CSS px, which maps to Compose dp with this viewport.
                    if (pixels > 0) currentContentHeight(pixels)
                }
            }
        }
        // A page can finish loading before Compose installs this callback. Ask the
        // document to report its current height again after the listener is ready.
        view.evaluateJavascript("window.__andriReportPreviewHeightNow && window.__andriReportPreviewHeightNow()", null)
        if (reader.contentVisible) cached = null
    }
    LaunchedEffect(reader.contentVisible, frameKey) {
        if (reader.contentVisible) {
            reader.frameKey = frameKey
            // Capture after Compose has applied an expanded/collapsed viewport.
            kotlinx.coroutines.delay(180)
            MarkdownFrameCache.capture(frameKey, view, height / density, false)
        }
    }
    DisposableEffect(view, lifecycle) {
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
            if (reader.contentVisible) MarkdownFrameCache.capture(currentFrameKey, view, view.height / density, false)
            if (store != null) store.release(readerKey, reader) else reader.destroy()
        }
    }
    Box(Modifier.fillMaxSize()) {
        key(reader) {
            AndroidView(factory = {
                (view.parent as? android.view.ViewGroup)?.removeView(view)
                view
            }, modifier = Modifier.matchParentSize(), update = {
                it.visibility = if (cached == null || reader.contentVisible) android.view.View.VISIBLE else android.view.View.INVISIBLE
            })
        }
        cached?.let { frame ->
            Image(frame.bitmap.asImageBitmap(), contentDescription = "已缓存的页面",
                modifier = Modifier.matchParentSize().align(Alignment.Center), contentScale = ContentScale.FillBounds)
        }
    }
}

private const val INLINE_PAGE_HEIGHT_OBSERVER = """
(function(){
  var last = 0;
  function reportHeight() {
    var d = document.documentElement, b = document.body;
    if (!d || !b) return;
    var h = Math.max(d.scrollHeight, d.offsetHeight, b.scrollHeight, b.offsetHeight);
    if (h > 0 && Math.abs(h - last) > 2) {
      last = h;
      console.log('__ANDRI_INLINE_HEIGHT__:' + h);
    }
  }
  window.__andriReportPreviewHeightNow = function() { last = 0; reportHeight(); };
  try { new ResizeObserver(reportHeight).observe(document.documentElement); } catch (_) {}
  try { new ResizeObserver(reportHeight).observe(document.body); } catch (_) {}
  window.addEventListener('load', reportHeight, {once:true});
  window.addEventListener('resize', reportHeight);
  reportHeight();
  window.setInterval(reportHeight, 500);
})();
"""
