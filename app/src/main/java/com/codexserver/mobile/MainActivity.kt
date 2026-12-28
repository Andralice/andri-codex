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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.foundation.*
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.platform.testTag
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
import androidx.compose.ui.unit.IntOffset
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
import kotlinx.coroutines.flow.collectLatest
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

internal object ChatPalette {
    val page = Color(0xFFFFFFFF)
    val control = Color(0xFFFCFAF6)
    val userBubble = Color(0xFFF2EEE7)
    val code = Color(0xFFF7F4EE)
    val text = Color(0xFF302B25)
    val muted = Color(0xFF8A847B)
    val secondary = Color(0xFF70685F)
    val rule = Color(0xFFE2DACA)
    val failure = Color(0xFFB0543F)
}

private val ChatMotionEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
internal val LocalReduceMotion = staticCompositionLocalOf { false }

@Composable
internal fun rememberPressScale(interactionSource: MutableInteractionSource, pressedScale: Float): Float {
    val pressed by interactionSource.collectIsPressedAsState()
    val reducedMotion = LocalReduceMotion.current
    return animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) pressedScale else 1f,
        animationSpec = if (reducedMotion) snap() else tween(85, easing = ChatMotionEasing),
        label = "press-scale"
    ).value
}

private fun processExpandTransition(reducedMotion: Boolean): EnterTransition =
    if (reducedMotion) fadeIn(tween(80))
    else expandVertically(animationSpec = tween(260, easing = ChatMotionEasing)) + fadeIn(tween(180, easing = ChatMotionEasing))

private fun processCollapseTransition(reducedMotion: Boolean): ExitTransition =
    if (reducedMotion) fadeOut(tween(80))
    else shrinkVertically(animationSpec = tween(260, easing = ChatMotionEasing)) + fadeOut(tween(180, easing = ChatMotionEasing))

internal val AppColors = lightColorScheme(
    primary = Color(0xFF606060), onPrimary = Color.White,
    secondary = Color(0xFF666666), onSecondary = Color.White,
    tertiary = Color(0xFF707070), onTertiary = Color.White,
    background = Color(0xFFF2F2F2), onBackground = Color(0xFF202020),
    surface = Color.White, onSurface = Color(0xFF202020),
    surfaceVariant = Color(0xFFF4F4F4), onSurfaceVariant = Color(0xFF666666),
    primaryContainer = Color(0xFFE8E8E8), onPrimaryContainer = Color(0xFF383838),
    secondaryContainer = Color(0xFFEFEFEF), onSecondaryContainer = Color(0xFF444444),
    tertiaryContainer = Color(0xFFEFEFEF), onTertiaryContainer = Color(0xFF444444),
    inverseSurface = Color(0xFF303030), inverseOnSurface = Color(0xFFFAFAFA),
    inversePrimary = Color(0xFFD0D0D0),
    error = Color(0xFFAE5A45), onError = Color.White,
    surfaceDim = Color(0xFFE8E8E8), surfaceBright = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF7F7F7), surfaceContainerHigh = Color(0xFFF2F2F2),
    surfaceContainerHighest = Color(0xFFEDEDED), surfaceTint = Color.Transparent,
    outline = Color(0xFFDEDEDE), outlineVariant = Color(0xFFE8E8E8)
)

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
        val systemBarColor = AppColors.background.toArgb()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(systemBarColor, systemBarColor),
            navigationBarStyle = SystemBarStyle.light(systemBarColor, AppColors.onBackground.toArgb())
        )
        notificationThreadId = intent?.getStringExtra("threadId")
        setContent {
            AppTheme(colorScheme = AppColors) {
                var settingsOpen by rememberSaveable { mutableStateOf(false) }
                CompositionLocalProvider(LocalOpenSettings provides { settingsOpen = true }) {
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
                val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) receiveSharedUris(listOf(uri), routeVideos = true)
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
                    vm.authLoading -> "auth-loading"
                    vm.authUser == null -> "auth"
                    !vm.connected && !vm.recoveringConnection -> "connection"
                    !vm.connected && vm.connecting && vm.privateKey.isNotBlank() && vm.activeThread == null && !vm.hasCachedSession -> "connecting"
                    !vm.connected && vm.activeThread == null && !vm.hasCachedSession -> "connection"
                    vm.managerPageVisible -> "manager"
                    vm.activeThread == null -> "empty-chat"
                    vm.openingThreadId != null || vm.threadOpenError.isNotBlank() -> "thread-loading"
                    workspacePage -> "workspace"
                    else -> "chat"
                }
                val bridgeGrant = vm.activeDotBridgeGrant
                LaunchedEffect(bridgeGrant?.id, vm.dotBridgeForeground, vm.selectedProfileId, vm.connected) {
                    if (vm.dotBridgeForeground && bridgeGrant != null && vm.connected &&
                        bridgeGrant.profileId == vm.selectedProfileId) vm.pollDotBridge(bridgeGrant)
                }
                val bridgeNavigation = vm.dotBridgeNavigation
                LaunchedEffect(bridgeNavigation?.id, vm.activeId) {
                    val request = bridgeNavigation ?: return@LaunchedEffect
                    if (request.page == "threads" || vm.activeId == request.threadId) {
                        settingsOpen = false
                        workspacePage = request.page == "workspace"
                    }
                }
                LaunchedEffect(bridgeNavigation?.id, destination, workspacePage, vm.activeId, settingsOpen) {
                    val request = bridgeNavigation ?: return@LaunchedEffect
                    if (!settingsOpen && dotBridgeNavigationMatches(request, destination, vm.activeId)) {
                        withFrameNanos { }
                        vm.finishDotBridgeNavigation(request.id, true)
                    }
                }
                val fullscreenPreview = destination == "workspace" && workspaceTab == 5 && previewSources.isNotEmpty()
                val markdownPageTheme = if (destination == "workspace") rememberWorkspaceTheme()
                    else rememberMarkdownTheme(dark = if (destination == "empty-chat" || destination == "thread-loading") false else isSystemInDarkTheme())
                val usesConversationTheme = destination in setOf("chat", "workspace", "empty-chat", "thread-loading")
                FullscreenPreviewWindow(fullscreenPreview, window)
                LaunchedEffect(destination, fullscreenPreview, markdownPageTheme.dark) {
                    if (!fullscreenPreview) {
                        val barColor = if (usesConversationTheme) markdownPageTheme.page.toArgb() else systemBarColor
                        window.statusBarColor = if (destination == "chat") android.graphics.Color.TRANSPARENT else barColor
                        if (android.os.Build.VERSION.SDK_INT >= 29) window.isStatusBarContrastEnforced = !usesConversationTheme
                        window.navigationBarColor = barColor
                        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                            isAppearanceLightStatusBars = !usesConversationTheme || !markdownPageTheme.dark
                            isAppearanceLightNavigationBars = !usesConversationTheme || !markdownPageTheme.dark
                        }
                    }
                }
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
                Surface(Modifier.fillMaxSize(), color = if (usesConversationTheme) markdownPageTheme.page else MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().then(when {
                        fullscreenPreview -> Modifier
                        destination == "chat" -> Modifier.windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).imePadding()
                        else -> Modifier.safeDrawingPadding().imePadding()
                    })) {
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
                                screen == "auth-loading" -> Column(Modifier.fillMaxSize().padding(32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center) {
                                    BrandMark(44)
                                    Spacer(Modifier.height(24.dp))
                                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                                    Text("正在恢复登录状态…", Modifier.padding(top = 14.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                screen == "auth" -> AuthScreen(vm)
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
                                screen == "empty-chat" -> MaterialTheme(colorScheme = LightColors) { EmptyChatScreen(vm) }
                                screen == "thread-loading" -> MaterialTheme(colorScheme = LightColors) { ThreadLoadingScreen(vm) }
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
                    if (!inlineCurrentQuestion) key(request.get("id").toString()) { MaterialTheme(colorScheme = LightColors) { RequestDialog(vm, request) } }
                }
                val pendingWorkspaceOpen = vm.workspaceOpenRequests.firstOrNull { it.threadId != vm.activeId }
                val pendingBrowserAction = vm.workspaceBrowserRequests.firstOrNull { it.threadId != vm.activeId }
                LaunchedEffect(pendingWorkspaceOpen?.id, pendingBrowserAction?.id) {
                    val pendingThread = pendingWorkspaceOpen?.threadId ?: pendingBrowserAction?.threadId
                    if (pendingThread != null && pendingThread != vm.activeId) vm.openThread(pendingThread)
                }
                if (settingsOpen || vm.historyDialog ||
                    (vm.updateDialog && vm.visibleRequestId == null && vm.connected)) SettingsHost(vm, settingsOpen,
                    dismiss = { settingsOpen = false }) { file ->
                    runCatching {
                        installUpdate(this@MainActivity, file, beforeInstall = vm::prepareForPackageReplacement)
                    }
                        .onFailure { vm.reportInstallError("无法打开系统安装器：" + it.message) }
                }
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

    private fun receiveSharedUris(uris: List<Uri>, routeVideos: Boolean = false) {
        lifecycleScope.launch {
            for (uri in uris.take(20)) {
                var staged: File? = null
                runCatching {
                    withContext(Dispatchers.IO) {
                        val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                            ?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment.orEmpty().substringAfterLast(':').ifBlank { "shared-file" }
                        val video = routeVideos && name.substringAfterLast('.', "").lowercase(Locale.ROOT) in SshCodexClient.VIDEO_EXTENSIONS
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
                                check(total <= if (video) SshCodexClient.MAX_CHAT_VIDEO_BYTES else SshCodexClient.MAX_SHARED_FILE_BYTES) {
                                    if (video) "视频超过 4 GB" else "文件超过 512 MB"
                                }
                                output.write(buffer, 0, count)
                            }
                        } } ?: error("无法读取分享的文件")
                        check(total > 0) { "分享的文件为空" }
                        Triple(file, name, contentResolver.getType(uri).orEmpty().ifBlank { "application/octet-stream" })
                    }
                }.onSuccess { (file, name, mime) ->
                    runCatching {
                        if (routeVideos && name.substringAfterLast('.', "").lowercase(Locale.ROOT) in SshCodexClient.VIDEO_EXTENSIONS) vm.importVideo(file, name)
                        else vm.importSharedFile(file, name, mime)
                    }.onFailure { file.delete(); vm.error = "添加文件失败：${it.message}" }
                }.onFailure { staged?.delete(); vm.error = "读取文件失败：${it.message}" }
            }
            if (uris.size > 20) vm.error = "一次最多接收 20 个文件，已忽略其余文件"
            setIntent(Intent(this@MainActivity, MainActivity::class.java))
        }
    }
    override fun onResume() { super.onResume(); vm.onForeground(); vm.dotBridgeForeground = true }
    override fun onPause() { vm.dotBridgeForeground = false; super.onPause() }
    override fun onStop() { vm.onBackground(); super.onStop() }
}

@Composable
private fun BrandMark(size: Int = 40) {
    Box(Modifier.size(size.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape((size / 2.4f).dp)),
        contentAlignment = Alignment.Center) {
        Text("A", color = MaterialTheme.colorScheme.onPrimary, fontSize = (size * 0.5f).sp,
            fontWeight = FontWeight.Medium, fontFamily = FontFamily.Serif)
    }
}

@Composable
private fun ManagerAvatar(size: Int = 58) {
    Box(Modifier.size(size.dp).background(Color(0xFFE9ECFF), RoundedCornerShape((size * .38f).dp)),
        contentAlignment = Alignment.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy((size * .13f).dp)) {
            Box(Modifier.size((size * .17f).dp).background(Color(0xFF171719), CircleShape))
            Box(Modifier.size((size * .17f).dp).background(Color(0xFF171719), CircleShape))
        }
    }
}

