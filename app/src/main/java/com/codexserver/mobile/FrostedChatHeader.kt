package com.codexserver.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val ChatHeaderFadeHeight = 40.dp

/** Place beside the scrolling haze source, never inside it. */
@Composable
internal fun FrostedChatHeader(
    state: FrostedBackdropState,
    title: String,
    project: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    pendingApprovalCount: Int = 0,
    onOpenApprovals: () -> Unit = {},
    actions: @Composable () -> Unit
) {
    val background = ChatPalette.page
    val foreground = MaterialTheme.colorScheme.onBackground
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val hardwareAccelerated = LocalView.current.isHardwareAccelerated
    var headerTopPx by remember { mutableFloatStateOf(0f) }
    var titleBottomPx by remember { mutableFloatStateOf(Float.NaN) }
    Box(modifier.fillMaxWidth().onGloballyPositioned {
        headerTopPx = it.positionInRoot().y
    }) {
        Box(Modifier.matchParentSize()
            .then(if (hardwareAccelerated) Modifier.graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            } else Modifier)
            .drawWithCache {
                // Anchor the transition to the actual title, including font scaling/insets.
                // The project subtitle participates in the fade instead of sitting on a solid slab.
                val fadeStart = (if (titleBottomPx.isFinite()) titleBottomPx - headerTopPx
                    else size.height - ChatHeaderFadeHeight.toPx()).coerceIn(0f, size.height - 1f)
                val stops = arrayOf(0f to 1f, .2f to .9f, .4f to .65f,
                    .6f to .35f, .8f to .1f, 1f to 0f)
                val surface = Brush.verticalGradient(
                    *stops.map { (position, alpha) -> position to background.copy(alpha = alpha) }.toTypedArray(),
                    startY = fadeStart, endY = size.height)
                val mask = Brush.verticalGradient(
                    *stops.map { (position, alpha) -> position to Color.White.copy(alpha = alpha) }.toTypedArray(),
                    startY = fadeStart, endY = size.height)
                val fallback = Brush.verticalGradient(
                    *stops.map { (position, alpha) -> position to background.copy(alpha = .90f * alpha) }.toTypedArray(),
                    startY = fadeStart, endY = size.height)
                onDrawWithContent {
                    if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                        drawContent()
                        drawRect(surface)
                        // Mask only the isolated decoration layer on the GPU.
                        drawRect(mask, blendMode = BlendMode.DstIn)
                    } else {
                        // Bitmap screenshots and software rendering do not isolate this
                        // layer. DstIn here would erase the page below the header too.
                        drawRect(fallback)
                    }
                }
            }) {
            FrostedBackdrop(state, background, Modifier.matchParentSize())
        }
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))) {
            Box(Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
                Column(Modifier.align(Alignment.Center).fillMaxWidth()
                    .padding(horizontal = 64.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, modifier = Modifier.onGloballyPositioned {
                        titleBottomPx = it.positionInRoot().y + it.size.height
                    }, fontFamily = rememberChatTitleFamily(), fontWeight = FontWeight.Normal,
                        fontSize = 18.sp, lineHeight = 24.sp, color = foreground,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(project, fontSize = 12.sp, lineHeight = 16.sp, color = ChatPalette.muted,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.align(Alignment.CenterStart).padding(start = 10.dp).size(44.dp),
                    contentAlignment = Alignment.Center) {
                    IconButton(onClick = onBack, modifier = Modifier.size(44.dp).chatPressFeedback()) {
                        Icon(painterResource(R.drawable.ic_material_arrow_back), contentDescription = "返回对话列表",
                            modifier = Modifier.size(20.dp), tint = secondary)
                    }
                }
                // Only the decorative circle is clipped; the action and badge are siblings.
                Box(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp).size(44.dp),
                    contentAlignment = Alignment.Center) {
                    actions()
                }
            }
            if (pendingApprovalCount > 0) {
                TextButton(onClick = onOpenApprovals,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).heightIn(min = 40.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("待处理问答与审批 · $pendingApprovalCount 项", Modifier.weight(1f),
                            color = secondary, fontSize = 12.sp, lineHeight = 18.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("›", color = secondary, fontSize = 18.sp)
                    }
                }
            }
            Spacer(Modifier.height(ChatHeaderFadeHeight))
        }
    }
}

/** Keep the count inside the hit area instead of BadgedBox's outward badge anchor. */
@Composable
internal fun PendingRequestMenuButton(requestCount: Int, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.size(44.dp)) {
        IconButton(onClick = onClick, modifier = Modifier.matchParentSize().chatPressFeedback().semantics {
            contentDescription = "更多选项"
            if (requestCount > 0) stateDescription = "$requestCount 项待处理问答与审批"
        }, content = content)
        if (requestCount > 0) {
            Badge(modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp).widthIn(max = 36.dp),
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError) {
                Text(if (requestCount > 99) "99+" else requestCount.toString(),
                    fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, softWrap = false,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
