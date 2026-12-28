package com.codexserver.mobile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val StepEase = CubicBezierEasing(.2f, .8f, .2f, 1f)

@Composable
internal fun ToolStepGroup(line: ChatLine, firstNumber: Int = 1) {
    val tools = remember(line) { line.processItems.ifEmpty { listOf(line) }.filter(::isToolStep) }
    if (tools.isEmpty()) return
    val summary = remember(tools) { toolGroupSummary(tools) }
    var expanded by rememberSaveable(line.id) { mutableStateOf(false) }
    var failedOnly by rememberSaveable(line.id) { mutableStateOf(false) }
    // Save only the selected step identifiers, not tool content.
    var expandedSteps by rememberSaveable(line.id) { mutableStateOf(arrayListOf<String>()) }
    val effectiveFailedOnly = failedOnly && summary.failed > 0
    val reduced = LocalReduceMotion.current
    val stateColor = when {
        summary.running > 0 || summary.pending > 0 -> ChatPalette.text
        summary.failed > 0 -> ChatPalette.failure
        else -> ChatPalette.secondary
    }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(start = 10.dp),
        color = ChatPalette.code,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(.65.dp, ChatPalette.rule.copy(alpha = .65f)),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)) {
            Column(Modifier.fillMaxWidth().clickable {
                expanded = !expanded
                if (!expanded) failedOnly = false
            }.chatPressFeedback(.985f).padding(vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        summary.running > 0 -> CircularProgressIndicator(
                            Modifier.size(14.dp).semantics { contentDescription = "步骤正在进行" },
                            color = stateColor, strokeWidth = 1.7.dp)
                        summary.pending > 0 -> ProcessStatusIcon(line.id, "pending", 14.dp)
                        summary.failed > 0 -> ProcessStatusIcon(line.id, "failed", 14.dp)
                        summary.interrupted > 0 || summary.declined > 0 || summary.unknown > 0 ->
                            ProcessStatusIcon(line.id, "interrupted", 14.dp)
                        else -> ProcessStatusIcon(line.id, "completed", 14.dp)
                    }
                    Text("执行过程", Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        color = ChatPalette.text)
                    Text(summary.state, fontSize = 11.5.sp, color = stateColor)
                    LineIcon(if (expanded) "chevron-up" else "chevron-down", Modifier.size(15.dp)
                        .semantics { contentDescription = if (expanded) "折叠工具步骤" else "展开工具步骤" },
                        ChatPalette.secondary)
                }
                summary.activeTitle?.let { title ->
                    Text(title, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium,
                        color = ChatPalette.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text("已记录 ${summary.total} 项 · 已结束 ${summary.finished} 项", fontSize = 11.5.sp,
                    color = ChatPalette.secondary)
            }
            // Failure/waiting counts remain visible even when the group is collapsed.
            // Use an explicit filter label and an always-visible way back to all steps.
            if (summary.running + summary.pending + summary.failed + summary.interrupted + summary.declined + summary.unknown > 0) {
                val descriptions = buildList {
                    if (summary.running > 0) add("${summary.running} 执行中")
                    if (summary.pending > 0) add("${summary.pending} 等待")
                    if (summary.interrupted > 0) add("${summary.interrupted} 中断")
                    if (summary.declined > 0) add("${summary.declined} 拒绝")
                    if (summary.unknown > 0) add("${summary.unknown} 待同步")
                }
                if (descriptions.isNotEmpty()) Text(descriptions.joinToString(" · "),
                    fontSize = 11.sp, color = ChatPalette.secondary, modifier = Modifier.padding(bottom = 5.dp))
                if (summary.failed > 0) {
                    TextButton(onClick = {
                        failedOnly = !effectiveFailedOnly
                        expanded = true
                    }, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)) {
                        Text(if (effectiveFailedOnly) "查看全部 ${summary.total} 项" else "查看失败 ${summary.failed} 项",
                            fontSize = 12.sp, color = ChatPalette.failure)
                    }
                }
            }
            AnimatedVisibility(expanded,
                enter = if (reduced) fadeIn(tween(80)) else expandVertically(tween(260, easing = StepEase)) + fadeIn(tween(180)),
                exit = if (reduced) fadeOut(tween(80)) else shrinkVertically(tween(260, easing = StepEase)) + fadeOut(tween(180))) {
                Column(Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 2.dp)) {
                    tools.forEachIndexed { index, item ->
                        if (!effectiveFailedOnly || toolStepStatus(item) == "failed") key(item.id) {
                            ToolStepRow(item, firstNumber + index, item.id in expandedSteps) {
                                expandedSteps = ArrayList(if (item.id in expandedSteps)
                                    expandedSteps.filterNot { it == item.id } else expandedSteps + item.id)
                            }
                        }
                    }
                }
            }
        }
    }
}