@Composable
internal fun LineIcon(name: String, modifier: Modifier = Modifier.size(20.dp), color: Color = LocalContentColor.current) {
    val resource = when (name) {
        "paperclip" -> R.drawable.ic_material_attach_file
        "sliders" -> R.drawable.ic_material_tune
        "code" -> R.drawable.ic_material_code
        "branch" -> R.drawable.ic_workspace_branch
        "terminal" -> R.drawable.ic_workspace_terminal
        "chevron" -> R.drawable.ic_material_chevron_right
        "back" -> R.drawable.ic_material_arrow_back
        "sidebar" -> R.drawable.ic_material_menu_open
        "plus" -> R.drawable.ic_material_add
        "send", "paperplane" -> R.drawable.ic_material_north
        "north", "arrow-down" -> R.drawable.ic_material_north
        "chevron-down" -> R.drawable.ic_material_expand_less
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
    Icon(painterResource(resource), contentDescription = null, modifier = if (name == "arrow-down" || name == "chevron-down") modifier.graphicsLayer { rotationZ = 180f } else modifier, tint = color)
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
internal fun MutedText(value: String, modifier: Modifier = Modifier) {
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
                    Text("!", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = 8.dp))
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
    if (vm.authUser?.role == "member") {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BrandMark()
                Text("Andri", fontSize = 21.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                TextButton(vm::logout, enabled = !vm.authBusy) { Text("退出账号") }
            }
            Spacer(Modifier.height(20.dp))
            Text("正在进入你的 Andri 工作区", fontSize = 24.sp, fontWeight = FontWeight.Medium)
            Text("服务器和独立连接身份会自动准备，无需选择服务器或导入 SSH 密钥。",
                color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 22.sp)
            if (vm.connecting) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(vm.status.ifBlank { "正在连接…" }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(vm::cancelConnection) { ActionLabel("close", "取消连接") }
            } else {
                vm.error.takeIf { it.isNotBlank() }?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(onClick = connect, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = RoundedCornerShape(16.dp)) { Text("重试连接") }
            }
        }
        return
    }
    var addServerOpen by rememberSaveable { mutableStateOf(false) }
    var manageMembersOpen by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BrandMark()
            Text("Andri", fontSize = 21.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
                TextButton(vm::logout, enabled = !vm.authBusy) { Text("退出账号") }
        }
        Spacer(Modifier.height(12.dp))
        Text("工作，随你而行。", fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.8).sp, fontFamily = FontFamily.Serif)
        Text("从手机继续对话，让任务在服务器上运行。", color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp, lineHeight = 22.sp)
        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MutedText("${vm.authUser?.username.orEmpty()} · ${if (vm.authUser?.isOwner == true) "所有者账号" else "个人账号"}")
                if (vm.authUser?.isOwner == true) {
                    TextButton(onClick = { manageMembersOpen = true; vm.refreshManagedMembers() }, enabled = !vm.authBusy) {
                        ActionLabel("settings", "管理朋友账号")
                    }
                }
                Text(if (vm.authUser?.isOwner == true) "选择服务器" else "默认 Andri 工作区",
                    fontWeight = FontWeight.Medium)
                val firstMemberServerId = vm.authProfiles.firstOrNull { it.id != "andri-workspace" }?.id
                vm.authProfiles.forEach { profile ->
                    val isMemberDefault = vm.authUser?.role == "member" && profile.id == "andri-workspace"
                    if (vm.authUser?.role == "member" && profile.id == firstMemberServerId) {
                        Text("自己的服务器", fontWeight = FontWeight.Medium)
                    }
                    Surface(onClick = { vm.selectServerProfile(profile.id) },
                        enabled = !vm.connecting && !isMemberDefault,
                        shape = RoundedCornerShape(12.dp),
                        color = if (vm.selectedProfileId == profile.id) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text(profile.name, fontWeight = FontWeight.Medium)
                            MutedText("${profile.host}:${profile.port} · ${profile.username}")
                        }
                    }
                }
                if (vm.authUser != null) {
                    TextButton(onClick = { addServerOpen = true }, enabled = !vm.authBusy && !vm.connecting) {
                        ActionLabel("plus", if (vm.authUser?.isOwner == true) "手动添加服务器" else "添加自己的服务器")
                    }
                }
                if (vm.authProfiles.isEmpty()) MutedText("当前账号没有可用的服务器配置。")
                ConnectionField("服务器地址", vm.host, {}, false)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ConnectionField("端口", vm.port, {}, false, Modifier.weight(1f), true)
                    ConnectionField("用户名", vm.username, {}, false, Modifier.weight(2f))
                }
                ConnectionField("空白工作区", vm.cwd, {}, false)
                vm.authError.takeIf { it.isNotBlank() }?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        }
        Surface(onClick = importKey, enabled = !vm.connecting, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center) { Text("SSH", color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 11.sp, fontWeight = FontWeight.Medium) }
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
        Button(connect, enabled = vm.authUser != null && vm.selectedProfile != null && vm.privateKey.isNotBlank() && !vm.connecting,
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) {
            if (vm.connecting) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else { Text("连接工作区", fontSize = 16.sp); Spacer(Modifier.weight(1f)); Text("→", fontSize = 22.sp) }
        }
        if (vm.connecting) TextButton(vm::cancelConnection) { ActionLabel("close", "取消连接") }
        TextButton(vm::openHistory) { ActionLabel("history", "历史版本与恢复下载 · v" + BuildConfig.VERSION_NAME) }
        SettingsEntry()
        MutedText("连接前验证服务器身份 · 中转密钥留在服务器")
        ErrorText(vm.error)

    }
    if (addServerOpen) AddServerProfileDialog(vm) { addServerOpen = false }
    if (manageMembersOpen) ManagedAccountsDialog(vm) { manageMembersOpen = false }
}

@Composable
private fun ManagedAccountsDialog(vm: MobileViewModel, onDismiss: () -> Unit) {
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var createdCredentials by rememberSaveable { mutableStateOf("") }
    var resettingMember by remember { mutableStateOf<ManagedMember?>(null) }
    var resetPassword by rememberSaveable { mutableStateOf("") }
    var notice by rememberSaveable { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(if (resettingMember == null) "朋友账号" else "重置密码") },
        text = {
            Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (resettingMember == null) {
                    OutlinedTextField(username, { username = it }, label = { Text("新账号") }, singleLine = true,
                        enabled = !vm.authBusy)
                    OutlinedTextField(password, { password = it }, label = { Text("初始密码（至少 10 位）") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), enabled = !vm.authBusy)
                    Button(onClick = {
                        vm.createManagedMember(username.trim(), password) { user ->
                            if (user != null) {
                                createdCredentials = "账号：${user.username}\n初始密码：$password"
                                username = ""
                                password = ""
                                notice = "账号已创建，请把初始密码单独交给朋友。"
                            }
                        }
                    }, enabled = !vm.authBusy && username.isNotBlank() && password.length >= 10,
                        modifier = Modifier.fillMaxWidth()) {
                        if (vm.authBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text("创建朋友账号")
                    }
                    if (createdCredentials.isNotBlank()) SelectionContainer {
                        Text(createdCredentials, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (vm.managedMembersBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    vm.managedMembers.forEach { member ->
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(member.username, fontWeight = FontWeight.Medium)
                                MutedText(if (member.enabled) "可登录" else "已停用")
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(enabled = !vm.authBusy, onClick = { vm.setManagedMemberEnabled(member, !member.enabled) }) {
                                        Text(if (member.enabled) "停用" else "启用")
                                    }
                                    TextButton(enabled = !vm.authBusy, onClick = {
                                        resettingMember = member
                                        resetPassword = ""
                                        notice = ""
                                    }) { Text("重置密码") }
                                }
                            }
                        }
                    }
                    if (vm.managedMembers.isEmpty() && !vm.managedMembersBusy) MutedText("还没有朋友账号。")
                } else {
                    Text("为 ${resettingMember?.username.orEmpty()} 设置新密码；重置后，对方需要重新登录。")
                    OutlinedTextField(resetPassword, { resetPassword = it }, label = { Text("新密码（至少 10 位）") },
                        singleLine = true, visualTransformation = PasswordVisualTransformation(), enabled = !vm.authBusy)
                    Button(onClick = {
                        val member = resettingMember ?: return@Button
                        vm.resetManagedMemberPassword(member, resetPassword) { success ->
                            if (success) {
                                createdCredentials = "账号：${member.username}\n新密码：$resetPassword"
                                notice = "密码已重置，请将新密码单独交给朋友。"
                                resetPassword = ""
                                resettingMember = null
                            }
                        }
                    }, enabled = !vm.authBusy && resetPassword.length >= 10,
                        modifier = Modifier.fillMaxWidth()) { Text("确认重置") }
                }
                if (notice.isNotBlank()) Text(notice, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                vm.authError.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
        dismissButton = { if (resettingMember != null) TextButton(onClick = { resettingMember = null }) { Text("返回") } })
}

@Composable
private fun AuthScreen(vm: MobileViewModel) {
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 26.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(36.dp))
        BrandMark(56)
        Text("Andri", fontSize = 25.sp, fontWeight = FontWeight.Medium)
        Text("登录后进入自己的工作区", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(username, { username = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("账号") }, singleLine = true, enabled = !vm.authBusy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text), shape = RoundedCornerShape(14.dp))
        OutlinedTextField(password, { password = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("密码") }, singleLine = true, enabled = !vm.authBusy,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), shape = RoundedCornerShape(14.dp))
        Button({ vm.login(username.trim(), password) }, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
            enabled = !vm.authBusy && username.isNotBlank() && password.isNotBlank(), shape = RoundedCornerShape(16.dp)) {
            if (vm.authBusy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text("登录", fontSize = 16.sp)
        }
        if (vm.canRetryAuthentication) TextButton(onClick = vm::retryRestoreAuthentication,
            enabled = !vm.authLoading && !vm.authBusy) { Text("重试恢复已保存的登录状态") }
        vm.authError.takeIf { it.isNotBlank() }?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        MutedText("登录状态会保留在这台设备；退出账号后会清除本机工作区缓存。")
    }
}

