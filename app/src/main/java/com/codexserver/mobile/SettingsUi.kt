package com.codexserver.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat


private val LocalSettingsWindow = staticCompositionLocalOf { false }
internal val LocalOpenSettings = staticCompositionLocalOf<() -> Unit> { {} }
private val SettingsHeaderHeight = 56.dp
private val SettingsHeaderFadeHeight = 40.dp

@Composable
internal fun SettingsWindow(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    WorkspaceTheme {
        val background = MaterialTheme.colorScheme.background
        val dark = LocalMarkdownChatTheme.current?.dark == true
        Dialog(onDismissRequest = onDismiss, properties = DialogProperties(
            // Compose 1.7's non-default-width path measures against screenHeightDp,
            // which excludes system bars on Android 14. Let WindowManager size this
            // window instead, so the status area cannot expose the activity behind it.
            usePlatformDefaultWidth = true, decorFitsSystemWindows = false)) {
            val dialogView = LocalView.current.parent as android.view.View
            val window = (dialogView as DialogWindowProvider).window
            SideEffect {
                // Settings has its own window. Paint beneath its system bars instead of
                // exposing the dimmed activity behind a floating dialog's status area.
                window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(background.toArgb()))
                window.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                window.setElevation(0f)
                dialogView.elevation = 0f
                // Floating dialog themes can otherwise keep fitting their window
                // frame below the status bar even with decorFitsSystemWindows=false.
                // Compose's safeDrawingPadding below handles these insets once.
                window.attributes = window.attributes.apply {
                    if (android.os.Build.VERSION.SDK_INT >= 30) setFitInsetsTypes(0)
                    if (android.os.Build.VERSION.SDK_INT >= 28) {
                        layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                    android.view.WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
                    android.view.WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS or
                    android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    window.isStatusBarContrastEnforced = false
                    window.isNavigationBarContrastEnforced = false
                }
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            CompositionLocalProvider(LocalSettingsWindow provides true) { content() }
        }
    }
}

/** One page inside the settings window; detail routes never allocate another window. */
@Composable
internal fun SettingsFrame(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    SettingsFrame(onDismiss, "设置", content)
}

@Composable
internal fun SettingsFrame(onDismiss: () -> Unit, title: String, content: @Composable ColumnScope.() -> Unit) {
    if (!LocalSettingsWindow.current) {
        SettingsWindow(onDismiss) { SettingsFrame(onDismiss, title, content) }
        return
    }
    val background = MaterialTheme.colorScheme.background
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(background).safeDrawingPadding().imePadding()) {
        val scroll = rememberScrollState()
        val headerHazeState = rememberFrostedBackdropState()
        val hardwareAccelerated = LocalView.current.isHardwareAccelerated
        var titleHeightPx by remember { mutableIntStateOf(0) }
        // The scroll source and header effect are siblings, so recording the
        // content never recursively draws the effect that consumes it.
        Column(Modifier.fillMaxSize().frostedSource(headerHazeState).verticalScroll(scroll)
            .padding(start = 12.dp, end = 12.dp, top = 68.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
        Box(Modifier.fillMaxWidth().height(SettingsHeaderHeight + SettingsHeaderFadeHeight)) {
            Box(Modifier.matchParentSize()
                // Mask only the decoration, never the window, title or back button.
                .then(if (hardwareAccelerated) Modifier.graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                } else Modifier)
                .drawWithCache {
                    // Match the chat header: keep the title frosted, then fade
                    // from its measured lower edge into the scrolling content.
                    val fadeStart = ((SettingsHeaderHeight.toPx() + titleHeightPx) / 2f)
                        .coerceIn(0f, size.height - 1f)
                    val stops = arrayOf(0f to 1f, .2f to .9f, .4f to .65f,
                        .6f to .35f, .8f to .1f, 1f to 0f)
                    val surface = Brush.verticalGradient(
                        *stops.map { (position, alpha) ->
                            position to background.copy(alpha = alpha)
                        }.toTypedArray(), startY = fadeStart, endY = size.height)
                    val mask = Brush.verticalGradient(
                        *stops.map { (position, alpha) ->
                            position to Color.White.copy(alpha = alpha)
                        }.toTypedArray(), startY = fadeStart, endY = size.height)
                    val fallback = Brush.verticalGradient(
                        *stops.map { (position, alpha) ->
                            position to background.copy(alpha = .90f * alpha)
                        }.toTypedArray(), startY = fadeStart, endY = size.height)
                    onDrawWithContent {
                        if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                            drawContent()
                            drawRect(surface)
                            // Mask only the isolated GPU layer.
                            drawRect(mask, blendMode = BlendMode.DstIn)
                        } else {
                            // Software canvases cannot isolate DstIn; keep the opaque
                            // page underneath and blend the fallback over it.
                            drawRect(fallback)
                        }
                    }
                }) {
                FrostedBackdrop(headerHazeState, background, Modifier.matchParentSize())
            }
            Box(Modifier.fillMaxWidth().height(SettingsHeaderHeight).padding(horizontal = 10.dp, vertical = 3.dp)) {
                Text(title, Modifier.align(Alignment.Center).padding(horizontal = 48.dp).onSizeChanged { titleHeightPx = it.height },
                    fontFamily = rememberChatBodyFamily(), fontSize = 19.sp, fontWeight = FontWeight.Normal,
                    color = colors.onBackground, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                IconButton(onClick = onDismiss, Modifier.align(Alignment.CenterStart).size(50.dp)
                    .background(colors.surface.copy(alpha = .75f), CircleShape)
                    .chatPressFeedback().semantics { contentDescription = "返回" }) {
                    LineIcon("back", Modifier.size(20.dp), colors.onSurfaceVariant)
                }
        }
    }
    }
}

@Composable
internal fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    SettingsCard(PaddingValues(16.dp), 12.dp, content)
}

@Composable
internal fun SettingsCard(contentPadding: PaddingValues,
    spacing: androidx.compose.ui.unit.Dp, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp, shadowElevation = 0.dp) {
        Column(Modifier.padding(contentPadding), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsDetail(onDismissRequest: () -> Unit, title: String,
    text: @Composable () -> Unit, confirmButton: @Composable () -> Unit = {}, dismissButton: (@Composable () -> Unit)? = null) {
    SettingsFrame(onDismissRequest, title) {
        SettingsCard {
            ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Normal,
                lineHeight = 23.sp, color = MaterialTheme.colorScheme.onSurface)) { text() }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
    }
}

@Composable
internal fun settingsFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.background,
    unfocusedContainerColor = MaterialTheme.colorScheme.background,
    focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    cursorColor = MaterialTheme.colorScheme.onSurfaceVariant)