internal val LocalProgressNarration = staticCompositionLocalOf { false }

/** Ordinary AI narration: never a numbered or collapsible tool step. */
@Composable
internal fun ProgressNarration(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(start = 10.dp, top = 2.dp, bottom = 2.dp)) {
        Canvas(Modifier.matchParentSize()) {
            val x = 5.dp.toPx()
            drawLine(ChatPalette.rule.copy(alpha = .65f), Offset(x, 11.dp.toPx()),
                Offset(x, size.height), strokeWidth = .65.dp.toPx())
            drawCircle(androidx.compose.ui.graphics.Color(0xFFE9EFE5), radius = 4.5.dp.toPx(), center = Offset(x, 5.dp.toPx()))
        }
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("进度说明", fontSize = 11.5.sp, lineHeight = 17.sp,
                fontWeight = FontWeight.Medium, color = androidx.compose.ui.graphics.Color(0xFF668064))
            CompositionLocalProvider(LocalProgressNarration provides true) { content() }
        }
    }
}

@Composable
private fun ToolStepRow(item: ChatLine, number: Int, expanded: Boolean, toggle: () -> Unit) {
    val status = toolStepStatus(item)
    val failed = status == "failed"
    val reduced = LocalReduceMotion.current
    val exit = toolStepExitCode(item)
    val turn by animateFloatAsState(if (expanded) 90f else 0f,
        tween(if (reduced) 80 else 260, easing = StepEase), label = "step-chevron")
    val label = if (item.toolType == "commandExecution") commandExecutionCategory(unwrapToolShell(item.stage))
        else if (item.toolType == "fileChange") "文件变更" else toolStepTitle(item)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 38.dp).clickable(onClick = toggle).chatPressFeedback(.985f)
            .padding(vertical = 5.dp, horizontal = 1.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            ProcessStatusIcon(item.id, if (status in setOf("inProgress", "pending", "completed", "failed", "interrupted", "declined")) status else "interrupted", 14.dp)
            Text(number.toString().padStart(2, '0'), fontFamily = FontFamily.Monospace,
                fontSize = 11.sp, color = if (failed) ChatPalette.failure else ChatPalette.secondary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp,
                    color = if (failed) ChatPalette.failure else ChatPalette.text,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(toolStepStateLabel(status) + if (exit != null && failed) " · 退出码 $exit" else "",
                    fontSize = 11.sp, color = if (failed) ChatPalette.failure else ChatPalette.secondary)
            }
            LineIcon("chevron", Modifier.padding(end = 5.dp).size(15.dp).graphicsLayer { rotationZ = turn }, ChatPalette.secondary)
        }
        AnimatedVisibility(expanded,
            enter = if (reduced) fadeIn(tween(80)) else expandVertically(tween(260, easing = StepEase)) + fadeIn(tween(180)),
            exit = if (reduced) fadeOut(tween(80)) else shrinkVertically(tween(260, easing = StepEase)) + fadeOut(tween(180))) {
            Box(Modifier.fillMaxWidth().padding(start = 18.dp, top = 2.dp, bottom = 6.dp)) { ToolOutputPanel(item) }
        }
    }
}

