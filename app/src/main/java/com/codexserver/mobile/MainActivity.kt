@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.codexserver.mobile

import android.app.Application
import android.os.Bundle
import android.net.Uri
import android.content.Intent
import android.content.ClipboardManager
import android.content.ClipData
import androidx.core.content.FileProvider
import android.provider.OpenableColumns
import android.provider.MediaStore
import android.content.ContentValues
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.*
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.first
import com.caverock.androidsvg.SVG
import org.json.JSONObject
import org.json.JSONArray
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.io.File
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.util.Base64
import android.os.Build
import android.content.pm.PackageManager
import android.Manifest
import java.net.URL
import java.net.URI
import java.net.URLConnection
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.widget.TextView
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.text.method.LinkMovementMethod
import android.text.style.ReplacementSpan
import org.commonmark.node.Code
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.Markwon
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.MarkwonSpansFactory
import io.noties.markwon.core.MarkwonTheme
import io.noties.markwon.linkify.LinkifyPlugin
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.ext.tasklist.TaskListPlugin
import kotlin.math.roundToInt

private val LightColors = lightColorScheme(
    primary = Color(0xFF896B4D), onPrimary = Color.White,
    secondary = Color(0xFF668064), onSecondary = Color.White,
    tertiary = Color(0xFFA8735D), onTertiary = Color.White,
    background = Color.White, onBackground = Color(0xFF302B25),
    surface = Color(0xFFFCFAF6), onSurface = Color(0xFF302B25),
    surfaceVariant = Color(0xFFF7F4EE), onSurfaceVariant = Color(0xFF70685F),
    primaryContainer = Color(0xFFEAD8C4), onPrimaryContainer = Color(0xFF55432E),
    secondaryContainer = Color(0xFFE9EFE5), onSecondaryContainer = Color(0xFF3D5A3C),
    error = Color(0xFFAE5A45), onError = Color.White,
    surfaceDim = Color(0xFFECE8DF), surfaceBright = Color(0xFFFCFAF6),
    surfaceContainerLowest = Color(0xFFFCFAF6), surfaceContainerLow = Color(0xFFFAF8F3),
    surfaceContainer = Color(0xFFF8F6F0), surfaceContainerHigh = Color(0xFFF5F2EB),
    surfaceContainerHighest = Color(0xFFF0ECE3), surfaceTint = Color.Transparent,
    outline = Color(0xFFE2DACA), outlineVariant = Color(0xFFE9E4D9)
)

class MainActivity : ComponentActivity() {
    private val vm by lazy { ConnectionSession.get(application) }
    private var notificationThreadId by mutableStateOf<String?>(null)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Compose owns safeDrawing/IME insets on every page, including after fullscreen preview.
        // Keep the window layout stable so the decor view never adds a second system-bar inset.
        val systemBarColor = LightColors.background.toArgb()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(systemBarColor, systemBarColor),
            navigationBarStyle = SystemBarStyle.light(systemBarColor, LightColors.onBackground.toArgb())
        )
        notificationThreadId = intent?.getStringExtra("threadId")
        setContent {
            AppTheme(colorScheme = LightColors) {
                Box(Modifier.fillMaxSize()) {
                val connectAfterNotificationPrompt = remember { mutableStateOf(false) }
                var notificationPermissionRequested by rememberSaveable { mutableStateOf(false) }
                val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    if (connectAfterNotificationPrompt.value) {
                        connectAfterNotificationPrompt.value = false
                        vm.connect()
                    }
                    if (!granted) vm.error = "通知权限未开启，无法显示系统任务提醒；可从菜单的任务通知设置中开启。"
                }
                LaunchedEffect(vm.connected) {
                    if (vm.connected && !notificationPermissionRequested && Build.VERSION.SDK_INT >= 33 &&
                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        notificationPermissionRequested = true
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                val connect = {
                    if (Build.VERSION.SDK_INT >= 33 &&
                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        connectAfterNotificationPrompt.value = true
                        notificationPermissionRequested = true
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else vm.connect()
                }
                val keyPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) lifecycleScope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                contentResolver.openInputStream(uri)?.use { stream ->
                                    val data = ByteArray(65_537)
                                    var size = 0
                                    while (size < data.size) {
                                        val read = stream.read(data, size, data.size - size)
                                        if (read < 0) break
                                        size += read
                                    }
                                    check(size <= 65_536) { "私钥文件过大，请选择 SSH 私钥" }
                                    String(data, 0, size, Charsets.UTF_8)
                                }.orEmpty()
                            }
                        }.onSuccess(vm::importKey).onFailure { vm.error = "私钥导入失败：" + it.message }
                    }
                }
                fun importImageUris(uris: List<Uri>) {
                    if (uris.isNotEmpty()) lifecycleScope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                check(uris.size <= 10) { "一次最多选择 10 张图片" }
                                var totalBytes = 0L
                                uris.map { uri ->
                                    val image = contentResolver.openInputStream(uri)?.use { stream ->
                                        val data = ByteArrayOutputStream()
                                        val buffer = ByteArray(64 * 1024)
                                        var size = 0
                                        while (true) {
                                            val read = stream.read(buffer)
                                            if (read < 0) break
                                            size += read
                                            totalBytes += read
                                            check(size <= 10 * 1024 * 1024) { "每张图片需小于 10 MB" }
                                            check(totalBytes <= 30L * 1024 * 1024) { "本次所选图片总大小需小于 30 MB" }
                                            data.write(buffer, 0, read)
                                        }
                                        IncomingImage(data.toByteArray(), contentResolver.getType(uri).orEmpty(),
                                            uri.lastPathSegment ?: "图片")
                                    } ?: error("无法读取图片")
                                    image
                                }
                            }
                        }.onSuccess(vm::importImages)
                            .onFailure { vm.reportChatError(it.message.orEmpty(), "图片添加失败") }
                    }
                }
                val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
                    importImageUris(uris)
                }
                val legacyImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                    result.data?.data?.let { importImageUris(listOf(it)) }
                }
                val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) lifecycleScope.launch {
                        var staged: File? = null
                        runCatching {
                            withContext(Dispatchers.IO) {
                                val displayName = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                                    ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                                    ?.takeIf { it.isNotBlank() }
                                    ?: uri.lastPathSegment.orEmpty().substringAfterLast(':').ifBlank { "video.mp4" }
                                check(displayName.substringAfterLast('.', "").lowercase() in SshCodexClient.VIDEO_EXTENSIONS) {
                                    "请选择 MP4、MOV、M4V、3GP、WebM、MKV 或 AVI 视频"
                                }
                                val directory = File(cacheDir, "video-attachments").apply { mkdirs() }
                                val file = File(directory, "${java.util.UUID.randomUUID()}-${displayName.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")}")
                                staged = file
                                contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { output ->
                                    val buffer = ByteArray(128 * 1024)
                                    var total = 0L
                                    while (true) {
                                        val count = input.read(buffer)
                                        if (count < 0) break
                                        total += count
                                        check(total <= SshCodexClient.MAX_CHAT_VIDEO_BYTES) { "视频超过 4 GB" }
                                        output.write(buffer, 0, count)
                                    }
                                    check(total > 0) { "视频文件为空" }
                                } } ?: error("无法读取视频")
                                file to displayName
                            }
                        }.onSuccess { (file, name) -> runCatching { vm.importVideo(file, name) }
                            .onFailure { file.delete(); vm.reportChatError(it.message.orEmpty(), "视频添加失败") } }
                            .onFailure { staged?.delete(); vm.reportChatError(it.message.orEmpty(), "视频添加失败") }
                    }
                }
                val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) receiveSharedUris(listOf(uri))
                }
                var workspacePage by rememberSaveable(vm.activeId) { mutableStateOf(false) }
                var initialConversationResolved by rememberSaveable { mutableStateOf(vm.activeId != null) }
                val chatState = rememberSaveableStateHolder()
                val workspacePanels = rememberSaveableStateHolder()
                val workspaceId = vm.activeId
                val workspaceProject = workspaceId?.let { vm.executionFor(it).cwd }
                val workspaceSession = vm.workspaceUiFor(workspaceId, workspaceProject)
                val previewSources = workspaceSession.previews
                val workspaceTab = workspaceSession.tab
                fun selectWorkspaceTab(tab: Int) {
                    vm.updateWorkspaceUi(workspaceId, workspaceProject) {
                        it.openTab(tab, location = if (tab == 0) workspaceProject.orEmpty() else "")
                    }
                }
                fun activateWorkspaceTab(id: String) { vm.updateWorkspaceUi(workspaceId, workspaceProject) { it.activateTab(id) } }
                fun closeWorkspaceTab(id: String) { vm.updateWorkspaceUi(workspaceId, workspaceProject) { it.closeTab(id) } }
                fun openWorkspaceHomeTab() { vm.updateWorkspaceUi(workspaceId, workspaceProject) { it.openHomeTab() } }
                fun openWorkspaceAddress(address: String) {
                    val entered = address.trim()
                    val target = if (entered.contains("://")) entered else if (entered.contains('.') && !entered.contains(' ')) "https://$entered"
                        else "https://www.google.com/search?q=${Uri.encode(entered)}"
                    vm.updateWorkspaceUi(workspaceId, workspaceProject) { it.openTab(2, entered.ifBlank { "网页" }, target) }
                }
                fun closeWorkspacePreview() {
                    vm.updateWorkspaceUi(workspaceId, workspaceProject) { it.closePreview() }
                    workspacePage = workspaceSession.previewFromPanel
                }
                fun previousWorkspacePreview() { vm.updateWorkspaceUi(workspaceId, workspaceProject) { it.previewBack() } }
                val openWorkspaceLink: (String, String) -> Unit = { link, base ->
                    val target = workspacePreviewTarget(link, base)
                    if (target == null) android.widget.Toast.makeText(this@MainActivity, "无法打开此链接", android.widget.Toast.LENGTH_SHORT).show()
                    else {
                        vm.updateWorkspaceUi(workspaceId, workspaceProject) { it.openPreview(target.navigationLink, workspacePage) }
                        workspacePage = true
                    }
                }
                val openAiWorkspaceLink: (String, String) -> Boolean = { link, base ->
                    val target = workspacePreviewTarget(link, base)
                    if (target == null) {
                        android.widget.Toast.makeText(this@MainActivity, "无法打开此链接", android.widget.Toast.LENGTH_SHORT).show()
                        false
                    } else {
                        vm.updateWorkspaceUi(workspaceId, workspaceProject) { it.openPreview(target.navigationLink, false) }
                        workspacePage = true
                        true
                    }
                }
                val workspaceOpenRequest = vm.workspaceOpenRequests.firstOrNull { it.threadId == vm.activeId }
                LaunchedEffect(workspaceOpenRequest?.id) {
                    val request = workspaceOpenRequest ?: return@LaunchedEffect
                    val target = workspacePreviewTarget(request.target, request.baseDirectory)
                    val opened = if (target?.kind == WorkspacePreviewKind.WEB) {
                        vm.updateWorkspaceUi(vm.activeId, workspaceProject) {
                            it.openTab(2, target.displayName, target.navigationLink)
                        }
                        workspacePage = true
                        true
                    } else openAiWorkspaceLink(request.target, request.baseDirectory)
                    vm.completeWorkspaceOpenRequest(request.id, opened)
                    vm.consumeWorkspaceOpenRequest(request.id)
                }
                val activeBrowserRequest = vm.workspaceBrowserRequests.firstOrNull { it.threadId == vm.activeId }
                LaunchedEffect(activeBrowserRequest?.id, vm.activeId) {
                    val request = activeBrowserRequest ?: return@LaunchedEffect
                    val session = vm.workspaceUiFor(request.threadId, vm.executionFor(request.threadId).cwd)
                    if (session.tab != 2) {
                        vm.updateWorkspaceUi(request.threadId, vm.executionFor(request.threadId).cwd) {
                            it.openTab(2, "网页", it.browserAddress.ifBlank { it.browserUrl })
                        }
                    }
                    workspacePage = true
                }
                BackHandler(enabled = vm.activeId != null || vm.managerPageVisible) {
                    if (vm.managerPageVisible) vm.closeManagerPage()
                    else if (workspacePage && workspaceTab == 5) {
                        if (previewSources.size > 1) previousWorkspacePreview() else closeWorkspacePreview()
                    } else if (workspacePage) workspacePage = false else vm.back()
                }
                LaunchedEffect(vm.connected, vm.activeId, vm.threads.size, vm.synchronizing, notificationThreadId) {
                    if (vm.activeId != null || notificationThreadId != null) {
                        initialConversationResolved = true
                    } else if (!initialConversationResolved && vm.connected && !vm.synchronizing) {
                        initialConversationResolved = true
                        vm.conversationThreads.maxByOrNull { it.updatedAt }?.let { vm.openThread(it.id) }
                    }
                }
                val destination = when {
                    !vm.connected && !vm.recoveringConnection -> "connection"
                    !vm.connected && vm.connecting && vm.privateKey.isNotBlank() && vm.activeThread == null && !vm.hasCachedSession -> "connecting"
                    !vm.connected && vm.activeThread == null && !vm.hasCachedSession -> "connection"
                    vm.managerPageVisible -> "manager"
                    vm.activeThread == null -> "empty-chat"
                    vm.openingThreadId != null || vm.threadOpenError.isNotBlank() -> "thread-loading"
                    workspacePage -> "workspace"
                    else -> "chat"
                }
                val fullscreenPreview = destination == "workspace" && workspaceTab == 5 && previewSources.isNotEmpty()
                FullscreenPreviewWindow(fullscreenPreview, window)
                val mainScreen = MainScreen(destination, vm.activeThread,
                    workspace = workspaceSession.takeIf { destination == "workspace" },
                    project = workspaceProject.takeIf { destination == "workspace" })
                val screenKey = mainScreen.key
                LaunchedEffect(screenKey, vm.foregroundGeneration, vm.connected, vm.threads.size) {
                    withFrameNanos { }
                    vm.recordScreenFrame(screenKey)
                }
                val notificationThreadCached = vm.threads.any { it.id == notificationThreadId }
                LaunchedEffect(vm.connected, notificationThreadCached, notificationThreadId) {
                    val threadId = notificationThreadId
                    if ((vm.connected || notificationThreadCached) && !threadId.isNullOrBlank()) {
                        vm.openThread(threadId)
                        notificationThreadId = null
                        intent.removeExtra("threadId")
                    }
                }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().then(if (fullscreenPreview) Modifier else Modifier.safeDrawingPadding().imePadding())) {
                        AnimatedContent(
                            targetState = mainScreen,
                            contentKey = { it.key },
                            modifier = Modifier.fillMaxSize(),
                            transitionSpec = {
                                val enteringChat = initialState.destination == "empty-chat" &&
                                    targetState.destination in setOf("chat", "thread-loading")
                                val leavingChat = targetState.destination == "empty-chat" &&
                                    initialState.destination in setOf("chat", "thread-loading")
                                val enteringWorkspace = initialState.destination == "chat" && targetState.destination == "workspace"
                                val leavingWorkspace = targetState.destination == "chat" && initialState.destination == "workspace"
                                if (enteringWorkspace || leavingWorkspace) {
                                    (slideInHorizontally(tween(250, easing = FastOutSlowInEasing)) { if (enteringWorkspace) it else -it / 4 } togetherWith
                                        slideOutHorizontally(tween(250, easing = FastOutSlowInEasing)) { if (enteringWorkspace) -it / 4 else it })
                                        .apply { targetContentZIndex = if (enteringWorkspace) 1f else -1f }
                                } else if (enteringChat || leavingChat) {
                                    val enterOffset: (Int) -> Int = { width ->
                                        if (enteringChat) width / 10 else -width / 24
                                    }
                                    val exitOffset: (Int) -> Int = { width ->
                                        if (enteringChat) -width / 18 else width / 3
                                    }
                                    (fadeIn(tween(180)) + slideInHorizontally(
                                        tween(260, easing = FastOutSlowInEasing), enterOffset
                                    )) togetherWith
                                        (fadeOut(tween(180)) + slideOutHorizontally(
                                            tween(260, easing = FastOutSlowInEasing), exitOffset
                                        ))
                                } else {
                                    val enterOffset: (Int) -> Int = { distance -> -distance / 18 }
                                    val exitOffset: (Int) -> Int = { distance -> distance / 24 }
                                    (fadeIn(tween(170)) + slideInVertically(tween(200, easing = FastOutSlowInEasing), enterOffset)) togetherWith
                                        (fadeOut(tween(130)) + slideOutVertically(tween(160, easing = FastOutSlowInEasing), exitOffset))
                                }
                            },
                            label = "main-screen-transition"
                        ) { page ->
                            val screen = page.destination
                            when {
                                screen == "connecting" -> Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center) {
                                    BrandMark(44)
                                    Spacer(Modifier.height(24.dp))
                                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                                    TextButton(vm::cancelConnection) { ActionLabel("close", "取消连接 / 修改配置") }
                                    TextButton(vm::openHistory) { ActionLabel("history", "历史版本与恢复下载") }
                                }
                                screen == "connection" -> ConnectionScreen(vm, connect) { keyPicker.launch(arrayOf("*/*")) }
                                screen == "manager" -> ManagerScreen(vm)
                                screen == "empty-chat" -> EmptyChatScreen(vm)
                                screen == "thread-loading" -> ThreadLoadingScreen(vm)
                                screen == "workspace" -> chatState.SaveableStateProvider(page.key) {
                                    WorkspacePage(vm, checkNotNull(page.thread), checkNotNull(page.project), checkNotNull(page.workspace), workspacePanels,
                                        onSelectTab = ::selectWorkspaceTab, onOpenLink = openWorkspaceLink,
                                        onActivateTab = ::activateWorkspaceTab, onCloseTab = ::closeWorkspaceTab,
                                        onNewTab = ::openWorkspaceHomeTab, onOpenAddress = ::openWorkspaceAddress,
                                        onPreviewBack = ::previousWorkspacePreview,
                                        onClosePreview = ::closeWorkspacePreview,
                                        onBack = { workspacePage = false })
                                }
                                else -> chatState.SaveableStateProvider(page.key) { ChatScreen(vm, checkNotNull(page.thread),
                                    isActive = page.key == screenKey,
                                    openWorkspace = { workspacePage = true },
                                    onOpenWorkspaceLink = openWorkspaceLink,
                                    addImage = {
                                        if (Build.VERSION.SDK_INT >= 33) {
                                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        } else {
                                            legacyImagePicker.launch(Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
                                                type = "image/*"
                                            })
                                        }
                                    },
                                    addVideo = { videoPicker.launch(arrayOf("video/*")) },
                                    addFiles = { filePicker.launch(arrayOf("*/*")) }) }
                            }
                        }

                    }
                }
                UpdateReminder(vm, enabled = destination == "chat" || destination == "empty-chat")
                vm.requests.firstOrNull { it.get("id").toString() == vm.visibleRequestId }?.let { request ->
                    val requestParams = request.optJSONObject("params")
                    val inlineCurrentQuestion = destination == "chat" && request.text("method") == "item/tool/requestUserInput" &&
                        requestParams?.text("threadId") == vm.activeId
                    if (!inlineCurrentQuestion) key(request.get("id").toString()) { RequestDialog(vm, request) }
                }
                val pendingWorkspaceOpen = vm.workspaceOpenRequests.firstOrNull { it.threadId != vm.activeId }
                val pendingBrowserAction = vm.workspaceBrowserRequests.firstOrNull { it.threadId != vm.activeId }
                if (pendingWorkspaceOpen != null || pendingBrowserAction != null) {
                    val pendingThread = pendingWorkspaceOpen?.threadId ?: pendingBrowserAction!!.threadId
                    val pendingTitle = vm.threads.firstOrNull { it.id == pendingThread }?.title?.ifBlank { null } ?: "另一个对话"
                    AlertDialog(
                        onDismissRequest = {},
                        title = { Text("AI 正在请求工作区") },
                        text = { Text("$pendingTitle 想在手机工作区${if (pendingBrowserAction != null) "检查或操作当前网页" else "打开页面"}。是否切换过去？") },
                        confirmButton = { TextButton(onClick = { vm.openThread(pendingThread) }) { Text("查看对话") } },
                        dismissButton = { TextButton(onClick = {
                            pendingWorkspaceOpen?.let { vm.completeWorkspaceOpenRequest(it.id, false); vm.consumeWorkspaceOpenRequest(it.id) }
                            pendingBrowserAction?.let { vm.resolveWorkspaceBrowserRequest(it.id,
                                workspaceBrowserToolResult(false, "用户暂未切换到该对话，未执行浏览器操作。")) }
                        }) { Text("忽略") } }
                    )
                }
                if (vm.historyDialog) ReleaseHistoryDialog(vm) { file -> installUpdate(this@MainActivity, file) }
                if (vm.updateDialog && !vm.historyDialog && vm.visibleRequestId == null && vm.connected) UpdateDialog(vm) { file ->
                    runCatching { installUpdate(this@MainActivity, file) }
                        .onFailure { vm.reportInstallError("无法打开系统安装器：" + it.message) }
                }
            }
        }
        }
        receiveSharedFiles(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        notificationThreadId = intent.getStringExtra("threadId")
        receiveSharedFiles(intent)
    }

    private fun receiveSharedFiles(intent: Intent?) {
        if (intent == null || intent.action !in setOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)) return
        val sharedText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        val sharedTitle = intent.getStringExtra(Intent.EXTRA_TITLE).orEmpty()
        val uris = linkedSetOf<Uri>()
        intent.data?.let(uris::add)
        intent.clipData?.let { clip -> for (index in 0 until clip.itemCount) clip.getItemAt(index).uri?.let(uris::add) }
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)?.forEach(uris::add)
        } else {
            @Suppress("DEPRECATION")
            (intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM) ?: emptyList()).forEach(uris::add)
        }
        if (intent.action == Intent.ACTION_SEND) {
            runCatching { intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) }.getOrNull()?.let(uris::add)
        }
        if (sharedText.isNotBlank()) runCatching { vm.importSharedText(sharedText, sharedTitle) }
            .onFailure { vm.error = "添加网页或文字上下文失败：${it.message}" }
        if (uris.isEmpty()) {
            if (sharedText.isBlank()) vm.error = "分享内容中没有文件、网页链接或文字"
            else setIntent(Intent(this@MainActivity, MainActivity::class.java))
            return
        }
        receiveSharedUris(uris.toList())
    }

    private fun receiveSharedUris(uris: List<Uri>) {
        lifecycleScope.launch {
            for (uri in uris.take(20)) {
                var staged: File? = null
                runCatching {
                    withContext(Dispatchers.IO) {
                        val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                            ?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment.orEmpty().substringAfterLast(':').ifBlank { "shared-file" }
                        val safeName = name.substringAfterLast('/').substringAfterLast('\\')
                            .replace(Regex("[^A-Za-z0-9._-]"), "_").take(120).ifBlank { "shared-file" }
                        val directory = File(cacheDir, "shared-files").apply { mkdirs() }
                        val file = File(directory, "${java.util.UUID.randomUUID()}-$safeName")
                        staged = file
                        var total = 0L
                        contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { output ->
                            val buffer = ByteArray(128 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                check(total <= SshCodexClient.MAX_SHARED_FILE_BYTES) { "文件超过 512 MB" }
                                output.write(buffer, 0, count)
                            }
                        } } ?: error("无法读取分享的文件")
                        check(total > 0) { "分享的文件为空" }
                        Triple(file, name, contentResolver.getType(uri).orEmpty().ifBlank { "application/octet-stream" })
                    }
                }.onSuccess { (file, name, mime) ->
                    runCatching { vm.importSharedFile(file, name, mime) }
                        .onFailure { file.delete(); vm.error = "添加分享文件失败：${it.message}" }
                }.onFailure { staged?.delete(); vm.error = "接收分享文件失败：${it.message}" }
            }
            if (uris.size > 20) vm.error = "一次最多接收 20 个文件，已忽略其余文件"
            setIntent(Intent(this@MainActivity, MainActivity::class.java))
        }
    }
    override fun onResume() { super.onResume(); vm.onForeground() }
    override fun onStop() { vm.onBackground(); super.onStop() }
}

@Composable
private fun BrandMark(size: Int = 40) {
    Box(Modifier.size(size.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape((size / 2.4f).dp)),
        contentAlignment = Alignment.Center) {
        Text("A", color = MaterialTheme.colorScheme.onPrimary, fontSize = (size * 0.5f).sp,
            fontWeight = FontWeight.Bold, fontFamily = LocalAppFont.current.headingFontFamily)
    }
}

@Composable
private fun LineIcon(name: String, modifier: Modifier = Modifier.size(20.dp), color: Color = LocalContentColor.current) {
    val resource = when (name) {
        "paperclip" -> R.drawable.ic_material_attach_file
        "sliders" -> R.drawable.ic_material_tune
        "code" -> R.drawable.ic_material_code
        "chevron" -> R.drawable.ic_material_chevron_right
        "back" -> R.drawable.ic_material_arrow_back
        "sidebar" -> R.drawable.ic_material_menu_open
        "plus" -> R.drawable.ic_material_add
        "send", "paperplane" -> R.drawable.ic_material_north
        "north" -> R.drawable.ic_material_north
        "pause" -> R.drawable.ic_material_pause
        "play" -> R.drawable.ic_material_play_arrow
        "chevron-up" -> R.drawable.ic_material_expand_less
        "edit" -> R.drawable.ic_material_edit
        "folder" -> R.drawable.ic_material_folder
        "folder-plus" -> R.drawable.ic_material_add
        "file" -> R.drawable.ic_material_description
        "eye" -> R.drawable.ic_material_visibility
        "image" -> R.drawable.ic_media_image
        "video" -> R.drawable.ic_media_video
        "link" -> R.drawable.ic_material_link
        "more" -> R.drawable.ic_material_more_vert
        "search" -> R.drawable.ic_material_search
        "close" -> R.drawable.ic_material_close
        "stop" -> R.drawable.ic_material_stop
        "chat" -> R.drawable.ic_material_chat_bubble_outline
        "history" -> R.drawable.ic_material_history
        "refresh" -> R.drawable.ic_material_refresh
        "download" -> R.drawable.ic_material_download
        "upload" -> R.drawable.ic_material_upload
        "share" -> R.drawable.ic_material_share
        "check" -> R.drawable.ic_material_check
        "pin" -> R.drawable.ic_material_push_pin
        "archive" -> R.drawable.ic_material_archive
        "trash" -> R.drawable.ic_material_delete_outline
        "settings" -> R.drawable.ic_material_settings
        "arrow-up" -> R.drawable.ic_material_arrow_upward
        "arrow-right" -> R.drawable.ic_material_arrow_forward
        "save" -> R.drawable.ic_material_save
        "copy" -> R.drawable.ic_content_copy
        "manager" -> R.drawable.ic_manager_shield
        "bolt" -> R.drawable.ic_material_bolt
        "info" -> R.drawable.ic_material_info_outline
        else -> R.drawable.ic_material_info_outline
    }
    Icon(painterResource(resource), contentDescription = null, modifier = modifier, tint = color)
}

@Composable
internal fun ActionLabel(icon: String?, label: String, color: Color = Color.Unspecified, iconSize: androidx.compose.ui.unit.Dp = 16.dp,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    modifier: Modifier = Modifier) {
    val contentColor = if (color == Color.Unspecified) LocalContentColor.current else color
    if (icon == null) {
        Text(label, modifier, color = contentColor, fontSize = fontSize)
    } else {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LineIcon(icon, Modifier.size(iconSize), contentColor)
            Text(label, color = contentColor, fontSize = fontSize)
        }
    }
}

@Composable
private fun MutedText(value: String, modifier: Modifier = Modifier) {
    Text(value, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun ErrorText(error: String) {
    var expanded by remember(error) { mutableStateOf(false) }
    AnimatedVisibility(error.isNotBlank(), enter = fadeIn(tween(150)) + expandVertically(),
        exit = fadeOut(tween(120)) + shrinkVertically()) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp),
            modifier = Modifier.animateContentSize(tween(180))) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("!", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 8.dp))
                    Text("操作未完成", Modifier.weight(1f), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                    TextButton({ expanded = !expanded }) {
                        ActionLabel(if (expanded) "chevron-up" else "chevron", if (expanded) "收起" else "查看详情", iconSize = 14.dp, fontSize = 12.sp)
                    }
                }
                AnimatedVisibility(expanded, enter = fadeIn(tween(140)) + expandVertically(),
                    exit = fadeOut(tween(100)) + shrinkVertically()) {
                    SelectionContainer { Text(error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 150.dp).verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) }
                }
            }
        }
    }
}