@Composable
private fun AddServerProfileDialog(vm: MobileViewModel, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("22") }
    var username by rememberSaveable { mutableStateOf("") }
    var workspace by rememberSaveable { mutableStateOf("") }
    var fingerprint by rememberSaveable { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(if (vm.authUser?.isOwner == true) "手动添加服务器" else "添加自己的服务器") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("显示名称") }, singleLine = true)
                OutlinedTextField(host, { host = it }, label = { Text("地址") }, singleLine = true)
                OutlinedTextField(port, { port = it }, label = { Text("SSH 端口") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(username, { username = it }, label = { Text("SSH 用户名") }, singleLine = true)
                OutlinedTextField(workspace, { workspace = it }, label = { Text("空白工作区绝对路径") }, singleLine = true)
                OutlinedTextField(fingerprint, { fingerprint = it }, label = { Text("主机密钥指纹（SHA256:…）") }, singleLine = true)
                Text("SSH 私钥只保存在这台手机的安全存储中。", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                vm.authError.takeIf { it.isNotBlank() }?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = { TextButton(enabled = !vm.authBusy && name.isNotBlank() && host.isNotBlank() && username.isNotBlank() &&
                workspace.startsWith("/") && fingerprint.startsWith("SHA256:"),
            onClick = { vm.addServerProfile(name, host, port, username, workspace, fingerprint); onDismiss() }) { Text("添加") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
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
private fun AppMenu(vm: MobileViewModel, thread: CodexThread? = null, onCreateScheduledTask: () -> Unit = {}, onOpenManagerRecords: () -> Unit = {}) {
    var expanded by remember { mutableStateOf(false) }
    val openSettings = LocalOpenSettings.current
    var renameDialog by remember(thread?.id) { mutableStateOf(false) }
    var titleDraft by remember(thread?.id) { mutableStateOf(thread?.title.orEmpty()) }
    Box {
        PendingRequestMenuButton(requestCount = vm.requests.size, onClick = { expanded = true }) {
            LineIcon("more", Modifier.size(20.dp), ChatPalette.secondary)
        }
        DropdownMenu(expanded, { expanded = false }, shape = RoundedCornerShape(18.dp),
            containerColor = ChatPalette.control, tonalElevation = 0.dp,
            shadowElevation = 0.dp, border = null) {
            if (vm.requests.isNotEmpty()) DropdownMenuItem(text = { Text("待处理问答与审批 · ${vm.requests.size}") },
                onClick = { expanded = false; vm.openPendingRequest() })
            if (thread != null) DropdownMenuItem(leadingIcon = { LineIcon("edit") }, text = { Text("修改对话名称") }, enabled = true,
                onClick = { expanded = false; titleDraft = thread.title; renameDialog = true })
            if (thread?.serverRole == "manager") DropdownMenuItem(leadingIcon = { LineIcon("plus") },
                text = { Text("新建定时任务") }, enabled = vm.connected && !vm.scheduleBusy,
                onClick = { expanded = false; onCreateScheduledTask() })
            if (thread?.serverRole == "manager") DropdownMenuItem(leadingIcon = { LineIcon("history") },
                text = { Text("查看跟进记录") }, enabled = vm.connected,
                onClick = { expanded = false; onOpenManagerRecords() })
            DropdownMenuItem(leadingIcon = { LineIcon("refresh") }, text = { Text("刷新") }, enabled = vm.connected && !vm.operationPending("刷新对话", null), onClick = { expanded = false; vm.refresh() })
            DropdownMenuItem(leadingIcon = { LineIcon("settings") }, text = { Text("设置") }, onClick = { expanded = false; openSettings() })
            DropdownMenuItem(leadingIcon = { LineIcon("close", color = MaterialTheme.colorScheme.error) },
                text = { Text("断开服务器", color = MaterialTheme.colorScheme.error) }, enabled = true, onClick = { expanded = false; vm.disconnect() })
            DropdownMenuItem(leadingIcon = { LineIcon("close", color = MaterialTheme.colorScheme.error) },
                text = { Text("退出账号", color = MaterialTheme.colorScheme.error) }, enabled = !vm.authBusy,
                onClick = { expanded = false; vm.logout() })
        }
    }
    if (renameDialog && thread != null) AlertDialog(
        onDismissRequest = { renameDialog = false },
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("修改对话名称", fontSize = 16.sp, fontWeight = FontWeight.Medium) },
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
            shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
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
internal fun GlobalInstructionsPage(vm: MobileViewModel, dismiss: () -> Unit) {
    val document = vm.globalInstructionsDocument
    SettingsDetail(onDismissRequest = dismiss,
        title = "全局指令",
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
                        textStyle = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp), shape = RoundedCornerShape(16.dp), colors = settingsFieldColors())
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
            vm.globalInstructionsDraft != document.content) { ActionLabel("save", if (vm.globalInstructionsBusy) "处理中…" else "保存") } })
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
private fun ReasoningEffortSlider(value: String, options: List<String>, model: String, enabled: Boolean,
    onChange: (String) -> Unit, modelPicker: (@Composable () -> Unit)? = null) {
    val choices = options.ifEmpty { listOf(value) }
    val index = choices.indexOf(value).coerceAtLeast(0)
    val lastStep = choices.lastIndex.coerceAtLeast(1)
    val adjustable = enabled && choices.size > 1
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val dragging by interaction.collectIsDraggedAsState()
    var position by remember(model, choices) { mutableFloatStateOf(index.toFloat()) }
    val visualPosition by animateFloatAsState(if (dragging) position else index.toFloat(),
        animationSpec = if (dragging) snap() else tween(220, easing = FastOutSlowInEasing), label = "effort-position")
    val thumbScale by animateFloatAsState(if (dragging) 1.08f else 1f, tween(120), label = "effort-thumb")
    fun selectPosition(target: Float) {
        position = target.coerceIn(0f, choices.lastIndex.toFloat())
        onChange(choices[position.roundToInt()])
    }
    LaunchedEffect(index, dragging) { if (!dragging) position = index.toFloat() }
    Surface(shape = RoundedCornerShape(20.dp), color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)) {
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 6.dp)) {
            Box(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 44.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(reasoningEffortLabel(value), fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, color = colors.primary)
                    if (modelPicker != null) modelPicker()
                    else Text(model, Modifier.padding(top = 2.dp), fontSize = 13.sp, lineHeight = 18.sp,
                        color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { onChange(if ("medium" in choices) "medium" else choices.first()) },
                    enabled = adjustable, modifier = Modifier.align(Alignment.TopEnd).size(44.dp).semantics { contentDescription = "恢复默认推理强度" }) {
                    Canvas(Modifier.size(18.dp)) {
                        val unit = size.width / 24f
                        val color = colors.onSurfaceVariant.copy(alpha = if (adjustable) 1f else .45f)
                        drawArc(color, 215f, 300f, false, Offset(5f * unit, 5f * unit),
                            androidx.compose.ui.geometry.Size(14f * unit, 14f * unit), style = Stroke(1.5f * unit, cap = StrokeCap.Round))
                        drawPath(Path().apply { moveTo(4f * unit, 9f * unit); lineTo(4f * unit, 4f * unit); lineTo(9f * unit, 4f * unit) },
                            color, style = Stroke(1.5f * unit, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                    }
                }
            }
            Slider(value = visualPosition, onValueChange = ::selectPosition,
                onValueChangeFinished = { position = index.toFloat() }, interactionSource = interaction,
                valueRange = 0f..lastStep.toFloat(), enabled = adjustable,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).onPreviewKeyEvent { event ->
                    if (!adjustable || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val target = when (event.key) {
                        Key.DirectionRight, Key.DirectionUp -> index + 1
                        Key.DirectionLeft, Key.DirectionDown -> index - 1
                        Key.MoveHome -> 0
                        Key.MoveEnd -> choices.lastIndex
                        else -> return@onPreviewKeyEvent false
                    }
                    selectPosition(target.toFloat()); true
                }.semantics {
                    contentDescription = "模型推理强度滑块"
                    stateDescription = reasoningEffortLabel(value)
                    progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..choices.lastIndex.toFloat(), (choices.size - 2).coerceAtLeast(0))
                    setProgress { target ->
                        if (!adjustable) false else { selectPosition(target.roundToInt().toFloat()); true }
                    }
                },
                thumb = {
                    Box(Modifier.size(34.dp).graphicsLayer {
                        alpha = if (adjustable) 1f else .45f
                        scaleX = thumbScale; scaleY = thumbScale
                    }
                        .shadow(2.dp, CircleShape).background(colors.surface, CircleShape)
                        .border(1.dp, Color(0xFFF0EEEB), CircleShape))
                },
                track = {
                    Canvas(Modifier.fillMaxWidth().height(30.dp).graphicsLayer { alpha = if (adjustable) 1f else .45f }) {
                        val centerY = size.height / 2f
                        drawLine(Color(0xFFF0E8E1), Offset(0f, centerY), Offset(size.width, centerY), size.height, StrokeCap.Round)
                        drawLine(Color(0xFFB88365),
                            Offset(0f, centerY), Offset(size.width * visualPosition / lastStep, centerY), size.height, StrokeCap.Round)
                        choices.indices.forEach { tick ->
                            drawCircle(if (tick <= visualPosition) Color(0xFFE4C8B6) else Color(0xFFC3B3A7), 2.5.dp.toPx(),
                                Offset(size.width * tick / lastStep, centerY))
                        }
                    }
                })
        }
    }
}

@Composable
private fun ModelPicker(vm: MobileViewModel, enabled: Boolean = true) {
    var expanded by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val menuHeight = (configuration.screenHeightDp - 180).coerceIn(220, 520).dp
    Box {
        Surface(onClick = { expanded = true }, enabled = enabled, shape = RoundedCornerShape(12.dp),
            modifier = Modifier.semantics { contentDescription = "选择模型，当前为 ${vm.model}" },
            color = Color.Transparent) {
            Row(Modifier.padding(horizontal = 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(vm.model, Modifier.weight(1f, fill = false), fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("⌄", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        DropdownMenu(expanded, { expanded = false }, shape = RoundedCornerShape(18.dp),
            containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp,
            shadowElevation = 8.dp, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Box(Modifier.fillMaxWidth().height(menuHeight)) {
                Column(Modifier.fillMaxSize().verticalScroll(scrollState).padding(end = 22.dp)) {
                    vm.availableModels.forEach { value ->
                        DropdownMenuItem(leadingIcon = { LineIcon("sliders") }, text = { Text(value + if (value == vm.model) "  ✓" else "") }, enabled = enabled,
                            onClick = { vm.selectModel(value); expanded = false })
                    }
                }
                ModelListScrollbar(scrollState, Modifier.align(Alignment.CenterEnd))
            }
        }
    }
}

@Composable
private fun ModelListScrollbar(state: ScrollState, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val thumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .72f)
    BoxWithConstraints(modifier.width(18.dp).fillMaxHeight().padding(vertical = 8.dp),
        contentAlignment = Alignment.TopCenter) {
        val trackHeightPx = with(density) { maxHeight.toPx() }
        val viewportPx = state.viewportSize.toFloat().coerceAtLeast(1f)
        val contentPx = viewportPx + state.maxValue
        val thumbHeightPx = (trackHeightPx * viewportPx / contentPx).coerceIn(with(density) { 30.dp.toPx() }, trackHeightPx)
        val maxTravel = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)
        val thumbOffset = if (state.maxValue == 0 || maxTravel == 0f) 0f
            else maxTravel * state.value / state.maxValue
        val dragState = rememberDraggableState { delta ->
            if (maxTravel > 0f && state.maxValue > 0) state.dispatchRawDelta(delta * state.maxValue / maxTravel)
        }
        Box(Modifier.fillMaxSize().draggable(dragState, Orientation.Vertical)) {
            Canvas(Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                drawLine(trackColor, Offset(centerX, 0f),
                    Offset(centerX, size.height), 3.dp.toPx(), StrokeCap.Round)
                drawLine(thumbColor,
                    Offset(centerX, thumbOffset), Offset(centerX, thumbOffset + thumbHeightPx),
                    5.dp.toPx(), StrokeCap.Round)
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
                    Text("玖玖", fontSize = 14.sp)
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
                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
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
                            fontWeight = FontWeight.Medium, fontFamily = FontFamily.Serif,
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
            Text("对话", fontSize = 17.sp, fontWeight = FontWeight.Medium)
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

internal val LocalMessageNavigation = staticCompositionLocalOf<((Float, Float, Float) -> (() -> Unit)?)?> { null }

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
internal fun ChatScreen(vm: MobileViewModel, thread: CodexThread, isActive: Boolean, openWorkspace: () -> Unit,
    onOpenWorkspaceLink: (String, String) -> Unit, addImage: () -> Unit, addFiles: () -> Unit) {
    val manager = thread.serverRole == "manager"
    LaunchedEffect(thread.id, manager, vm.connected, isActive) {
        if (manager && vm.connected && isActive) vm.refreshManager()
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val reducedMotion = rememberChatReducedMotion()
    val chatPalette = rememberMarkdownTheme()
    val chatColors = chatPalette.chatColorScheme(LightColors)
    val markdownDensity = LocalDensity.current.density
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
    val toolNumbers = remember(messages) {
        var next = 1
        var turn = ""
        messages.associate { row ->
            if (row.role == "user" || (row.turnId.isNotBlank() && row.turnId != turn)) next = 1
            if (row.turnId.isNotBlank()) turn = row.turnId
            val start = next
            next += row.processItems.ifEmpty { listOf(row) }.count(::isToolStep)
            row.id to start
        }
    }
    val sending = thread.id in vm.sending
    val queueSubmitting = thread.id in vm.queueSubmitting
    val hasActiveProcessRecord = messages.any {
        it.role == "thought" && it.turnId == activeTurnId && it.status == "inProgress"
    }
    val list = rememberLazyListState()
    val userDragging by list.interactionSource.collectIsDraggedAsState()
    // WebViews and image views need their normal window drawing path. Recording the entire
    // chat into Haze's GraphicsLayer makes native interop content depend on off-screen capture.
    val headerHazeState = rememberFrostedBackdropState(allowContentCapture = false)
    val markdownReaders = remember(context, thread.id, vm) { MarkdownReaderStore() }
    DisposableEffect(markdownReaders) { onDispose { markdownReaders.close() } }
    var headerHeight by remember { mutableStateOf(60.dp) }
    var expanded by rememberSaveable(thread.id) { mutableStateOf(true) }
    var focusComposer by rememberSaveable(thread.id) { mutableStateOf(messages.isEmpty()) }
    var composerHeight by remember { mutableStateOf(64.dp) }
    val density = LocalDensity.current
    val composerShake = remember(thread.id) { Animatable(0f) }
    var sendNudge by remember(thread.id) { mutableIntStateOf(0) }
    LaunchedEffect(sendNudge, reducedMotion) {
        if (sendNudge > 0 && !reducedMotion) {
            composerShake.snapTo(0f)
            composerShake.animateTo(0f, chatShakeSpec())
        }
    }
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
    var executionSettings by rememberSaveable(thread.id) { mutableStateOf(false) }
    var createScheduledTask by rememberSaveable(thread.id) { mutableStateOf(false) }
    var managerRecords by rememberSaveable(thread.id) { mutableStateOf(false) }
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
                        fontWeight = FontWeight.Medium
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
    var pendingChatLink by rememberSaveable(thread.id) { mutableStateOf<String?>(null) }
    fun openChatLink(url: String) {
        focusComposer = false
        keyboard?.hide()
        if (markdownLinkNeedsConfirmation(url, thread.cwd.ifBlank { vm.cwd })) pendingChatLink = url
        else onOpenWorkspaceLink(url, thread.cwd.ifBlank { vm.cwd })
    }
    var leftBottom by rememberSaveable(thread.id) { mutableStateOf(false) }
    var markdownLayoutRevision by remember(thread.id) { mutableIntStateOf(0) }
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
            Triple(userDragging, list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0, list.isScrollInProgress)
        }.collect { (dragging, atBottom, scrolling) ->
            leftBottom = chatReadingHistory(leftBottom, dragging, atBottom, scrolling)
        }
    }
    var hasUnseenMessages by remember(thread.id) { mutableStateOf(false) }
    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0 }
            .collect { if (it) hasUnseenMessages = false }
    }
    val latestMessageRevision = messages.lastOrNull()?.let { "${it.id}:${it.text.length}:${it.processItems.hashCode()}:${it.status}" }
    // One non-animated positioning path for streamed text, inserted rows and measured heights.
    // Animating on every delta fights remeasurement and used to mark our own scroll as history reading.
    LaunchedEffect(latestMessageRevision, messages.size, markdownLayoutRevision, composerHeight, expanded, leftBottom,
        list.isScrollInProgress) {
        if (!leftBottom && !list.isScrollInProgress &&
            (list.firstVisibleItemIndex != 0 || list.firstVisibleItemScrollOffset != 0)) {
            list.scrollToItem(0)
        }
    }
    LaunchedEffect(latestMessageRevision, messages.size) {
        if (leftBottom) hasUnseenMessages = true
    }
    CompositionLocalProvider(LocalReduceMotion provides reducedMotion, LocalMarkdownChatTheme provides chatPalette,
        LocalMarkdownReaderStore provides markdownReaders,
        LocalMarkdownFollowBottom provides !leftBottom,
        LocalMarkdownOnAnchorNavigation provides { leftBottom = true },
        LocalMarkdownLayoutCorrection provides { delta ->
            if (!leftBottom) markdownLayoutRevision++
            else if (delta != 0f) sidebarScope.launch {
                if (!list.isScrollInProgress) {
                    list.scrollBy(-delta * markdownDensity)
                }
            }
        }) {
    MaterialTheme(colorScheme = chatColors, typography = MaterialTheme.typography.copy(
        bodyLarge = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Normal),
        bodyMedium = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Normal),
        labelLarge = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium))) {
    ModalNavigationDrawer(
        drawerState = sidebarState,
        gesturesEnabled = sidebarState.isOpen,
        scrimColor = chatPalette.text.copy(alpha = .4f),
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
    Column(Modifier.fillMaxSize().background(chatPalette.page)
        .pageNavigationSwipe(isActive && sidebarState.isClosed, swipeTarget)) {
        val requestsForDialog = vm.requests.filterNot { request ->
            request.text("method") == "item/tool/requestUserInput" &&
                request.optJSONObject("params")?.text("threadId") == thread.id
        }
        val queuedTasks = vm.queuedTasks[thread.id].orEmpty()
        var queueExpanded by rememberSaveable(thread.id) { mutableStateOf(false) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize().frostedSource(headerHazeState), state = list, reverseLayout = true,
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = headerHeight + 12.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.Bottom) {
                // reverseLayout places the first item at the physical bottom. Keep a real
                // spacer here so the last message clears the floating composer.
                item("chatBottom") { Spacer(Modifier.height(chatBottomInset(composerHeight.value, expanded).dp)) }
                if (manager) item("manager-results") {
                    val inbox = vm.managerOverview?.takeIf { it.threadId == thread.id }?.inbox
                    val update = inbox?.notifications?.firstOrNull { it.kind == "watch" }
                    if (update != null || (inbox?.questionsCount ?: 0) > 0) {
                        Surface(onClick = { managerRecords = true }, shape = RoundedCornerShape(18.dp),
                            color = chatPalette.userBubble, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                if (update != null) {
                                    Text("跟进结果 · " + update.title, fontSize = 12.sp, color = chatPalette.secondary)
                                    Text(update.message, maxLines = 4, overflow = TextOverflow.Ellipsis, color = chatPalette.text)
                                }
                                Text(if ((inbox?.questionsCount ?: 0) > 0) "有 ${inbox?.questionsCount} 件事等你回答 ›" else "查看依据和记录 ›",
                                    color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                            }
                        }
                    }
                    if (vm.scheduleError.isNotBlank()) ErrorText(vm.scheduleError)
                }
                item("chatNotices") {
                    ErrorText(vm.error)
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
                }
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
                    // Live row heights change frequently; placement/entrance animations make
                    // adjacent rows drift and can briefly hide a newly composed final answer.
                    val rowTop = when {
                        line.role == "assistant" && line.phase == "commentary" -> 10.dp
                        line.role == "thought" || isToolStep(line) -> 8.dp
                        else -> 16.dp
                    }
                    Column(Modifier.fillMaxWidth().padding(top = rowTop)) {
                        when (line.role) {
                            "error" -> TimelineError(line)
                            "errorGroup" -> TimelineErrorGroup(line)
                            "monitor" -> MonitorFollowupRecord(line, thread, vm, running && line.turnId == monitorActiveTurnId, ::openChatLink)
                            "thought" -> Box(Modifier.fillMaxWidth()) { TimelineOutput(line, vm, ::openChatLink, toolNumbers[line.id] ?: 1) }
                            "tool", "request" -> Box(Modifier.fillMaxWidth()) { TimelineOutput(line, vm, ::openChatLink, toolNumbers[line.id] ?: 1) }
                            "user" -> BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                val base = thread.cwd.ifBlank { vm.cwd }
                                val displayText = remember(line.text) { userMessageDisplayText(line.text) }
                                val sources = remember(displayText, line.images, base) {
                                    extraChatImageSources(displayText, userMessageImageSources(displayText, line.images, base), base)
                                }
                                val measurementText = remember(displayText, base) {
                                    val bounded = visualizationPreviewLinks(displayText)
                                    removePlainWorkspaceImagePaths(bounded, plainWorkspaceImagePaths(bounded, base), base)
                                }
                                val blocks = remember(measurementText) { userBubbleBlocks(measurementText) }
                                val cardContent = remember(measurementText, base, blocks) {
                                    blocks.wide || workspaceHtmlAttachments(measurementText, base).isNotEmpty() ||
                                        audioAttachmentPaths(measurementText).isNotEmpty() ||
                                        videoAttachmentPaths(measurementText).isNotEmpty() ||
                                        markdownImageDestinations(measurementText).isNotEmpty()
                                }
                                val galleryWidth = if (sources.isEmpty()) 0.dp else minOf(240.dp, maxWidth * 0.84f)
                                // Code controls need room even when the command itself is short.
                                val codeWidth = if (blocks.code)
                                    180.dp * LocalDensity.current.fontScale else 0.dp
                                Surface(Modifier.widthIn(max = maxWidth * 0.84f).wrapContentWidth(Alignment.End)
                                    .testTag("user-bubble:${line.id}"), color = if (manager && !chatPalette.dark) Color(0xFFEAF4FF) else if (chatPalette.dark) chatPalette.userBubble else Color(0xFFF0EBE3),
                                    shape = RoundedCornerShape(18.dp, 18.dp, 5.dp, 18.dp)) {
                                    UserBubbleContent(measurementText, maxOf(galleryWidth, codeWidth), cardContent) {
                                        if (displayText.isNotBlank()) ChatMarkdown(displayText, vm, base, ::openChatLink,
                                            excludedImages = sources.toSet(), textSize = 16.sp, lineSpacing = 1.65f,
                                            textColor = chatPalette.text)
                                        if (sources.isNotEmpty()) ChatImageGallery(sources, vm, base)
                                    }
                                }
                            }
                            else -> {
                                if (thread.serverRole == "manager" && line.text.isNotBlank()) {
                                    Surface(Modifier.fillMaxWidth(.86f), color = if (chatPalette.dark) chatPalette.userBubble else Color(0xFFF2F2F2), shape = RoundedCornerShape(20.dp)) {
                                        Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                        AssistantMessage(line, vm, ::openChatLink,
                                            canCopy = assistantReplyCanCopy(line, activeTurnId, running))
                                        }
                                    }
                                } else if (line.role == "assistant" && line.text.isNotBlank()) {
                                    val shape = RoundedCornerShape(5.dp, 18.dp, 18.dp, 18.dp)
                                    AssistantMessage(line, vm, ::openChatLink,
                                        canCopy = assistantReplyCanCopy(line, activeTurnId, running),
                                        bodyModifier = Modifier.fillMaxWidth(.96f)
                                            .background(chatPalette.control, shape)
                                            .border(1.dp, if (chatPalette.dark) chatPalette.rule else Color(0xFFE9E2D7), shape)
                                            .padding(horizontal = 14.dp, vertical = 10.dp))
                                } else AssistantMessage(line, vm, ::openChatLink,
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
                            if (thread.serverRole == "manager") ManagerAvatar(58) else BrandMark(44)
                            Text(if (thread.serverRole == "manager") "把事情，\r\n交给玖玖。" else "把想法，\r\n变成下一步。", fontSize = 30.sp, lineHeight = 42.sp, fontWeight = FontWeight.Medium,
                                letterSpacing = (-0.8).sp, fontFamily = FontFamily.Serif)
                            Text(if (thread.serverRole == "manager") "告诉我想盯哪个任务、要核对什么。\r\n有结果或需要你决定时，我再回来告诉你。" else "写下你想完成的事。\r\nAndri 会在服务器上与你一起处理。", fontSize = 14.sp, lineHeight = 23.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                item("historyHeader") {
                    if (!vm.historyCursors[thread.id].isNullOrBlank()) TextButton(vm::loadOlder, enabled = vm.connected && !vm.operationPending("加载历史")) { ActionLabel("arrow-up", "查看更早的消息", iconSize = 14.dp, fontSize = 12.sp) }
                }
            }
            // The blur source is the LazyColumn above. The effect is its sibling,
            // never its descendant (Haze 1.0 rejects that hierarchy during drawing).
            FrostedChatHeader(
                state = headerHazeState, title = if (thread.serverRole == "manager") "玖玖" else thread.title,
                project = if (thread.serverRole == "manager") "你的个人助理" else vm.currentExecution.cwd.trimEnd('/').substringAfterLast('/').ifBlank { "/" },
                onManager = { vm.openManagerPage() },
                pendingApprovalCount = requestsForDialog.size,
                onOpenApprovals = {
                    requestsForDialog.firstOrNull()?.let { vm.openPendingRequest(it.get("id").toString()) }
                },
                modifier = Modifier.align(Alignment.TopCenter).onSizeChanged {
                    // The decorative fade overlaps messages without adding a blank strip.
                    headerHeight = with(density) { it.height.toDp() } - ChatHeaderFadeHeight
                }
            ) { AppMenu(vm, thread, onCreateScheduledTask = { createScheduledTask = true }, onOpenManagerRecords = { managerRecords = true }) }
            androidx.compose.animation.AnimatedVisibility(leftBottom || hasUnseenMessages,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = composerHeight + 30.dp),
                enter = fadeIn(tween(180, easing = ChatMotionEasing)), exit = fadeOut(tween(180, easing = ChatMotionEasing))) {
                Surface(onClick = { sidebarScope.launch {
                    if (reducedMotion) list.scrollToItem(0) else list.animateScrollToItem(0)
                    leftBottom = false; hasUnseenMessages = false
                } }, modifier = Modifier.size(34.dp).chatPressFeedback().semantics { contentDescription = "回到底部" },
                    shape = CircleShape, color = Color.Transparent) {
                    Box(contentAlignment = Alignment.Center) {
                        FrostedBackdrop(headerHazeState, chatPalette.page, Modifier.matchParentSize())
                        LineIcon("arrow-down", Modifier.size(18.dp), chatPalette.secondary)
                    }
                }
            }
            // Only the rounded surface receives input; there is no opaque rectangular footer.
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 14.dp).padding(top = 18.dp, bottom = 18.dp)) {
                androidx.compose.animation.AnimatedVisibility(!expanded, modifier = Modifier.align(Alignment.BottomStart),
                    enter = if (reducedMotion) fadeIn(tween(80)) else fadeIn(tween(180)) + scaleIn(tween(260, easing = ChatMotionEasing), initialScale = .97f),
                    exit = if (reducedMotion) fadeOut(tween(80)) else fadeOut(tween(180)) + scaleOut(tween(260, easing = ChatMotionEasing), targetScale = .97f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box {
                        Surface(onClick = { focusComposer = true; expanded = true }, modifier = Modifier.size(34.dp).chatPressFeedback()
                            .semantics { contentDescription = "展开输入框" }, shape = CircleShape,
                            color = Color.Transparent) {
                            Box(contentAlignment = Alignment.Center) {
                                FrostedBackdrop(headerHazeState, chatPalette.page, Modifier.matchParentSize())
                                LineIcon("north", Modifier.size(18.dp), chatPalette.secondary)
                            }
                        }
                        if (draft.isNotBlank() || imageAttachments.isNotEmpty() || videoAttachment != null || sharedFiles.isNotEmpty() || references.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).size(7.dp).background(chatPalette.muted, CircleShape))
                    }
                }
                }
                androidx.compose.animation.AnimatedVisibility(expanded, modifier = Modifier.align(Alignment.BottomStart),
                    enter = if (reducedMotion) fadeIn(tween(80)) else fadeIn(tween(180)) + slideInVertically(tween(260, easing = ChatMotionEasing)) { it / 4 },
                    exit = if (reducedMotion) fadeOut(tween(80)) else fadeOut(tween(180)) + slideOutVertically(tween(260, easing = ChatMotionEasing)) { it / 4 }) {
                // A single line is 24sp + 20dp text padding (at least the 44dp buttons),
                // plus 12dp outer padding. Half that height makes exact semicircular ends.
                // Keep this radius as more lines/attachments increase the surface height.
                val composerRadius = (maxOf(44.dp, with(density) { 24.sp.toDp() } + 20.dp) + 12.dp) / 2
                Surface(Modifier.fillMaxWidth().offset { IntOffset(with(density) { composerShake.value.dp.roundToPx() }, 0) }.onSizeChanged { composerHeight = with(density) { it.height.toDp() } }, shape = RoundedCornerShape(composerRadius), shadowElevation = .5.dp,
                    border = BorderStroke(1.dp, Color(0xFF606060)), color = Color.White,
                    contentColor = ChatPalette.text, tonalElevation = 0.dp) {
                    Column(Modifier.animateContentSize(tween(180)).padding(6.dp)) {
                        val attachmentCount = imageAttachments.size + (if (videoAttachment != null) 1 else 0) + sharedFiles.size + references.size
                        var attachmentsExpanded by rememberSaveable(thread.id) { mutableStateOf(false) }
                        if (attachmentCount > 0) {
                            TextButton({ attachmentsExpanded = !attachmentsExpanded }, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 10.dp)) {
                                LineIcon("paperclip", Modifier.size(17.dp), ChatPalette.secondary)
                                Text("附件与引用 · $attachmentCount 项", Modifier.weight(1f).padding(horizontal = 8.dp), fontSize = 12.sp, color = ChatPalette.secondary)
                                LineIcon(if (attachmentsExpanded) "chevron-up" else "chevron", Modifier.size(16.dp), ChatPalette.secondary)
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
                                color = MaterialTheme.colorScheme.surface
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
                                                        fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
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
                                IconButton({ tools = true }, Modifier.size(44.dp).chatPressFeedback().semantics { contentDescription = "附件与对话设置" }) {
                                    LineIcon("plus", color = ChatPalette.secondary)
                                }
                                DropdownMenu(tools, { tools = false }, modifier = Modifier.width(300.dp), shape = RoundedCornerShape(24.dp),
                                    containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp,
                                    shadowElevation = 0.dp, border = null) {
                                    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Surface(onClick = { tools = false; addImage() }, enabled = true,
                                            color = Color.Transparent, shape = RoundedCornerShape(12.dp)) {
                                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                LineIcon("paperclip", Modifier.size(20.dp))
                                                Text("添加图片", fontSize = 14.sp)
                                            }
                                        }
                                        Surface(onClick = { tools = false; addFiles() }, enabled = true,
                                            color = Color.Transparent, shape = RoundedCornerShape(12.dp)) {
                                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                LineIcon("file", Modifier.size(20.dp))
                                                Text("添加文件 / 视频", fontSize = 14.sp)
                                            }
                                        }
                                        Surface(onClick = { tools = false; executionSettings = true }, enabled = true,
                                            color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp)) {
                                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                LineIcon("sliders", Modifier.size(20.dp), MaterialTheme.colorScheme.primary)
                                                Text("工作区与权限", fontSize = 14.sp,
                                                    color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        ReasoningEffortSlider(
                                            value = vm.currentExecution.effort, options = vm.reasoningEfforts(), model = vm.model,
                                            enabled = true, onChange = vm::setReasoningEffort,
                                            modelPicker = { ModelPicker(vm) })
                                        MutedText("用于下一次发送或排队")
                                    }
                                }
                            }
                            BasicTextField(composerValue, { value ->
                                if (value.text != composerValue.text) dismissedMentionStart = -1
                                composerValue = value
                                vm.updateDraft(thread.id, value.text)
                            },
                                Modifier.weight(1f).padding(vertical = 10.dp, horizontal = 4.dp).focusRequester(focus)
                                    .semantics { contentDescription = "消息输入框" }
,
                                enabled = true, minLines = 1, maxLines = 4,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = ChatPalette.text, fontFamily = rememberChatBodyFamily(), fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 24.sp, letterSpacing = 0.sp),
                                cursorBrush = SolidColor(ChatPalette.secondary),
                                visualTransformation = mentionTransformation,
                                decorationBox = { field ->
                                    if (draft.isEmpty()) Text(if (thread.serverRole == "manager") "向玖玖发消息" else "发消息…", color = ChatPalette.muted, fontSize = 15.sp, lineHeight = 24.sp, fontFamily = rememberChatBodyFamily())
                                    field()
                                })
                            if (running) IconButton(vm::stop,
                                enabled = vm.connected && !vm.operationPending("停止任务", thread.id),
                                modifier = Modifier.size(44.dp).semantics { contentDescription = "停止当前任务" }) {
                                if (vm.operationPending("停止任务", thread.id)) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                else LineIcon("stop", Modifier.size(19.dp), ChatPalette.secondary)
                            }
                            val sendInteraction = remember { MutableInteractionSource() }
                            val sendScale = rememberPressScale(sendInteraction, 0.92f)
                            val hasSendContent = draft.isNotBlank() || imageAttachments.isNotEmpty() || videoAttachment != null || sharedFiles.isNotEmpty() || references.isNotEmpty()
                            FilledIconButton({
                                if (!hasSendContent) sendNudge++
                                else if (running) vm.enqueueDraft() else vm.send()
                            },
                                enabled = vm.canSendToThread(thread.id) && !sending && thread.id !in vm.queueSubmitting,
                                modifier = Modifier.size(44.dp).graphicsLayer { scaleX = sendScale; scaleY = sendScale }
                                    .semantics { contentDescription = if (running) "排队发送消息" else "发送消息" }, shape = CircleShape,
                                interactionSource = sendInteraction,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = ChatPalette.code,
                                    contentColor = ChatPalette.secondary,
                                    disabledContainerColor = ChatPalette.code,
                                    disabledContentColor = ChatPalette.secondary)) {
                                if (sending || thread.id in vm.queueSubmitting) SmallProgress("正在提交消息", Modifier.size(18.dp))
                                else LineIcon(if (running) "history" else "north", Modifier.size(21.dp), ChatPalette.secondary)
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
    if (executionSettings) ExecutionSettingsDialog(vm) { executionSettings = false }
    if (createScheduledTask) CreateScheduledTaskDialog(vm) { createScheduledTask = false }
    if (managerRecords) {
        LaunchedEffect(Unit) { vm.refreshManager() }
        ManagerRecordsDialog(vm) { managerRecords = false }
    }
    pendingChatLink?.let { link ->
        AlertDialog(onDismissRequest = { pendingChatLink = null },
            title = { Text("打开外部链接？") },
            text = { Text("将打开 ${runCatching { java.net.URI(link).host }.getOrNull().orEmpty()} 的内容。") },
            confirmButton = { TextButton(onClick = {
                pendingChatLink = null
                onOpenWorkspaceLink(link, thread.cwd.ifBlank { vm.cwd })
            }) { Text("打开") } },
            dismissButton = { TextButton(onClick = { pendingChatLink = null }) { Text("取消") } })
    }

}
}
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
    WorkspaceTheme {
    CompositionLocalProvider(LocalMessageNavigation provides swipeTarget) {
    val showingPreview = selectedTab == 5 && preview != null
    Column(modifier.background(MaterialTheme.colorScheme.background)
        .then(if (showingPreview) Modifier.safeDrawingPadding() else Modifier)
        .pageNavigationSwipe(target = swipeTarget)) {
        WorkspaceTopBar(
            title = if (showingPreview) checkNotNull(preview).displayName else active?.title ?: "新标签页",
            project = cwd, tabCount = session.tabs.size, expanded = tabsExpanded,
            onBack = if (showingPreview) { if (previewSources.size > 1) onPreviewBack else onClosePreview } else onBack,
            backDescription = if (showingPreview) { if (previewSources.size > 1) "返回上一个预览" else "返回工作区" } else "返回聊天",
            onToggleTabs = { tabsExpanded = !tabsExpanded }, onNewTab = onNewTab,
            onQuote = if (showingPreview && preview?.remote == false && preview.kind != WorkspacePreviewKind.DIRECTORY) ({
                vm.addWorkspaceFileContext(preview.source, preview.name)
                onBack()
            }) else null, quoteEnabled = vm.connected)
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
                8 -> WorkbookScreen(vm, Modifier.weight(1f))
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
}

private fun pathForTerminal(location: String?, cwd: String): String =
    workspaceDirectory(location.orEmpty().ifBlank { cwd }, cwd)

@Composable
private fun WorkspaceTerminal(vm: MobileViewModel, tabId: String, path: String, modifier: Modifier = Modifier) {
    val state = vm.workspaceTerminalFor(tabId)
    var command by rememberSaveable(tabId) { mutableStateOf("") }
    val scroll = rememberScrollState()
    LaunchedEffect(state.output) { scroll.animateScrollTo(scroll.maxValue) }
    Column(modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            LineIcon("terminal", Modifier.size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            Text(path.removePrefix(vm.workspaceRoot).ifBlank { "/" }, Modifier.weight(1f).padding(start = 8.dp),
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
                shape = RoundedCornerShape(28.dp),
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
                Text(target.displayName, Modifier.weight(1f).padding(horizontal = 8.dp), fontWeight = FontWeight.Medium,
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
    var previewLimit by remember(target.source) { mutableIntStateOf(192_000) }
    var loadingMoreText by remember(target.source) { mutableStateOf(false) }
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
        previewLimit = 192_000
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
    val documentMenuHaze = rememberFrostedBackdropState(allowContentCapture = false)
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
    Box(modifier.fillMaxSize()) {
      Column(Modifier.fillMaxSize().frostedSource(documentMenuHaze)) {
        if (isMarkdown || isHtml) Row(Modifier.fillMaxWidth().padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            TextButton({ raw = !raw }) { Text(if (raw) (if (isHtml) "网页预览" else "阅读模式") else "查看源码") }
            if (isHtml && !raw) TextButton({ attempt++ }, enabled = html != null) {
                ActionLabel("refresh", "刷新网页", iconSize = 16.dp, fontSize = 12.sp)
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
                            onOpenLink = { onOpenLink(it, target.linkBase) }, lineSpacing = 1.45f,
                            textColor = MaterialTheme.colorScheme.onSurface)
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
                    if (content.truncated) Column(Modifier.padding(top = 12.dp)) {
                        Text("文件较长，已分段加载。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(enabled = !loadingMoreText, onClick = {
                            val cached = file ?: return@TextButton
                            scope.launch {
                                loadingMoreText = true
                                try {
                                    val nextLimit = (previewLimit.toLong() + 192_000).coerceAtMost(Int.MAX_VALUE.toLong() - 1).toInt()
                                    val next = withContext(Dispatchers.IO) { readWorkspacePreviewText(cached, nextLimit) }
                                    previewLimit = nextLimit
                                    text = next
                                } catch (cancelled: CancellationException) { throw cancelled }
                                catch (failure: Exception) { status = "加载失败：${failure.message}" }
                                finally { loadingMoreText = false }
                            }
                        }) { Text(if (loadingMoreText) "正在加载…" else "继续加载正文") }
                    }
                }
            }
            else -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("该格式暂不支持直接阅读，可以保存或使用手机上的兼容应用打开。", fontSize = 13.sp)
                TextButton(onClick = ::openDocument) { ActionLabel("link", "用其他应用打开") }
            }
        }
      }
      Box(Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 10.dp)
          .size(40.dp).clip(CircleShape).border(1.dp, Color.White.copy(alpha = .62f), CircleShape)) {
          FrostedBackdrop(documentMenuHaze, MaterialTheme.colorScheme.surface.copy(alpha = .70f), Modifier.matchParentSize())
          IconButton({ documentMenu = true }, Modifier.fillMaxSize()
              .semantics { contentDescription = "阅读与文件选项" }) {
              LineIcon("more", Modifier.size(19.dp), MaterialTheme.colorScheme.onSurface)
          }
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
    WorkspaceTheme(rememberMarkdownTheme(), LightColors) {
        Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            WorkspaceSideChatBody(vm, threadId, project, Modifier.fillMaxSize(), onOpenLink)
        }
    }
}

@Composable
private fun WorkspaceSideChatBody(vm: MobileViewModel, threadId: String, project: String, modifier: Modifier,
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
            shape = RoundedCornerShape(28.dp), color = Color.White, contentColor = ChatPalette.text,
            border = BorderStroke(1.dp, Color(0xFF606060))) {
            Row(Modifier.padding(6.dp), verticalAlignment = Alignment.Bottom) {
                BasicTextField(chat.draft, { vm.editSideChat(threadId, it) },
                    Modifier.weight(1f).heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                    maxLines = 4, textStyle = LocalTextStyle.current.copy(fontSize = 15.sp, lineHeight = 24.sp, color = ChatPalette.text),
                    cursorBrush = SolidColor(ChatPalette.secondary),
                    decorationBox = { field ->
                        Box { if (chat.draft.isBlank()) Text("问一个问题…", fontSize = 15.sp, lineHeight = 24.sp, color = ChatPalette.muted); field() }
                    })
                FilledIconButton(onClick = { keyboard?.hide(); vm.sendSideChat(threadId) },
                    enabled = vm.connected && pending == null && chat.draft.isNotBlank(),
                    modifier = Modifier.size(44.dp).chatPressFeedback().semantics { contentDescription = "发送侧边问题" },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = ChatPalette.code,
                        contentColor = ChatPalette.secondary, disabledContainerColor = ChatPalette.code,
                        disabledContentColor = ChatPalette.muted)) {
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
        Surface(if (isAssistant) Modifier.fillMaxWidth() else Modifier.widthIn(max = maxWidth * 0.78f),
            shape = RoundedCornerShape(22.dp),
            color = if (isAssistant) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant) {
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
private fun AssistantMessage(line: ChatLine, vm: MobileViewModel, onOpenLink: (String) -> Unit,
    canCopy: Boolean, bodyModifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // MarkdownReader already coalesces network deltas. Keep one authoritative text source
    // instead of replaying a second frame-by-frame animation through an asynchronous renderer.
    val answerText = line.text
    var copied by remember(line.id) { mutableStateOf(false) }
    LaunchedEffect(copied, answerText) {
        if (copied) { delay(1_500); copied = false }
    }
    val base = vm.activeThread?.cwd?.ifBlank { vm.cwd } ?: vm.cwd
    val sources = remember(line.images, answerText, base) {
        extraChatImageSources(answerText, line.images, base)
    }
    Column {
        Column(bodyModifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (line.phase == "commentary") ProgressNarration {
                if (answerText.isNotEmpty()) ChatMarkdown(answerText, vm, base, onOpenLink, excludedImages = sources.toSet(), selectable = canCopy,
                    streaming = line.streaming)
                if (sources.isNotEmpty()) ChatImageGallery(sources, vm, base)
            } else {
                if (answerText.isNotEmpty()) ChatMarkdown(answerText, vm, base, onOpenLink, excludedImages = sources.toSet(), selectable = canCopy,
                    inlinePages = true, pagesReady = !line.streaming,
                    streaming = line.streaming)
                if (sources.isNotEmpty()) ChatImageGallery(sources, vm, base)
            }
        }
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

@Composable
private fun ChatImageGallery(sources: List<String>, vm: MobileViewModel, baseDirectory: String) {
    var selectedIndex by remember(sources) { mutableIntStateOf(-1) }
    val inlinePager = rememberPagerState { sources.size }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (sources.size > 1) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text("图片", fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${inlinePager.currentPage + 1} / ${sources.size}", fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalPager(state = inlinePager, modifier = Modifier.fillMaxWidth(),
            pageSpacing = 8.dp) { page ->
            ChatImageSource(sources[page], vm, baseDirectory, onClick = { selectedIndex = page })
        }
        if (sources.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            sources.forEachIndexed { index, source ->
                key("thumbnail-$index", source) {
                    Box(Modifier.size(width = 58.dp, height = 64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .then(if (inlinePager.currentPage == index)
                            Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                        else Modifier)
                        .clickable { scope.launch { inlinePager.animateScrollToPage(index) } }) {
                        ChatImageSource(source, vm, baseDirectory, compact = true,
                            modifier = Modifier.fillMaxSize().padding(if (inlinePager.currentPage == index) 2.dp else 0.dp))
                    }
                }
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
    val rememberedImage = remember(source) { chatImageMemoryCache.get(source) }
    val imageLoad by produceState<ChatImageLoad?>(rememberedImage, source, retryCount) {
        val cached = chatImageMemoryCache.get(source)
        if (retryCount == 0 && cached?.bitmap != null) {
            value = cached
            return@produceState
        }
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
                ChatImageLoad(bytes = bytes, bitmap = decoded).also { loaded ->
                    if (chatImageMemoryWeight(source, loaded) <= CHAT_IMAGE_MEMORY_LIMIT)
                        chatImageMemoryCache.put(source, loaded)
                }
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
private const val CHAT_IMAGE_MEMORY_LIMIT = 24 * 1024 * 1024
private fun chatImageMemoryWeight(source: String, image: ChatImageLoad): Int =
    (source.length.toLong() * 2 + (image.bytes?.size ?: 0) + (image.bitmap?.allocationByteCount ?: 0))
        .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
private val chatImageMemoryCache = object : android.util.LruCache<String, ChatImageLoad>(CHAT_IMAGE_MEMORY_LIMIT) {
    override fun sizeOf(key: String, value: ChatImageLoad): Int = chatImageMemoryWeight(key, value)
}
private data class WorkspaceImageLoad(val uri: String? = null, val error: String? = null)

internal fun decodeChatBitmap(bytes: ByteArray, maxPixels: Long = MAX_CHAT_IMAGE_DECODE_PIXELS): android.graphics.Bitmap? {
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
    val indexedCache = remember(source, baseDirectory, vm.connected, vm.host, vm.port, vm.username, vm.mediaCacheRevision) {
        val resolved = workspacePreviewTarget(source, baseDirectory)?.source ?: source
        if (galleryPage) vm.cachedWorkspaceMedia(WorkspaceMedia(resolved, false, ""), baseDirectory)
        else vm.cachedChatImage(resolved, baseDirectory)
    }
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
    excludedImages: Set<String> = emptySet(), selectable: Boolean = true, textSize: androidx.compose.ui.unit.TextUnit = 16.sp,
    lineSpacing: Float = 1.65f, textColor: Color = Color.Unspecified, inlinePages: Boolean = false, pagesReady: Boolean = true,
    streaming: Boolean = false) {
    val bounded = remember(markdown) { visualizationPreviewLinks(markdown) }
    val plainImagePaths = remember(bounded, baseDirectory) { plainWorkspaceImagePaths(bounded, baseDirectory) }
    val compacted = remember(bounded, plainImagePaths, baseDirectory) {
        removePlainWorkspaceImagePaths(bounded, plainImagePaths, baseDirectory)
    }
    if (compacted.isNotBlank()) MarkdownMessage(compacted, onOpenLink, selectable, textSize, lineSpacing, textColor,
        vm = vm, baseDirectory = baseDirectory, streaming = streaming)
    // Actual image nodes render in place. Only bare paths remain separate file attachments.
    val attachmentImages = remember(compacted, plainImagePaths, baseDirectory) { extraChatImageSources(compacted, plainImagePaths, baseDirectory) }
    val visibleAttachments = attachmentImages.filterNot { it in excludedImages }
    if (visibleAttachments.isNotEmpty()) {
        key("plain-image-attachments:${visibleAttachments.joinToString()}") {
            ChatImageGallery(visibleAttachments, vm, baseDirectory)
        }
    }
    val htmlPages = remember(bounded, baseDirectory) { workspaceHtmlAttachments(bounded, baseDirectory) }
    htmlPages.forEachIndexed { index, page ->
        key("html-attachment:${page.source}") {
            if (inlinePages && !page.remote && index < 3) {
                InlineChatPagePreview(page, vm, pagesReady, onOpenLink)
            } else {
                Surface(shape = RoundedCornerShape(13.dp), color = MaterialTheme.colorScheme.surface,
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
    }
    val audioPages = remember(compacted, baseDirectory) {
        audioAttachmentPaths(compacted).mapNotNull { workspacePreviewTarget(it, baseDirectory) }
            .filter { it.kind == WorkspacePreviewKind.AUDIO }.distinctBy { it.source }
    }
    audioPages.forEach { audio ->
        key("audio-attachment:${audio.source}") {
            Surface(shape = RoundedCornerShape(13.dp), color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()) {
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
    val cachedVideo = remember(path, baseDirectory, vm.host, vm.port, vm.username, vm.mediaCacheRevision) {
        val resolved = workspacePreviewTarget(path, baseDirectory)?.source ?: path
        vm.cachedWorkspaceMedia(WorkspaceMedia(resolved, true, ""), baseDirectory)
    }
    val videoResult by produceState<Result<File>?>(cachedVideo?.let { Result.success(it) },
        path, baseDirectory, vm.connected, vm.host, vm.port, vm.username, cachedVideo) {
        if (cachedVideo != null) { value = Result.success(cachedVideo); return@produceState }
        value = try {
            Result.success(vm.cacheWorkspaceVideo(path, baseDirectory))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }
    val videoFile = videoResult?.getOrNull()
    var savedVideoRatio by rememberSaveable(path, baseDirectory) { mutableFloatStateOf(16f / 9f) }
    val videoAspectRatio by produceState(savedVideoRatio, videoFile) {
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
            }.getOrDefault(savedVideoRatio)
        }
        savedVideoRatio = value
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

internal fun loadCachedRemoteImage(url: String, cacheDir: File): ByteArray {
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
private fun TimelineOutput(line: ChatLine, vm: MobileViewModel, onOpenLink: (String) -> Unit, firstNumber: Int = 1) {
    when {
        isInlineUserInputRequest(line) -> TimelineRequestOptionsCard(vm, line,
            vm.requests.firstOrNull { requestMatchesChatLine(it, line) })
        line.role == "request" -> {
            val pending = vm.requests.firstOrNull { requestMatchesChatLine(it, line) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(line.stage.ifBlank { "审批请求" }, fontSize = 13.sp, color = ChatPalette.secondary)
                if (line.text.isNotBlank()) Text(line.text, fontSize = 12.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, color = ChatPalette.muted)
                if (pending != null) TextButton({ vm.openPendingRequest(pending.get("id").toString()) }) {
                    Text("处理此审批", fontSize = 12.sp)
                }
            }
        }
        line.role == "thought" || isToolStep(line) -> ToolStepGroup(line, firstNumber)
        line.text.isNotBlank() -> MarkdownMessage(line.text, onOpenLink)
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
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal)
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
                        fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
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
        modifier = Modifier.fillMaxWidth()) {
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
                Text(if (answered) "已回答" else "请选择或填写", fontSize = 14.sp, fontWeight = FontWeight.Medium,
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
                                    else Text((optionIndex + 1).toString(), fontSize = 13.sp, fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(label, fontSize = 14.sp, lineHeight = 20.sp,
                                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Medium)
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
internal fun NativeMarkdownMessage(value: String, onOpenLink: (String) -> Unit, selectable: Boolean = true,
    textSize: androidx.compose.ui.unit.TextUnit = 15.sp, lineSpacing: Float = 1.6f,
    textColor: Color = ChatPalette.text, measurementOnly: Boolean = false, parseCache: MarkdownParseCache? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val textSizePx = with(LocalDensity.current) { textSize.toPx() }
    val color = textColor
    val theme = LocalMarkdownChatTheme.current
    val linkColor = theme?.color("link") ?: ChatPalette.secondary
    val codeBg = theme?.code ?: ChatPalette.code
    val codeFg = theme?.text ?: ChatPalette.text
    val rule = theme?.rule ?: ChatPalette.rule
    val codeSizePx = with(LocalDensity.current) { 13.sp.toPx() }
    val codeHorizontalPaddingPx = with(LocalDensity.current) { 6.dp.toPx() }
    val codeVerticalPaddingPx = with(LocalDensity.current) { 1.dp.toPx() }
    val codeCornerRadiusPx = with(LocalDensity.current) { 5.dp.toPx() }
    val currentOpenLink by rememberUpdatedState(onOpenLink)
    val navigationTarget by rememberUpdatedState(LocalMessageNavigation.current)
    val bodyTypeface = rememberChatBodyTypeface()
    val headingTypeface = rememberChatBodyTypeface(medium = true)
    val markwon = remember(context, codeBg, codeFg, rule, headingTypeface, codeSizePx, codeHorizontalPaddingPx, codeVerticalPaddingPx, codeCornerRadiusPx) {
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
                        .blockQuoteColor(rule.toArgb())
                        .blockQuoteWidth(2)
                        .codeTextColor(codeFg.toArgb())
                        .codeBackgroundColor(android.graphics.Color.TRANSPARENT)
                        .codeBlockTextColor(codeFg.toArgb())
                        .codeBlockBackgroundColor(android.graphics.Color.TRANSPARENT)
                        .codeBlockTextSize(codeSizePx.toInt())
                        .codeBlockMargin(with(context.resources.displayMetrics) { (14 * density).toInt() })
                }
                override fun configureSpansFactory(builder: MarkwonSpansFactory.Builder) {
                    builder.setFactory(org.commonmark.node.FencedCodeBlock::class.java) { configuration, _ ->
                        ChatCodeBlockSpan(configuration.theme(), codeBg.toArgb(), context.resources.displayMetrics.density)
                    }
                    builder.setFactory(org.commonmark.node.IndentedCodeBlock::class.java) { configuration, _ ->
                        ChatCodeBlockSpan(configuration.theme(), codeBg.toArgb(), context.resources.displayMetrics.density)
                    }
                    builder.setFactory(Code::class.java) { _, _ -> RoundedInlineCodeSpan(
                        codeBg.toArgb(), codeFg.toArgb(), codeSizePx,
                        codeHorizontalPaddingPx, codeVerticalPaddingPx, codeCornerRadiusPx)
                    }
                }
            })
            .build()
    }
    val source = remember(value) { visualizationPreviewLinks(value) }
    val document = remember(source, markwon, parseCache) {
        parseCache?.getOrParse(source) { markwon.parse(source) } ?: markwon.parse(source)
    }
    val rendered = remember(document, markwon) { markwon.render(document) }
    AndroidView(
        factory = { viewContext -> TextView(viewContext).apply {
            layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
            includeFontPadding = false
            visibility = if (measurementOnly) android.view.View.INVISIBLE else android.view.View.VISIBLE
            importantForAccessibility = if (measurementOnly) android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                else android.view.View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            letterSpacing = 0f
            setPadding(0, 0, 0, 0)
            typeface = bodyTypeface
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, textSizePx)
            setTextColor(color.toArgb())
            setLineSpacing((textSizePx * lineSpacing - paint.fontSpacing).coerceAtLeast(0f), 1f)
            setTextIsSelectable(selectable)
            isLongClickable = selectable
            movementMethod = LinkMovementMethod.getInstance()
            setLinkTextColor(linkColor.toArgb())
            setOnTouchListener(MessageNavigationTouch { start, width, delta -> navigationTarget?.invoke(start, width, delta) })
        } },
        update = { textView ->
            textView.visibility = if (measurementOnly) android.view.View.INVISIBLE else android.view.View.VISIBLE
            textView.typeface = bodyTypeface
            textView.letterSpacing = 0f
            if (textView.isTextSelectable != selectable) {
                textView.setTextIsSelectable(selectable)
                textView.movementMethod = LinkMovementMethod.getInstance()
            }
            textView.isLongClickable = selectable
            textView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, textSizePx)
            textView.typeface = bodyTypeface
            textView.setLineSpacing((textSizePx * lineSpacing - textView.paint.fontSpacing).coerceAtLeast(0f), 1f)
            textView.setTextColor(color.toArgb())
            textView.setLinkTextColor(linkColor.toArgb())
            // Unrelated chat updates must not reset selection, spans or text layout.
            if (textView.tag !== rendered) {
                markwon.setParsedMarkdown(textView, rendered)
                applyChatListAndWeightSpans(textView, headingTypeface)
                textView.tag = rendered
            }
        }
    )
}

private class RoundedInlineCodeSpan(
    private val backgroundColor: Int,
    private val textColor: Int,
    private val codeTextSize: Float,
    private val horizontalPadding: Float,
    private val verticalPadding: Float,
    private val cornerRadius: Float
) : ReplacementSpan() {

    private fun codePaint(paint: android.graphics.Paint) = android.graphics.Paint(paint).apply {
        typeface = android.graphics.Typeface.MONOSPACE
        textSize = codeTextSize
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
        canvas.drawRoundRect(x, rectTop, x + width + horizontalPadding * 2, rectBottom,
            cornerRadius, cornerRadius, bgPaint)
        canvas.drawText(text, start, end, x + horizontalPadding, y.toFloat(), codePaint)
    }
}


@Composable
private fun TimelineError(line: ChatLine) {
    var expanded by remember(line.id) { mutableStateOf(false) }
    val errorAccent = ChatPalette.failure
    val errorTint = Color.Transparent
    Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.animateContentSize(tween(180))) {
        Surface(onClick = { expanded = !expanded }, color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(13.dp),
            border = null) {
            Row(Modifier.padding(horizontal = 12.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(20.dp).background(errorTint, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center) { Text("!", color = errorAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium) }
                Text(line.stage.ifBlank { "任务出现异常" }, Modifier.weight(1f), fontSize = 12.sp, color = ChatPalette.failure)
                Text(if (expanded) "⌃" else "⌄", fontSize = 13.sp, color = ChatPalette.failure)
            }
        }
        AnimatedVisibility(expanded, enter = fadeIn(tween(140)) + processExpandTransition(LocalReduceMotion.current),
            exit = fadeOut(tween(100)) + processCollapseTransition(LocalReduceMotion.current)) {
            SelectionContainer {
                Text(line.text, Modifier.fillMaxWidth().padding(horizontal = 4.dp), fontSize = 13.sp, lineHeight = 21.sp, color = ChatPalette.failure)
            }
        }
    }
}

@Composable
private fun TimelineErrorGroup(line: ChatLine) {
    val errors = line.processItems
    var expanded by rememberSaveable(line.id) { mutableStateOf(false) }
    val errorAccent = ChatPalette.failure
    val errorTint = Color.Transparent
    Column(
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.animateContentSize(tween(180))
    ) {
        Surface(
            onClick = { expanded = !expanded },
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(13.dp),
            border = null
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp).heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    Modifier.size(20.dp).background(errorTint, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("!", color = errorAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        line.stage.ifBlank { "任务出现异常" },
                        fontSize = 12.sp,
                        color = ChatPalette.failure,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${errors.size} 条错误 · ${if (expanded) "已展开" else "已折叠"}",
                        fontSize = 11.sp,
                        color = ChatPalette.failure
                    )
                }
                Text(if (expanded) "⌃" else "⌄", fontSize = 13.sp, color = ChatPalette.failure)
            }
        }
        AnimatedVisibility(
            expanded,
            enter = fadeIn(tween(140)) + processExpandTransition(LocalReduceMotion.current),
            exit = fadeOut(tween(100)) + processCollapseTransition(LocalReduceMotion.current)
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                errors.forEachIndexed { index, error ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(11.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Box(Modifier.size(16.dp).background(errorTint, RoundedCornerShape(5.dp)),
                                    contentAlignment = Alignment.Center) {
                                    Text("!", color = errorAccent, fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium)
                                }
                                Text("第 ${index + 1} 条", fontSize = 11.sp,
                                    color = ChatPalette.failure)
                            }
                            SelectionContainer {
                                Text(error.text, Modifier.fillMaxWidth(), fontSize = 13.sp, lineHeight = 21.sp,
                                    color = ChatPalette.failure)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReleaseHistoryPage(vm: MobileViewModel, onBack: () -> Unit, install: (java.io.File) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val exportBusy = vm.historyExportBusy
    val exportMessage = vm.historyExportMessage
    val saveApk = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri ->
        val downloaded = vm.historicalDownload
        if (uri != null && downloaded != null) vm.exportHistory(uri, downloaded)
    }
    SettingsDetail(
        onDismissRequest = onBack,
        title = "历史版本与恢复下载",
        text = {
            Column(Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("当前版本 " + BuildConfig.VERSION_NAME)
                Text("通过独立 SSH 下载，不依赖 Codex 连接。", fontSize = 12.sp)
                if ((vm.historyBusy && vm.historyProgress == null) || exportBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                vm.historyProgress?.let { progress ->
                    Text(progress.description, fontSize = 12.sp)
                    if (vm.historyBusy) LinearProgressIndicator(progress = { progress.fraction ?: 0f }, modifier = Modifier.fillMaxWidth())
                }
                if (vm.historyMessage.isNotBlank()) Text(vm.historyMessage, fontSize = 12.sp)
                ErrorText(vm.historyError)
                if (exportMessage.isNotBlank()) Text(exportMessage, fontSize = 12.sp)
                vm.historicalDownload?.let { downloaded ->
                    Text("已下载 " + downloaded.info.versionName, fontWeight = FontWeight.Medium)
                    if (downloaded.info.versionCode < BuildConfig.VERSION_CODE) {
                        Text("这是旧版原包。Android 通常禁止直接覆盖降级，系统可能拒绝安装。卸载会删除本机私钥配置和缓存；请先妥善备份，服务器对话仍会保留。", fontSize = 12.sp)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        confirmButton = { TextButton(vm::refreshHistory, enabled = !vm.historyBusy && !exportBusy) { ActionLabel("refresh", "刷新列表") } }
    )
}

@Composable
internal fun UpdatePage(vm: MobileViewModel, onBack: () -> Unit, install: (java.io.File) -> Unit) {
    SettingsDetail(
        onDismissRequest = onBack,
        title = "应用更新",
        text = {
            Column(Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("当前版本 " + BuildConfig.VERSION_NAME)
                TextButton(vm::openHistory) { ActionLabel("history", "历史版本与恢复下载") }
                if (vm.updateChecking) SmallProgress("正在检查更新")
                else Text(vm.updateMessage)
                vm.updateInfo?.let { info ->
                    if (info.notes.isNotBlank()) SelectionContainer {
                        Text(info.notes, Modifier.fillMaxWidth(), lineHeight = 19.sp)
                    }
                    Text("安装包约 " + (info.sizeBytes / 1024 / 1024) + " MB，支持断点续传。")
                    Text("首次安装需允许此来源安装应用；授权后返回这里，再点「安装更新」。系统会要求你确认安装。")
                }
                vm.updateProgress?.let { progress ->
                    Text(progress.description, fontSize = 12.sp)
                    if (vm.updateBusy && progress.total > 0) LinearProgressIndicator(
                        progress = { progress.fraction ?: 0f }, modifier = Modifier.fillMaxWidth())
                }
                if (vm.updateBusy && vm.updateProgress?.total?.let { it > 0 } != true) SmallProgress("正在准备更新")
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
            else TextButton(onClick = { vm.checkForUpdate(manual = true) }, enabled = !vm.updateChecking) { ActionLabel("refresh", "检查更新") }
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
        title = { Text(if (userInput) "需要你的回答" else "需要你的批准", fontWeight = FontWeight.Medium) },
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
    // Kept as a short offline fallback. Online entry opens the persistent assistant chat directly.
    Column(Modifier.fillMaxSize()) {
      Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(vm::closeManagerPage) { LineIcon("back") }
        Text("玖玖", fontSize = 18.sp, fontWeight = FontWeight.Medium)
      }
      Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(80.dp))
        LineIcon("manager", Modifier.size(42.dp), MaterialTheme.colorScheme.primary)
        Text(if (vm.managerLoading) "正在连接玖玖…" else "暂时无法打开玖玖", fontSize = 16.sp)
        Text("请检查连接和管家配置，恢复后再试。",
            fontSize = 13.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (vm.managerLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        if (vm.managerError.isNotBlank()) Text(vm.managerError, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
        TextButton(vm::openManagerPage) { Text("重试") }
      }
    }
}

@Composable
private fun ManagerRecordsDialog(vm: MobileViewModel, onDismiss: () -> Unit) {
    val overview = vm.managerOverview
    val inbox = overview?.inbox
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth().fillMaxHeight(.89f).padding(horizontal = 12.dp),
            shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("跟进记录", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    IconButton({ vm.refreshManager() }, enabled = vm.connected && !vm.managerLoading) { LineIcon("refresh") }
                    IconButton(onDismiss) { LineIcon("close") }
                }
                if (vm.managerLoading && overview == null) SmallProgress("正在读取记录")
                if (vm.managerError.isNotBlank()) Text(vm.managerError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                if (overview?.available != true) {
                    Text(overview?.message?.ifBlank { "当前连接尚未提供跟进记录。" } ?: "正在读取跟进记录…",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (inbox != null) {
                        item("questions-title") { Text("待你回答 · ${inbox.questionsCount}", fontSize = 15.sp, fontWeight = FontWeight.Medium) }
                        items(inbox.questions, key = { "question:${it.id}" }) { item -> ManagerInboxCard(vm, item, onDismiss) }
                        if (inbox.questionsNextCursor.isNotBlank()) item("questions-more") {
                            TextButton({ vm.refreshManager(loadMore = true, inboxSection = "questions") }, enabled = vm.connected && !vm.managerLoading) { Text("查看更多待回答事项") }
                        }
                        item("notices-title") { Text("通知 · ${inbox.notificationsCount}", fontSize = 15.sp, fontWeight = FontWeight.Medium) }
                        items(inbox.notifications, key = { "notice:${it.id}" }) { item -> ManagerInboxCard(vm, item, onDismiss) }
                        if (inbox.notificationsNextCursor.isNotBlank()) item("notices-more") {
                            TextButton({ vm.refreshManager(loadMore = true, inboxSection = "notifications") }, enabled = vm.connected && !vm.managerLoading) { Text("查看更早通知") }
                        }
                    }
                    item("schedules-title") { Text("定时任务", fontSize = 15.sp, fontWeight = FontWeight.Medium) }
                    if (vm.scheduleError.isNotBlank()) item("schedule-error") { Text(vm.scheduleError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                    if (vm.scheduleError.isBlank() && vm.scheduledTasks.isEmpty()) item("schedule-empty") { Text("还没有定时任务。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(vm.scheduledTasks, key = { "schedule:${it.id}" }) { task ->
                        val title = vm.conversationThreads.firstOrNull { it.id == task.threadId }?.title ?: "会话 ${task.threadId.take(8)}"
                        ManagerScheduledTaskCard(task, title, vm.scheduleBusy, vm::cancelScheduledTask)
                    }
                    item("history-title") { Text("工作记录 · ${overview.recordCount}", fontSize = 15.sp, fontWeight = FontWeight.Medium) }
                    items(overview.entries, key = { "event:${it.id}" }) { event -> ManagerEventCard(vm, event, onDismiss) }
                    if (overview.nextCursor.isNotBlank()) item("history-more") {
                        TextButton({ vm.refreshManager(loadMore = true) }, enabled = vm.connected && !vm.managerLoading) { Text("查看更早记录") }
                    }
                    item("scope-note") { Text("本轮检查结束不代表所有需求都已独立验收。", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}

@Composable
private fun ManagerScheduledTaskCard(task: ScheduledTask, threadTitle: String, busy: Boolean,
    onCancel: (String) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(task.title, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium,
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
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Text("  $count", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.weight(1f))
        TextButton(onToggle) { Text(if (expanded) "收起" else "展开", fontSize = 12.sp) }
    }
}

@Composable
private fun ManagerInboxCard(vm: MobileViewModel, item: ManagerInboxItem, onDismiss: () -> Unit) {
    val question = item.kind == "question"
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (question) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineIcon(if (question || item.kind == "blocked") "info" else "manager", Modifier.size(17.dp), MaterialTheme.colorScheme.primary)
                Text(when (item.kind) {
                    "question" -> "需要你的决定"
                    "watch" -> if (item.status == "completed") "委托检查结果" else "委托未完成"
                    "blocked" -> "跟进受阻记录"
                    "inspection" -> when (item.status) { "completed" -> "独立检查已返回"; "stale" -> "独立检查已过期"; else -> "独立检查未完成" }
                    else -> "本轮跟进检查已结束"
                }, Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                Text(remember(item.created) { java.text.SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(java.util.Date(item.created)) },
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(item.title.ifBlank { "未命名任务" }, fontSize = 14.sp, fontWeight = FontWeight.Medium)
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
                TextButton({ onDismiss(); vm.openManagerTask(item.threadId, item.title) }) { Text("打开任务", fontSize = 12.sp) }
                if (question) TextButton({ onDismiss(); vm.openManagerQuestion(item) }, enabled = vm.connected) { Text("前往回答", fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun ManagerEventCard(vm: MobileViewModel, event: ManagerEvent, onDismiss: () -> Unit) {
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
            Text(event.title.ifBlank { "未命名任务" }, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(event.summary.ifBlank { "等待管家完成判断。" }, fontSize = 13.sp, lineHeight = 21.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
            if (event.outcome.isNotBlank()) Text("后续情况：${event.outcome}", fontSize = 12.sp, lineHeight = 20.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
            if (event.question.isNotBlank()) Text(event.question, fontSize = 13.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.primary)
            AnimatedVisibility(expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (event.followup.isNotBlank()) {
                        Text("跟进要求", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text(event.followup, fontSize = 12.sp, lineHeight = 20.sp)
                    }
                    if (event.inspectionSummary.isNotBlank()) {
                        Text("独立检查", fontSize = 12.sp, fontWeight = FontWeight.Medium)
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
                TextButton({ onDismiss(); vm.openManagerTask(event) }) { Text("打开任务", fontSize = 12.sp) }
                if (event.question.isNotBlank()) TextButton({ onDismiss(); vm.openManagerChat() }, enabled = vm.connected) { Text("前往处理", fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun MonitorFollowupRecord(line: ChatLine, thread: CodexThread, vm: MobileViewModel, active: Boolean, onOpenLink: (String) -> Unit) {
    var expanded by rememberSaveable(line.id) { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(15.dp),
        border = null) {
        Column(Modifier.fillMaxWidth()) {
            Surface(onClick = { expanded = !expanded }, color = Color.Transparent) {
                Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LineIcon("manager", Modifier.size(23.dp), MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("管家跟进", fontSize = 13.sp, fontWeight = FontWeight.Medium)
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
                                Text("跟进要求", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                ChatMarkdown(monitorFollowupText(item.text), vm, thread.cwd, onOpenLink)
                            }
                            "thought", "tool" -> TimelineOutput(item, vm, onOpenLink)
                            else -> AssistantMessage(item, vm, onOpenLink, canCopy = !active && item.phase != "commentary")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsEntry() {
    val openSettings = LocalOpenSettings.current
    TextButton(onClick = openSettings) { Text("设置") }
}