@Composable
private fun ToolOutputPanel(item: ChatLine) {
    val output = remember(item.text, item.stage, item.status) { toolStepOutput(item).ifBlank { executionRecordEmptyHint(item) } }
    val command = item.stage.takeIf { item.toolType == "commandExecution" && it != "命令执行" }?.let(::unwrapToolShell)
    val copyText = remember(command, output) { listOfNotNull(command?.let { "$ $it" }, output).joinToString("\n\n") }
    val displayText = remember(command, output) {
        if (command != null) "$ $command\n\n输出\n$output" else output
    }
    var fullScreen by rememberSaveable(item.id) { mutableStateOf(false) }
    var outputHeight by rememberSaveable(item.id) { mutableFloatStateOf(220f) }
    val density = LocalDensity.current
    Surface(shape = RoundedCornerShape(11.dp), color = ChatPalette.code, border = BorderStroke(.65.dp, ChatPalette.rule.copy(alpha = .65f)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (command != null) "命令与输出" else "工具输出", Modifier.weight(1f), fontSize = 11.sp, color = ChatPalette.muted)
                OutputActions(copyText) { fullScreen = true }
            }
            Text("完整内容 · 可上下、左右滚动", fontSize = 10.sp, color = ChatPalette.muted)
            // Keep the complete output in the expanded step. The viewport is bounded so a
            // large log does not push the conversation away, and the handle gives the user
            // control over how much of it is visible without hiding any lines.
            OutputViewport(displayText, toolStepStatus(item) == "failed", maxHeight = outputHeight)
            Box(
                Modifier.fillMaxWidth().height(32.dp)
                    .semantics { contentDescription = "上下拖动调整内容区域高度" }
                    .pointerInput(density) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val delta = dragAmount.y / density.density
                            outputHeight = (outputHeight + delta).coerceIn(140f, 560f)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.width(44.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(ChatPalette.secondary.copy(alpha = .45f)))
            }
        }
    }
    if (fullScreen) Dialog(onDismissRequest = { fullScreen = false },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = ChatPalette.page) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("工具输出", Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    OutputActions(copyText)
                    TextButton({ fullScreen = false }) { Text("关闭") }
                }
                SelectionContainer(Modifier.weight(1f)) {
                    OutputViewport(displayText, toolStepStatus(item) == "failed", fill = true)
                }
            }
        }
    }
}

@Composable
private fun OutputActions(output: String, openFullScreen: (() -> Unit)? = null) {
    val context = LocalContext.current
    var copied by remember(output) { mutableStateOf(false) }
    IconButton(onClick = {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText("工具输出", output))
        copied = true
    }, modifier = Modifier.size(30.dp).semantics { contentDescription = if (copied) "已复制完整输出" else "复制完整输出" }) {
        LineIcon(if (copied) "check" else "copy", Modifier.size(15.dp), ChatPalette.secondary)
    }
    if (openFullScreen != null) IconButton(onClick = openFullScreen,
        modifier = Modifier.size(30.dp).semantics { contentDescription = "全屏查看输出" }) {
        // Existing expand icon, without a font glyph dependency.
        Canvas(Modifier.size(15.dp)) {
            val s = size.width; val paint = ChatPalette.secondary; val stroke = 1.3.dp.toPx()
            drawLine(paint, Offset(0f, s * .35f), Offset.Zero, stroke)
            drawLine(paint, Offset.Zero, Offset(s * .35f, 0f), stroke)
            drawLine(paint, Offset(s, s * .65f), Offset(s, s), stroke)
            drawLine(paint, Offset(s, s), Offset(s * .65f, s), stroke)
        }
    }
}