@Composable
private fun ConnectionScreen(vm: MobileViewModel, connect: () -> Unit, importKey: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BrandMark()
            Text("Andri", fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Text("工作，随你而行。", fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.8).sp, fontFamily = LocalAppFont.current.headingFontFamily)
        Text("从手机继续对话，让任务在服务器上运行。", color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp, lineHeight = 22.sp)
        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MutedText("服务器连接")
                ConnectionField("服务器地址", vm.host, { vm.host = it }, !vm.connecting)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ConnectionField("端口", vm.port, { vm.port = it }, !vm.connecting, Modifier.weight(1f), true)
                    ConnectionField("用户名", vm.username, { vm.username = it }, !vm.connecting, Modifier.weight(2f))
                }
                ConnectionField("工作目录", vm.cwd, { vm.cwd = it }, !vm.connecting)
            }
        }
        Surface(onClick = importKey, enabled = !vm.connecting, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center) { Text("SSH", color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                Column(Modifier.weight(1f)) {
                    Text(if (vm.privateKey.isBlank()) "导入 SSH 私钥" else "SSH 私钥已就绪", fontWeight = FontWeight.Medium)
                    MutedText(if (vm.privateKey.isBlank()) "选择手机中的私钥文件" else "点击更换私钥")
                }
                Text("›", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (vm.privateKey.isNotBlank()) OutlinedTextField(vm.passphrase, { vm.passphrase = it }, label = { Text("私钥口令（如有）") },
            modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(14.dp), enabled = !vm.connecting)
        Button(connect, enabled = vm.privateKey.isNotBlank() && !vm.connecting,
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) {
            if (vm.connecting) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else { Text("连接工作区", fontSize = 16.sp); Spacer(Modifier.weight(1f)); Text("→", fontSize = 22.sp) }
        }
        if (vm.connecting) TextButton(vm::cancelConnection) { ActionLabel("close", "取消连接") }
        TextButton(vm::openHistory) { ActionLabel("history", "历史版本与恢复下载 · v" + BuildConfig.VERSION_NAME) }
        SettingsEntry(vm)
        MutedText("连接前验证服务器身份 · 中转密钥留在服务器")
        ErrorText(vm.error)

    }
}

@Composable
private fun ConnectionField(label: String, value: String, change: (String) -> Unit, enabled: Boolean,
    modifier: Modifier = Modifier, numeric: Boolean = false) {
    TextField(value, change, modifier.fillMaxWidth(), label = { Text(label, fontSize = 12.sp) }, singleLine = true,
        enabled = enabled, shape = RoundedCornerShape(12.dp),
        textStyle = MaterialTheme.typography.bodyMedium,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
        colors = TextFieldDefaults.colors(focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent))
}

@Composable
private fun AppMenu(vm: MobileViewModel, thread: CodexThread? = null, openWorkspace: (() -> Unit)? = null) {
    var expanded by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var renameDialog by remember(thread?.id) { mutableStateOf(false) }
    var titleDraft by remember(thread?.id) { mutableStateOf(thread?.title.orEmpty()) }
    Box {
        BadgedBox(badge = { if (vm.requests.isNotEmpty()) Badge { Text(vm.requests.size.toString()) } }) {
            IconButton({ expanded = true }, modifier = Modifier.semantics { contentDescription = "更多选项" }) { LineIcon("more") }
        }
        DropdownMenu(expanded, { expanded = false }, shape = RoundedCornerShape(18.dp),
            containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp,
            shadowElevation = 8.dp, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            if (vm.requests.isNotEmpty()) DropdownMenuItem(text = { Text("待处理问答与审批 · ${vm.requests.size}") },
                onClick = { expanded = false; vm.openPendingRequest() })
            if (thread != null) DropdownMenuItem(leadingIcon = { LineIcon("edit") }, text = { Text("修改对话名称") }, enabled = true,
                onClick = { expanded = false; titleDraft = thread.title; renameDialog = true })
            if (openWorkspace != null) DropdownMenuItem(leadingIcon = { LineIcon("folder") }, text = { Text("工作区") },
                onClick = { expanded = false; openWorkspace() })
            DropdownMenuItem(leadingIcon = { LineIcon("refresh") }, text = { Text("刷新") }, enabled = vm.connected && !vm.operationPending("刷新对话", null), onClick = { expanded = false; vm.refresh() })
            DropdownMenuItem(leadingIcon = { LineIcon("settings") }, text = { Text("设置") }, onClick = { expanded = false; settingsOpen = true })
            DropdownMenuItem(leadingIcon = { LineIcon("close", color = MaterialTheme.colorScheme.error) },
                text = { Text("断开服务器", color = MaterialTheme.colorScheme.error) }, enabled = true, onClick = { expanded = false; vm.disconnect() })
        }
    }
    if (renameDialog && thread != null) AlertDialog(
        onDismissRequest = { renameDialog = false },
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("修改对话名称", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            OutlinedTextField(titleDraft, { titleDraft = it.take(120) }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, label = { Text("对话名称") }, shape = RoundedCornerShape(12.dp))
        },
        confirmButton = {
            Button(onClick = { vm.renameActiveThread(titleDraft); renameDialog = false },
                enabled = vm.connected && !vm.operationPending("修改对话名称", thread.id) && titleDraft.isNotBlank() && titleDraft.trim() != thread.title,
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = { renameDialog = false }, enabled = true) { Text("取消") } }
    )
    if (settingsOpen) SettingsHome(vm) { settingsOpen = false }
}

@Composable
private fun AddContextDialog(vm: MobileViewModel, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("添加网页或文字") },
        text = { Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(title, { title = it }, label = { Text("名称（可选）") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(text, { text = it }, label = { Text("链接或文字") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            if (error.isNotBlank()) Text(error, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
        } }, confirmButton = { TextButton({
            runCatching { vm.importSharedText(text, title) }.onSuccess { onDismiss() }
                .onFailure { error = it.message ?: "添加失败，请重试" }
        }, enabled = text.isNotBlank()) { Text("添加") } }, dismissButton = { TextButton(onDismiss) { Text("取消") } })
}

@Composable
private fun AttachmentRow(label: String, icon: String, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        LineIcon(icon, Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
        Text(label, Modifier.weight(1f).padding(start = 8.dp), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        IconButton(onRemove, Modifier.semantics { contentDescription = "移除 $label" }) { LineIcon("close", Modifier.size(18.dp)) }
    }
}

// The producer assigns value below; Compose lint misses assignments across withContext.
@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
private fun AttachmentThumbnail(source: String, onClick: (() -> Unit)? = null) {
    ChatImage(source, compact = true, onClick = onClick, modifier = Modifier.size(48.dp))
}

@Composable
private fun WorkspaceBrowser(
    initialUrl: String = "",
    onAdd: ((String, String) -> Unit)?,
    modifier: Modifier = Modifier,
    session: WorkspaceSessionState? = null,
    onSession: (((WorkspaceSessionState) -> WorkspaceSessionState) -> Unit)? = null,
    browserRequest: WorkspaceBrowserRequest? = null,
    onBrowserResult: ((String, JSONObject) -> Unit)? = null
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    var address by rememberSaveable(initialUrl) { mutableStateOf(session?.browserAddress?.ifBlank { initialUrl } ?: initialUrl) }
    var currentUrl by rememberSaveable(initialUrl) { mutableStateOf(session?.browserUrl.orEmpty()) }
    var browserOpened by rememberSaveable(initialUrl) { mutableStateOf(initialUrl.isNotBlank() || session?.browserUrl?.isNotBlank() == true) }
    var title by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var extracting by remember { mutableStateOf(false) }
    var navigation by remember { mutableIntStateOf(0) }
    val browserErrors = remember { mutableStateListOf<String>() }
    val browserBundle = rememberSaveable(initialUrl) { Bundle() }
    val restoredX = remember(initialUrl) { browserBundle.getInt("andri.scrollX", session?.browserScrollX ?: 0) }
    val restoredY = remember(initialUrl) { browserBundle.getInt("andri.scrollY", session?.browserScrollY ?: 0) }
    var restoreScroll by remember(initialUrl) { mutableStateOf(true) }
    val pageView = remember(context) {
        WebView(context).apply {
            outlineProvider = android.view.ViewOutlineProvider.BOUNDS
            clipToOutline = true
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            settings.safeBrowsingEnabled = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    workspaceBrowserUrl(request.url.toString()) == null

                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    navigation++
                    extracting = false
                    loading = true
                    pageProgress = 0
                    error = ""
                    title = ""
                    browserErrors.clear()
                    if (workspaceBrowserUrl(url) == null) {
                        view.stopLoading()
                        error = "无法打开此地址"
                        loading = false
                        return
                    }
                    currentUrl = url
                    address = url
                }

                override fun onPageFinished(view: WebView, url: String) {
                    if (url != view.url || workspaceBrowserUrl(url) == null) return
                    loading = false
                    currentUrl = url
                    title = view.title.orEmpty()
                    canGoBack = view.canGoBack()
                    view.saveState(browserBundle)
                    onSession?.invoke { it.copy(browserUrl = url, browserAddress = address).updateActiveLocation(url) }
                    if (restoreScroll) {
                        restoreScroll = false
                        view.post { view.scrollTo(restoredX, restoredY) }
                    }
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, detail: android.webkit.WebResourceError) {
                    if (browserErrors.size < 30) browserErrors.add("${if (request.isForMainFrame) "主文档" else "资源"}加载失败：${detail.description}（${request.url.host.orEmpty()}）")
                    if (request.isForMainFrame) {
                        error = "无法打开网页：${detail.description}"
                        loading = false
                        canGoBack = view.canGoBack()
                    }
                }

                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: android.webkit.WebResourceResponse) {
                    if (browserErrors.size < 30 && response.statusCode >= 400)
                        browserErrors.add("HTTP ${response.statusCode}：${request.url}")
                    if (request.isForMainFrame) {
                        error = "无法打开网页（HTTP ${response.statusCode}）"
                        loading = false
                    }
                }

                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                    if (workspaceBrowserUrl(url) != null) {
                        if (url != currentUrl) {
                            navigation++
                            extracting = false
                        }
                        currentUrl = url
                        address = url
                        canGoBack = view.canGoBack()
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) { pageProgress = newProgress }
                override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                    if (message.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR && browserErrors.size < 30)
                        browserErrors.add("Console: ${message.message()}（${message.sourceId()}:${message.lineNumber()}）")
                    return true
                }
            }
        }
    }
    DisposableEffect(pageView) {
        fun saveBrowser() {
            pageView.saveState(browserBundle)
            browserBundle.putInt("andri.scrollX", pageView.scrollX)
            browserBundle.putInt("andri.scrollY", pageView.scrollY)
            onSession?.invoke { it.copy(browserUrl = currentUrl, browserAddress = address,
                browserScrollX = pageView.scrollX, browserScrollY = pageView.scrollY).updateActiveLocation(currentUrl) }
        }
        pageView.setOnScrollChangeListener { _, x, y, _, _ ->
            browserBundle.putInt("andri.scrollX", x)
            browserBundle.putInt("andri.scrollY", y)
        }
        val lifecycle = (context as? androidx.lifecycle.LifecycleOwner)?.lifecycle
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) saveBrowser()
        }
        lifecycle?.addObserver(observer)
        onDispose {
            lifecycle?.removeObserver(observer)
            saveBrowser()
            navigation++
            pageView.stopLoading()
            pageView.destroy()
        }
    }
    LaunchedEffect(pageView, initialUrl) {
        val targetUrl = workspaceBrowserUrl(currentUrl.ifBlank { initialUrl })
        // onPageFinished persists the current URL into the active workspace tab.
        // That changes initialUrl and restarts this effect. The WebView is already
        // at that URL, so restoring/reloading it here can flash the page and leave
        // a blank surface while the duplicate navigation runs.
        if (targetUrl != null && pageView.url == targetUrl) {
            canGoBack = pageView.canGoBack()
            browserOpened = true
            return@LaunchedEffect
        }
        val restored = if (!browserBundle.isEmpty) pageView.restoreState(browserBundle) else null
        if (restored != null) {
            canGoBack = pageView.canGoBack()
            browserOpened = true
        } else targetUrl?.let(pageView::loadUrl)
    }

    LaunchedEffect(pageView, browserRequest?.id, currentUrl, loading, pageProgress) {
        val request = browserRequest ?: return@LaunchedEffect
        if (loading || pageProgress < 100 || pageView.url.isNullOrBlank()) return@LaunchedEffect
        if (!browserOpened || currentUrl.isBlank()) {
            onBrowserResult?.invoke(request.id, workspaceBrowserToolResult(false,
                "工作区网页标签当前没有打开网页。先使用 workspace_open 打开要测试的 URL，再调用浏览器检查。"))
            return@LaunchedEffect
        }
        when (request.action) {
            "screenshot" -> {
                val width = pageView.width
                val height = pageView.height
                if (width <= 0 || height <= 0) {
                    onBrowserResult?.invoke(request.id, workspaceBrowserToolResult(false, "网页视图还没有完成布局，暂时无法截图。"))
                } else runCatching {
                    val scale = minOf(1f, 960f / maxOf(width, height))
                    val bitmap = Bitmap.createBitmap((width * scale).toInt().coerceAtLeast(1),
                        (height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    android.graphics.Canvas(bitmap).apply { scale(scale, scale); pageView.draw(this) }
                    val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 68, it) }.toByteArray()
                    bitmap.recycle()
                    val image = JSONObject().put("type", "inputImage")
                        .put("imageUrl", "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP))
                    JSONObject().put("success", true).put("contentItems", JSONArray()
                        .put(JSONObject().put("type", "inputText").put("text", "工作区网页截图：$currentUrl"))
                        .put(image))
                }.onSuccess { onBrowserResult?.invoke(request.id, it) }
                    .onFailure { onBrowserResult?.invoke(request.id, workspaceBrowserToolResult(false, "网页截图失败：${it.message.orEmpty()}")) }
                return@LaunchedEffect
            }
            "refresh" -> {
                pageView.reload()
                onBrowserResult?.invoke(request.id, workspaceBrowserToolResult(true, "已刷新网页：$currentUrl"))
                return@LaunchedEffect
            }
            "back" -> {
                if (pageView.canGoBack()) {
                    pageView.goBack()
                    onBrowserResult?.invoke(request.id, workspaceBrowserToolResult(true, "已返回上一页。"))
                } else onBrowserResult?.invoke(request.id, workspaceBrowserToolResult(false, "当前网页没有可返回的历史记录。"))
                return@LaunchedEffect
            }
        }
        val args = request.arguments.toString()
        val js = when (request.action) {
            "inspect" -> """(function(){var vis=function(e){var r=e.getBoundingClientRect(),s=getComputedStyle(e);return r.width>0&&r.height>0&&s.visibility!=='hidden'&&s.display!=='none'};var els=[].slice.call(document.querySelectorAll('a,button,input,textarea,select,[role=button],[onclick]')).filter(vis).slice(0,40).map(function(e){return {tag:e.tagName.toLowerCase(),id:e.id||'',name:e.name||'',type:e.type||'',text:(e.innerText||e.getAttribute('aria-label')||e.placeholder||e.value||'').trim().replace(/\\s+/g,' ').slice(0,90),placeholder:e.placeholder||'',href:e.href||'',disabled:!!e.disabled}});return JSON.stringify({success:true,url:location.href,title:document.title,readyState:document.readyState,viewport:{width:innerWidth,height:innerHeight},text:(document.body&&document.body.innerText||'').slice(0,8000),elements:els})})()"""
            "click" -> """(function(a){try{var e=a.selector?document.querySelector(a.selector):null;if(!e){var q=(a.text||'').trim().toLowerCase();e=[].slice.call(document.querySelectorAll('button,a,[role=button],input[type=button],input[type=submit]')).find(function(x){return (x.innerText||x.getAttribute('aria-label')||x.value||'').trim().toLowerCase()===q})}if(!e)return JSON.stringify({success:false,error:'没有找到匹配的按钮或链接'});if(e.disabled||e.getAttribute('aria-disabled')==='true')return JSON.stringify({success:false,error:'目标控件已禁用'});e.click();return JSON.stringify({success:true,result:'已点击 '+(e.innerText||e.getAttribute('aria-label')||e.tagName)})}catch(e){return JSON.stringify({success:false,error:String(e)})}})(ARGS)""".replace("ARGS", args)
            "fill" -> """(function(a){try{var e=document.querySelector(a.selector);if(!e)return JSON.stringify({success:false,error:'没有找到 '+a.selector});var p=e instanceof HTMLTextAreaElement?HTMLTextAreaElement.prototype:e instanceof HTMLInputElement?HTMLInputElement.prototype:null;if(p){var d=Object.getOwnPropertyDescriptor(p,'value');if(d&&d.set)d.set.call(e,a.value);else e.value=a.value}else e.value=a.value;e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}));return JSON.stringify({success:true,result:'已填写 '+a.selector})}catch(e){return JSON.stringify({success:false,error:String(e)})}})(ARGS)""".replace("ARGS", args)
            "press" -> """(function(a){try{var e=document.querySelector(a.selector);if(!e)return JSON.stringify({success:false,error:'没有找到 '+a.selector});e.focus();['keydown','keypress','keyup'].forEach(function(t){e.dispatchEvent(new KeyboardEvent(t,{key:a.key,bubbles:true,cancelable:true}))});if(a.key==='Enter'&&e.form)e.form.requestSubmit();return JSON.stringify({success:true,result:'已向 '+a.selector+' 发送按键 '+a.key})}catch(e){return JSON.stringify({success:false,error:String(e)})}})(ARGS)""".replace("ARGS", args)
            "scroll" -> """(function(a){try{var e=a.selector?document.querySelector(a.selector):null;if(a.selector&&!e)return JSON.stringify({success:false,error:'没有找到 '+a.selector});(e||window).scrollBy({top:Number(a.deltaY)||600,behavior:'smooth'});return JSON.stringify({success:true,result:'网页已滚动'})}catch(e){return JSON.stringify({success:false,error:String(e)})}})(ARGS)""".replace("ARGS", args)
            else -> "JSON.stringify({success:false,error:'不支持的操作'})"
        }
        pageView.evaluateJavascript(js) { raw ->
            val result = runCatching {
                val value = JSONTokener(raw ?: "null").nextValue()
                JSONObject(value as? String ?: "{}")
            }.getOrElse { JSONObject().put("success", false).put("error", "网页返回了无法解析的结果") }
            if (request.action == "inspect") result.put("consoleErrors", JSONArray(browserErrors.takeLast(15).map { it.take(240) }))
            onBrowserResult?.invoke(request.id, workspaceBrowserToolResult(result.optBoolean("success"), result.toString().take(24_000)))
        }
    }

    fun openAddress() {
        val entered = address.trim()
        val url = workspaceBrowserUrl(if ("://" in entered) entered else "https://$entered")
        if (url == null) error = "请输入有效的网址"
        else {
            keyboard?.hide()
            browserOpened = true
            restoreScroll = false
            pageView.loadUrl(url)
        }
    }

    fun addCurrentPage() {
        val add = onAdd ?: return
        extracting = true
        val request = navigation
        val expectedUrl = currentUrl
        pageView.evaluateJavascript("(function(){return JSON.stringify({title:document.title,url:location.href,text:document.body?document.body.innerText.slice(0,24000):''})})()") { raw ->
            if (navigation != request) return@evaluateJavascript
            extracting = false
            runCatching {
                val json = JSONTokener(raw ?: "null").nextValue() as? String ?: error("页面没有返回可读内容")
                JSONObject(json)
            }.onSuccess { page ->
                val url = page.text("url")
                val text = page.text("text").take(24_000)
                if (url != expectedUrl) error = "网页已切换，请重试"
                else if (text.isBlank()) error = "页面没有可读取的正文"
                else {
                    val label = page.text("title").ifBlank { url }
                    add(label, "网页标题：$label\n网页地址：$url\n页面文字：\n$text")
                }
            }.onFailure { error = "读取页面失败：${it.message}" }
        }
    }

    Column(modifier.fillMaxSize().clipToBounds()) {
        Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (browserOpened) IconButton({ pageView.goBack() }, enabled = canGoBack,
                    modifier = Modifier.semantics { contentDescription = "返回上一网页" }) { LineIcon("back", Modifier.size(18.dp)) }
                else Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    LineIcon("link", Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                }
                BasicTextField(address, { address = it }, Modifier.weight(1f).heightIn(min = 48.dp)
                    .semantics { contentDescription = "网页地址" }, singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Go),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { openAddress() }),
                    decorationBox = { field -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        if (address.isBlank()) Text("输入网址", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        field()
                    } })
                IconButton({
                    if (loading) { pageView.stopLoading(); loading = false }
                    else if (currentUrl.isNotBlank() && address.trim() == currentUrl) pageView.reload()
                    else openAddress()
                }, enabled = address.isNotBlank(), modifier = Modifier.semantics {
                    contentDescription = when { loading -> "停止加载"; currentUrl.isNotBlank() && address.trim() == currentUrl -> "刷新网页"; else -> "打开网页" }
                }) {
                    if (loading) SmallProgress("正在加载网页")
                    else LineIcon(if (currentUrl.isNotBlank() && address.trim() == currentUrl) "refresh" else "chevron", Modifier.size(18.dp))
                }
            }
        }
        if (loading) LinearProgressIndicator(progress = { pageProgress / 100f }, modifier = Modifier.fillMaxWidth())
        if (browserOpened && currentUrl.isNotBlank()) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(title.ifBlank { currentUrl }, Modifier.weight(1f), fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (onAdd != null) TextButton(::addCurrentPage, enabled = !loading && !extracting && error.isBlank()) {
                if (extracting) SmallProgress("正在读取网页正文") else ActionLabel("plus", "引用正文", iconSize = 16.dp, fontSize = 12.sp)
            }
        }
        if (error.isNotBlank()) Text(error, Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            if (browserOpened) AndroidView(factory = { pageView }, modifier = Modifier.fillMaxSize().clipToBounds())
            else Column(Modifier.align(Alignment.Center).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                        LineIcon("link", Modifier.size(28.dp), MaterialTheme.colorScheme.primary)
                    }
                }
                Text("浏览网页", fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Text(if (onAdd != null) "输入网址，浏览后可引用正文到聊天" else "在上方输入网址",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun workspaceBrowserUrl(value: String): String? = runCatching {
    val uri = URI(value)
    value.takeIf {
        (uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true)) &&
            !uri.host.isNullOrBlank() && uri.rawUserInfo == null
    }
}.getOrNull()

private fun workspaceBrowserToolResult(success: Boolean, text: String): JSONObject = JSONObject()
    .put("success", success)
    .put("contentItems", JSONArray().put(JSONObject().put("type", "inputText").put("text", text)))

@Composable
private fun ContextAction(title: String, detail: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(detail, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun GlobalInstructionsDialog(vm: MobileViewModel, dismiss: () -> Unit) {
    val document = vm.globalInstructionsDocument
    SettingsDetail(onDismissRequest = dismiss,
        title = { Text("全局指令") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MutedText("统一设置回答习惯和工作要求，适用于此服务器账号下的新对话。已有任务不会重启。")
                if (vm.globalInstructionsBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                document?.let {
                    Text(it.path, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (it.path.endsWith("/AGENTS.override.md")) MutedText("正在编辑优先使用的覆盖文件；清空后会恢复 AGENTS.md 中的指令。")
                    OutlinedTextField(vm.globalInstructionsDraft, vm::editGlobalInstructions,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 280.dp),
                        enabled = true, label = { Text("给助手的长期要求") },
                        placeholder = { Text("例如：默认使用中文；修改前先阅读相关代码。") },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp), shape = RoundedCornerShape(16.dp))
                    MutedText("保存前会检查其他修改，并备份已有指令。最多 32 KiB。")
                }
                if (vm.globalInstructionsError.isNotBlank()) {
                    Text(vm.globalInstructionsError, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    TextButton(vm::loadGlobalInstructions, enabled = !vm.globalInstructionsBusy) { ActionLabel("refresh", "重新读取服务器内容") }
                }
                if (vm.globalInstructionsMessage.isNotBlank()) Text(vm.globalInstructionsMessage, fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
            }
        },
        confirmButton = { TextButton(vm::saveGlobalInstructions, enabled = !vm.globalInstructionsBusy && document != null &&
            vm.globalInstructionsDraft != document.content) { ActionLabel("save", if (vm.globalInstructionsBusy) "处理中…" else "保存") } },
        dismissButton = { TextButton(dismiss) { ActionLabel(null, "关闭") } })
}

@Composable
private fun ExecutionSettingsDialog(vm: MobileViewModel, dismiss: () -> Unit) {
    val dialogScope = rememberCoroutineScope()
    val original = vm.currentExecution
    val root = WORKSPACE_ROOT
    var path by remember { mutableStateOf(if (original.cwd.trimEnd('/') == "/home/ubuntu") root else original.cwd) }
    var mode by remember { mutableStateOf(original.mode) }
    var effort by remember { mutableStateOf(original.effort) }
    var selectedFile by remember { mutableStateOf<String?>(null) }
    var creatingFolder by remember { mutableStateOf(false) }
    var folderName by remember { mutableStateOf("") }
    val active = vm.activeId
    val locked = active != null && (active in vm.running || active in vm.sending)
    LaunchedEffect(Unit) { vm.browseWorkspace(root) }
    SettingsDetail(onDismissRequest = dismiss,
        title = { Text("工作区与权限") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MutedText(if (active == null) "新对话的默认设置" else "只应用到当前对话")
                Text("项目归属：${projectNameForPath(path)}（根据所选工作区自动设置）",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(14.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LineIcon("folder", Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
                        Text(vm.workspaceListing?.path ?: root, Modifier.weight(1f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TextButton({ vm.browseWorkspace(root) }, enabled = vm.connected && root != (vm.workspaceListing?.path ?: root), contentPadding = PaddingValues(horizontal = 6.dp)) { ActionLabel("folder", "根目录") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ path = vm.workspaceListing?.path ?: path; selectedFile = null }, enabled = vm.workspaceListing != null) { ActionLabel("check", "选择此目录") }
                    TextButton({ creatingFolder = !creatingFolder; folderName = "" }, enabled = !vm.workspaceCreating) { ActionLabel(if (creatingFolder) "close" else "folder-plus", if (creatingFolder) "取消新建" else "新建项目") }
                }
                if (creatingFolder) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(folderName, { folderName = it }, Modifier.weight(1f), singleLine = true, enabled = vm.connected,
                        label = { Text("新项目文件夹名称") }, textStyle = MaterialTheme.typography.bodySmall)
                    TextButton({
                        val selectedAtStart = path
                        val nameAtStart = folderName
                        vm.createWorkspaceFolder(nameAtStart) { created ->
                            if (dialogScope.isActive && path == selectedAtStart && folderName == nameAtStart) {
                                path = created
                                selectedFile = null
                                creatingFolder = false
                            }
                        }
                    },
                        enabled = vm.connected && !vm.workspaceCreating && folderName.isNotBlank()) { ActionLabel("folder-plus", "创建") }
                }
                if (vm.workspaceBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                vm.workspaceListing?.let { listing ->
                    Text("工作区内容", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    TextButton({ vm.browseWorkspace(listing.path.substringBeforeLast('/').ifBlank { "/" }) }, enabled = vm.connected && listing.path != "/") { ActionLabel("arrow-up", "上一级") }
                    Column(Modifier.heightIn(max = 190.dp).verticalScroll(rememberScrollState())) {
                        if (listing.children.isEmpty() && listing.files.isEmpty()) MutedText("此目录为空，可以直接新建项目")
                        listing.children.forEach { child ->
                            val childPath = listing.path.trimEnd('/') + "/" + child
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton({ vm.browseWorkspace(childPath) }, enabled = vm.connected, modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp)) {
                                    LineIcon("folder", Modifier.size(17.dp), MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Text(child, Modifier.fillMaxWidth(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                TextButton({ path = childPath; selectedFile = null }, enabled = vm.connected, contentPadding = PaddingValues(horizontal = 6.dp)) { ActionLabel(if (path == childPath) "check" else "folder", if (path == childPath) "已选择" else "选择") }
                            }
                        }
                        listing.files.forEach { file ->
                            TextButton({ path = listing.path; selectedFile = file }, enabled = vm.connected, modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 8.dp)) {
                                LineIcon("file", Modifier.size(17.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(8.dp))
                                Text(file, Modifier.fillMaxWidth(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Text("已选工作区：$path", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                selectedFile?.let { MutedText("已选择文件：$it\r\n将使用它所在的目录作为工作区") }
                HorizontalDivider()
                Text("执行模式", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                ExecutionMode.entries.forEach { option ->
                    Surface(onClick = { mode = option }, enabled = vm.connected, shape = RoundedCornerShape(12.dp),
                        color = if (mode == option) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent) {
                        Row(Modifier.fillMaxWidth().padding(end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(mode == option, onClick = null, modifier = Modifier.padding(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(option.label, fontSize = 14.sp)
                                Text(option.description, fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                val effortOptions = vm.reasoningEfforts(vm.model)
                ReasoningEffortSlider(effort, effortOptions, vm.model, true) { effort = it }
                if (locked || (active != null && vm.hasPendingExecution(active))) MutedText("当前任务继续使用原设置；保存后从下一次发送或排队任务启动时生效。")
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                if (vm.workspaceError.isNotBlank()) Text(vm.workspaceError, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                if (vm.workspaceStatus.isNotBlank()) MutedText(vm.workspaceStatus)
                TextButton({
                    val submitted = ExecutionOptions(path.trim(), mode, effort)
                    vm.saveExecution(submitted) {
                        if (dialogScope.isActive && vm.activeId == active && submitted == ExecutionOptions(path.trim(), mode, effort)) dismiss()
                    }
                },
                    enabled = vm.connected && (active ?: "__defaults__") !in vm.executionSaving && path.startsWith("/")) { ActionLabel("save", if ((active ?: "__defaults__") in vm.executionSaving) "保存中…" else "保存到下次执行") }
            }
        },
        dismissButton = { TextButton(dismiss) { ActionLabel(null, "取消") } })
}

private fun reasoningEffortLabel(value: String): String = when (value) {
    "low" -> "低"
    "medium" -> "标准"
    "high" -> "高"
    "xhigh" -> "很高"
    "max" -> "极高"
    "ultra" -> "Ultra"
    else -> value
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReasoningEffortSlider(value: String, options: List<String>, model: String, enabled: Boolean, onChange: (String) -> Unit) {
    val index = options.indexOf(value).coerceAtLeast(0)
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val dragging by interaction.collectIsDraggedAsState()
    var position by remember(model, options) { mutableFloatStateOf(index.toFloat()) }
    val visualPosition by animateFloatAsState(if (dragging) position else index.toFloat(),
        animationSpec = if (dragging) snap() else tween(220, easing = FastOutSlowInEasing), label = "effort-position")
    val thumbScale by animateFloatAsState(if (dragging) 1.08f else 1f, tween(120), label = "effort-thumb")
    fun selectPosition(target: Float) {
        position = target.coerceIn(0f, options.lastIndex.toFloat())
        onChange(options[position.roundToInt()])
    }
    LaunchedEffect(index, dragging) { if (!dragging) position = index.toFloat() }
    Surface(shape = RoundedCornerShape(20.dp), color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)) {
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 6.dp)) {
            Box(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 44.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(reasoningEffortLabel(value), fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, color = colors.primary)
                    Text(model, Modifier.padding(top = 2.dp), fontSize = 13.sp, lineHeight = 18.sp,
                        color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { onChange(if ("medium" in options) "medium" else options.first()) },
                    enabled = enabled, modifier = Modifier.align(Alignment.TopEnd).size(44.dp).semantics { contentDescription = "恢复默认推理强度" }) {
                    Canvas(Modifier.size(18.dp)) {
                        val unit = size.width / 24f
                        val color = colors.onSurfaceVariant.copy(alpha = if (enabled) 1f else .45f)
                        drawArc(color, 215f, 300f, false, Offset(5f * unit, 5f * unit),
                            androidx.compose.ui.geometry.Size(14f * unit, 14f * unit), style = Stroke(1.5f * unit, cap = StrokeCap.Round))
                        drawPath(Path().apply { moveTo(4f * unit, 9f * unit); lineTo(4f * unit, 4f * unit); lineTo(9f * unit, 4f * unit) },
                            color, style = Stroke(1.5f * unit, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                    }
                }
            }
            Slider(value = visualPosition, onValueChange = ::selectPosition,
                onValueChangeFinished = { position = index.toFloat() }, interactionSource = interaction,
                valueRange = 0f..options.lastIndex.toFloat(), enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).onPreviewKeyEvent { event ->
                    if (!enabled || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val target = when (event.key) {
                        Key.DirectionRight, Key.DirectionUp -> index + 1
                        Key.DirectionLeft, Key.DirectionDown -> index - 1
                        Key.MoveHome -> 0
                        Key.MoveEnd -> options.lastIndex
                        else -> return@onPreviewKeyEvent false
                    }
                    selectPosition(target.toFloat()); true
                }.semantics {
                    contentDescription = "模型推理强度滑块"
                    stateDescription = reasoningEffortLabel(value)
                    progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..options.lastIndex.toFloat(), options.size - 2)
                    setProgress { target ->
                        if (!enabled) false else { selectPosition(target.roundToInt().toFloat()); true }
                    }
                },
                thumb = {
                    Box(Modifier.size(34.dp).graphicsLayer {
                        alpha = if (enabled) 1f else .45f
                        scaleX = thumbScale; scaleY = thumbScale
                    }
                        .shadow(2.dp, CircleShape).background(colors.surface, CircleShape)
                        .border(1.dp, Color(0xFFF0EEEB), CircleShape))
                },
                track = {
                    Canvas(Modifier.fillMaxWidth().height(30.dp).graphicsLayer { alpha = if (enabled) 1f else .45f }) {
                        val centerY = size.height / 2f
                        drawLine(Color(0xFFF0E8E1), Offset(0f, centerY), Offset(size.width, centerY), size.height, StrokeCap.Round)
                        drawLine(Color(0xFFB88365),
                            Offset(0f, centerY), Offset(size.width * visualPosition / options.lastIndex, centerY), size.height, StrokeCap.Round)
                        options.indices.forEach { tick ->
                            drawCircle(if (tick <= visualPosition) Color(0xFFE4C8B6) else Color(0xFFC3B3A7), 2.5.dp.toPx(),
                                Offset(size.width * tick / options.lastIndex, centerY))
                        }
                    }
                })
        }
    }
}

@Composable
private fun ModelPicker(vm: MobileViewModel, enabled: Boolean = true) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(onClick = { expanded = true }, enabled = enabled, shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant) {
            Row(Modifier.padding(horizontal = 12.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(vm.model, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text("⌄", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        DropdownMenu(expanded, { expanded = false }, shape = RoundedCornerShape(18.dp),
            containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp,
            shadowElevation = 8.dp, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            vm.availableModels.forEach { value ->
                DropdownMenuItem(leadingIcon = { LineIcon("sliders") }, text = { Text(value + if (value == vm.model) "  ✓" else "") }, enabled = enabled,
                    onClick = { vm.selectModel(value); expanded = false })
            }
        }
    }
}

@Composable
private fun UpdateReminder(vm: MobileViewModel, enabled: Boolean) {
    var reminder by remember { mutableStateOf<UpdateInfo?>(null) }
    var visible by remember { mutableStateOf(false) }
    val info = vm.updateInfo
    val allowed = enabled && vm.connected && !vm.updateDialog && !vm.historyDialog && vm.visibleRequestId == null
    val accessibility = androidx.compose.ui.platform.LocalAccessibilityManager.current
    val timeout = accessibility?.calculateRecommendedTimeoutMillis(4_000L,
        containsIcons = true, containsText = true, containsControls = true) ?: 4_000L
    LaunchedEffect(info?.versionCode, allowed, timeout) {
        visible = false
        if (allowed && info != null && vm.shouldRemindUpdate(info)) {
            reminder = info
            vm.markUpdateReminded(info)
            visible = true
            delay(timeout)
            visible = false
        }
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp, vertical = 72.dp),
        contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(visible && allowed, enter = fadeIn(tween(150)) + slideInVertically(tween(180)) { -it / 2 },
            exit = fadeOut(tween(120))) {
            reminder?.let { update ->
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), shadowElevation = 1.dp,
                    modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }) {
                    Row(Modifier.widthIn(max = 320.dp).heightIn(min = 48.dp).padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        LineIcon("download", Modifier.size(16.dp), MaterialTheme.colorScheme.primary)
                        Text("新版本 ${update.versionName}", Modifier.weight(1f, fill = false).padding(start = 8.dp),
                            fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TextButton({ visible = false; vm.openUpdates() }, contentPadding = PaddingValues(horizontal = 10.dp)) {
                            Text("查看", fontSize = 13.sp)
                        }
                        IconButton({ visible = false }, Modifier.size(40.dp).semantics { contentDescription = "忽略本次更新提醒" }) {
                            LineIcon("close", Modifier.size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallProgress(label: String, modifier: Modifier = Modifier.size(14.dp)) {
    CircularProgressIndicator(modifier.semantics { contentDescription = label }, strokeWidth = 1.75.dp)
}

@Composable
private fun ConnectionIndicator(vm: MobileViewModel, threadId: String? = null, modifier: Modifier = Modifier.size(40.dp)) {
    val syncing = vm.synchronizing || (threadId != null && threadId in vm.syncingThreadIds)
    val pending = vm.connecting || vm.recoveringConnection || syncing || vm.busy
    val needsSync = threadId != null && vm.connected && !vm.canSendToThread(threadId)
    val label = when {
        vm.connecting || vm.recoveringConnection -> "正在重连"
        syncing -> "正在同步"
        vm.busy -> "正在加载"
        !vm.connected -> "连接已断开，点击重连"
        needsSync -> "对话未同步，点击重试"
        else -> "已连接"
    }
    IconButton(onClick = {
        if (!vm.connected && !vm.connecting) vm.connect()
        else if (needsSync && !syncing) vm.retryThreadSync(checkNotNull(threadId))
    }, enabled = !pending && (!vm.connected || needsSync),
        modifier = modifier.semantics { contentDescription = label }) {
        if (pending) SmallProgress(label)
        else if (!vm.connected || needsSync) LineIcon("refresh", Modifier.size(18.dp), MaterialTheme.colorScheme.error)
        else Box(Modifier.size(6.dp).background(MaterialTheme.colorScheme.secondary, CircleShape))
    }
}

@Composable
private fun ThreadSidebar(vm: MobileViewModel, activeId: String, onSelect: (String) -> Unit, onNew: () -> Unit, onManager: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val matching = vm.conversationThreads.filter { thread ->
        query.isBlank() || thread.title.contains(query.trim(), ignoreCase = true) ||
            thread.model.contains(query.trim(), ignoreCase = true) ||
            vm.projectFor(thread.id).contains(query.trim(), ignoreCase = true)
    }.sortedWith(compareByDescending<CodexThread> { vm.isPinned(it.id) }.thenByDescending { it.updatedAt })
    ModalDrawerSheet(
        modifier = Modifier.fillMaxHeight().width(320.dp),
        drawerContainerColor = MaterialTheme.colorScheme.background,
        drawerContentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp)) {
            Surface(onClick = onManager, color = Color.Transparent,
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LineIcon("manager", Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("管家", fontSize = 14.sp)
                }
            }
            TextField(query, { query = it }, modifier = Modifier.fillMaxWidth().height(52.dp),
                placeholder = { Text("搜索对话", fontSize = 13.sp) }, singleLine = true,
                leadingIcon = { LineIcon("search", Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant) },
                trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { LineIcon("close", Modifier.size(16.dp)) } },
                shape = RoundedCornerShape(14.dp), colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface, unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp),
                contentPadding = PaddingValues(bottom = 10.dp)) {
                items(matching, key = { "sidebar-${it.id}" }) { item ->
                    val selected = item.id == activeId
                    val waiting = vm.requests.any { request ->
                        request.optJSONObject("params")?.optString("threadId") == item.id
                    }
                    val failed = vm.lastTaskStatus(item.id).contains("失败")
                    Surface(onClick = { onSelect(item.id) }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f) else Color.Transparent) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            when {
                                waiting -> LineIcon("info", Modifier.size(17.dp), MaterialTheme.colorScheme.primary)
                                item.id in vm.running -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.secondary)
                                failed -> LineIcon("close", Modifier.size(17.dp), MaterialTheme.colorScheme.error)
                                else -> LineIcon("chat", Modifier.size(17.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(item.title, Modifier.weight(1f), fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp)
                            if (vm.isPinned(item.id)) LineIcon("pin", Modifier.size(13.dp), MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if (matching.isEmpty()) item {
                    Text(if (vm.threads.isEmpty()) "还没有对话" else "没有匹配的对话",
                        Modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 8.dp), fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Button(onClick = onNew, enabled = vm.connected && !vm.operationPending("新建对话", null),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) {
                ActionLabel("plus", "新建对话")
            }
        }
    }
}

@Composable
private fun EmptyChatScreen(vm: MobileViewModel) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        scrimColor = Color(0x66000000),
        drawerContent = {
            ThreadSidebar(vm, "", onSelect = { id ->
                scope.launch { drawerState.close(); vm.openThread(id) }
            }, onNew = {
                scope.launch { drawerState.close(); vm.newThread() }
            }, onManager = { scope.launch { drawerState.close(); vm.openManagerPage() } })
        }
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { scope.launch { drawerState.open() } },
                    modifier = Modifier.semantics { contentDescription = "打开对话侧边栏" }) { LineIcon("sidebar") }
                Spacer(Modifier.weight(1f))
                ConnectionIndicator(vm)
                AppMenu(vm)
            }
            ErrorText(vm.error)
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 30.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (vm.synchronizing) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SmallProgress("正在载入对话")
                            Text("正在载入对话", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        Text("开始新对话", fontSize = 23.sp, lineHeight = 32.sp,
                            fontWeight = FontWeight.Medium, fontFamily = LocalAppFont.current.headingFontFamily,
                            color = MaterialTheme.colorScheme.onSurface)
                        Button(onClick = vm::newThread,
                            enabled = vm.connected && !vm.operationPending("新建对话", null),
                            modifier = Modifier.padding(top = 5.dp), shape = RoundedCornerShape(16.dp)) {
                            ActionLabel("plus", "新建对话")
                        }
                    }
                }
            }
        }
    }
}

private fun relativeThreadTime(updatedAt: Long): String? {
    if (updatedAt <= 0L) return null
    val elapsed = (System.currentTimeMillis() - updatedAt).coerceAtLeast(0L)
    val minutes = elapsed / 60_000L
    return when {
        minutes < 1 -> "刚刚"
        minutes < 60 -> "$minutes 分钟前"
        minutes < 24 * 60 -> "${minutes / 60} 小时前"
        minutes < 48 * 60 -> "昨天"
        minutes < 7 * 24 * 60 -> "${minutes / (24 * 60)} 天前"
        else -> SimpleDateFormat("MM月dd日", Locale.CHINA).format(Date(updatedAt))
    }
}

@Composable
private fun ThreadLoadingScreen(vm: MobileViewModel) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::back, modifier = Modifier.semantics { contentDescription = "返回对话列表" }) { LineIcon("back") }
            Text("对话", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(32.dp)) {
                if (vm.openingThreadId != null) {
                    CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp)

                } else {
                    Text(vm.threadOpenError, fontSize = 14.sp, color = MaterialTheme.colorScheme.error)
                    Button(onClick = { vm.activeId?.let(vm::openThread) }) { ActionLabel("refresh", "重试") }
                }
            }
        }
    }
}

private val LocalMessageNavigation = staticCompositionLocalOf<((Float, Float, Float) -> (() -> Unit)?)?> { null }

// Allow horizontal swipes to begin over clickable content too. Vertical scrolling still
// wins through touch slop cancellation, and taps remain with their child.
@Composable
private fun Modifier.pageNavigationSwipe(enabled: Boolean = true,
    target: (Float, Float, Float) -> (() -> Unit)?): Modifier {
    val currentTarget by rememberUpdatedState(target)
    return pointerInput(enabled) {
        if (!enabled) return@pointerInput
        val minimum = 42.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var action: (() -> Unit)? = null
            var distance = 0f
            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                val dx = change.position.x - down.position.x
                val dy = change.position.y - down.position.y
                if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                    action = currentTarget(down.position.x / density, size.width / density, dx / density)
                    if (action != null) {
                        distance = dx
                        change.consume()
                    }
                }
            } ?: return@awaitEachGesture
            val direction = distance
            val released = horizontalDrag(start.id) { change ->
                distance = change.position.x - down.position.x
                change.consume()
            }
            if (released && kotlin.math.abs(distance) >= minimum && direction * distance > 0f) action?.invoke()
        }
    }
}

@Composable
private fun ChatScreen(vm: MobileViewModel, thread: CodexThread, isActive: Boolean, openWorkspace: () -> Unit,
    onOpenWorkspaceLink: (String, String) -> Unit, addImage: () -> Unit, addVideo: () -> Unit, addFiles: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val sidebarState = rememberDrawerState(DrawerValue.Closed)
    val sidebarScope = rememberCoroutineScope()
    val running = thread.id in vm.running
    val sourceMessages = vm.messages[thread.id].orEmpty()
    val visibleMessages = remember(sourceMessages) { visibleChatLines(sourceMessages) }
    val activeTurnId = vm.running[thread.id]
    val monitorActiveTurnId = activeTurnId?.takeIf { it.isNotBlank() }
        ?: if (running) sourceMessages.lastOrNull { it.turnId.isNotBlank() }?.turnId else null
    val messages = remember(visibleMessages, activeTurnId, running) {
        groupChatErrors(placeActiveProcessAtReadingEdge(
            foldCompletedProcessLines(visibleMessages, activeTurnId, running), activeTurnId, running
        ))
    }
    // Only the newest unanswered question group may be interactive. An assistant can emit
    // another question or explanatory text before the user replies; checking merely for a
    // later user message made every such older group look active at the same time.
    val latestQuestionIndex = remember(messages) { messages.indexOfLast { it.questions.isNotEmpty() } }
    val latestQuestionId = messages.getOrNull(latestQuestionIndex)?.id
    val latestQuestionAnswered = latestQuestionIndex >= 0 &&
        messages.drop(latestQuestionIndex + 1).any { it.role == "user" }
    val keyedMessages = remember(messages) {
        val used = mutableSetOf<String>()
        messages.asReversed().mapIndexed { index, line ->
            var key = line.id.takeIf { it.isNotBlank() } ?: "chat-row-$index"
            while (!used.add(key)) key = "${line.id.ifBlank { "chat-row" }}-$index-${used.size}"
            line to key
        }
    }
    val sending = thread.id in vm.sending
    val queueSubmitting = thread.id in vm.queueSubmitting
    val hasActiveProcessRecord = messages.any {
        it.role == "thought" && it.turnId == activeTurnId && it.status == "inProgress"
    }
    val list = rememberLazyListState()
    var expanded by rememberSaveable(thread.id) { mutableStateOf(true) }
    var focusComposer by rememberSaveable(thread.id) { mutableStateOf(messages.isEmpty()) }
    var composerHeight by remember { mutableStateOf(64.dp) }
    val density = LocalDensity.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val draft = vm.drafts[thread.id].orEmpty()
    var dismissedMentionStart by rememberSaveable(thread.id) { mutableIntStateOf(-1) }
    var composerValue by rememberSaveable(thread.id, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(draft, TextRange(draft.length)))
    }
    LaunchedEffect(thread.id, draft) {
        if (composerValue.text != draft) {
            val selection = composerValue.selection
            composerValue = TextFieldValue(draft, TextRange(
                selection.start.coerceIn(0, draft.length), selection.end.coerceIn(0, draft.length)))
        }
    }
    val imageAttachments = vm.imageAttachments[thread.id].orEmpty()
    val videoAttachment = vm.videoAttachments[thread.id]
    val sharedFiles = vm.sharedFilesFor(thread.id)
    var addingContext by rememberSaveable(thread.id) { mutableStateOf(false) }
    val references = vm.contextFor(thread.id)
    val mentionCursor = composerValue.selection.start.coerceIn(0, composerValue.text.length)
    val detectedMentionAt = if (composerValue.selection.collapsed) composerValue.text.lastIndexOf('@', (mentionCursor - 1).coerceAtLeast(0))
        .takeIf { it >= 0 && mentionCursor > it && composerValue.text.substring(it + 1, mentionCursor).none(Char::isWhitespace) }
        else null
    val mentionAt = detectedMentionAt?.takeIf { it != dismissedMentionStart }
    val mentionQuery = mentionAt?.let { composerValue.text.substring(it + 1, mentionCursor).lowercase(Locale.ROOT) }.orEmpty()
    val imageMentionOptions = imageAttachments.mapIndexed { index, image -> index to image }
        .filter { (index, image) -> mentionQuery.isBlank() || (index + 1).toString().startsWith(mentionQuery) ||
            image.label.lowercase(Locale.ROOT).contains(mentionQuery) }
    val mentionColor = MaterialTheme.colorScheme.primary
    val mentionBackground = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
    val mentionTransformation = remember(imageAttachments.size, mentionColor, mentionBackground) {
        VisualTransformation { original ->
            val styled = AnnotatedString.Builder().apply { append(original) }
            Regex("@([1-9][0-9]*)").findAll(original.text).forEach { match ->
                val index = match.groupValues[1].toIntOrNull()
                if (index != null && index <= imageAttachments.size) {
                    styled.addStyle(SpanStyle(
                        color = mentionColor,
                        background = mentionBackground,
                        fontWeight = FontWeight.SemiBold
                    ), match.range.first, match.range.last + 1)
                }
            }
            TransformedText(styled.toAnnotatedString(), OffsetMapping.Identity)
        }
    }
    fun insertImageReference(index: Int) {
        val current = composerValue
        val cursor = current.selection.start.coerceIn(0, current.text.length)
        val start = current.text.lastIndexOf('@', (cursor - 1).coerceAtLeast(0))
            .takeIf { it >= 0 && cursor > it && current.text.substring(it + 1, cursor).none(Char::isWhitespace) }
            ?: return
        val mention = "@${index + 1}"
        val suffix = if (cursor < current.text.length && current.text[cursor].isWhitespace()) "" else " "
        val insertion = mention + suffix
        val updated = current.text.replaceRange(start, cursor, insertion)
        val newCursor = start + insertion.length
        dismissedMentionStart = start
        composerValue = TextFieldValue(updated, TextRange(newCursor))
        vm.updateDraft(thread.id, updated)
        focusComposer = true
        expanded = true
        focus.requestFocus()
        keyboard?.show()
    }
    fun openChatLink(url: String) {
        focusComposer = false
        keyboard?.hide()
        onOpenWorkspaceLink(url, thread.cwd.ifBlank { vm.cwd })
    }
    var leftBottom by rememberSaveable(thread.id) { mutableStateOf(false) }
    fun collapse() { expanded = false; focusComposer = false; keyboard?.hide() }
    BackHandler(isActive) {
        if (expanded) collapse() else sidebarScope.launch { sidebarState.open() }
    }
    LaunchedEffect(expanded, focusComposer, isActive) {
        if (isActive && expanded && focusComposer) { focus.requestFocus(); keyboard?.show() }
    }
    val enterWorkspace = {
        focusComposer = false
        keyboard?.hide()
        openWorkspace()
    }
    LaunchedEffect(list) {
        snapshotFlow {
            Triple(list.isScrollInProgress, list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0, expanded)
        }.collect { (scrolling, atBottom, isExpanded) ->
            if (scrolling && !atBottom) {
                leftBottom = true
                if (isExpanded) collapse()
            } else if (!scrolling && atBottom && leftBottom) {
                leftBottom = false
                focusComposer = false
                expanded = true
            }
        }
    }
    ModalNavigationDrawer(
        drawerState = sidebarState,
        gesturesEnabled = sidebarState.isOpen,
        scrimColor = Color(0x66000000),
        drawerContent = {
            ThreadSidebar(vm, thread.id,
                onSelect = { id ->
                    sidebarScope.launch {
                        sidebarState.close()
                        if (id != thread.id) vm.openThread(id)
                    }
                },
                onNew = {
                    sidebarScope.launch {
                        sidebarState.close()
                        vm.newThread()
                    }
                }, onManager = { sidebarScope.launch { sidebarState.close(); vm.openManagerPage() } })
        }
    ) {
    val swipeTarget: (Float, Float, Float) -> (() -> Unit)? = { _, _, delta ->
        when (chatSwipeTarget(delta)) {
            ChatSwipe.SIDEBAR -> ({ sidebarScope.launch { sidebarState.open() }; Unit })
            ChatSwipe.WORKSPACE -> enterWorkspace
            null -> null
        }
    }
    CompositionLocalProvider(LocalMessageNavigation provides swipeTarget.takeIf { isActive && sidebarState.isClosed }) {
    Column(Modifier.fillMaxSize().pageNavigationSwipe(isActive && sidebarState.isClosed, swipeTarget)) {
        Row(Modifier.padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { sidebarScope.launch { sidebarState.open() } },
                modifier = Modifier.semantics { contentDescription = "打开对话侧栏" }) { LineIcon("sidebar") }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(thread.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ConnectionIndicator(vm, thread.id, Modifier.size(24.dp))
                    Text(vm.currentExecution.cwd.trimEnd('/').substringAfterLast('/').ifBlank { "/" },
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(enterWorkspace, modifier = Modifier.semantics { contentDescription = "打开工作区" }) {
                LineIcon("folder")
            }
            AppMenu(vm, thread, enterWorkspace)
        }
        ErrorText(vm.error)
        val requestsForDialog = vm.requests.filterNot { request ->
            request.text("method") == "item/tool/requestUserInput" &&
                request.optJSONObject("params")?.text("threadId") == thread.id
        }
        if (requestsForDialog.isNotEmpty()) TextButton({ vm.openPendingRequest(requestsForDialog.first().get("id").toString()) }) {
            Text("待处理问答与审批 · ${requestsForDialog.size} 项", fontSize = 12.sp)
        }
        val queuedTasks = vm.queuedTasks[thread.id].orEmpty()
        var queueExpanded by rememberSaveable(thread.id) { mutableStateOf(false) }
        if (queuedTasks.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
            val needsConfirmation = queuedTasks.any { !it.autoStartAllowed }
            TextButton({ queueExpanded = !queueExpanded }) {
                ActionLabel(if (queueExpanded) "chevron-up" else "history",
                    "${queuedTasks.size} 条排队消息" + if (needsConfirmation) " · 需确认" else "", fontSize = 12.sp)
            }
            AnimatedVisibility(queueExpanded) {
                Column(Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
                    queuedTasks.forEachIndexed { index, task ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(task.prompt, Modifier.weight(1f), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (!task.autoStartAllowed) TextButton({ vm.startQueuedTask(task.id) }, enabled = index == 0 && !running) { Text("确认启动") }
                            IconButton({ vm.removeQueuedTask(task.id) }, enabled = task.id !in vm.removingQueuedTasks,
                                modifier = Modifier.semantics { contentDescription = "移除排队消息" }) {
                                if (task.id in vm.removingQueuedTasks) SmallProgress("正在移除") else LineIcon("close", Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize(), state = list, reverseLayout = true,
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.Bottom) {
                // reverseLayout places the first item at the physical bottom. Keep a real
                // spacer here so the last message clears the floating composer.
                item("chatBottom") { Spacer(Modifier.height(chatBottomInset(composerHeight.value, expanded).dp)) }
                item("chatActivity") {
                    val progressLabel = chatBottomProgressLabel(sending, queueSubmitting, running,
                        hasActiveProcessRecord, vm.activity[thread.id].orEmpty())
                    if (progressLabel.isNotBlank()) Row(
                        Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        SmallProgress(progressLabel, Modifier.size(14.dp))
                        Text(progressLabel, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(keyedMessages, key = { it.second }) { (line, _) ->
                    Column(Modifier.animateItem(
                        fadeInSpec = tween(190), placementSpec = tween(230, easing = FastOutSlowInEasing),
                        fadeOutSpec = tween(130)).fillMaxWidth().padding(top = 24.dp)) {
                        when (line.role) {
                            "error" -> TimelineError(line)
                            "errorGroup" -> TimelineErrorGroup(line)
                            "monitor" -> MonitorFollowupRecord(line, thread, vm, running && line.turnId == monitorActiveTurnId, ::openChatLink)
                            "thought" -> TimelineOutput(line, vm, ::openChatLink)
                            "tool", "request" -> TimelineOutput(line, vm, ::openChatLink)
                            "user" -> BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                Surface(Modifier.widthIn(max = maxWidth * 0.88f), color = Color(0xFFE6DCC8),
                                    shape = RoundedCornerShape(16.dp, 16.dp, 5.dp, 16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                                    Column(Modifier.padding(horizontal = 17.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val base = thread.cwd.ifBlank { vm.cwd }
                                        val displayText = remember(line.text) { userMessageDisplayText(line.text) }
                                        val sources = remember(displayText, line.images, base) { userMessageImageSources(displayText, line.images, base) }
                                        if (displayText.isNotBlank()) ChatMarkdown(displayText, vm, base, ::openChatLink, excludedImages = sources.toSet())
                                        if (sources.isNotEmpty()) ChatImageGallery(sources, vm, base, thumbnailSize = if (sources.size == 1) 112.dp else 76.dp)
                                    }
                                }
                            }
                            else -> {
                                SmoothAssistantMessage(line, vm, ::openChatLink,
                                    canCopy = assistantReplyCanCopy(line, activeTurnId, running))
                                if (line.questions.isNotEmpty()) AsyncQuestionCard(vm, line,
                                    line.id == latestQuestionId && !latestQuestionAnswered)
                            }
                        }
                    }
                }
                item(key = "chat-welcome") {
                    androidx.compose.animation.AnimatedVisibility(messages.isEmpty() ,
                        enter = fadeIn(tween(220)) + expandVertically(tween(220)),
                        exit = fadeOut(tween(140)) + shrinkVertically(tween(180))) {
                        Column(Modifier.padding(top = 40.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            BrandMark(44)
                            Text("把想法，\r\n变成下一步。", fontSize = 30.sp, lineHeight = 42.sp, fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.8).sp, fontFamily = LocalAppFont.current.headingFontFamily)
                            Text("写下你想完成的事。\r\nAndri 会在服务器上与你一起处理。", fontSize = 14.sp, lineHeight = 23.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                item("historyHeader") {
                    if (!vm.historyCursors[thread.id].isNullOrBlank()) TextButton(vm::loadOlder, enabled = vm.connected && !vm.operationPending("加载历史")) { ActionLabel("arrow-up", "查看更早的消息", iconSize = 14.dp, fontSize = 12.sp) }
                }
            }
            // Only the rounded surface receives input; there is no opaque rectangular footer.
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 12.dp).padding(top = 18.dp, bottom = 18.dp)) {
                androidx.compose.animation.AnimatedVisibility(!expanded, modifier = Modifier.align(Alignment.BottomStart),
                    enter = fadeIn(tween(180)) + scaleIn(tween(220), initialScale = .88f),
                    exit = fadeOut(tween(120)) + scaleOut(tween(180), targetScale = .88f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box {
                        Surface(onClick = { focusComposer = true; expanded = true }, modifier = Modifier.size(56.dp)
                            .semantics { contentDescription = "展开输入框" }, shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            shadowElevation = 2.dp) {
                            Box(contentAlignment = Alignment.Center) { LineIcon("north", Modifier.size(24.dp), MaterialTheme.colorScheme.onPrimary) }
                        }
                        if (draft.isNotBlank() || imageAttachments.isNotEmpty() || videoAttachment != null || sharedFiles.isNotEmpty() || references.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).size(9.dp).background(MaterialTheme.colorScheme.surface, CircleShape))
                    }
                }
                }
                androidx.compose.animation.AnimatedVisibility(expanded, modifier = Modifier.align(Alignment.BottomStart),
                    enter = fadeIn(tween(180)) + slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 4 },
                    exit = fadeOut(tween(140)) + slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it / 4 }) {
                Surface(Modifier.fillMaxWidth().onSizeChanged { composerHeight = with(density) { it.height.toDp() } }, shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface, shadowElevation = 3.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                    Column(Modifier.animateContentSize(tween(180)).padding(6.dp)) {
                        val attachmentCount = imageAttachments.size + (if (videoAttachment != null) 1 else 0) + sharedFiles.size + references.size
                        var attachmentsExpanded by rememberSaveable(thread.id) { mutableStateOf(false) }
                        if (attachmentCount > 0) {
                            TextButton({ attachmentsExpanded = !attachmentsExpanded }, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 10.dp)) {
                                LineIcon("paperclip", Modifier.size(17.dp))
                                Text("附件与引用 · $attachmentCount 项", Modifier.weight(1f).padding(horizontal = 8.dp), fontSize = 12.sp)
                                LineIcon(if (attachmentsExpanded) "chevron-up" else "chevron", Modifier.size(16.dp))
                            }
                            AnimatedVisibility(attachmentsExpanded) {
                                Column(Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
                                    imageAttachments.forEachIndexed { index, image ->
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 10.dp)) {
                                            AttachmentThumbnail(image.dataUrl)
                                            Text(image.label, Modifier.weight(1f).padding(start = 8.dp), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            IconButton({ vm.removeImage(index) }, Modifier.semantics { contentDescription = "移除${image.label}" }) { LineIcon("close") }
                                        }
                                    }
                                    videoAttachment?.let { AttachmentRow(it.label, "play", vm::removeVideo) }
                                    sharedFiles.forEachIndexed { index, file -> AttachmentRow(file.label, "file", { vm.removeSharedFile(index) }) }
                                    references.forEach { reference -> AttachmentRow(reference.label, "file", { vm.removeContextReference(reference.id) }) }
                                }
                            }
                        }
                        if (mentionAt != null && imageMentionOptions.isNotEmpty()) {
                            Surface(
                                Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(13.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                shadowElevation = 3.dp
                            ) {
                                Column(Modifier.heightIn(max = 184.dp).verticalScroll(rememberScrollState()).padding(5.dp)) {
                                    imageMentionOptions.forEach { (index, image) ->
                                        Surface(
                                            onClick = { insertImageReference(index) },
                                            color = Color.Transparent,
                                            shape = RoundedCornerShape(9.dp)
                                        ) {
                                            Row(
                                                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(9.dp)
                                            ) {
                                                AttachmentThumbnail(image.dataUrl) { insertImageReference(index) }
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text("@${index + 1}", fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                                    Text(image.label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            var tools by remember { mutableStateOf(false) }
                            Box {
                                IconButton({ tools = true }, Modifier.size(44.dp).semantics { contentDescription = "附件与模型" }) { LineIcon("plus") }
                                DropdownMenu(tools, { tools = false }, modifier = Modifier.widthIn(max = 300.dp), shape = RoundedCornerShape(24.dp),
                                    containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp,
                                    shadowElevation = 4.dp, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                                    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Surface(onClick = { tools = false; addImage() }, enabled = true,
                                            color = Color.Transparent, shape = RoundedCornerShape(12.dp)) {
                                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                LineIcon("paperclip", Modifier.size(20.dp))
                                                Text("添加图片", fontSize = 14.sp)
                                            }
                                        }
                                        Surface(onClick = { tools = false; addVideo() }, enabled = true,
                                            color = Color.Transparent, shape = RoundedCornerShape(12.dp)) {
                                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                LineIcon("play", Modifier.size(20.dp))
                                                Text("添加视频（原画质）", fontSize = 14.sp)
                                            }
                                        }
                                        Surface(onClick = { tools = false; addFiles() }, enabled = true,
                                            color = Color.Transparent, shape = RoundedCornerShape(12.dp)) {
                                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                LineIcon("file", Modifier.size(20.dp))
                                                Text("添加文件（也可从 QQ / 微信分享）", fontSize = 14.sp)
                                            }
                                        }
                                        Surface(onClick = { tools = false; enterWorkspace() }, enabled = true,
                                            color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp)) {
                                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                LineIcon("sliders", Modifier.size(20.dp), MaterialTheme.colorScheme.primary)
                                                Text("打开工作区", fontSize = 14.sp,
                                                    color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        TextButton({ tools = false; addingContext = true }, Modifier.fillMaxWidth()) { ActionLabel("link", "添加网页或文字") }
                                        var modelExpanded by remember { mutableStateOf(false) }
                                        TextButton({ modelExpanded = !modelExpanded }, Modifier.fillMaxWidth()) { ActionLabel("sliders", "模型与推理强度", fontSize = 13.sp) }
                                        AnimatedVisibility(modelExpanded) {
                                            Column {
                                                ModelPicker(vm)
                                                ReasoningEffortSlider(vm.currentExecution.effort, vm.reasoningEfforts(), vm.model, true, vm::setReasoningEffort)
                                            }
                                        }
                                        MutedText("模型与推理强度用于下一次发送或排队")
                                    }
                                }
                            }
                            BasicTextField(composerValue, { value ->
                                if (value.text != composerValue.text) dismissedMentionStart = -1
                                composerValue = value
                                vm.updateDraft(thread.id, value.text)
                            },
                                Modifier.weight(1f).padding(vertical = 10.dp, horizontal = 4.dp).focusRequester(focus)
,
                                enabled = true, minLines = 1, maxLines = 4,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface, lineHeight = 24.sp),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                visualTransformation = mentionTransformation,
                                decorationBox = { field ->
                                    if (draft.isEmpty()) Text("发消息…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
                                    field()
                                })
                            if (running) IconButton(vm::stop,
                                enabled = vm.connected && !vm.operationPending("停止任务", thread.id),
                                modifier = Modifier.size(44.dp).semantics { contentDescription = "停止当前任务" }) {
                                if (vm.operationPending("停止任务", thread.id)) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                else LineIcon("stop", Modifier.size(21.dp))
                            }
                            FilledIconButton(if (running) vm::enqueueDraft else vm::send,
                                enabled = vm.canSendToThread(thread.id) && (draft.isNotBlank() || imageAttachments.isNotEmpty() || videoAttachment != null || sharedFiles.isNotEmpty() || references.isNotEmpty()) && !sending && thread.id !in vm.queueSubmitting,
                                modifier = Modifier.size(44.dp).semantics { contentDescription = if (running) "排队发送消息" else "发送消息" }, shape = CircleShape,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant)) {
                                if (sending || thread.id in vm.queueSubmitting) SmallProgress("正在提交消息", Modifier.size(18.dp))
                                else LineIcon(if (running) "history" else "north", Modifier.size(21.dp))
                            }
                        }
                    }
                }
                }
            }
        }
    }
    }

    }
    if (addingContext) AddContextDialog(vm) { addingContext = false }

}

@Composable
private fun FullscreenPreviewWindow(enabled: Boolean, window: android.view.Window) {
    DisposableEffect(enabled, window) {
        if (!enabled) return@DisposableEffect onDispose { }
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        val insets = androidx.core.view.ViewCompat.getRootWindowInsets(window.decorView)
        val statusBars = androidx.core.view.WindowInsetsCompat.Type.statusBars()
        val navigationBars = androidx.core.view.WindowInsetsCompat.Type.navigationBars()
        val statusVisible = insets?.isVisible(statusBars) ?: true
        val navigationVisible = insets?.isVisible(navigationBars) ?: true
        val behavior = controller.systemBarsBehavior
        controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(statusBars or navigationBars)
        onDispose {
            controller.systemBarsBehavior = behavior
            if (statusVisible) controller.show(statusBars) else controller.hide(statusBars)
            if (navigationVisible) controller.show(navigationBars) else controller.hide(navigationBars)
        }
    }
}

@Composable
private fun WorkspacePage(vm: MobileViewModel, thread: CodexThread, project: String, session: WorkspaceSessionState,
    panels: androidx.compose.runtime.saveable.SaveableStateHolder,
    onSelectTab: (Int) -> Unit, onOpenLink: (String, String) -> Unit, onPreviewBack: () -> Unit,
    onClosePreview: () -> Unit, onBack: () -> Unit, onActivateTab: (String) -> Unit,
    onCloseTab: (String) -> Unit, onNewTab: () -> Unit, onOpenAddress: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxSize()) {
    val cwd = project.trimEnd('/').ifBlank { "/" }
    val previewSources = session.previews
    val selectedTab = session.tab
    val preview = previewSources.lastOrNull()?.let { workspacePreviewTarget(it, cwd) }
    val active = session.activeTab
    val tabId = active?.id ?: "start"
    var tabsExpanded by rememberSaveable(thread.id, cwd) { mutableStateOf(false) }
    val path = workspaceDirectory(active?.location?.takeIf { selectedTab == 0 }.orEmpty().ifBlank { session.directory }, cwd)
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(path, vm.connected, selectedTab) { if (vm.connected && selectedTab == 0) vm.loadProjectFiles(path) }
    fun browse(directory: String) { vm.updateWorkspaceUi(thread.id, cwd) { it.updateActiveLocation(directory) } }
    val swipeTarget: (Float, Float, Float) -> (() -> Unit)? = { _, _, delta ->
        if (delta > 0f) onBack else null
    }
    CompositionLocalProvider(LocalMessageNavigation provides swipeTarget) {
    val showingPreview = selectedTab == 5 && preview != null
    Column(modifier.background(MaterialTheme.colorScheme.background)
        .then(if (showingPreview) Modifier.safeDrawingPadding() else Modifier)
        .pageNavigationSwipe(target = swipeTarget)) {
        if (showingPreview) {
            val target = checkNotNull(preview)
            val returnFromPreview = if (previewSources.size > 1) onPreviewBack else onClosePreview
            val canQuote = !target.remote && target.kind != WorkspacePreviewKind.DIRECTORY
            Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(returnFromPreview, Modifier.size(40.dp).semantics {
                    contentDescription = if (previewSources.size > 1) "返回上一个预览" else "返回工作区"
                }) { LineIcon("back", Modifier.size(19.dp)) }
                Surface(onClick = { tabsExpanded = !tabsExpanded }, modifier = Modifier.weight(1f).padding(horizontal = 3.dp),
                    shape = RoundedCornerShape(13.dp), color = if (tabsExpanded) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .45f) else Color.Transparent) {
                    Row(Modifier.fillMaxWidth().height(38.dp).padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        LineIcon(workspaceTabIcon(active?.kind ?: 5), Modifier.size(15.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(target.displayName, Modifier.weight(1f).padding(horizontal = 8.dp), fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${session.tabs.size}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (tabsExpanded) "⌃" else "⌄", Modifier.padding(start = 7.dp), fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (canQuote) TextButton(onClick = {
                    vm.addWorkspaceFileContext(target.source, target.name)
                    onBack()
                }, enabled = vm.connected, contentPadding = PaddingValues(horizontal = 5.dp),
                    modifier = Modifier.semantics { contentDescription = "引用到聊天" }) {
                    LineIcon("plus", Modifier.size(15.dp))
                    Text("引用", fontSize = 12.sp)
                }
                IconButton(onNewTab, Modifier.size(40.dp).semantics { contentDescription = "新建标签页" }) {
                    LineIcon("plus", Modifier.size(19.dp))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        } else {
            Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack, Modifier.size(40.dp).semantics { contentDescription = "返回聊天" }) { LineIcon("back", Modifier.size(19.dp)) }
                Surface(onClick = { tabsExpanded = !tabsExpanded }, modifier = Modifier.weight(1f).padding(horizontal = 3.dp),
                    shape = RoundedCornerShape(13.dp), color = if (tabsExpanded) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .45f) else Color.Transparent) {
                    Row(Modifier.fillMaxWidth().height(38.dp).padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        LineIcon(workspaceTabIcon(active?.kind ?: 7), Modifier.size(15.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(active?.title ?: "新标签页", Modifier.weight(1f).padding(horizontal = 8.dp), fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${session.tabs.size}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (tabsExpanded) "⌃" else "⌄", Modifier.padding(start = 7.dp), fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(onNewTab, Modifier.size(40.dp).semantics { contentDescription = "新建标签页" }) { LineIcon("plus", Modifier.size(19.dp)) }
            }
        }
        if (tabsExpanded) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 6.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            session.tabs.forEach { page ->
                val current = page.id == session.activeTabId
                val bringRequester = remember(page.id) { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                LaunchedEffect(current) { if (current) bringRequester.bringIntoView() }
                Surface(onClick = { onActivateTab(page.id) }, modifier = Modifier.bringIntoViewRequester(bringRequester), shape = RoundedCornerShape(13.dp),
                    color = if (current) MaterialTheme.colorScheme.surface else Color.Transparent,
                    border = if (current) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null) {
                    Row(Modifier.widthIn(max = 154.dp).height(38.dp).padding(start = 11.dp, end = 5.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        LineIcon(workspaceTabIcon(page.kind), Modifier.size(15.dp), if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(page.title, Modifier.padding(start = 7.dp).weight(1f, fill = false), fontSize = 12.sp,
                            color = if (current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { onCloseTab(page.id) }, Modifier.size(28.dp).semantics { contentDescription = "关闭${page.title}" }) {
                            LineIcon("close", Modifier.size(13.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            IconButton(onNewTab, Modifier.size(36.dp).semantics { contentDescription = "新建标签页" }) { LineIcon("plus", Modifier.size(16.dp)) }
        }
        if (vm.workspaceError.isNotBlank()) ErrorText(vm.workspaceError)
        if (selectedTab == 5 && preview != null) {
            panels.SaveableStateProvider("preview:${thread.id}:$cwd:$tabId") {
                WorkspaceLinkPreview(vm, thread.id, cwd, preview, previewSources.size > 1, onOpenLink, onPreviewBack,
                    onClose = onClosePreview, onReturnToChat = onBack, navigationInParent = true,
                    modifier = Modifier.weight(1f).fillMaxWidth())
            }
        } else panels.SaveableStateProvider("panel:${thread.id}:$cwd:$tabId:${if (selectedTab == 0) path else ""}") {
            when (selectedTab) {
                7 -> WorkspaceStartPage(onOpenTab = onSelectTab, onOpenAddress = onOpenAddress, modifier = Modifier.weight(1f))
                0 -> {
                    val relativePath = if (path == cwd) "项目根目录" else path.removePrefix(cwd.trimEnd('/') + "/")
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(relativePath, Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (path != cwd) {
                            IconButton({ browse(cwd) }, enabled = vm.connected, modifier = Modifier.semantics { contentDescription = "返回项目根目录" }) { LineIcon("folder", Modifier.size(18.dp)) }
                            IconButton({ browse(path.substringBeforeLast('/').ifBlank { cwd }) }, enabled = vm.connected && path.startsWith(cwd.trimEnd('/') + "/"),
                                modifier = Modifier.semantics { contentDescription = "上一级目录" }) { LineIcon("arrow-up", Modifier.size(18.dp)) }
                        }
                        IconButton({ vm.loadProjectFiles(path) }, enabled = vm.connected && !vm.projectFilesBusy,
                            modifier = Modifier.semantics { contentDescription = "刷新文件" }) {
                            if (vm.projectFilesBusy) SmallProgress("正在加载文件") else LineIcon("refresh", Modifier.size(18.dp))
                        }
                    }
                    val listing = vm.projectFilesListing.takeIf { it?.path == path }
                    when {
                        !vm.connected -> WorkspaceEmptyCard("连接服务器后查看项目文件。")
                        vm.projectFilesBusy && listing == null -> Unit
                        vm.projectFilesError.isNotBlank() -> Text(vm.projectFilesError, Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                            color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                        listing != null -> {
                            LazyColumn(Modifier.fillMaxSize(), state = rememberWorkspaceListState(vm, thread.id, cwd, "files:$path"), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(0.dp)) {
                                if (listing.children.isEmpty() && listing.files.isEmpty()) item("empty-directory") {
                                    WorkspaceEmptyCard("这个目录里没有文件。")
                                }
                                items(listing.children, key = { "dir:$it" }) { name ->
                                    WorkspaceFileRow(name, true, onClick = { browse(listing.path.trimEnd('/') + "/" + name) })
                                }
                                items(listing.files, key = { "file:$it" }) { name ->
                                    val path = listing.path.trimEnd('/') + "/" + name
                                    WorkspaceFileRow(name, false, onClick = { onOpenLink(workspaceFileLink(path), cwd) })
                                }
                            }
                        }
                    }
                }
                1 -> WorkspaceGit(vm, thread.id, cwd, panels)
                2 -> WorkspaceBrowser(initialUrl = active?.location.orEmpty(), onAdd = { title, text ->
                    vm.addContextReference(title, text)
                    android.widget.Toast.makeText(context, "已加入附件与引用", android.widget.Toast.LENGTH_SHORT).show()
                }, modifier = Modifier.weight(1f),
                    session = session, onSession = { change -> vm.updateWorkspaceUi(thread.id, cwd, change) },
                    browserRequest = vm.workspaceBrowserRequests.firstOrNull { it.threadId == thread.id },
                    onBrowserResult = { requestId, result -> vm.resolveWorkspaceBrowserRequest(requestId, result) })
                3 -> WorkspaceMediaList(vm, thread.id, vm.messages[thread.id].orEmpty(), cwd, onOpen = { media ->
                    val target = if (media.source.startsWith("/")) workspaceFileLink(media.source) else media.source
                    onOpenLink(target, cwd)
                })
                5 -> WorkspaceEmptyCard("从文件或聊天链接打开预览。")
                6 -> WorkspaceTerminal(vm, tabId, pathForTerminal(active?.location, cwd), Modifier.weight(1f))
                else -> WorkspaceSideChat(vm, thread.id, cwd, Modifier.weight(1f), onOpenLink = { onOpenLink(it, cwd) })
            }
        }
    }
    }
}

private fun workspaceTabIcon(kind: Int): String = when (kind) {
    0 -> "folder"
    1 -> "code"
    2 -> "link"
    3 -> "image"
    4 -> "chat"
    5 -> "eye"
    6 -> "code"
    else -> "plus"
}

private fun pathForTerminal(location: String?, cwd: String): String =
    workspaceDirectory(location.orEmpty().ifBlank { cwd }, cwd)

@Composable
private fun WorkspaceStartPage(onOpenTab: (Int) -> Unit, onOpenAddress: (String) -> Unit,
    modifier: Modifier = Modifier) {
    var address by rememberSaveable { mutableStateOf("") }
    var moreOpen by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.Top) {
        Surface(Modifier.fillMaxWidth().shadow(2.dp, RoundedCornerShape(28.dp)), shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .65f))) {
            Row(Modifier.fillMaxWidth().height(52.dp).padding(start = 14.dp, end = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                LineIcon("search", Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                BasicTextField(address, { address = it }, Modifier.weight(1f).padding(horizontal = 11.dp), singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = androidx.compose.ui.text.input.ImeAction.Go),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { if (address.isNotBlank()) { onOpenAddress(address); keyboard?.hide() } }),
                    decorationBox = { field -> Box {
                        if (address.isBlank()) Text("搜索或输入网址", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        field()
                    } })
                IconButton(onClick = { if (address.isNotBlank()) { onOpenAddress(address); keyboard?.hide() } },
                    enabled = address.isNotBlank(), modifier = Modifier.size(40.dp)) { LineIcon("arrow-right", Modifier.size(17.dp)) }
            }
        }
        Spacer(Modifier.height(25.dp))
        Row(Modifier.fillMaxWidth().padding(start = 1.dp, end = 1.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("打开", Modifier.weight(1f), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium)
            Box {
                IconButton(onClick = { moreOpen = true }, Modifier.size(36.dp).semantics { contentDescription = "更多工作区入口" }) {
                    LineIcon("more", Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                    DropdownMenuItem(leadingIcon = { LineIcon("image", Modifier.size(18.dp)) },
                        text = { Text("媒体库", fontSize = 13.sp) }, onClick = { moreOpen = false; onOpenTab(3) })
                }
            }
        }
        val shortcuts = listOf(0 to "文件", 1 to "变更", 6 to "终端", 4 to "侧边聊天")
        shortcuts.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (kind, title) ->
                    Surface(onClick = { onOpenTab(kind) }, modifier = Modifier.weight(1f).padding(vertical = 3.dp),
                        shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Column(Modifier.fillMaxWidth().height(88.dp).padding(13.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            LineIcon(workspaceTabIcon(kind), Modifier.size(17.dp), MaterialTheme.colorScheme.onSurface)
                            Text(title, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun WorkspaceTerminal(vm: MobileViewModel, tabId: String, path: String, modifier: Modifier = Modifier) {
    val state = vm.workspaceTerminalFor(tabId)
    var command by rememberSaveable(tabId) { mutableStateOf("") }
    val scroll = rememberScrollState()
    LaunchedEffect(state.output) { scroll.animateScrollTo(scroll.maxValue) }
    Column(modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            LineIcon("code", Modifier.size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            Text(path.removePrefix(WORKSPACE_ROOT).ifBlank { "/" }, Modifier.weight(1f).padding(start = 8.dp),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextButton(onClick = { vm.clearWorkspaceTerminal(tabId) }, enabled = !state.running) { Text("清空", fontSize = 12.sp) }
        }
        Surface(Modifier.weight(1f).fillMaxWidth(), shape = RoundedCornerShape(15.dp),
            color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            SelectionContainer {
                Text(state.output.ifBlank { "在此目录运行命令" }, Modifier.fillMaxSize().verticalScroll(scroll).padding(13.dp),
                    fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp,
                    color = if (state.output.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
            }
        }
        if (state.error.isNotBlank()) Text(state.error, Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            fontSize = 11.sp, color = MaterialTheme.colorScheme.error, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth().padding(top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(command, { command = it }, Modifier.weight(1f), singleLine = true,
                placeholder = { Text("输入命令", fontSize = 13.sp) }, textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = androidx.compose.ui.text.input.ImeAction.Send),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = {
                    if (command.isNotBlank() && !state.running) { vm.runWorkspaceCommand(tabId, path, command); command = "" }
                }))
            IconButton(onClick = { vm.runWorkspaceCommand(tabId, path, command); command = "" },
                enabled = command.isNotBlank() && !state.running, modifier = Modifier.padding(start = 4.dp).size(44.dp)) {
                if (state.running) SmallProgress("命令运行中") else LineIcon("send", Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun WorkspaceLinkPreview(vm: MobileViewModel, threadId: String, project: String, target: WorkspacePreviewTarget, canGoBack: Boolean,
    onOpenLink: (String, String) -> Unit, onBack: () -> Unit, onClose: () -> Unit,
    onReturnToChat: () -> Unit, navigationInParent: Boolean = false, modifier: Modifier = Modifier) {
    val back = if (canGoBack) onBack else onClose
    if (target.kind == WorkspacePreviewKind.IMAGE) {
        Box(modifier.fillMaxSize().background(Color.Black)) {
            ChatImageSource(target.source, vm, target.linkBase, galleryPage = true)
            if (!navigationInParent) {
                Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().safeDrawingPadding().padding(8.dp)
                    .background(Color.Black.copy(alpha = .5f), RoundedCornerShape(16.dp)),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(back, modifier = Modifier.semantics { contentDescription = if (canGoBack) "返回上一个预览" else "返回" }) {
                        LineIcon("back", color = Color.White)
                    }
                    Text(target.name, Modifier.weight(1f), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!target.remote) IconButton({ vm.addWorkspaceFileContext(target.source, target.name); onReturnToChat() },
                        enabled = vm.connected, modifier = Modifier.semantics { contentDescription = "引用到聊天" }) { LineIcon("plus", color = Color.White) }
                    IconButton(onClose, modifier = Modifier.semantics { contentDescription = "关闭预览" }) { LineIcon("close", color = Color.White) }
                }
            }
        }
        return
    }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
        .then(if (navigationInParent) Modifier.imePadding() else Modifier.safeDrawingPadding().imePadding())) {
        if (!navigationInParent) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(back, modifier = Modifier.semantics { contentDescription = if (canGoBack) "返回上一个预览" else "返回" }) { LineIcon("back") }
                Text(target.displayName, Modifier.weight(1f).padding(horizontal = 8.dp), fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClose, Modifier.semantics { contentDescription = "关闭预览" }) { LineIcon("close") }
            }
            if (!target.remote && target.kind != WorkspacePreviewKind.DIRECTORY) TextButton({
                vm.addWorkspaceFileContext(target.source, target.name)
                onReturnToChat()
            }, enabled = vm.connected) { ActionLabel("plus", "引用到聊天") }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        when (target.kind) {
            WorkspacePreviewKind.WEB -> WorkspaceBrowser(target.source, onAdd = null,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
            WorkspacePreviewKind.VIDEO -> Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
                if (target.remote) {
                    val cached = remember(target.source, vm.mediaCacheRevision) {
                        vm.cachedWorkspaceMedia(WorkspaceMedia(target.source, true, target.name), project)
                    }
                    WorkspaceVideoPlayer(cached?.toURI()?.toString() ?: target.source)
                }
                else ChatVideoSource(target.source, vm, target.linkBase)
            }
            WorkspacePreviewKind.FILE, WorkspacePreviewKind.AUDIO -> WorkspaceDocumentPreview(vm, threadId, project, target, onOpenLink, Modifier.weight(1f))
            WorkspacePreviewKind.DIRECTORY -> WorkspaceDirectoryPreview(vm, target, onOpenLink, Modifier.weight(1f))
            WorkspacePreviewKind.IMAGE -> Unit
        }
    }
}

@Composable
private fun WorkspaceDirectoryPreview(vm: MobileViewModel, target: WorkspacePreviewTarget,
    onOpenLink: (String, String) -> Unit, modifier: Modifier = Modifier) {
    val path = target.source.trimEnd('/')
    LaunchedEffect(path, vm.connected) { if (vm.connected) vm.loadProjectFiles(path) }
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val listing = vm.projectFilesListing?.takeIf { it.path.trimEnd('/') == path }
        when {
            !vm.connected -> WorkspaceEmptyCard("连接服务器后查看目录。")
            vm.projectFilesBusy -> LinearProgressIndicator(Modifier.fillMaxWidth())
            vm.projectFilesError.isNotBlank() -> Text(vm.projectFilesError, color = MaterialTheme.colorScheme.error)
            listing != null -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (listing.children.isEmpty() && listing.files.isEmpty()) item { WorkspaceEmptyCard("这个目录里没有文件。") }
                items(listing.children, key = { "dir:$it" }) { name ->
                    ContextAction(name, "目录") { onOpenLink(workspaceFileLink("$path/$name/"), path) }
                }
                items(listing.files, key = { "file:$it" }) { name ->
                    ContextAction(name, "打开预览") { onOpenLink(workspaceFileLink("$path/$name"), path) }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceDocumentPreview(vm: MobileViewModel, threadId: String, project: String, target: WorkspacePreviewTarget,
    onOpenLink: (String, String) -> Unit, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember(target.source) { mutableStateOf<File?>(null) }
    var text by remember(target.source) { mutableStateOf<WorkspacePreviewText?>(null) }
    var html by remember(target.source) { mutableStateOf<String?>(null) }
    var error by remember(target.source) { mutableStateOf("") }
    var status by remember(target.source) { mutableStateOf("") }
    var attempt by remember(target.source) { mutableIntStateOf(0) }
    var raw by rememberSaveable(target.navigationLink) { mutableStateOf(target.location != null) }
    var textZoom by rememberSaveable(target.source) { mutableFloatStateOf(1f) }
    val sourceScroll = rememberWorkspaceReadingScroll(vm, threadId, project, "read:${target.navigationLink}")
    val sourceHorizontalScroll = rememberWorkspaceReadingScroll(vm, threadId, project, "read-x:${target.navigationLink}")
    var sourcePositioned by rememberSaveable(target.navigationLink) { mutableStateOf(false) }
    val textDensity = LocalDensity.current
    var wrapSourceLines by rememberSaveable("mobile-wrap-v2", target.source) { mutableStateOf(true) }
    val isMarkdown = target.extension in workspaceMarkdownExtensions
    val isHtml = target.extension in workspaceHtmlExtensions
    val isAudio = target.kind == WorkspacePreviewKind.AUDIO
    val fileMime = workspaceAudioMimeTypes[target.extension] ?: URLConnection.guessContentTypeFromName(target.name) ?: "application/octet-stream"
    val isText = target.extension in workspaceTextExtensions || target.name.startsWith('.') || '.' !in target.name
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val source = file
        if (uri != null && source != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri, "w")) { "无法写入文件" }.use { output ->
                        source.inputStream().use { it.copyTo(output) }
                    }
                }
                status = "已保存到手机"
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { status = "保存失败：${failure.message}" }
        }
    }
    LaunchedEffect(target.source, attempt, vm.connected) {
        // A fully loaded audio file remains playable when SSH reconnects.
        if (isAudio && file?.isFile == true) return@LaunchedEffect
        error = ""
        file = null
        text = null
        html = null
        try {
            val cached = if (target.remote) downloadWorkspacePreviewUrl(target.source, File(context.cacheDir, "workspace-files"))
                else vm.cacheWorkspaceFile(target.source, target.linkBase)
            file = cached
            if (isText) text = withContext(Dispatchers.IO) { readWorkspacePreviewText(cached) }
            if (isHtml) html = withContext(Dispatchers.IO) {
                workspaceHtmlDocument(readWorkspaceHtml(cached),
                    context.assets.open("preview/visualize.css").bufferedReader().use { it.readText() },
                    context.assets.open("preview/visualize.html").bufferedReader().use { it.readText() })
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { error = failure.message ?: "文件读取失败" }
    }
    var documentMenu by remember { mutableStateOf(false) }
    fun shareDocument() {
        val cached = file ?: return
        runCatching {
            val uri = FileProvider.getUriForFile(context, context.packageName + ".files", cached)
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = fileMime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TITLE, target.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, "分享文件"))
        }.onFailure { status = "分享失败：${it.message}" }
    }
    fun openDocument() {
        runCatching {
            val uri = FileProvider.getUriForFile(context, context.packageName + ".files", checkNotNull(file))
            context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, fileMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        }.onFailure { status = "无法打开：${it.message}" }
    }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (isMarkdown || isHtml) TextButton({ raw = !raw }) { Text(if (raw) (if (isHtml) "网页预览" else "阅读模式") else "查看源码") }
            if (isHtml && !raw) TextButton({ attempt++ }, enabled = html != null) {
                ActionLabel("refresh", "刷新网页", iconSize = 16.dp, fontSize = 12.sp)
            }
            Spacer(Modifier.weight(1f))
            Box {
                IconButton({ documentMenu = true }, Modifier.semantics { contentDescription = "阅读与文件选项" }) { LineIcon("more") }
                DropdownMenu(documentMenu, { documentMenu = false }) {
                    if (isText && (!isHtml || raw)) {
                        DropdownMenuItem(text = { Text("缩小文字") }, enabled = textZoom > .75f,
                            onClick = { textZoom = (textZoom - .25f).coerceAtLeast(.75f) })
                        DropdownMenuItem(text = { Text("放大文字") }, enabled = textZoom < 2.5f,
                            onClick = { textZoom = (textZoom + .25f).coerceAtMost(2.5f) })
                        if (textZoom != 1f) DropdownMenuItem(text = { Text("恢复字号") }, onClick = { textZoom = 1f; documentMenu = false })
                        DropdownMenuItem(text = { Text(if (wrapSourceLines) "关闭自动换行" else "开启自动换行") },
                            onClick = { wrapSourceLines = !wrapSourceLines; documentMenu = false })
                        HorizontalDivider()
                    }
                    DropdownMenuItem(text = { Text("保存到手机") }, leadingIcon = { LineIcon("download") }, enabled = file != null,
                        onClick = { documentMenu = false; saveLauncher.launch(target.name) })
                    DropdownMenuItem(text = { Text("分享文件") }, leadingIcon = { LineIcon("share") }, enabled = file != null,
                        onClick = { documentMenu = false; shareDocument() })
                    if (isAudio) DropdownMenuItem(text = { Text("用其他应用打开") }, leadingIcon = { LineIcon("link") }, enabled = file != null,
                        onClick = { documentMenu = false; openDocument() })
                    file?.let { cached -> DropdownMenuItem(text = { Text(formatVideoSize(cached.length())) }, enabled = false, onClick = {}) }
                }
            }
        }
        if (status.isNotBlank()) Text(status, Modifier.padding(horizontal = 16.dp), fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        when {
            error.isNotBlank() -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(error, color = MaterialTheme.colorScheme.error)
                TextButton({ attempt++ }) { ActionLabel("refresh", "重试") }
            }
            file == null || (isText && text == null) -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                SmallProgress(if (isAudio) "正在加载音频" else "正在读取文件")
            }
            isAudio -> Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
                WorkspaceAudioPlayer(checkNotNull(file), onRetry = { file = null; attempt++ })
            }
            isHtml && !raw -> html?.let { document ->
                key(target.source, attempt) {
                    WorkspaceHtmlPreview(document, target, vm, onOpenLink, modifier = Modifier.weight(1f))
                }
            }
            isText -> {
                val content = text!!
                val sourceOffset = remember(content.text, target.location) {
                    target.location?.let { workspaceSourceOffset(content.text, it) }
                }
                if (target.location != null && sourceOffset == null) Text(
                    if (content.truncated) "目标行不在当前预览范围内；保存完整文件可查看。"
                    else "当前文件没有第 ${target.location.line} 行，文件内容可能已更新。",
                    Modifier.padding(horizontal = 16.dp), fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(sourceScroll).padding(16.dp)) {
                    CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(textDensity.density, textDensity.fontScale * textZoom)) {
                        if (isMarkdown && !raw) ChatMarkdown(content.text, vm, target.linkBase,
                            onOpenLink = { onOpenLink(it, target.linkBase) })
                        else SelectionContainer {
                            val highlightedSource = remember(content.text, target.extension) {
                                highlightWorkspaceSource(content.text, target.extension)
                            }
                            val sourceModifier = if (wrapSourceLines) Modifier.fillMaxWidth()
                                else Modifier.fillMaxWidth().horizontalScroll(sourceHorizontalScroll).widthIn(max = 8000.dp)
                            Text(highlightedSource, sourceModifier,
                                fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp, softWrap = wrapSourceLines,
                                onTextLayout = { layout ->
                                    if (sourceOffset != null && !sourcePositioned) {
                                        sourcePositioned = true
                                        val line = layout.getLineForOffset(sourceOffset)
                                        val top = layout.getLineTop(line).roundToInt()
                                        val left = layout.getCursorRect(sourceOffset).left.roundToInt()
                                        scope.launch {
                                            withFrameNanos { }
                                            sourceScroll.scrollTo(top)
                                            sourceHorizontalScroll.scrollTo(left)
                                        }
                                    }
                                })
                        }
                    }
                    if (content.truncated) Text("文件较长，当前只预览开头部分；保存可获取完整文件。",
                        Modifier.padding(top = 12.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            else -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("该格式暂不支持直接阅读，可以保存或使用手机上的兼容应用打开。", fontSize = 13.sp)
                TextButton(onClick = ::openDocument) { ActionLabel("link", "用其他应用打开") }
            }
        }
    }
}

@Composable
private fun WorkspaceVideoPlayer(source: String, initialRatio: Float? = null, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var ratio by remember(source, initialRatio) { mutableFloatStateOf(initialRatio ?: (16f / 9f)) }
    var error by remember(source) { mutableStateOf("") }
    var attempt by remember(source) { mutableIntStateOf(0) }
    val player = remember(context) { android.widget.VideoView(context) }
    DisposableEffect(player) { onDispose { player.stopPlayback() } }
    LaunchedEffect(player, source, attempt) {
        error = ""
        player.setOnPreparedListener { media ->
            if (initialRatio == null && media.videoWidth > 0 && media.videoHeight > 0) ratio = (media.videoWidth.toFloat() / media.videoHeight).coerceIn(0.1f, 10f)
        }
        player.setOnErrorListener { _, _, _ -> error = "视频暂时无法播放，请检查链接或编码格式。"; true }
        player.setVideoURI(Uri.parse(source))
        player.setMediaController(android.widget.MediaController(context).also { it.setAnchorView(player) })
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AndroidView(factory = { player }, modifier = Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(14.dp)))
        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            TextButton({ attempt++ }) { ActionLabel("refresh", "重试") }
        }
    }
}

@Composable
private fun WorkspaceSideChat(vm: MobileViewModel, threadId: String, project: String, modifier: Modifier = Modifier,
    onOpenLink: (String) -> Unit) {
    val chat = vm.sideChatFor(threadId)
    val pending = chat.pendingQuestion
    var confirmReset by rememberSaveable(threadId) { mutableStateOf(false) }
    var showInfo by rememberSaveable(threadId) { mutableStateOf(false) }
    val list = rememberWorkspaceListState(vm, threadId, project, "side-chat")
    var lastExchangeCount by rememberSaveable { mutableIntStateOf(chat.exchanges.size) }
    var lastPending by rememberSaveable { mutableStateOf(pending) }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(pending, chat.exchanges.lastOrNull()) {
        if (lastPending != pending || lastExchangeCount != chat.exchanges.size) list.scrollToItem(0)
        lastPending = pending
        lastExchangeCount = chat.exchanges.size
    }
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("跟随主对话", Modifier.weight(1f).padding(start = 4.dp), fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            IconButton({ showInfo = true }, Modifier.semantics { contentDescription = "侧聊说明" }) {
                LineIcon("info", Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (chat.exchanges.isNotEmpty() || chat.error.isNotBlank()) {
                IconButton({ confirmReset = true }, enabled = pending == null,
                    modifier = Modifier.semantics { contentDescription = "结束侧聊" }) {
                    LineIcon("trash", Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (chat.notice.isNotBlank()) MutedText(chat.notice, Modifier.padding(top = 6.dp))
        if (!vm.connected) MutedText("连接 Codex 后可以发送侧边问题。", Modifier.padding(top = 6.dp))
        if (chat.exchanges.isEmpty() && pending == null) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                        LineIcon("chat", Modifier.size(28.dp), MaterialTheme.colorScheme.secondary)
                    }
                }
                Text("围绕当前任务，随时问一句", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text("比如：刚才为什么这样改？", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else LazyColumn(state = list, reverseLayout = true, modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (pending != null) item {
                SideChatBubble("你", pending)
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallProgress("正在回答")
                }
            }
            items(chat.exchanges.asReversed()) { exchange ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SideChatBubble("你", exchange.question)
                    SideChatBubble("Codex", exchange.answer, onOpenLink)
                }
            }
        }
        if (chat.error.isNotBlank()) Text(chat.error, fontSize = 12.sp, color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(bottom = 6.dp))
        Surface(Modifier.fillMaxWidth().padding(bottom = 12.dp).animateContentSize(),
            shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
            Row(Modifier.padding(6.dp), verticalAlignment = Alignment.Bottom) {
                BasicTextField(chat.draft, { vm.editSideChat(threadId, it) },
                    Modifier.weight(1f).heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 13.dp),
                    maxLines = 4, textStyle = LocalTextStyle.current.copy(fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { field ->
                        Box { if (chat.draft.isBlank()) Text("问一个问题…", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); field() }
                    })
                FilledIconButton(onClick = { keyboard?.hide(); vm.sendSideChat(threadId) },
                    enabled = vm.connected && pending == null && chat.draft.isNotBlank(),
                    modifier = Modifier.size(48.dp).semantics { contentDescription = "发送侧边问题" },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) {
                    LineIcon("send")
                }
            }
        }
    }
    if (showInfo) AlertDialog(onDismissRequest = { showInfo = false }, title = { Text("关于侧聊") },
        text = { Text("参考主对话继续问答，不执行命令或修改文件。结束侧聊会清除这里的问答。") },
        confirmButton = { TextButton({ showInfo = false }) { Text("知道了") } })
    if (confirmReset) AlertDialog(onDismissRequest = { confirmReset = false },
        title = { Text("结束这条侧聊？") },
        text = { Text("这条临时侧聊的问答将清除。下次提问时会从主对话重新分出。") },
        confirmButton = { TextButton({ confirmReset = false; vm.resetSideChat(threadId) }) { Text("结束侧聊") } },
        dismissButton = { TextButton({ confirmReset = false }) { Text("取消") } })
}

@Composable
private fun SideChatBubble(author: String, message: String, onOpenLink: (String) -> Unit = {}) {
    val isAssistant = author == "Codex"
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = if (isAssistant) Alignment.CenterStart else Alignment.CenterEnd) {
        Surface(if (isAssistant) Modifier.fillMaxWidth() else Modifier.widthIn(max = maxWidth * 0.88f),
            shape = RoundedCornerShape(16.dp, 16.dp, if (isAssistant) 16.dp else 5.dp, 16.dp),
            color = if (isAssistant) Color.Transparent else Color(0xFFE6DCC8)) {
            Column(Modifier.padding(horizontal = if (isAssistant) 4.dp else 14.dp, vertical = 10.dp)) {
                if (isAssistant) MarkdownMessage(message, onOpenLink = onOpenLink)
                else SelectionContainer { Text(message, fontSize = 14.sp) }
            }
        }
    }
}

@Composable
private fun WorkspaceMediaList(vm: MobileViewModel, threadId: String, messages: List<ChatLine>, cwd: String, onOpen: (WorkspaceMedia) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var media by remember(cwd) { mutableStateOf<List<WorkspaceMedia>>(emptyList()) }
    var indexed by remember(cwd) { mutableStateOf(false) }
    LaunchedEffect(messages, cwd) {
        media = withContext(Dispatchers.Default) { workspaceConversationMedia(messages, cwd) }
        indexed = true
    }
    var pendingKey by rememberSaveable(threadId, cwd) { mutableStateOf("") }
    var pendingLegacyVideoKey by rememberSaveable(threadId, cwd) { mutableStateOf("") }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val entry = vm.takeMediaExport(pendingKey) ?: media.firstOrNull { it.key == pendingKey }
        pendingKey = ""
        if (uri != null && entry != null) vm.saveWorkspaceMedia(entry, cwd, uri)
        else if (uri != null) android.widget.Toast.makeText(context, "媒体列表已更新，请重新选择下载", android.widget.Toast.LENGTH_SHORT).show()
    }
    fun saveVideoToGallery(entry: WorkspaceMedia) {
        if (vm.mediaDownloadFor(entry.key).busy) return
        val destination = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) createPendingVideoUri(context, entry.downloadName)
            else createLegacyVideoUri(context, entry.downloadName)
        }
        if (destination.isSuccess) {
            vm.saveWorkspaceMedia(entry, cwd, destination.getOrThrow(),
                publishVideoToGallery = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        } else {
            android.widget.Toast.makeText(context, "无法创建相册视频：${destination.exceptionOrNull()?.message ?: "未知错误"}", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val legacyVideoPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val entry = media.firstOrNull { it.key == pendingLegacyVideoKey }
        pendingLegacyVideoKey = ""
        if (granted && entry != null) saveVideoToGallery(entry)
        else if (!granted) android.widget.Toast.makeText(context, "需要存储权限才能保存到相册", android.widget.Toast.LENGTH_SHORT).show()
    }
    fun downloadMedia(entry: WorkspaceMedia) {
        if (entry.video) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                pendingLegacyVideoKey = entry.key
                legacyVideoPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else saveVideoToGallery(entry)
        } else {
            vm.prepareMediaExport(entry)
            pendingKey = entry.key
            saveLauncher.launch(entry.downloadName)
        }
    }
    if (!indexed) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { SmallProgress("正在整理媒体") }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), state = rememberWorkspaceListState(vm, threadId, cwd, "media"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        if (media.isEmpty()) item("empty-media") {
            WorkspaceEmptyCard("当前对话里还没有找到图片或视频。项目里的媒体也可以在「文件」中打开。")
        }
        items(media, key = { it.key }) { entry ->
            WorkspaceMediaRow(entry, vm, cwd, onOpen = { onOpen(entry) }, onDownload = { downloadMedia(entry) })
        }
        if (!vm.historyCursors[threadId].isNullOrBlank()) item("older-media") {
            TextButton({ vm.loadOlder() }, enabled = vm.connected && !vm.operationPending("加载历史", threadId), modifier = Modifier.fillMaxWidth()) {
                if (vm.operationPending("加载历史", threadId)) SmallProgress("正在查找更早的媒体") else Text("查找更早的媒体")
            }
        }
    }
}

private fun createPendingVideoUri(context: android.content.Context, name: String): Uri {
    val safeName = galleryVideoName(name)
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
        put(MediaStore.Video.Media.MIME_TYPE, videoMimeType(safeName))
        put(MediaStore.Video.Media.RELATIVE_PATH, "${android.os.Environment.DIRECTORY_MOVIES}/Andri")
        put(MediaStore.Video.Media.IS_PENDING, 1)
    }
    return context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        ?: error("无法创建相册视频")
}

@Suppress("DEPRECATION")
private fun createLegacyVideoUri(context: android.content.Context, name: String): Uri {
    val safeName = galleryVideoName(name)
    val directory = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES), "Andri")
    check(directory.exists() || directory.mkdirs()) { "无法创建相册目录" }
    val output = File(directory, safeName)
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DATA, output.absolutePath)
        put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
        put(MediaStore.Video.Media.MIME_TYPE, videoMimeType(safeName))
    }
    return context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        ?: error("无法创建相册视频")
}

private fun galleryVideoName(name: String): String {
    val candidate = name.substringAfterLast('/').substringAfterLast('\\').take(120)
    return candidate.takeUnless { it.isBlank() || it == "." || it == ".." } ?: "andri-video.mp4"
}

// The assignment crosses withContext, which the Compose lint detector does not follow.
@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
private fun WorkspaceMediaRow(entry: WorkspaceMedia, vm: MobileViewModel, cwd: String, onOpen: () -> Unit, onDownload: () -> Unit) {
    val cached by produceState<File?>(null, entry.key, cwd, vm.mediaCacheRevision) {
        value = withContext(Dispatchers.IO) { vm.cachedWorkspaceMedia(entry, cwd) }
    }
    val transfer = vm.mediaDownloadFor(entry.key)
    Surface(onClick = onOpen, shape = RoundedCornerShape(13.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WorkspaceMediaThumbnail(entry, cached)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(entry.label, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val available = cached != null || entry.source.startsWith("data:image/", true)
                    val status = when {
                        transfer.busy -> "下载中"
                        transfer.saved -> "已保存"
                        available -> "已下载"
                        else -> "未下载"
                    }
                    Text(listOf(entry.typeLabel, entry.formatLabel, status).filter { it.isNotBlank() }.joinToString(" · "),
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onDownload, enabled = !transfer.busy, modifier = Modifier.semantics {
                    contentDescription = if (entry.video) "保存视频到相册 ${entry.label}" else "下载 ${entry.label}"
                }) {
                    if (transfer.busy) SmallProgress("正在下载媒体") else LineIcon("download", Modifier.size(20.dp))
                }
            }
            if (transfer.busy) Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val fraction = transfer.progress.fraction
                if (fraction != null) LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(transfer.progress.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (entry.video) Text("离开页面仍会下载，网络中断后自动续传", fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (transfer.error.isNotBlank()) Text(transfer.error, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun WorkspaceEmptyCard(message: String) {
    Text(message, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp), fontSize = 13.sp,
        lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun WorkspaceFileRow(name: String, directory: Boolean, onClick: () -> Unit) {
    Column {
        Surface(onClick = onClick, color = Color.Transparent) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LineIcon(if (directory) "folder" else "file", Modifier.size(20.dp), MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(name, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (directory) "文件夹" else name.substringAfterLast('.', "文件").uppercase().take(16),
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LineIcon("chevron", Modifier.size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun rememberWorkspaceListState(vm: MobileViewModel, id: String, project: String, key: String): LazyListState {
    val position = vm.workspaceUiFor(id, project).positions[key] ?: WorkspacePosition()
    val state = rememberLazyListState(position.index, position.offset)
    LaunchedEffect(state, id, project, key) {
        snapshotFlow { Triple(state.isScrollInProgress, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) }
            .collect { (scrolling, index, offset) -> if (!scrolling) vm.updateWorkspaceUi(id, project) { it.at(key, WorkspacePosition(index, offset)) } }
    }
    DisposableEffect(state, id, project, key) {
        onDispose { vm.updateWorkspaceUi(id, project) { it.at(key, WorkspacePosition(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)) } }
    }
    return state
}

@Composable
private fun rememberWorkspaceReadingScroll(vm: MobileViewModel, id: String, project: String, key: String): ScrollState {
    val state = rememberScrollState(vm.workspaceUiFor(id, project).positions[key]?.offset ?: 0)
    LaunchedEffect(state, id, project, key) {
        snapshotFlow { state.isScrollInProgress to state.value }.collect { (scrolling, offset) ->
            if (!scrolling) vm.updateWorkspaceUi(id, project) { it.at(key, WorkspacePosition(offset = offset)) }
        }
    }
    DisposableEffect(state, id, project, key) {
        onDispose { vm.updateWorkspaceUi(id, project) { it.at(key, WorkspacePosition(offset = state.value)) } }
    }
    return state
}

@Composable
private fun WorkspaceGit(vm: MobileViewModel, threadId: String, cwd: String,
    panels: androidx.compose.runtime.saveable.SaveableStateHolder) {
    val session = vm.workspaceUiFor(threadId, cwd)
    val history = vm.gitHistoryFor(cwd)
    val detail = vm.gitCommitDiffFor(cwd, session.commit)
    val showingCommit = session.history && session.commit.isNotBlank()
    LaunchedEffect(cwd, vm.connected, session.history, session.commit) {
        if (vm.connected) {
            if (showingCommit) vm.loadGitCommitDiff(cwd, session.commit)
            else if (session.history) vm.loadGitHistory(cwd)
            else vm.loadGitDiff(cwd)
        }
    }
    val busy = if (showingCommit) detail.busy else if (session.history) history.busy else vm.gitDiffPath == cwd && vm.gitDiffBusy
    fun refresh() {
        if (showingCommit) vm.loadGitCommitDiff(cwd, session.commit, refresh = true)
        else if (session.history) vm.loadGitHistory(cwd, refresh = true)
        else vm.loadGitDiff(cwd)
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showingCommit) {
                IconButton({ vm.updateWorkspaceUi(threadId, cwd) { it.updateActiveGit(commit = "", commitTitle = "") } },
                    Modifier.semantics { contentDescription = "返回提交历史" }) { LineIcon("back") }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(session.commitTitle.ifBlank { "提交差异" }, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(session.commit.take(8), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Row(Modifier.weight(1f)) {
                    TextButton({ vm.updateWorkspaceUi(threadId, cwd) { it.updateActiveGit(history = false) } }, colors = ButtonDefaults.textButtonColors(
                        contentColor = if (!session.history) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)) { Text("未提交") }
                    TextButton({ vm.updateWorkspaceUi(threadId, cwd) { it.updateActiveGit(history = true, commit = "", commitTitle = "") } }, colors = ButtonDefaults.textButtonColors(
                        contentColor = if (session.history) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)) { Text("提交历史") }
                }
            }
            IconButton(::refresh, enabled = vm.connected && !busy,
                modifier = Modifier.semantics { contentDescription = "刷新 Git 内容" }) {
                if (busy) SmallProgress("正在读取 Git 内容") else LineIcon("refresh", Modifier.size(18.dp))
            }
        }
        val error = if (showingCommit) detail.error else if (session.history) history.error else vm.gitDiffError.takeIf { vm.gitDiffPath == cwd }.orEmpty()
        if (error.isNotBlank()) Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(error, Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
            TextButton(::refresh, enabled = vm.connected && !busy) { Text("重试") }
        }
        panels.SaveableStateProvider("git:$threadId:$cwd:${if (showingCommit) session.commit else if (session.history) "history" else "uncommitted"}") {
            when {
                showingCommit && detail.loaded -> WorkspaceDiffList(detail.text, emptyMessage = "此提交没有可显示的文件差异。", stageLabel = "提交差异", listState = rememberWorkspaceListState(vm, threadId, cwd, "commit:${session.commit}"))
                showingCommit && !vm.connected -> WorkspaceEmptyCard("连接服务器后读取该次提交。")
                showingCommit -> Unit
                session.history && !history.loaded && history.commits.isEmpty() -> { if (!vm.connected) WorkspaceEmptyCard("连接服务器后查看提交历史。") }
                session.history -> LazyColumn(Modifier.fillMaxSize(), state = rememberWorkspaceListState(vm, threadId, cwd, "git:history"),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
                    item("scope") { Text("当前分支的提交记录", Modifier.padding(bottom = 8.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (history.loaded && history.commits.isEmpty()) item("empty-history") { WorkspaceEmptyCard("这个仓库还没有提交记录。") }
                    if (!vm.connected && history.commits.isEmpty()) item("offline-history") { WorkspaceEmptyCard("连接服务器后查看提交历史。") }
                    items(history.commits, key = { it.revision }) { commit ->
                        Column {
                            Surface(onClick = { vm.updateWorkspaceUi(threadId, cwd) { it.updateActiveGit(commit = commit.revision, commitTitle = commit.title) } }, color = Color.Transparent) {
                                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(commit.title.ifBlank { "（无提交说明）" }, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(listOf(commit.revision.take(8), commit.author, relativeThreadTime(commit.timeSeconds * 1000)).filterNotNull().filter(String::isNotBlank).joinToString(" · "),
                                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    LineIcon("chevron", Modifier.size(18.dp))
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    if (history.hasMore) item("more-history") {
                        TextButton({ vm.loadGitHistory(cwd, more = true) }, enabled = vm.connected && !history.busy, modifier = Modifier.fillMaxWidth()) {
                            if (history.busy) SmallProgress("正在读取更多提交") else Text("更早的提交")
                        }
                    }
                }
                vm.gitDiffLoaded && vm.gitDiffPath == cwd -> {
                    val sections = remember(vm.gitDiff) { workspaceDiffSections(vm.gitDiff) }
                    if (sections.isEmpty()) Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text("暂无未提交改动", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton({ vm.updateWorkspaceUi(threadId, cwd) { it.updateActiveGit(history = true) } }) { Text("查看提交历史") }
                    } else WorkspaceDiffList(vm.gitDiff, listState = rememberWorkspaceListState(vm, threadId, cwd, "git:uncommitted"))
                }
                !vm.connected -> WorkspaceEmptyCard("连接服务器后查看未提交改动。")
                else -> Unit
            }
        }
    }
}

@Composable
private fun WorkspaceDiffList(diff: String, emptyMessage: String = "当前没有 Git 改动。",
    stageLabel: String = "工作区状态", listState: LazyListState = rememberLazyListState()) {
    val sections = remember(diff, stageLabel) { workspaceDiffSections(diff, stageLabel) }
    if (sections.isEmpty()) { WorkspaceEmptyCard(emptyMessage); return }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
        items(sections, key = { it.id }) { section ->
            var expanded by rememberSaveable(section.id) { mutableStateOf(false) }
            Column {
                Surface(onClick = { expanded = !expanded }, color = Color.Transparent) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(section.title, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("+${section.additions}", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                                Text("−${section.deletions}", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                        LineIcon(if (expanded) "chevron-up" else "chevron", Modifier.size(18.dp))
                    }
                }
                AnimatedVisibility(expanded) {
                    SelectionContainer {
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                            items(section.lines) { line ->
                                val added = line.startsWith('+') && !line.startsWith("+++")
                                val removed = line.startsWith('-') && !line.startsWith("---")
                                Text(line, Modifier.fillMaxWidth().background(when {
                                    added -> MaterialTheme.colorScheme.secondaryContainer
                                    removed -> MaterialTheme.colorScheme.error.copy(alpha = .08f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                }).padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 12.sp, lineHeight = 19.sp,
                                    fontFamily = FontFamily.Monospace, color = when {
                                        added -> MaterialTheme.colorScheme.onSecondaryContainer
                                        removed -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    })
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

// The producer assigns value below; Compose lint misses assignments across withContext.
@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
private fun WorkspaceMediaThumbnail(entry: WorkspaceMedia, cached: File?) {
    val bitmap by produceState<Bitmap?>(null, entry.key, cached?.path) {
        value = if (entry.video) null else withContext(Dispatchers.IO) {
            runCatching {
                val bytes = when {
                    entry.source.startsWith("data:image/", true) -> {
                        val encoded = entry.source.substringAfter(',')
                        check(encoded.length <= MAX_CHAT_IMAGE_BYTES * 2)
                        Base64.decode(encoded, Base64.DEFAULT)
                    }
                    cached != null && cached.length() <= MAX_CHAT_IMAGE_BYTES -> cached.readBytes()
                    else -> null
                }
                bytes?.let { imageDecodeSemaphore.withPermit { decodeChatBitmap(it, 65_536) } }
            }.getOrNull()
        }
    }
    Box(Modifier.size(60.dp).clip(RoundedCornerShape(10.dp))
        .background(if (entry.video) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer)
        .semantics { contentDescription = "${entry.typeLabel}缩略图" }, contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val tint = if (entry.video) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
            LineIcon(if (entry.video) "video" else "image", Modifier.size(24.dp), tint)
            Text(entry.typeLabel, fontSize = 10.sp, color = tint)
        }
    }
}

@Composable
private fun SmoothAssistantMessage(line: ChatLine, vm: MobileViewModel, onOpenLink: (String) -> Unit, canCopy: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var visible by rememberSaveable(line.id) { mutableStateOf(if (line.streaming) "" else assistantAnswerText(line.text)) }
    var animate by remember(line.id) { mutableStateOf(line.streaming) }
    val answerText = assistantAnswerText(line.text)
    var copied by remember(line.id) { mutableStateOf(false) }
    LaunchedEffect(copied, answerText) {
        if (copied) { delay(1_500); copied = false }
    }
    // The ViewModel replaces the line for each delta. Keying by the actual target
    // makes each replacement observable while keeping the already revealed prefix.
    LaunchedEffect(line.id, answerText, line.streaming) {
        animate = animate || line.streaming
        if (!animate) {
            visible = answerText
            return@LaunchedEffect
        }
        while (visible != answerText) {
            withFrameNanos { }
            visible = nextStreamText(visible, answerText)
        }
    }
    val base = vm.activeThread?.cwd?.ifBlank { vm.cwd } ?: vm.cwd
    val sources = remember(line.images, base) { distinctChatImageSources(line.images, base) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (visible.isNotEmpty()) ChatMarkdown(visible, vm, base, onOpenLink, excludedImages = sources.toSet(), selectable = canCopy)
        if (sources.isNotEmpty()) ChatImageGallery(sources, vm, base)
        if (canCopy && answerText.isNotBlank()) {
            IconButton(onClick = {
                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Andri 生成文字", answerText))
                copied = true
            }, modifier = Modifier.size(48.dp).semantics { contentDescription = if (copied) "已复制最终答复" else "复制最终答复" }) {
                LineIcon(if (copied) "check" else "copy", Modifier.size(18.dp),
                    if (copied) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
            }
        }
    }
}

private fun assistantAnswerText(text: String): String {
    val marker = Regex("(?m)^[ \\t]*(?:改动见|改动位于|修改见|修改位于|相关文件见|文件改动见|代码改动见)\\s*[:：]?").find(text)
    return if (marker != null && text.substring(0, marker.range.first).isNotBlank())
        text.substring(0, marker.range.first).trimEnd() else text
}

@Composable
private fun ChatImageGallery(sources: List<String>, vm: MobileViewModel, baseDirectory: String,
    thumbnailSize: androidx.compose.ui.unit.Dp = 76.dp) {
    var selectedIndex by remember(sources) { mutableIntStateOf(-1) }
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        sources.forEachIndexed { index, source ->
            key(index, source) {
                ChatImageSource(source, vm, baseDirectory, compact = true, onClick = { selectedIndex = index },
                    modifier = Modifier.size(thumbnailSize))
            }
        }
    }
    if (selectedIndex >= 0) {
        val pagerState = rememberPagerState(initialPage = selectedIndex) { sources.size }
        Dialog(onDismissRequest = { selectedIndex = -1 }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                    ChatImageSource(sources[page], vm, baseDirectory, galleryPage = true)
                }
                TextButton(onClick = { selectedIndex = -1 }, modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)) {
                    ActionLabel("close", "关闭", Color.White)
                }
                if (sources.size > 1) {
                    Text("${pagerState.currentPage + 1} / ${sources.size}",
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp), color = MaterialTheme.colorScheme.surface,
                        fontSize = 13.sp)
                }
            }
        }
    }
}

// Every produceState producer below assigns value; the current lint detector misses these assignments.
@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
private fun ChatImage(
    source: String,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null,
    galleryPage: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val saveScope = rememberCoroutineScope()
    var retryCount by remember(source) { mutableIntStateOf(0) }
    val imageLoad by produceState<ChatImageLoad?>(null, source, retryCount) {
        value = null
        value = withContext(Dispatchers.IO) {
            try {
                val bytes = when {
                    source.startsWith("data:image/", true) -> {
                        val encoded = source.substringAfter(",", "")
                        check(encoded.length <= MAX_CHAT_IMAGE_BYTES * 2) { "图片超过 10 MB" }
                        Base64.decode(encoded, Base64.DEFAULT).also {
                            check(it.size <= MAX_CHAT_IMAGE_BYTES) { "图片超过 10 MB" }
                        }
                    }
                    source.startsWith("https://", true) ->
                        remoteImageLoadSemaphore.withPermit { loadCachedRemoteImage(source, context.cacheDir) }
                    source.startsWith("file:") -> {
                        val file = File(URI(source)).canonicalFile
                        val allowedFolders = listOf("markdown-images", "linked-images").map {
                            File(context.cacheDir, it).canonicalPath + "/"
                        }
                        check(allowedFolders.any(file.path::startsWith)) { "图片缓存路径无效" }
                        check(file.length() in 1..MAX_CHAT_IMAGE_BYTES.toLong()) { "图片超过 10 MB" }
                        file.readBytes()
                    }
                    else -> null
                }
                check(bytes != null) { "图片来源格式不受支持" }
                val decoded = imageDecodeSemaphore.withPermit { decodeChatBitmap(bytes) }
                check(decoded != null) { "图片格式无法解码" }
                ChatImageLoad(bytes = bytes, bitmap = decoded)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                ChatImageLoad(error = error.message?.take(180).orEmpty().ifBlank { "图片读取失败" })
            }
        }
    }
    val originalBytes = imageLoad?.bytes
    val bitmap = imageLoad?.bitmap
    val loadError = imageLoad?.error
    var previewOpen by remember(source) { mutableStateOf(false) }
    val previewTransition = remember(source) { MutableTransitionState(false) }
    val previewScope = rememberCoroutineScope()
    fun openPreview() {
        previewOpen = true
        previewTransition.targetState = true
    }
    fun closePreview() {
        if (!previewOpen || !previewTransition.targetState) return
        previewTransition.targetState = false
        previewScope.launch {
            delay(220)
            if (!previewTransition.targetState) previewOpen = false
        }
    }
    val previewBitmap by produceState<android.graphics.Bitmap?>(null, source, previewOpen, originalBytes) {
        value = if (!previewOpen && !galleryPage) null else withContext(Dispatchers.IO) {
            originalBytes?.let { decodeChatBitmap(it, MAX_CHAT_IMAGE_PREVIEW_PIXELS) }
        }
    }
    var saveStatus by remember(source) { mutableStateOf("") }
    var saving by remember(source) { mutableStateOf(false) }
    var pendingLegacySave by remember(source) { mutableStateOf<Triple<ByteArray, String, String>?>(null) }
    val mimeType = remember(source, originalBytes) { imageMimeType(source, originalBytes) }
    val suggestedName = remember(source, mimeType) { imageFileName(source, mimeType) }
    fun reportSaveResult(message: String) {
        saveStatus = message
        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
    }
    fun saveToGallery(bytes: ByteArray, name: String, type: String, legacy: Boolean) {
        saving = true
        saveStatus = "正在保存到相册…"
        saveScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (legacy) saveImageToLegacyGallery(context, bytes, name, type)
                    else saveImageToGallery(context, bytes, name, type)
                }
                reportSaveResult("原图已保存到相册")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                reportSaveResult("保存失败：${error.message ?: "无法写入相册"}")
            } finally {
                saving = false
            }
        }
    }
    val legacyStoragePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val pending = pendingLegacySave
        pendingLegacySave = null
        if (granted && pending != null) saveToGallery(pending.first, pending.second, pending.third, legacy = true)
        else {
            saving = false
            if (!granted) reportSaveResult("需要存储权限才能保存到相册")
        }
    }
    fun saveOriginal() {
        if (saving) return
        val bytes = originalBytes
        if (bytes == null) reportSaveResult("图片尚未加载完成")
        else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveToGallery(bytes, suggestedName, mimeType, legacy = false)
        } else if (context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingLegacySave = Triple(bytes, suggestedName, mimeType)
            saving = true
            saveStatus = "等待存储权限…"
            legacyStoragePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else saveToGallery(bytes, suggestedName, mimeType, legacy = true)
    }

    if (bitmap != null && galleryPage) {
        Box(Modifier.fillMaxSize()) {
            ZoomablePreviewImage((previewBitmap ?: bitmap)!!, source)
            Column(Modifier.align(Alignment.BottomStart).safeDrawingPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = ::saveOriginal, enabled = !saving) {
                    ActionLabel("download", if (saving) "正在保存…" else "下载原图", Color.White)
                }
                if (saveStatus.isNotBlank()) ImageSaveFeedback(saveStatus)
            }
        }
    } else if (bitmap != null) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Image(bitmap!!.asImageBitmap(), contentDescription = if (compact) "点按放大图片" else "点按查看原图",
                modifier = (if (compact) modifier else modifier.fillMaxWidth().heightIn(max = 360.dp))
                    .clip(RoundedCornerShape(if (compact) 10.dp else 14.dp))
                    .clickable { onClick?.invoke() ?: openPreview() },
                contentScale = if (compact) ContentScale.Crop else ContentScale.Fit)
            if (!compact) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onClick?.invoke() ?: openPreview() }) { ActionLabel("eye", "查看原图") }
                    TextButton(onClick = ::saveOriginal, enabled = !saving) {
                        ActionLabel("download", if (saving) "正在保存…" else "下载原图")
                    }
                }
                if (saveStatus.isNotBlank()) Text(saveStatus, fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    } else if (source.isNotBlank() && imageLoad == null) {
        if (galleryPage) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (compact) {
            Box(modifier.size(76.dp).clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        } else SmallProgress("正在加载图片")
    } else if (source.isNotBlank()) {
        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
        val retryAction: @Composable () -> Unit = {
            TextButton(onClick = { retryCount++ }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                ActionLabel("refresh", "重试加载", iconSize = 14.dp, fontSize = 12.sp)
            }
        }
        val copyLinkAction: @Composable () -> Unit = {
            if (source.startsWith("https://", true)) {
                TextButton(onClick = {
                    clipboard.setPrimaryClip(ClipData.newPlainText("图片链接", source))
                }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    ActionLabel("link", "复制链接", iconSize = 14.dp, fontSize = 12.sp)
                }
            }
        }
        if (compact) {
            Column(modifier.size(76.dp).clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant).padding(3.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("加载失败", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                retryAction()
            }
        } else if (galleryPage) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text("图片加载失败：${loadError.orEmpty()}", color = Color.White, fontSize = 13.sp)
                Row { retryAction(); copyLinkAction() }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("图片加载失败：${loadError.orEmpty()}", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row { retryAction(); copyLinkAction() }
            }
        }
    }

    if (previewOpen && bitmap != null) {
        val zoomBitmap = previewBitmap ?: bitmap
        var scale by remember(source) { mutableFloatStateOf(1f) }
        var offsetX by remember(source) { mutableFloatStateOf(0f) }
        var offsetY by remember(source) { mutableFloatStateOf(0f) }
        androidx.compose.ui.window.Dialog(
            onDismissRequest = ::closePreview,
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            AnimatedVisibility(visibleState = previewTransition,
                enter = fadeIn(tween(180)) + scaleIn(tween(220), initialScale = .96f),
                exit = fadeOut(tween(150)) + scaleOut(tween(180), targetScale = .98f)) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Image(zoomBitmap!!.asImageBitmap(), contentDescription = "原图预览，可双指缩放并拖动",
                        modifier = Modifier.fillMaxSize()
                            .pointerInput(source) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    scale = (scale * zoom).coerceIn(1f, 6f)
                                    if (scale <= 1f) { offsetX = 0f; offsetY = 0f }
                                    else { offsetX += pan.x; offsetY += pan.y }
                                }
                            }
                            .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offsetX, translationY = offsetY),
                        contentScale = ContentScale.Fit)
                    TextButton(onClick = ::closePreview, modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)) {
                        ActionLabel("close", "关闭", Color.White)
                    }
                    Column(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (saveStatus.isNotBlank()) ImageSaveFeedback(saveStatus)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextButton(onClick = { scale = 1f; offsetX = 0f; offsetY = 0f }) { ActionLabel("refresh", "重置缩放", Color.White) }
                            TextButton(onClick = ::saveOriginal, enabled = !saving) {
                                ActionLabel("download", if (saving) "正在保存…" else "下载原图", Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomablePreviewImage(bitmap: Bitmap, source: String) {
    var transform by remember(source) { mutableStateOf(PreviewImageTransform()) }
    var viewport by remember(source) { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    fun applyGesture(zoom: Float, pan: Offset, focus: Offset) {
        transform = transformPreviewImage(transform, zoom, pan.x, pan.y, focus.x, focus.y,
            viewport.width.toFloat(), viewport.height.toFloat(), bitmap.width.toFloat(), bitmap.height.toFloat())
    }
    fun toggleZoom(focus: Offset) {
        if (transform.scale > 1f) transform = PreviewImageTransform()
        else applyGesture(3f, Offset.Zero, focus)
    }
    Box(Modifier.fillMaxSize().clipToBounds().onSizeChanged {
        viewport = it
        applyGesture(1f, Offset.Zero, Offset(it.width / 2f, it.height / 2f))
    }) {
        Box(Modifier.fillMaxSize()
                .pointerInput(source, bitmap) {
                    detectTapGestures(onDoubleTap = { toggleZoom(it) })
                }
                .pointerInput(source, bitmap) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            // At 1x, leave a single-finger swipe to the attachment gallery pager.
                            if (event.changes.count { it.pressed } > 1 || transform.scale > 1f) {
                                val focus = event.calculateCentroid(useCurrent = false)
                                if (focus.x.isFinite() && focus.y.isFinite()) {
                                    applyGesture(event.calculateZoom(), event.calculatePan(), focus)
                                    event.changes.forEach { change ->
                                        if (change.position != change.previousPosition) change.consume()
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }) {
            Image(bitmap.asImageBitmap(), contentDescription = "图片预览，可双指缩放、拖动和双击放大复原",
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = transform.scale
                    scaleY = transform.scale
                    translationX = transform.x
                    translationY = transform.y
                }, contentScale = ContentScale.Fit)
        }
        TextButton(onClick = { toggleZoom(Offset(viewport.width / 2f, viewport.height / 2f)) },
            modifier = Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(16.dp)
                .background(Color.Black.copy(alpha = .5f), RoundedCornerShape(12.dp))) {
            ActionLabel(if (transform.scale > 1f) "refresh" else "plus", if (transform.scale > 1f) "复原" else "放大", Color.White)
        }
    }
}

@Composable
private fun ImageSaveFeedback(status: String) {
    Text(status, Modifier.background(Color.Black.copy(alpha = .7f), RoundedCornerShape(8.dp))
        .padding(horizontal = 12.dp, vertical = 8.dp).semantics {
            liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
        }, fontSize = 13.sp, color = Color.White)
}

private fun saveImageToGallery(context: android.content.Context, bytes: ByteArray, name: String, mimeType: String) {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, mimeType)
        put(MediaStore.Images.Media.RELATIVE_PATH, "${android.os.Environment.DIRECTORY_PICTURES}/Andri")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("无法创建相册图片")
    try {
        resolver.openOutputStream(uri, "w")?.use { it.write(bytes) } ?: error("无法写入相册图片")
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    } catch (error: Throwable) {
        resolver.delete(uri, null, null)
        throw error
    }
}

private fun saveVideoToGallery(context: android.content.Context, source: File, name: String) {
    val mimeType = videoMimeType(name)
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, name)
        put(MediaStore.Video.Media.MIME_TYPE, mimeType)
        put(MediaStore.Video.Media.RELATIVE_PATH, "${android.os.Environment.DIRECTORY_MOVIES}/Andri")
        put(MediaStore.Video.Media.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: error("无法创建相册视频")
    try {
        resolver.openOutputStream(uri, "w")?.use { output -> source.inputStream().use { it.copyTo(output, 128 * 1024) } }
            ?: error("无法写入相册视频")
        resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
    } catch (error: Throwable) {
        resolver.delete(uri, null, null)
        throw error
    }
}

@Suppress("DEPRECATION")
private fun saveVideoToLegacyGallery(context: android.content.Context, source: File, name: String) {
    val directory = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES), "Andri")
    check(directory.exists() || directory.mkdirs()) { "无法创建相册目录" }
    val output = File(directory, name)
    source.inputStream().use { input -> output.outputStream().use { input.copyTo(it, 128 * 1024) } }
    android.media.MediaScannerConnection.scanFile(context, arrayOf(output.absolutePath), arrayOf(videoMimeType(name)), null)
}

private fun videoMimeType(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "m4v" -> "video/x-m4v"
    "mov" -> "video/quicktime"
    "3gp" -> "video/3gpp"
    "webm" -> "video/webm"
    "mkv" -> "video/x-matroska"
    "avi" -> "video/x-msvideo"
    else -> "video/mp4"
}

@Suppress("DEPRECATION")
private fun saveImageToLegacyGallery(context: android.content.Context, bytes: ByteArray, name: String, mimeType: String) {
    val directory = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), "Andri")
    check(directory.exists() || directory.mkdirs()) { "无法创建相册目录" }
    val output = File(directory, name)
    output.outputStream().use { it.write(bytes) }
    android.media.MediaScannerConnection.scanFile(context, arrayOf(output.absolutePath), arrayOf(mimeType), null)
}

private fun imageMimeType(source: String, bytes: ByteArray?): String {
    if (source.startsWith("data:image/", true)) return source.substringAfter("data:").substringBefore(';')
    val path = runCatching { if (source.startsWith("file:", true)) URI(source).path else URI(source).path }.getOrNull().orEmpty()
    return when (path.substringAfterLast('.', "").lowercase()) {
        "svg" -> "image/svg+xml"
        "png" -> "image/png"; "gif" -> "image/gif"; "webp" -> "image/webp"; "bmp" -> "image/bmp"
        "avif" -> "image/avif"; "heic" -> "image/heic"; "heif" -> "image/heif"
        else -> when {
            bytes?.getOrNull(0) == 0xFF.toByte() && bytes.getOrNull(1) == 0xD8.toByte() -> "image/jpeg"
            bytes != null && isPngImage(bytes) -> "image/png"
            bytes?.take(6)?.toByteArray()?.decodeToString()?.startsWith("GIF8") == true -> "image/gif"
            else -> "image/jpeg"
        }
    }
}

private fun imageFileName(source: String, mimeType: String): String {
    val extension = when (mimeType.lowercase()) {
        "image/svg+xml" -> "svg"
        "image/png" -> "png"; "image/gif" -> "gif"; "image/webp" -> "webp"; "image/bmp" -> "bmp"
        "image/avif" -> "avif"; "image/heic" -> "heic"; "image/heif" -> "heif"; else -> "jpg"
    }
    val candidate = runCatching { URI(source).path.orEmpty().substringAfterLast('/') }.getOrDefault("")
        .substringBefore('?').take(80)
    return candidate.takeIf { it.matches(Regex("[A-Za-z0-9._-]+\\.[A-Za-z0-9]{1,8}")) } ?: "andri-image.$extension"
}

private const val MAX_CHAT_IMAGE_BYTES = 10 * 1024 * 1024
private val remoteImageLoadSemaphore = Semaphore(permits = 4)
private val imageDecodeSemaphore = Semaphore(permits = 2)
private const val MAX_CHAT_IMAGE_SOURCE_PIXELS = 100_000_000L
private const val MAX_CHAT_IMAGE_DECODE_PIXELS = 2_500_000L
private const val MAX_CHAT_IMAGE_PREVIEW_PIXELS = 20_000_000L
private data class ChatImageLoad(val bytes: ByteArray? = null, val bitmap: android.graphics.Bitmap? = null, val error: String? = null)
private data class WorkspaceImageLoad(val uri: String? = null, val error: String? = null)

private fun decodeChatBitmap(bytes: ByteArray, maxPixels: Long = MAX_CHAT_IMAGE_DECODE_PIXELS): android.graphics.Bitmap? {
    if (bytes.isEmpty() || bytes.size > MAX_CHAT_IMAGE_BYTES) return null
    if (isSvgImage(bytes)) return decodeSvgBitmap(bytes, maxPixels)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        decodeWithImageDecoder(bytes, maxPixels)?.let { return it }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val width = bounds.outWidth
    val height = bounds.outHeight
    if (width <= 0 || height <= 0 || width.toLong() * height > MAX_CHAT_IMAGE_SOURCE_PIXELS) return null
    var sample = 1
    while ((width.toLong() / sample) * (height.toLong() / sample) > maxPixels ||
        maxOf(width, height) / sample > 8192) sample *= 2
    return try {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inSampleSize = sample
        })
    } catch (_: OutOfMemoryError) {
        null
    }
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.P)
private fun decodeWithImageDecoder(bytes: ByteArray, maxPixels: Long): Bitmap? = try {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))) { decoder, info, _ ->
        val width = info.size.width
        val height = info.size.height
        require(width > 0 && height > 0 && width.toLong() * height <= MAX_CHAT_IMAGE_SOURCE_PIXELS) { "图片尺寸过大" }
        val scale = minOf(1.0, kotlin.math.sqrt(maxPixels.toDouble() / (width.toDouble() * height)), 8192.0 / maxOf(width, height))
        decoder.setTargetSize((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
} catch (_: Exception) {
    null
} catch (_: OutOfMemoryError) {
    null
}

private fun decodeSvgBitmap(bytes: ByteArray, maxPixels: Long): Bitmap? {
    return try {
        val svg = SVG.getFromString(bytes.toString(Charsets.UTF_8))
        val viewBox = svg.documentViewBox
        val width = svg.documentWidth.takeIf { it.isFinite() && it > 0f } ?: viewBox?.width()
        val height = svg.documentHeight.takeIf { it.isFinite() && it > 0f } ?: viewBox?.height()
        if (width == null || height == null || !width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f) return null
        val scale = minOf(1f, kotlin.math.sqrt(maxPixels.toDouble() / (width.toDouble() * height)).toFloat(), 8192f / maxOf(width, height))
        val outWidth = (width * scale).toInt().coerceAtLeast(1)
        val outHeight = (height * scale).toInt().coerceAtLeast(1)
        Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            canvas.scale(outWidth / width, outHeight / height)
            svg.renderToCanvas(canvas)
        }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }
}

// Every produceState producer below assigns value; the current lint detector misses these assignments.
@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
private fun ChatImageSource(
    source: String,
    vm: MobileViewModel,
    baseDirectory: String,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null,
    galleryPage: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cachedFile = source.startsWith("file:") && runCatching {
        File(URI(source)).canonicalPath.startsWith(File(context.cacheDir, "markdown-images").canonicalPath + "/")
    }.getOrDefault(false)
    val indexedCache = if (galleryPage) remember(source, baseDirectory, vm.mediaCacheRevision) {
        val resolved = workspacePreviewTarget(source, baseDirectory)?.source ?: source
        vm.cachedWorkspaceMedia(WorkspaceMedia(resolved, false, ""), baseDirectory)
    } else null
    if (indexedCache != null) {
        ChatImage(indexedCache.toURI().toString(), compact, onClick, galleryPage, modifier)
        return
    }
    if (source.startsWith("http://", true)) {
        Text("图片链接不安全，已跳过", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else if (source.startsWith("https://", true) || source.startsWith("data:image/", true) || cachedFile) {
        ChatImage(source, compact, onClick, galleryPage, modifier)
    } else {
        val serverPath = if (source.startsWith("file:", true)) runCatching { URI(source).path }.getOrNull() ?: source else source
        var retryCount by remember(serverPath, baseDirectory) { mutableIntStateOf(0) }
        val local by produceState<WorkspaceImageLoad?>(null, serverPath, baseDirectory, retryCount) {
            value = null
            value = try {
                WorkspaceImageLoad(uri = vm.cacheWorkspaceImage(serverPath, baseDirectory))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                WorkspaceImageLoad(error = error.message?.take(180).orEmpty().ifBlank { "服务器图片读取失败" })
            }
        }
        when {
            local == null -> SmallProgress("正在读取图片")
            local!!.uri != null -> ChatImage(local!!.uri!!, compact, onClick, galleryPage, modifier)
            else -> {
                val errorModifier = if (galleryPage) Modifier.fillMaxSize() else Modifier.then(if (compact) modifier else Modifier)
                Column(errorModifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Text("无法读取图片：${local!!.error}", fontSize = 11.sp,
                        color = if (galleryPage) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { retryCount++ }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                        ActionLabel("refresh", "重试", iconSize = 14.dp, fontSize = 12.sp,
                            color = if (galleryPage) Color.White else Color.Unspecified)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMarkdown(markdown: String, vm: MobileViewModel, baseDirectory: String, onOpenLink: (String) -> Unit = {},
    excludedImages: Set<String> = emptySet(), selectable: Boolean = true) {
    val bounded = truncateChatText(visualizationPreviewLinks(markdown))
    val plainImagePaths = remember(bounded, baseDirectory) { plainWorkspaceImagePaths(bounded, baseDirectory) }
    val compacted = remember(bounded, plainImagePaths) {
        removePlainWorkspaceImagePaths(bounded, plainImagePaths, baseDirectory)
    }
    if (compacted.isNotBlank()) MarkdownMessage(compacted, onOpenLink, selectable)
    if (markdown.codePointCount(0, markdown.length) > MAX_MARKDOWN_RENDER_CHARS) {
        Text("内容较长，仅展示前 ${MAX_MARKDOWN_RENDER_CHARS / 1000} 千字符。", fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    distinctChatImageSources(markdownImageDestinations(compacted), baseDirectory).filterNot { it in excludedImages }.forEach { destination ->
        val target = workspacePreviewTarget(destination, baseDirectory)
        val source = target?.source ?: destination
        key(source) { ChatImageSource(source, vm, baseDirectory,
            onClick = if (source.startsWith("data:image/", true)) null else ({ onOpenLink(target?.navigationLink ?: source) })) }
    }
    plainImagePaths.filterNot { it in excludedImages }.forEach { path ->
        key("plain-image-attachment:$path") {
            ChatWorkspaceImageAttachment(path, vm, baseDirectory, onOpenLink)
        }
    }
    val htmlPages = remember(bounded, baseDirectory) { workspaceHtmlAttachments(bounded, baseDirectory) }
    htmlPages.forEach { page ->
        key("html-attachment:${page.source}") {
            Surface(shape = RoundedCornerShape(13.dp), color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.clickable { onOpenLink(page.navigationLink) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LineIcon("link", Modifier.size(24.dp), MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(page.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        Text("HTML 网页 · 点击打开", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LineIcon("chevron", Modifier.size(18.dp))
                }
            }
        }
    }
    val audioPages = remember(compacted, baseDirectory) {
        audioAttachmentPaths(compacted).mapNotNull { workspacePreviewTarget(it, baseDirectory) }
            .filter { it.kind == WorkspacePreviewKind.AUDIO }.distinctBy { it.source }
    }
    audioPages.forEach { audio ->
        key("audio-attachment:${audio.source}") {
            Surface(shape = RoundedCornerShape(13.dp), color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.clickable { onOpenLink(audio.navigationLink) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LineIcon("play", Modifier.size(24.dp), MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(audio.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("音频 · 点击试听", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LineIcon("chevron", Modifier.size(18.dp))
                }
            }
        }
    }
    videoAttachmentPaths(compacted).forEach { path ->
        val target = workspacePreviewTarget(path, baseDirectory)
        if (target?.kind == WorkspacePreviewKind.VIDEO) {
            if (target.remote) WorkspaceVideoPlayer(target.source)
            else ChatVideoSource(target.source, vm, baseDirectory)
        }
    }
}

@Composable
private fun ChatWorkspaceImageAttachment(
    path: String,
    vm: MobileViewModel,
    baseDirectory: String,
    onOpenLink: (String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var expanded by rememberSaveable(path) { mutableStateOf(false) }
    val fileName = path.substringAfterLast('/').ifBlank { "聊天图片" }
    val extension = fileName.substringAfterLast('.', "图片").uppercase()
    Surface(
        shape = RoundedCornerShape(13.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().animateContentSize(tween(180))
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ChatImageSource(
                    workspaceFileLink(path), vm, baseDirectory, compact = true,
                    onClick = { onOpenLink(workspaceFileLink(path)) },
                    modifier = Modifier.size(58.dp)
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("图片附件", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("$extension 图片 · 点击查看", fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(if (expanded) "⌃" else "⌄", fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AnimatedVisibility(expanded, enter = fadeIn(tween(120)) + expandVertically(),
                exit = fadeOut(tween(100)) + shrinkVertically()) {
                Column(Modifier.padding(start = 77.dp, end = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(fileName, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SelectionContainer {
                        Text(path, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            fontSize = 10.sp, lineHeight = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("图片路径", path))
                    }, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)) {
                        ActionLabel("link", "复制路径", iconSize = 13.dp, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}


// Every produceState producer below assigns value; the current lint detector misses these assignments.
@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
private fun ChatVideoSource(path: String, vm: MobileViewModel, baseDirectory: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val videoResult by produceState<Result<File>?>(null, path, baseDirectory, vm.connected) {
        value = try {
            Result.success(vm.cacheWorkspaceVideo(path, baseDirectory))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }
    val videoFile = videoResult?.getOrNull()
    val videoAspectRatio by produceState(16f / 9f, videoFile) {
        val file = videoFile
        value = if (file == null) 16f / 9f else withContext(Dispatchers.IO) {
            runCatching {
                val retriever = android.media.MediaMetadataRetriever()
                try {
                    retriever.setDataSource(file.absolutePath)
                    var width = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toFloatOrNull()
                        ?: error("无法读取视频宽度")
                    var height = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toFloatOrNull()
                        ?: error("无法读取视频高度")
                    val rotation = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    if (rotation == 90 || rotation == 270) { val oldWidth = width; width = height; height = oldWidth }
                    (width / height).coerceIn(0.1f, 10f)
                } finally { retriever.release() }
            }.getOrDefault(16f / 9f)
        }
    }
    var status by remember(path) { mutableStateOf("") }
    val name = path.substringAfterLast('/').substringAfterLast('\\').take(100).ifBlank { "andri-video.mp4" }
    val legacyStoragePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val file = videoFile
        if (granted && file?.isFile == true) scope.launch {
            status = "正在保存到相册…"
            val result = runCatching { withContext(Dispatchers.IO) { saveVideoToLegacyGallery(context, file, name) } }
            status = result.fold({ "已保存到相册" }, { "保存失败：${it.message ?: "无法写入相册"}" })
        } else if (!granted) status = "需要存储权限才能保存到相册"
    }
    fun saveVideo() {
        val file = videoFile
        if (file?.isFile != true) { status = "视频尚未下载完成"; return }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            status = "正在保存到相册…"
            scope.launch {
                val result = runCatching { withContext(Dispatchers.IO) { saveVideoToGallery(context, file, name) } }
                status = result.fold({ "已保存到相册" }, { "保存失败：${it.message ?: "无法写入相册"}" })
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            legacyStoragePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            status = "正在保存到相册…"
            scope.launch {
                val result = runCatching { withContext(Dispatchers.IO) { saveVideoToLegacyGallery(context, file, name) } }
                status = result.fold({ "已保存到相册" }, { "保存失败：${it.message ?: "无法写入相册"}" })
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(name, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        when {
            videoResult == null -> SmallProgress("正在加载视频")
            videoFile?.isFile != true -> Text("视频暂时无法读取：${videoResult?.exceptionOrNull()?.message ?: "请检查 SSH 连接"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> WorkspaceVideoPlayer(videoFile.toURI().toString(), initialRatio = videoAspectRatio)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = ::saveVideo, enabled = videoFile?.isFile == true) {
                ActionLabel("download", "保存视频到相册", MaterialTheme.colorScheme.primary)
            }
            if (status.isNotBlank()) Text(status, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatVideoSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    else -> "${(bytes / 1024).coerceAtLeast(1)} KB"
}

private const val MAX_MARKDOWN_RENDER_CHARS = 48_000
private fun truncateChatText(value: String): String =
    if (value.codePointCount(0, value.length) <= MAX_MARKDOWN_RENDER_CHARS) value
    else value.substring(0, value.offsetByCodePoints(0, MAX_MARKDOWN_RENDER_CHARS))

private fun loadCachedRemoteImage(url: String, cacheDir: File): ByteArray {
    val folder = File(cacheDir, "linked-images").apply { mkdirs() }
    val key = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
    val cached = File(folder, "$key.img")
    if (cached.isFile && cached.length() in 1..MAX_CHAT_IMAGE_BYTES.toLong()) {
        cached.setLastModified(System.currentTimeMillis())
        return cached.readBytes()
    }

    val connection = URL(url).openConnection().apply {
        connectTimeout = 10_000
        readTimeout = 20_000
        setRequestProperty("Accept", "image/avif,image/webp,image/*,*/*;q=0.8")
        setRequestProperty("User-Agent", "Andri/Android")
    }
    val contentType = connection.contentType.orEmpty().substringBefore(';').trim().lowercase()
    val pathExtension = runCatching { URI(url).path.orEmpty().substringAfterLast('.', "").lowercase() }
        .getOrDefault("")
    check(contentType.startsWith("image/") || pathExtension in chatImageExtensions) {
        "链接返回的不是图片（${contentType.ifBlank { "未知类型" }}）"
    }
    val bytes = connection.getInputStream().use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            check(output.size() + count <= MAX_CHAT_IMAGE_BYTES) { "图片超过 10 MB" }
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    }
    check(bytes.isNotEmpty()) { "图片为空" }
    val staged = File(folder, "$key-${java.util.UUID.randomUUID()}.tmp")
    staged.writeBytes(bytes)
    check(staged.renameTo(cached)) { "无法缓存图片" }
    trimLinkedImageCache(folder)
    CacheMaintenance.trim(cacheDir)
    return bytes
}

private fun trimLinkedImageCache(folder: File) {
    val files = folder.listFiles()?.filter { it.isFile && it.extension == "img" }
        ?.sortedBy { it.lastModified() } ?: return
    var total = files.sumOf { it.length() }
    for (file in files) {
        if (total <= MAX_LINKED_IMAGE_CACHE_BYTES) break
        total -= file.length()
        file.delete()
    }
}

private const val MAX_LINKED_IMAGE_CACHE_BYTES = 100L * 1024 * 1024

@Composable
private fun TimelineOutput(line: ChatLine, vm: MobileViewModel, onOpenLink: (String) -> Unit) {
    val running = line.status == "inProgress" || line.status == "pending"
    val processItems = remember(line.processItems) { visibleProcessItems(line.processItems) }
    if (line.role == "thought" && processItems.isEmpty()) return
    val activityItems = processItems.ifEmpty { listOf(line) }
    val pendingQuestion = activityItems.any { isInlineUserInputRequest(it) && it.status == "pending" }
    val answeredQuestion = activityItems.any { isInlineUserInputRequest(it) && it.status != "pending" }
    var expanded by rememberSaveable(line.id) { mutableStateOf(running || pendingQuestion) }
    val processEntries = remember(processItems) { processTimelineEntries(processItems) }
    val pending = vm.requests.firstOrNull { "request:" + it.opt("id") == line.id }
    val hasDetails = pending != null || isInlineUserInputRequest(line) || processEntries.isNotEmpty() || hasExecutionRecordBody(line)
    val status = when (line.status) {
        "pending" -> "等待回答"; "inProgress" -> "进行中"; "failed" -> "失败"; "declined" -> "已拒绝"
        "answered" -> "已回答"; "approved" -> "已批准"; "interrupted" -> "已中断"; "resolved" -> "已处理"; else -> "已完成"
    }
    val statusSummary = if (running && line.processItems.any { it.status == "failed" }) "$status · 有失败项" else status
    val stepCount = activityItems.count { !isInlineUserInputRequest(it) }
    val questionSummary = when {
        pendingQuestion && line.status != "pending" -> "等待回答"
        pendingQuestion -> null
        answeredQuestion -> "已记录回答"
        else -> null
    }
    val headerSummary = listOfNotNull("$stepCount 个步骤", questionSummary, statusSummary).joinToString(" · ")
    LaunchedEffect(line.id, pendingQuestion) { if (pendingQuestion) expanded = true }
    Column(Modifier.fillMaxWidth()) {
        Surface(onClick = { expanded = !expanded }, enabled = hasDetails, color = Color.Transparent) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(25.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center) {
                    if (running) CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 1.7.dp,
                        color = MaterialTheme.colorScheme.primary)
                    else LineIcon(if (line.status == "failed") "close" else if (line.status == "interrupted") "stop" else "check",
                        Modifier.size(15.dp), if (line.status == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(line.stage.takeIf { it.isNotBlank() } ?: "执行过程",
                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(headerSummary, fontSize = 12.sp,
                        color = if (line.status == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (hasDetails) LineIcon("chevron", Modifier.size(16.dp).graphicsLayer { rotationZ = if (expanded) 90f else 0f },
                    MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!hasDetails) Text(executionRecordEmptyHint(line), Modifier.padding(start = 39.dp, bottom = 8.dp),
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AnimatedVisibility(expanded && hasDetails, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 2.dp)) {
                androidx.compose.foundation.text.selection.DisableSelection {
                    if (isInlineUserInputRequest(line)) {
                        TimelineRequestOptionsCard(vm, line, pending)
                    } else if (processEntries.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                            var commandNumber = 0
                            processEntries.forEach { entry ->
                                if (entry.progress) {
                                    TimelineProgressSegment(entry.items, vm, onOpenLink)
                                } else {
                                    groupProcessSteps(entry.items).forEach { group ->
                                        val firstNumber = commandNumber + 1
                                        commandNumber += group.items.count { !isInlineUserInputRequest(it) }
                                        if (group.items.all(::isInlineUserInputRequest)) {
                                            group.items.forEach { question ->
                                                TimelineRequestOptionsCard(vm, question,
                                                    vm.requests.firstOrNull { "request:" + it.opt("id") == question.id })
                                            }
                                        } else if (group.items.size > 1) {
                                            TimelineProcessGroup(group, firstNumber, vm, onOpenLink)
                                        } else {
                                            TimelineProcessItem(group.items.single(), firstNumber, vm, onOpenLink, collapsible = true)
                                        }
                                    }
                                }
                            }
                        }
                    } else TimelineProcessBody(line, vm, onOpenLink)
                }
                if (pending != null && !isInlineUserInputRequest(line)) TextButton({ vm.openPendingRequest(pending.get("id").toString()) }) {
                    Text("处理此问答或审批", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                }
            }
        }
    }
}

@Composable
private fun TimelineProcessGroup(group: ProcessStepGroup, firstNumber: Int, vm: MobileViewModel,
    onOpenLink: (String) -> Unit) {
    val running = group.items.any { it.status == "inProgress" || it.status == "pending" }
    val failed = group.items.any { it.status == "failed" }
    val hasDetails = group.items.any(::hasExecutionRecordBody)
    val lastNumber = firstNumber + group.items.lastIndex
    val range = if (lastNumber == firstNumber) String.format(Locale.ROOT, "%02d", firstNumber)
        else "${String.format(Locale.ROOT, "%02d", firstNumber)}–${String.format(Locale.ROOT, "%02d", lastNumber)}"
    val status = when {
        running -> "进行中"
        failed -> "有失败项"
        else -> "已完成"
    }
    var expanded by rememberSaveable("process-group:${group.items.first().id}", running) { mutableStateOf(running) }
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Surface(onClick = { expanded = !expanded }, enabled = hasDetails,
            color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(Modifier.size(9.dp).background(
                    if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondaryContainer, CircleShape))
                Text(range, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium,
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(group.type, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${group.items.size} 条同类步骤 · $status", fontSize = 11.sp,
                        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (hasDetails) LineIcon("chevron", Modifier.size(15.dp).graphicsLayer { rotationZ = if (expanded) 90f else 0f },
                    MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!hasDetails) Text("未收到详细内容", Modifier.padding(start = 18.dp),
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AnimatedVisibility(expanded && hasDetails, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.fillMaxWidth().padding(start = 17.dp)) {
                group.items.forEachIndexed { index, item ->
                    key("process-step-${firstNumber + index}-${item.id}") {
                        TimelineProcessItem(item, firstNumber + index, vm, onOpenLink, collapsible = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineProgressSegment(items: List<ChatLine>, vm: MobileViewModel, onOpenLink: (String) -> Unit) {
    val railColor = MaterialTheme.colorScheme.outlineVariant
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth()) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val x = 5.dp.toPx()
            drawLine(railColor, androidx.compose.ui.geometry.Offset(x, 10.dp.toPx()),
                androidx.compose.ui.geometry.Offset(x, size.height), strokeWidth = 1.dp.toPx())
        }
        Column(Modifier.fillMaxWidth().padding(start = 19.dp, bottom = 13.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.forEachIndexed { index, item ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top) {
                    Box(Modifier.padding(top = 5.dp).size(9.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(if (index == 0) "进度说明" else "继续处理", fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary)
                        TimelineProcessBody(item, vm, onOpenLink)
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineProcessItem(item: ChatLine, number: Int, vm: MobileViewModel, onOpenLink: (String) -> Unit,
    collapsible: Boolean = false) {
    var expanded by rememberSaveable("process:${item.id}", collapsible) { mutableStateOf(!collapsible) }
    val hasBody = hasExecutionRecordBody(item)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 12.dp).size(9.dp).background(
            if (item.status == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline, CircleShape))
        Column(Modifier.weight(1f).padding(bottom = 13.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (collapsible && hasBody) {
                Surface(onClick = { expanded = !expanded }, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
                    TimelineProcessHeader(item, number, showChevron = true, expanded = expanded)
                }
            } else {
                TimelineProcessHeader(item, number)
            }
            if (!hasBody) Text(executionRecordEmptyHint(item), fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            else AnimatedVisibility(!collapsible || expanded,
                enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.fillMaxWidth()) { TimelineProcessBody(item, vm, onOpenLink) }
            }
        }
    }
}

@Composable
private fun TimelineProcessHeader(item: ChatLine, number: Int, showChevron: Boolean = false, expanded: Boolean = true) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(String.format(Locale.ROOT, "%02d", number), fontSize = 11.sp,
            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium,
            color = if (item.status == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary)
        Text(processStepType(item),
            fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f))
        if (showChevron) LineIcon("chevron", Modifier.size(15.dp).graphicsLayer {
            rotationZ = if (expanded) 90f else 0f
        }, MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TimelineProcessBody(item: ChatLine, vm: MobileViewModel, onOpenLink: (String) -> Unit) {
    val body = executionRecordBody(item)
    if (item.role == "assistant") {
        val base = vm.activeThread?.cwd?.ifBlank { vm.cwd } ?: vm.cwd
        val sources = distinctChatImageSources(item.images, base)
        if (item.text.isNotBlank()) ChatMarkdown(item.text, vm, base, onOpenLink,
            excludedImages = sources.toSet(), selectable = false)
        if (sources.isNotEmpty()) ChatImageGallery(sources, vm, base)
    } else if (item.isReasoningSummary) {
        if (item.text.isNotBlank()) MarkdownMessage(item.text, onOpenLink, selectable = false)
    } else if (body.isNotBlank()) {
        val output = truncateChatText(body) +
            if (body.codePointCount(0, body.length) > MAX_MARKDOWN_RENDER_CHARS) "\r\n\r\n…内容过长，已截断显示。" else ""
        TimelineOutputBlock(output, item.stage, item.toolType)
    }
}

@Composable
private fun TimelineOutputBlock(source: String, command: String, toolType: String) {
    val scroll = rememberScrollState()
    val palette = MaterialTheme.colorScheme
    val highlighted = remember(source, command, toolType) {
        highlightExecutionRecord(source, command, toolType)
    }
    LaunchedEffect(highlighted.failure) {
        highlighted.failure?.let { failure ->
            // Record the failure class without including commands or file contents in logs.
            android.util.Log.w("ExecutionRecord", "Highlighting unavailable; showing original output: " +
                failure.javaClass.simpleName)
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(11.dp),
        color = palette.surfaceVariant.copy(alpha = 0.58f),
        border = BorderStroke(1.dp, palette.outlineVariant.copy(alpha = 0.7f))
    ) {
        Text(
            text = highlighted.text,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 248.dp)
                .verticalScroll(scroll)
                .drawWithContent {
                    drawContent()
                    val maxScroll = scroll.maxValue
                    if (maxScroll > 0) {
                        val trackHeight = size.height
                        val thumbHeight = (trackHeight * (scroll.viewportSize.toFloat() / (scroll.viewportSize + maxScroll)))
                            .coerceAtLeast(22.dp.toPx())
                            .coerceAtMost(trackHeight)
                        val thumbTravel = (trackHeight - thumbHeight).coerceAtLeast(0f)
                        val thumbTop = if (maxScroll == 0) 0f else thumbTravel * scroll.value / maxScroll
                        drawRoundRect(
                            color = palette.onSurfaceVariant.copy(alpha = 0.42f),
                            topLeft = Offset(size.width - 4.dp.toPx(), thumbTop),
                            size = Size(2.dp.toPx(), thumbHeight),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
                        )
                    }
                }
                .padding(start = 11.dp, top = 9.dp, end = 11.dp, bottom = 9.dp),
            fontSize = 11.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.Monospace,
            color = palette.onSurfaceVariant
        )
    }
}

@Composable
private fun QuestionFields(title: String, options: List<Pair<String, String>>, value: String, enabled: Boolean,
    secret: Boolean = false, collapsibleCustomInput: Boolean = false, onChange: (String) -> Unit) {
    val hasCustomValue = options.isNotEmpty() && value.isNotBlank() && options.none { it.first == value }
    var customInputExpanded by rememberSaveable(title) { mutableStateOf(hasCustomValue) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontSize = 14.sp, lineHeight = 21.sp)
        if (options.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()) {
            options.forEach { (label, description) ->
                val selected = value == label
                Surface(onClick = { onChange(if (selected) "" else label) }, enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(11.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(label, fontSize = 14.sp, lineHeight = 20.sp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                        if (description.isNotBlank()) Text(description, fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (options.isNotEmpty() && collapsibleCustomInput) {
            val expanded = customInputExpanded
            Row(Modifier.clickable(enabled = enabled) { customInputExpanded = !expanded }
                .padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(if (expanded) "▾" else "▸", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("自己填写", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AnimatedVisibility(expanded) {
                OutlinedTextField(value, onChange, modifier = Modifier.fillMaxWidth(), enabled = enabled,
                    label = { Text("你的回答") }, shape = RoundedCornerShape(12.dp),
                    textStyle = MaterialTheme.typography.bodyMedium, minLines = 1, maxLines = 4,
                    visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None)
            }
        } else {
            OutlinedTextField(value, onChange, modifier = Modifier.fillMaxWidth(), enabled = enabled,
                label = { Text(if (options.isEmpty()) "你的回答" else "也可以自己填写") },
                shape = RoundedCornerShape(12.dp), textStyle = MaterialTheme.typography.bodyMedium,
                minLines = 1, maxLines = 4,
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None)
        }
    }
}

@Composable
private fun TimelineRequestOptionsCard(vm: MobileViewModel, line: ChatLine, request: JSONObject?) {
    val answered = line.status != "pending"
    var detailsExpanded by rememberSaveable("answered-request:${line.id}") { mutableStateOf(false) }
    if (answered) {
        Column(Modifier.fillMaxWidth().padding(bottom = 13.dp)) {
            Surface(onClick = { detailsExpanded = !detailsExpanded }, color = Color.Transparent,
                modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(Modifier.size(9.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape))
                    Text(if (line.status == "answered" || line.answers.any(String::isNotBlank)) "已回答" else "问答已处理",
                        fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                    LineIcon("chevron", Modifier.size(15.dp).graphicsLayer {
                        rotationZ = if (detailsExpanded) 90f else 0f
                    }, MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!detailsExpanded) Column(Modifier.fillMaxWidth().padding(start = 18.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                line.questions.forEachIndexed { index, question ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(question.title, fontSize = 12.sp, lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val value = line.answers.getOrNull(index).orEmpty()
                        Text(if (question.secret && value.isNotBlank()) "已提交保密回答"
                            else value.ifBlank { "回答已处理，未保存具体内容" },
                            fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        if (!detailsExpanded) return
    }
    val requestId = request?.opt("id")?.toString().orEmpty()
    val params = request?.optJSONObject("params")
    val requestQuestions = params?.optJSONArray("questions")
    val count = requestQuestions?.length() ?: line.questions.size
    val answers = vm.requestAnswers[requestId].orEmpty()
    val responding = requestId in vm.respondingRequests
    val canAnswer = request != null && !answered && !responding
    val complete = count > 0 && (0 until count).all { index ->
        val question = requestQuestions?.optJSONObject(index)
        val questionId = question?.text("id").orEmpty().ifBlank { "question:$index" }
        answers[questionId].orEmpty().isNotBlank()
    }
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 17.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (answered) {
                    Box(Modifier.size(29.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center) {
                        LineIcon("check", Modifier.size(16.dp), MaterialTheme.colorScheme.secondary)
                    }
                } else {
                    Box(Modifier.size(9.dp).background(MaterialTheme.colorScheme.secondary, CircleShape))
                }
                Text(if (answered) "已回答" else "请选择或填写", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f))
                if (responding) SmallProgress("正在提交")
            }
            for (index in 0 until count) {
                val requestQuestion = requestQuestions?.optJSONObject(index)
                val savedQuestion = line.questions.getOrNull(index)
                val questionId = requestQuestion?.text("id").orEmpty().ifBlank { "question:$index" }
                val title = requestQuestion?.text("question").orEmpty().ifBlank { savedQuestion?.title.orEmpty() }
                val secret = requestQuestion?.optBoolean("isSecret") ?: (savedQuestion?.secret == true)
                val requestOptions = requestQuestion?.optJSONArray("options")
                val options = if (requestOptions != null) buildList {
                    for (optionIndex in 0 until requestOptions.length()) {
                        val option = requestOptions.optJSONObject(optionIndex) ?: continue
                        add(option.text("label") to option.text("description"))
                    }
                } else savedQuestion?.options.orEmpty().mapIndexed { optionIndex, label ->
                    label to savedQuestion?.descriptions?.getOrNull(optionIndex).orEmpty()
                }
                val value = if (request != null && !answered) answers[questionId].orEmpty()
                    else line.answers.getOrNull(index).orEmpty()
                val selectedOption = options.indexOfFirst { it.first == value }
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(title, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
                    options.forEachIndexed { optionIndex, (label, description) ->
                        val selected = optionIndex == selectedOption
                        Surface(onClick = { if (canAnswer) vm.setRequestAnswer(requestId, questionId, label) },
                            enabled = canAnswer, shape = RoundedCornerShape(16.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp)
                                .padding(horizontal = 13.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(30.dp).background(
                                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    else MaterialTheme.colorScheme.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
                                    if (selected) LineIcon("check", Modifier.size(15.dp), MaterialTheme.colorScheme.primary)
                                    else Text((optionIndex + 1).toString(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(label, fontSize = 14.sp, lineHeight = 20.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                                    if (description.isNotBlank()) Text(description, fontSize = 12.sp, lineHeight = 17.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    if (answered) {
                        when {
                            secret && value.isNotBlank() -> Text("已提交保密回答", fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            value.isNotBlank() && selectedOption < 0 -> Surface(shape = RoundedCornerShape(13.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                                Text("你的回答\n$value", Modifier.padding(13.dp), fontSize = 13.sp, lineHeight = 19.sp)
                            }
                            value.isBlank() -> Text("未提供回答", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        val custom = value.takeIf { candidate -> options.none { it.first == candidate } }.orEmpty()
                        OutlinedTextField(value = custom,
                            onValueChange = { vm.setRequestAnswer(requestId, questionId, it) },
                            enabled = canAnswer, modifier = Modifier.fillMaxWidth(),
                            label = { Text(if (options.isEmpty()) "填写回答" else "输入其他答案") },
                            shape = RoundedCornerShape(14.dp), minLines = 1, maxLines = 3,
                            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None)
                    }
                }
            }
            ErrorText(if (requestId.isBlank()) "" else vm.requestErrors[requestId].orEmpty())
            if (!answered) {
                if (request == null) Text("该请求已离线，重新连接后才能提交。", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { request?.let { vm.respond(it, approved = true, answers = answers) } },
                    enabled = canAnswer && complete, modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary)) {
                    ActionLabel("send", "提交回答")
                }
            }
        }
    }
}

@Composable
private fun AsyncQuestionCard(vm: MobileViewModel, line: ChatLine, latestQuestion: Boolean) {
    val answers = vm.questionAnswerDrafts[line.id].orEmpty()
    val answered = line.id in vm.answeredQuestionItems || !latestQuestion
    val enabled = !answered && vm.canSendToThread(vm.activeId.orEmpty()) && vm.activeId !in vm.sending && vm.activeId !in vm.queueSubmitting
    val allAnswered = line.questions.indices.all { !answers[it].isNullOrBlank() }
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        if (!answered && line.questions.isNotEmpty()) Text("可以，确认几个小地方就开始。",
            fontSize = 14.sp, lineHeight = 22.sp, color = MaterialTheme.colorScheme.onSurface)
        line.questions.forEachIndexed { index, question ->
            QuestionFields(question.title, question.options.map { it to "" }, answers[index].orEmpty(), !answered,
                collapsibleCustomInput = true) { vm.questionAnswerDrafts[line.id] = answers + (index to it) }
        }
        if (!answered) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { vm.sendQuestionAnswers(line, line.questions.indices.map { answers[it].orEmpty() }) },
                enabled = enabled && allAnswered, shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant)) { ActionLabel("send", "按这些要求继续") }
            TextButton(onClick = { vm.sendQuestionAnswers(line, line.questions.indices.map { "" }, skip = true) },
                enabled = enabled) { Text("先出一版", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun MarkdownMessage(value: String, onOpenLink: (String) -> Unit, selectable: Boolean = true) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val textSizePx = with(LocalDensity.current) { 15.sp.toPx() }
    val color = MaterialTheme.colorScheme.onSurface
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.primaryContainer
    val codeFg = MaterialTheme.colorScheme.primary
    val currentOpenLink by rememberUpdatedState(onOpenLink)
    val navigationTarget by rememberUpdatedState(LocalMessageNavigation.current)
    val font = LocalAppFont.current
    val resolver = androidx.compose.ui.platform.LocalFontFamilyResolver.current
    val bodyTypeface = resolver.resolve(font.fontFamily).value as android.graphics.Typeface
    val headingTypeface = resolver.resolve(font.headingFontFamily, FontWeight.Bold).value as android.graphics.Typeface
    val markwon = remember(context, codeBg, codeFg, headingTypeface) {
        Markwon.builder(context)
            .usePlugin(TablePlugin.create(context))
            .usePlugin(StrikethroughPlugin.create())
            .usePlugin(TaskListPlugin.create(context))
            .usePlugin(LinkifyPlugin.create())
            .usePlugin(object : AbstractMarkwonPlugin() {
                override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
                    builder.linkResolver { _, link -> currentOpenLink(link) }
                }
                override fun configureTheme(builder: MarkwonTheme.Builder) {
                    builder
                        .headingTypeface(headingTypeface)
                        .codeTypeface(android.graphics.Typeface.MONOSPACE)
                        .headingBreakHeight(0)
                        .blockQuoteColor(Color(0xFFE3D5C7).toArgb())
                        .blockQuoteWidth(2)
                        .codeTextColor(codeFg.toArgb())
                        .codeBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
                override fun configureSpansFactory(builder: MarkwonSpansFactory.Builder) {
                    builder.setFactory(Code::class.java) { _, _ -> RoundedInlineCodeSpan(codeBg.toArgb(), codeFg.toArgb()) }
                }
            })
            .build()
    }
    AndroidView(
        factory = { viewContext -> TextView(viewContext).apply {
            typeface = bodyTypeface
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, textSizePx)
            setTextColor(color.toArgb())
            setLineSpacing(0f, 1.45f)
            setTextIsSelectable(selectable)
            isLongClickable = selectable
            movementMethod = LinkMovementMethod.getInstance()
            setLinkTextColor(linkColor.toArgb())
            setOnTouchListener(MessageNavigationTouch { start, width, delta -> navigationTarget?.invoke(start, width, delta) })
        } },
        update = { textView ->
            textView.typeface = bodyTypeface
            if (textView.isTextSelectable != selectable) {
                textView.setTextIsSelectable(selectable)
                textView.movementMethod = LinkMovementMethod.getInstance()
            }
            textView.isLongClickable = selectable
            textView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, textSizePx)
            textView.setTextColor(color.toArgb())
            textView.setLinkTextColor(linkColor.toArgb())
            markwon.setMarkdown(textView, filterGfmDisallowedHtml(repairCommonMarkdownSpacing(truncateChatText(visualizationPreviewLinks(value)))))
        }
    )
}

private class RoundedInlineCodeSpan(private val backgroundColor: Int, private val textColor: Int) : ReplacementSpan() {
    private val horizontalPadding = 4f
    private val verticalPadding = 2f

    private fun codePaint(paint: android.graphics.Paint) = android.graphics.Paint(paint).apply {
        typeface = android.graphics.Typeface.MONOSPACE
        color = textColor
    }

    override fun getSize(paint: android.graphics.Paint, text: CharSequence, start: Int, end: Int,
                         fontMetrics: android.graphics.Paint.FontMetricsInt?): Int =
        (codePaint(paint).measureText(text, start, end) + horizontalPadding * 2).roundToInt()

    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int,
                      y: Int, bottom: Int, paint: android.graphics.Paint) {
        val codePaint = codePaint(paint)
        val width = codePaint.measureText(text, start, end)
        val metrics = codePaint.fontMetrics
        val rectTop = y + metrics.ascent - verticalPadding
        val rectBottom = y + metrics.descent + verticalPadding
        val bgPaint = android.graphics.Paint(paint).apply {
            color = backgroundColor
            style = android.graphics.Paint.Style.FILL
        }
        canvas.drawRoundRect(x, rectTop, x + width + horizontalPadding * 2, rectBottom, 5f, 5f, bgPaint)
        canvas.drawText(text, start, end, x + horizontalPadding, y, codePaint)
    }
}

/** Recover generated role labels that put whitespace before `**` and no separating space after it. */
private fun repairCommonMarkdownSpacing(markdown: String): String =
    Regex("(\\*\\*[^*\\n]+?[：:])[ \\t]+\\*\\*(?=\\S)").replace(markdown, "$1** ")
        .let { normalized ->
            // A space before the closing delimiter prevents CommonMark from recognizing bold text.
            // Move it outside the delimiters so generated prose such as `**text. **next` renders bold.
            Regex("(\\*\\*[^*\\n]+?)([ \\t]+)(\\*\\*)").replace(normalized) { match ->
                "${match.groupValues[1]}${match.groupValues[3]}${match.groupValues[2]}"
            }
        }



private val disallowedGfmHtmlTag = Regex(
    "(?i)</?(?:title|textarea|style|xmp|iframe|noembed|noframes|script|plaintext)(?:\\s[^<>]*?)?\\s*/?>"
)

/** GFM tagfilter: keep prohibited raw tags visible as text instead of handing them to HTML rendering. */
private fun filterGfmDisallowedHtml(markdown: String): String {
    val fenced = Regex("^ {0,3}(`{3,}|~{3,})")
    var fenceChar: Char? = null
    var fenceSize = 0
    return markdown.lineSequence().map { line ->
        val start = fenced.find(line)
        if (fenceChar == null && start != null) {
            fenceChar = start.groupValues[1].first()
            fenceSize = start.groupValues[1].length
            line
        } else if (fenceChar != null) {
            val marker = fenceChar!!
            val closing = line.trimStart().takeWhile { it == marker }.length >= fenceSize &&
                line.trimStart().firstOrNull() == marker && line.trimStart().dropWhile { it == marker }.isBlank()
            if (closing) { fenceChar = null; fenceSize = 0 }
            line
        } else {
            // Inline code is opaque to HTML parsing, so leave any tag-like text inside it untouched.
            val codeSpans = Regex("(`+)(.*?)\\1").findAll(line).toList()
            if (codeSpans.isEmpty()) escapeDisallowedHtmlTags(line)
            else buildString {
                var cursor = 0
                for (span in codeSpans) {
                    append(escapeDisallowedHtmlTags(line.substring(cursor, span.range.first)))
                    append(span.value)
                    cursor = span.range.last + 1
                }
                append(escapeDisallowedHtmlTags(line.substring(cursor)))
            }
        }
    }.joinToString("\r\n")
}

private fun escapeDisallowedHtmlTags(value: String): String = disallowedGfmHtmlTag.replace(value) { match ->
    "&lt;" + match.value.substring(1, match.value.length - 1) + "&gt;"
}

@Composable
private fun TimelineError(line: ChatLine) {
    var expanded by remember(line.id) { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.animateContentSize(tween(180))) {
        Surface(onClick = { expanded = !expanded }, color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(13.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
            Row(Modifier.padding(horizontal = 12.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(20.dp).background(Color(0xFFF6E4DE), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center) { Text("!", color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                Text(line.stage.ifBlank { "任务出现异常" }, Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (expanded) "⌃" else "⌄", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        AnimatedVisibility(expanded, enter = fadeIn(tween(140)) + expandVertically(),
            exit = fadeOut(tween(100)) + shrinkVertically()) {
            SelectionContainer {
                Text(line.text, Modifier.fillMaxWidth().padding(horizontal = 4.dp), fontSize = 13.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TimelineErrorGroup(line: ChatLine) {
    val errors = line.processItems
    var expanded by rememberSaveable(line.id) { mutableStateOf(false) }
    Column(
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.animateContentSize(tween(180))
    ) {
        Surface(
            onClick = { expanded = !expanded },
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(13.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp).heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    Modifier.size(20.dp).background(Color(0xFFF6E4DE), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("!", color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        line.stage.ifBlank { "任务出现异常" },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${errors.size} 条错误 · ${if (expanded) "已展开" else "已折叠"}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(if (expanded) "⌃" else "⌄", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        AnimatedVisibility(
            expanded,
            enter = fadeIn(tween(140)) + expandVertically(),
            exit = fadeOut(tween(100)) + shrinkVertically()
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                errors.forEachIndexed { index, error ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(11.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Box(Modifier.size(16.dp).background(Color(0xFFF6E4DE), RoundedCornerShape(5.dp)),
                                    contentAlignment = Alignment.Center) {
                                    Text("!", color = MaterialTheme.colorScheme.error, fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold)
                                }
                                Text("第 ${index + 1} 条", fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            SelectionContainer {
                                Text(error.text, Modifier.fillMaxWidth(), fontSize = 13.sp, lineHeight = 21.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseHistoryDialog(vm: MobileViewModel, install: (java.io.File) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val exportBusy = vm.historyExportBusy
    val exportMessage = vm.historyExportMessage
    val saveApk = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri ->
        val downloaded = vm.historicalDownload
        if (uri != null && downloaded != null) vm.exportHistory(uri, downloaded)
    }
    AlertDialog(
        onDismissRequest = vm::dismissHistory,
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("历史版本与恢复下载", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("当前版本 " + BuildConfig.VERSION_NAME)
                Text("通过独立 SSH 下载，不依赖 Codex 连接。", fontSize = 12.sp)
                if (vm.historyBusy || exportBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (vm.historyMessage.isNotBlank()) Text(vm.historyMessage, fontSize = 12.sp)
                ErrorText(vm.historyError)
                if (exportMessage.isNotBlank()) Text(exportMessage, fontSize = 12.sp)
                vm.historicalDownload?.let { downloaded ->
                    Text("已下载 " + downloaded.info.versionName, fontWeight = FontWeight.SemiBold)
                    if (downloaded.info.versionCode < BuildConfig.VERSION_CODE) {
                        Text("这是旧版原包。Android 通常禁止直接覆盖降级，系统可能拒绝安装。卸载会删除本机私钥配置和缓存；请先妥善备份，服务器对话仍会保留。", fontSize = 12.sp)
                    }
                    Row {
                        TextButton(enabled = !vm.historyBusy && !exportBusy, onClick = {
                            saveApk.launch("Andri-Android-" + downloaded.info.versionName + ".apk")
                        }) { ActionLabel("save", "保存 APK") }
                        TextButton(enabled = !vm.historyBusy && !exportBusy, onClick = { vm.installHistory(install) }) {
                            ActionLabel("download", "打开系统安装器")
                        }
                    }
                }
                vm.historyReleases.forEach { info ->
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(info.versionName + if (info.versionCode == BuildConfig.VERSION_CODE) " · 当前版本" else "",
                                fontWeight = FontWeight.Medium)
                            Text("${info.sizeBytes / 1024 / 1024} MB", fontSize = 12.sp)
                        }
                        TextButton(enabled = !vm.historyBusy && !exportBusy, onClick = {
                            vm.downloadHistory(info)
                        }) { ActionLabel("download", "下载") }
                    }
                    if (info.notes.isNotBlank()) Text(info.notes, fontSize = 12.sp)
                }
            }
        },
        confirmButton = { TextButton(vm::refreshHistory, enabled = !vm.historyBusy && !exportBusy) { ActionLabel("refresh", "刷新列表") } },
        dismissButton = { TextButton(vm::dismissHistory) { ActionLabel(null, if (vm.historyBusy) "取消" else "关闭") } }
    )
}

@Composable
private fun UpdateDialog(vm: MobileViewModel, install: (java.io.File) -> Unit) {
    AlertDialog(
        onDismissRequest = vm::dismissUpdate,
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("应用更新", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            // Keep the action buttons reachable while allowing the complete release
            // notes to be read inside the dialog when a version has a long changelog.
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("当前版本 " + BuildConfig.VERSION_NAME)
                TextButton(vm::openHistory) { ActionLabel("history", "历史版本与恢复下载") }
                if (vm.updateChecking) SmallProgress("正在检查更新")
                else Text(vm.updateMessage)
                vm.updateInfo?.let { info ->
                    if (info.notes.isNotBlank()) SelectionContainer {
                        Text(info.notes, Modifier.fillMaxWidth(), lineHeight = 19.sp)
                    }
                    Text("安装包约 " + (info.sizeBytes / 1024 / 1024) + " MB，通过 SSH 下载。")
                    Text("首次安装需允许此来源安装应用；授权后返回这里，再点「安装更新」。系统会要求你确认安装。")
                }
                if (vm.updateBusy) SmallProgress("正在下载并校验更新")
                if (vm.updateFile != null) Text("版本 " + vm.updateInfo?.versionName.orEmpty() + " 下载完成，已验证包名、版本、SHA-256 和应用签名。")
                ErrorText(vm.updateError)
            }
        },
        confirmButton = {
            if (vm.updateInfo != null) TextButton(enabled = !vm.updateBusy && !vm.updateChecking, onClick = {
                val file = vm.updateFile
                if (file == null) vm.downloadUpdate() else vm.prepareUpdateInstall(install)
            }) { ActionLabel(if (vm.updateFile == null) "download" else "upload", if (vm.updateFile == null) "下载更新" else "安装更新") }
            else if (vm.updateError.isNotBlank()) TextButton(enabled = !vm.updateBusy && !vm.updateChecking,
                onClick = { vm.checkForUpdate(manual = true) }) { ActionLabel("refresh", "重新检查") }
            else TextButton(vm::dismissUpdate) { ActionLabel(null, "知道了") }
        },
        dismissButton = {
            if (vm.updateInfo != null) TextButton(vm::dismissUpdate) { ActionLabel(null, "稍后") }
        }
    )
}

@Composable
private fun RequestDialog(vm: MobileViewModel, request: JSONObject) {
    val params = request.optJSONObject("params") ?: JSONObject()
    val method = request.text("method")
    val userInput = method == "item/tool/requestUserInput"
    val requestId = request.get("id").toString()
    val answers = vm.requestAnswers[requestId].orEmpty()
    val responding = requestId in vm.respondingRequests
    val questions = params.optJSONArray("questions")
    val count = questions?.length() ?: 0
    var currentQuestionIndex by rememberSaveable(requestId) { mutableIntStateOf(0) }
    val decisions = params.optJSONArray("availableDecisions")
    val canApprove = decisions == null || (0 until decisions.length()).any { decisions.opt(it) == "accept" }
    AlertDialog(
        onDismissRequest = vm::dismissPendingRequest,
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(if (userInput) "需要你的回答" else "需要你的批准", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val threadId = params.text("threadId").ifBlank { params.text("conversationId") }
                Text(vm.threads.firstOrNull { it.id == threadId }?.title ?: threadId.take(12),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ErrorText(vm.requestErrors[requestId].orEmpty())
                if (userInput) {
                    if (count > 1) {
                        Text("第 ${currentQuestionIndex + 1} 题，共 $count 题",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (count > 0) {
                        val i = currentQuestionIndex.coerceIn(0, count - 1)
                        val question = questions!!.getJSONObject(i)
                        val id = question.text("id")
                        val options = question.optJSONArray("options") ?: org.json.JSONArray()
                        QuestionFields(question.text("question"), (0 until options.length()).map { j ->
                            val option = options.getJSONObject(j)
                            option.text("label") to option.text("description")
                        }, answers[id].orEmpty(), !responding, question.optBoolean("isSecret")) { vm.setRequestAnswer(requestId, id, it) }
                    }
                    if (count > 1) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = { currentQuestionIndex = nextRequestQuestionIndex(currentQuestionIndex, count, -1) },
                                enabled = currentQuestionIndex > 0 && !responding) { Text("上一题") }
                            TextButton(onClick = { currentQuestionIndex = nextRequestQuestionIndex(currentQuestionIndex, count, 1) },
                                enabled = currentQuestionIndex < count - 1 && !responding) { Text("下一题") }
                        }
                    }
                } else {
                    params.text("command").ifBlank { params.text("cwd").ifBlank { null } }?.let { command ->
                        var fullCommand by rememberSaveable(requestId) { mutableStateOf(false) }
                        if (command.lines().size > 6 || command.length > 240) TextButton({ fullCommand = !fullCommand }) {
                            Text(if (fullCommand) "收起命令" else "展开完整命令")
                        }
                        Surface(color = Color(0xFF2A2620), shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()) {
                            SelectionContainer {
                                Text(command, Modifier.padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth(),
                                    fontSize = 12.sp, lineHeight = 19.sp, color = Color(0xFFC9C2B2),
                                    fontFamily = FontFamily.Monospace, maxLines = if (fullCommand) Int.MAX_VALUE else 6, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    val reason = params.text("reason")
                    if (reason.isNotBlank()) Text(reason, fontSize = 12.sp, lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val detailKeys = listOf("grantRoot", "permissions", "additionalPermissions", "networkApprovalContext")
                    detailKeys.forEach { name ->
                        if (params.has(name) && !params.isNull(name)) SelectionContainer {
                            Text(name + "：\r\n" + params.opt(name)?.toString().orEmpty(), fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp)
                        }
                    }
                    val item = vm.toolItems[params.text("itemId")]
                    val changes = item?.optJSONArray("changes")
                    if (changes != null) SelectionContainer { Text(changes.toString(2), fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp) }
                    if (!canApprove) Text("服务器未提供单次批准选项，可拒绝本次请求。", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !responding && if (userInput) requestQuestionsComplete(questions, answers) else canApprove,
                onClick = { vm.respond(request, approved = true, answers = answers.toMap()) },
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary)
            ) { ActionLabel(if (userInput) "send" else "check", if (userInput) "提交回答" else "批准执行") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(vm::dismissPendingRequest) { Text("稍后处理") }
            if (!userInput) OutlinedButton(enabled = !responding, onClick = { vm.respond(request, approved = false) },
                shape = RoundedCornerShape(11.dp)) { Text("拒绝") }
            }
        }
    )
}

@Composable
private fun ManagerScreen(vm: MobileViewModel) {
    val overview = vm.managerOverview
    var createSchedule by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf("全部") }
    var questionsExpanded by rememberSaveable { mutableStateOf(true) }
    var notificationsExpanded by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(vm.connected) {
        if (vm.connected) vm.refreshManager()
        while (vm.connected) {
            kotlinx.coroutines.delay(20_000)
            vm.refreshManager(automatic = true)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(vm::closeManagerPage, Modifier.semantics { contentDescription = "返回对话" }) { LineIcon("back") }
            Text("任务管家", Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            TextButton({ createSchedule = true }, enabled = vm.connected && !vm.scheduleBusy) {
                ActionLabel("plus", "定时任务", fontSize = 12.sp)
            }
            IconButton({ vm.refreshManager() }, enabled = vm.connected && !vm.managerLoading,
                modifier = Modifier.semantics { contentDescription = "刷新管家记录" }) {
                if (vm.managerLoading) SmallProgress("正在刷新") else LineIcon("refresh")
            }
            TextButton(vm::openManagerChat, enabled = vm.connected && !overview?.threadId.isNullOrBlank()) {
                ActionLabel("chat", "询问管家")
            }
        }
        if (vm.managerError.isNotBlank()) Text(vm.managerError, Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        if (overview?.available != true) {
            Column(Modifier.fillMaxWidth().padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                LineIcon("manager", Modifier.size(36.dp), MaterialTheme.colorScheme.primary)
                Text(if (vm.managerLoading) "正在读取管家记录…" else overview?.message?.ifBlank { "连接后可查看管家的工作记录。" }
                    ?: "连接后可查看管家的工作记录。", fontSize = 14.sp)
            }
        } else LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("manager-overview") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LineIcon("manager", Modifier.size(23.dp), MaterialTheme.colorScheme.primary)
                        Text(when {
                            !vm.connected -> "离线 · 显示上次读取的记录"
                            overview.heartbeatAge > 120 -> "状态更新延迟"
                            overview.enabled -> "正在关注服务器任务"
                            else -> "自动监控已暂停"
                        }, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("检查记录" to overview.recordCount, "已发起跟进" to overview.followupCount, "待处理" to overview.attentionCount).forEach { (label, count) ->
                            Surface(Modifier.weight(1f), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(count.toString(), fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                                    Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    Text("需要你回答的问题和管家通知集中在下方，你也可以随时询问管家。", fontSize = 12.sp,
                        lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item("manager-schedules-heading") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("定时任务", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("由项目服务按时提交到选定的持久会话。", fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton({ createSchedule = true }, enabled = vm.connected && !vm.scheduleBusy) {
                        ActionLabel("plus", "新建", fontSize = 12.sp)
                    }
                }
            }
            if (vm.scheduleError.isNotBlank()) item("schedule-error") {
                Text(vm.scheduleError, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
            }
            if (vm.scheduledTasks.isEmpty()) item("schedule-empty") {
                Text(if (vm.scheduleError.isBlank()) "还没有定时任务。" else "连接定时任务服务后可管理计划。",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(vm.scheduledTasks, key = { "scheduled-task:${it.id}" }) { task ->
                val threadTitle = vm.conversationThreads.firstOrNull { it.id == task.threadId }?.title
                    ?: "会话 ${task.threadId.take(8)}"
                ManagerScheduledTaskCard(task, threadTitle, vm.scheduleBusy, vm::cancelScheduledTask)
            }
            val inbox = overview.inbox
            if (inbox == null) item("manager-inbox-unavailable") {
                Text("当前服务器尚未提供提问与通知汇总，请先在管家对话中查看。", fontSize = 12.sp,
                    lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                item("manager-questions-heading") {
                    ManagerInboxHeading("待你回答", inbox.questionsCount, questionsExpanded) { questionsExpanded = !questionsExpanded }
                }
                if (questionsExpanded) {
                    if (inbox.questions.isEmpty()) item("manager-questions-empty") {
                        Text("目前没有待你回答的问题。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(inbox.questions, key = { "manager-question:${it.id}" }) { item -> ManagerInboxCard(vm, item) }
                    if (inbox.questionsNextCursor.isNotBlank()) item("manager-questions-more") {
                        TextButton({ vm.refreshManager(loadMore = true, inboxSection = "questions") }, enabled = vm.connected && !vm.managerLoading) {
                            Text("查看更多待回答事项", fontSize = 12.sp)
                        }
                    }
                }
                item("manager-notifications-heading") {
                    ManagerInboxHeading("通知", inbox.notificationsCount, notificationsExpanded) { notificationsExpanded = !notificationsExpanded }
                }
                if (notificationsExpanded) {
                    if (inbox.notifications.isEmpty()) item("manager-notifications-empty") {
                        Text("目前没有需要通知的事项。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(inbox.notifications, key = { "manager-notification:${it.id}" }) { item -> ManagerInboxCard(vm, item) }
                    if (inbox.notificationsNextCursor.isNotBlank()) item("manager-notifications-more") {
                        TextButton({ vm.refreshManager(loadMore = true, inboxSection = "notifications") }, enabled = vm.connected && !vm.managerLoading) {
                            Text("查看更早通知", fontSize = 12.sp)
                        }
                    }
                }
            }
            item("manager-history-heading") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("工作记录", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("全部", "已跟进", "待处理").forEach { name ->
                            FilterChip(selected = filter == name, onClick = { filter = name }, label = { Text(name, fontSize = 12.sp) })
                        }
                    }
                }
            }
            val entries = overview.entries.filter { when (filter) {
                "已跟进" -> it.phase == "followed_up"
                "待处理" -> it.phase == "needs_attention"
                else -> true
            } }
            items(entries, key = { "manager-event:${it.id}" }) { event -> ManagerEventCard(vm, event) }
            if (entries.isEmpty()) item("manager-empty") {
                Text(if (overview.entries.isEmpty()) "暂时没有工作记录。" else "当前已加载的记录中没有此类事项。",
                    Modifier.padding(vertical = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
            if (overview.nextCursor.isNotBlank()) item("manager-more") {
                TextButton({ vm.refreshManager(loadMore = true) }, enabled = vm.connected && !vm.managerLoading,
                    modifier = Modifier.fillMaxWidth()) { Text(if (vm.managerLoading) "正在读取…" else "查看更早记录") }
            }
            item("manager-boundary") {
                Text("“本轮已关闭”表示管家结束了这次检查，不代表所有需求都已独立验收。",
                    Modifier.padding(bottom = 20.dp), fontSize = 11.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (createSchedule) CreateScheduledTaskDialog(vm) { createSchedule = false }
}

@Composable
private fun ManagerScheduledTaskCard(task: ScheduledTask, threadTitle: String, busy: Boolean,
    onCancel: (String) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(task.title, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(scheduledTaskStateLabel(task.state), fontSize = 11.sp,
                    color = if (task.state in setOf("needs_attention", "delivery_unknown", "unsupported"))
                        MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
            Text("目标会话：$threadTitle", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("下次执行：${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                .format(java.util.Date(task.nextRunAt))}${if (task.repeatDaily) " · 每日" else ""}",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(task.prompt, fontSize = 12.sp, lineHeight = 18.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (task.detail.isNotBlank()) Text(task.detail, fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (task.state !in setOf("completed", "cancelled") &&
                !(task.state == "running" && !task.repeatDaily)) {
                TextButton({ onCancel(task.id) }, enabled = !busy, contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Text(if (task.state == "running" && task.repeatDaily) "取消后续计划" else "取消计划", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun CreateScheduledTaskDialog(vm: MobileViewModel, onDismiss: () -> Unit) {
    val threads = vm.conversationThreads
    val formatter = remember { java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT) }
    var selectedThreadId by rememberSaveable { mutableStateOf(threads.firstOrNull()?.id.orEmpty()) }
    var prompt by rememberSaveable { mutableStateOf("") }
    var runAtText by rememberSaveable {
        mutableStateOf(java.time.LocalDateTime.now().plusMinutes(30).withSecond(0).withNano(0).format(formatter))
    }
    var repeatDaily by rememberSaveable { mutableStateOf(false) }
    var targetMenu by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val selectedThread = threads.firstOrNull { it.id == selectedThreadId }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("新建定时任务") },
        text = {
            Column(Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("选择持久会话。临时会话不能作为定时任务目标。", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box {
                    OutlinedButton(onClick = { targetMenu = true }, enabled = threads.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()) {
                        Text(selectedThread?.title ?: "没有可用的持久会话", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = targetMenu, onDismissRequest = { targetMenu = false }) {
                        threads.take(100).forEach { thread ->
                            DropdownMenuItem(text = { Text(thread.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                onClick = { selectedThreadId = thread.id; targetMenu = false })
                        }
                    }
                }
                OutlinedTextField(value = runAtText, onValueChange = { runAtText = it; error = "" },
                    modifier = Modifier.fillMaxWidth(), label = { Text("执行时间（本地时区）") },
                    supportingText = { Text("格式：yyyy-MM-dd HH:mm，例如 2026-11-28 09:30") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = repeatDaily, onCheckedChange = { repeatDaily = it })
                    Text("每天重复", fontSize = 13.sp)
                }
                OutlinedTextField(value = prompt, onValueChange = { prompt = it; error = "" },
                    modifier = Modifier.fillMaxWidth(), label = { Text("到时要执行的内容") }, minLines = 3, maxLines = 6)
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                try {
                    val thread = checkNotNull(threads.firstOrNull { it.id == selectedThreadId }) {
                        "请选择一个持久会话。"
                    }
                    val local = java.time.LocalDateTime.parse(runAtText.trim(), formatter)
                    val zone = java.time.ZoneId.systemDefault()
                    val instant = local.atZone(zone).toInstant().epochSecond
                    require(instant >= System.currentTimeMillis() / 1000 + 60) { "执行时间至少要晚于当前时间一分钟。" }
                    require(prompt.isNotBlank()) { "请填写到时要执行的内容。" }
                    vm.createScheduledTask(thread.id, prompt.trim(), instant, zone.id, repeatDaily,
                        prompt.trim().lineSequence().first().take(160))
                    onDismiss()
                } catch (e: Exception) {
                    error = e.message?.ifBlank { "时间格式无效，请按示例填写。" } ?: "时间格式无效，请按示例填写。"
                }
            }, enabled = vm.connected && !vm.scheduleBusy && threads.isNotEmpty() && prompt.isNotBlank()) {
                if (vm.scheduleBusy) SmallProgress("正在保存") else Text("保存计划")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable
private fun ManagerInboxHeading(title: String, count: Int, expanded: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text("  $count", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.weight(1f))
        TextButton(onToggle) { Text(if (expanded) "收起" else "展开", fontSize = 12.sp) }
    }
}

@Composable
private fun ManagerInboxCard(vm: MobileViewModel, item: ManagerInboxItem) {
    val question = item.kind == "question"
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (question) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineIcon(if (question || item.kind == "blocked") "info" else "manager", Modifier.size(17.dp), MaterialTheme.colorScheme.primary)
                Text(when (item.kind) {
                    "question" -> "需要你的决定"
                    "blocked" -> "跟进受阻记录"
                    "inspection" -> when (item.status) { "completed" -> "独立检查已返回"; "stale" -> "独立检查已过期"; else -> "独立检查未完成" }
                    else -> "本轮跟进检查已结束"
                }, Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                Text(remember(item.created) { java.text.SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(java.util.Date(item.created)) },
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(item.title.ifBlank { "未命名任务" }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            SelectionContainer {
                Text(item.message.ifBlank { "管家暂未返回详细说明，请打开原任务核对。" }, fontSize = 13.sp, lineHeight = 21.sp,
                    maxLines = if (question || expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
            }
            if (question) Text(managerQuestionDeliveryLabel(item.delivery), fontSize = 11.sp, lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (expanded && item.detail.isNotBlank()) SelectionContainer {
                Text(item.detail, fontSize = 12.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton({ expanded = !expanded }, contentPadding = PaddingValues(end = 10.dp)) {
                    Text(if (expanded) "收起详情" else "查看详情", fontSize = 12.sp)
                }
                Spacer(Modifier.weight(1f))
                TextButton({ vm.openManagerTask(item.threadId, item.title) }) { Text("打开任务", fontSize = 12.sp) }
                if (question) TextButton({ vm.openManagerQuestion(item) }, enabled = vm.connected) { Text("前往回答", fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun ManagerEventCard(vm: MobileViewModel, event: ManagerEvent) {
    var expanded by rememberSaveable(event.id) { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineIcon(if (event.phase == "needs_attention") "info" else "manager", Modifier.size(17.dp), MaterialTheme.colorScheme.primary)
                Text(monitorPhaseLabel(event.phase), Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                Text(remember(event.created) { java.text.SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(java.util.Date(event.created)) },
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(event.title.ifBlank { "未命名任务" }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(event.summary.ifBlank { "等待管家完成判断。" }, fontSize = 13.sp, lineHeight = 21.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
            if (event.outcome.isNotBlank()) Text("后续情况：${event.outcome}", fontSize = 12.sp, lineHeight = 20.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
            if (event.question.isNotBlank()) Text(event.question, fontSize = 13.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.primary)
            AnimatedVisibility(expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (event.followup.isNotBlank()) {
                        Text("跟进要求", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(event.followup, fontSize = 12.sp, lineHeight = 20.sp)
                    }
                    if (event.inspectionSummary.isNotBlank()) {
                        Text("独立检查", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(event.inspectionSummary, fontSize = 12.sp, lineHeight = 20.sp)
                        event.inspectionLimitations.forEach { Text(it, fontSize = 11.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    Text(if (event.evidenceLevel == "tool_observed") "依据包含工具执行记录，仍需区分实际验收范围。" else "现有结论主要依据任务汇报，尚不代表独立验收。",
                        fontSize = 11.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton({ expanded = !expanded }, contentPadding = PaddingValues(end = 12.dp)) {
                    ActionLabel(if (expanded) "chevron-up" else "chevron", if (expanded) "收起详情" else "查看详情", fontSize = 12.sp)
                }
                Spacer(Modifier.weight(1f))
                TextButton({ vm.openManagerTask(event) }) { Text("打开任务", fontSize = 12.sp) }
                if (event.question.isNotBlank()) TextButton(vm::openManagerChat, enabled = vm.connected) { Text("前往处理", fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun MonitorFollowupRecord(line: ChatLine, thread: CodexThread, vm: MobileViewModel, active: Boolean, onOpenLink: (String) -> Unit) {
    var expanded by rememberSaveable(line.id) { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(15.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth()) {
            Surface(onClick = { expanded = !expanded }, color = Color.Transparent) {
                Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LineIcon("manager", Modifier.size(23.dp), MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("管家跟进", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            if (active) SmallProgress("进行中")
                            else Text(when (line.status) { "failed" -> "遇到问题"; "interrupted" -> "已中断"; else -> "跟进记录" },
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(line.text, maxLines = if (expanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis, fontSize = 12.sp,
                            lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LineIcon(if (expanded) "chevron-up" else "chevron", Modifier.size(17.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    foldCompletedProcessLines(line.processItems, vm.running[thread.id], active).forEach { item ->
                        when (item.role) {
                            "user" -> {
                                Text("跟进要求", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                ChatMarkdown(monitorFollowupText(item.text), vm, thread.cwd, onOpenLink)
                            }
                            "thought", "tool" -> TimelineOutput(item, vm, onOpenLink)
                            else -> SmoothAssistantMessage(item, vm, onOpenLink, canCopy = !active && item.phase != "commentary")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsEntry(vm: MobileViewModel) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("设置") }
    if (open) SettingsHome(vm) { open = false }
}

@Composable
private fun SettingsHome(vm: MobileViewModel, dismiss: () -> Unit) {
    var page by remember { mutableStateOf("") }
    val context = androidx.compose.ui.platform.LocalContext.current
    SettingsFrame(dismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White)) {
            listOf(
                "后台连接" to "管理后台保活、自动重连与连接诊断",
                "服务器与 SSH" to "查看服务器、密钥与工作目录",
                "任务通知" to "管理任务提醒和系统通知",
                "字体设置" to "调整阅读字体与显示体验",
                "模型网络路线" to "查看与切换模型网络路线",
                "全局指令" to "管理默认工作约束",
                "工作区与权限" to "管理工作区与权限",
                "关于与更新" to "查看版本信息与更新记录"
            ).forEach { (name, description) ->
                Row(Modifier.fillMaxWidth().clickable {
                    page = name
                    if (name == "模型网络路线" && vm.connected) vm.changeModelRoute("status")
                    if (name == "全局指令" && vm.globalInstructionsDocument == null) vm.loadGlobalInstructions()
                }.heightIn(min = 70.dp).padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(name, fontSize = 15.sp, fontWeight = FontWeight.Normal, color = Color(0xFF111111))
                        Text(description, fontSize = 12.sp, lineHeight = 17.sp, color = Color(0xFF8C8C8C))
                    }
                    Text("›", fontSize = 23.sp, fontWeight = FontWeight.Light, color = Color(0xFFB6B6B6))
                }
            }
        }
    }
    val close = { page = "" }
    when (page) {
        "后台连接" -> BackgroundConnectionSettingsDialog(close)
        "字体设置" -> FontSettingsDialog(close)
        "模型网络路线" -> ModelRouteDialog(vm, close)
        "全局指令" -> GlobalInstructionsDialog(vm, close)
        "工作区与权限" -> ExecutionSettingsDialog(vm, close)
        "服务器与 SSH" -> SettingsDetail(close, title = { Text("服务器与 SSH") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("服务器地址：${vm.host}")
                Text("端口：${vm.port}")
                Text("用户名：${vm.username}")
                Text("工作目录：${vm.cwd}")
                Text(if (vm.privateKey.isBlank()) "SSH 私钥：未导入" else "SSH 私钥：已导入")
                Text("要修改连接信息或更换私钥，请断开连接后在连接页面操作。", fontSize = 12.sp, color = Color.Gray)
            }
        }, confirmButton = {})
        "任务通知" -> SettingsDetail(close, title = { Text("任务通知") }, text = {
            Text("通知权限与横幅提醒在手机系统中管理。")
        }, confirmButton = { TextButton(onClick = {
            runCatching { context.startActivity(TaskNotifications.settingsIntent(context)) }
                .onFailure { android.widget.Toast.makeText(context, "无法打开通知设置，请在手机系统设置中开启 Andri 的通知和横幅提醒。", android.widget.Toast.LENGTH_LONG).show() }
        }) { Text("打开系统通知设置") } })
        "关于与更新" -> SettingsDetail(close, title = { Text("关于与更新") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("当前版本 ${BuildConfig.VERSION_NAME}")
                Text("查看历史版本及恢复下载选项。", fontSize = 12.sp, color = Color.Gray)
                TextButton(onClick = { close(); dismiss(); vm.openHistory() }) { Text("历史版本与恢复下载") }
            }
        }, confirmButton = { TextButton(onClick = { close(); dismiss(); vm.openUpdates() }) { Text("检查更新") } })
    }
}