@Composable
private fun OutputViewport(output: String, failed: Boolean, fill: Boolean = false, maxHeight: Float = 220f) {
    val lines = remember(output) { toolOutputDisplayLines(output) }
    val horizontal = rememberScrollState()
    val vertical = rememberLazyListState()
    val density = LocalDensity.current
    val fontSizePx = with(density) { 12.sp.toPx() }
    // Fix the width using every line, including offscreen lines. Measuring only visible lazy
    // rows makes the horizontal range shrink and can hide the ends of longer lines below.
    val textWidth = remember(lines, fontSizePx) {
        val paint = android.text.TextPaint().apply {
            typeface = android.graphics.Typeface.MONOSPACE
            textSize = fontSizePx
        }
        lines.maxOfOrNull { android.text.Layout.getDesiredWidth(it, paint) } ?: 0f
    }
    val verticalMetrics by remember {
        derivedStateOf {
            val layout = vertical.layoutInfo
            val rowHeight = layout.visibleItemsInfo.firstOrNull()?.size?.toFloat() ?: 1f
            val viewport = (layout.viewportEndOffset - layout.viewportStartOffset).toFloat()
            val total = rowHeight * layout.totalItemsCount
            val range = (total - viewport).coerceAtLeast(0f)
            OutputScrollMetrics(
                offset = (vertical.firstVisibleItemIndex * rowHeight + vertical.firstVisibleItemScrollOffset).coerceIn(0f, range),
                range = range,
                visibleFraction = if (total > 0f) (viewport / total).coerceIn(0f, 1f) else 1f
            )
        }
    }
    val viewportModifier = if (fill) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(maxHeight.dp)
    BoxWithConstraints(viewportModifier) {
        val contentWidth = maxOf(maxWidth - 18.dp, with(density) { textWidth.toDp() } + 2.dp)
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Box(Modifier.fillMaxWidth().padding(end = 18.dp).horizontalScroll(horizontal)) {
                    LazyColumn(
                        Modifier.width(contentWidth).then(if (fill) Modifier.fillMaxHeight() else Modifier.heightIn(max = maxHeight.dp)),
                        state = vertical
                    ) {
                        itemsIndexed(lines) { _, text ->
                            Text(text.ifEmpty { " " },
                                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Normal, fontSize = 12.sp,
                                letterSpacing = 0.sp, lineHeight = 19.8.sp,
                                color = if (failed) ChatPalette.failure else ChatPalette.muted,
                                maxLines = 1, softWrap = false)
                        }
                    }
                }
                if (verticalMetrics.range > 0f) Box(Modifier.matchParentSize()) {
                    OutputScrollRail(
                        Modifier.align(Alignment.CenterEnd).width(18.dp).fillMaxHeight(),
                        vertical = true,
                        fraction = verticalMetrics.offset / verticalMetrics.range,
                        visibleFraction = verticalMetrics.visibleFraction
                    ) { delta -> vertical.dispatchRawDelta(delta * verticalMetrics.range) }
                }
            }
            if (horizontal.maxValue > 0) OutputScrollRail(
                Modifier.fillMaxWidth().padding(end = 18.dp).height(18.dp),
                vertical = false,
                fraction = horizontal.value.toFloat() / horizontal.maxValue,
                visibleFraction = horizontal.viewportSize.toFloat() / (horizontal.viewportSize.toFloat() + horizontal.maxValue)
            ) { delta -> horizontal.dispatchRawDelta(delta * horizontal.maxValue) }
        }
    }
}

private data class OutputScrollMetrics(val offset: Float, val range: Float, val visibleFraction: Float)

/** A persistent scroll thumb also acts as a drag target, without intercepting text gestures. */
@Composable
private fun OutputScrollRail(
    modifier: Modifier,
    vertical: Boolean,
    fraction: Float,
    visibleFraction: Float,
    onDragFraction: (Float) -> Unit
) {
    val currentVisibleFraction by rememberUpdatedState(visibleFraction)
    val currentOnDrag by rememberUpdatedState(onDragFraction)
    Canvas(modifier.semantics { contentDescription = if (vertical) "拖动上下滚动完整内容" else "拖动左右滚动完整内容" }
        .pointerInput(vertical) {
            detectDragGestures { change, amount ->
                change.consume()
                val length = ((if (vertical) size.height else size.width).toFloat() - 6.dp.toPx()).coerceAtLeast(0f)
                val thumb = maxOf(24.dp.toPx(), length * currentVisibleFraction).coerceAtMost(length)
                val travel = length - thumb
                if (travel > 0f) currentOnDrag((if (vertical) amount.y else amount.x) / travel)
            }
        }) {
        val inset = 3.dp.toPx()
        val length = ((if (vertical) size.height else size.width) - 2 * inset).coerceAtLeast(0f)
        val thumb = maxOf(24.dp.toPx(), length * visibleFraction).coerceAtMost(length)
        val start = inset + fraction.coerceIn(0f, 1f) * (length - thumb)
        val thickness = 4.dp.toPx()
        val cross = ((if (vertical) size.width else size.height) - thickness) / 2
        drawRoundRect(ChatPalette.rule.copy(alpha = .4f),
            topLeft = if (vertical) Offset(cross, inset) else Offset(inset, cross),
            size = if (vertical) Size(thickness, length) else Size(length, thickness),
            cornerRadius = CornerRadius(thickness / 2))
        drawRoundRect(ChatPalette.secondary.copy(alpha = .6f),
            topLeft = if (vertical) Offset(cross, start) else Offset(start, cross),
            size = if (vertical) Size(thickness, thumb) else Size(thumb, thickness),
            cornerRadius = CornerRadius(thickness / 2))
    }
}
