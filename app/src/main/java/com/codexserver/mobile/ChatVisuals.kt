package com.codexserver.mobile

import android.animation.ValueAnimator
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.style.LeadingMarginSpan
import android.text.style.MetricAffectingSpan
import android.text.style.StyleSpan
import android.widget.TextView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val Ease = CubicBezierEasing(.2f, .8f, .2f, 1f)

@Composable
internal fun rememberChatReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var reduced by remember(resolver) { mutableStateOf(!ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { reduced = !ValueAnimator.areAnimatorsEnabled() }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}

@Composable
internal fun ChatEntrance(animate: Boolean, content: @Composable () -> Unit) {
    val reduced = LocalReduceMotion.current
    val offset = with(LocalDensity.current) { 8.dp.roundToPx() }
    val state = remember { MutableTransitionState(!animate).apply { targetState = true } }
    AnimatedVisibility(state,
        enter = if (reduced) fadeIn(tween(80)) else fadeIn(tween(300, easing = Ease)) +
            slideInVertically(tween(300, easing = Ease)) { offset }) { content() }
}

internal fun chatShakeSpec() = keyframes<Float> {
    durationMillis = 380
    0f at 0
    -4f at 60
    4f at 140
    -3f at 220
    2f at 300
    0f at 380
}

@Composable
internal fun ProcessStatusIcon(id: String, status: String, size: Dp) {
    val running = status == "inProgress" || status == "pending"
    val reduced = LocalReduceMotion.current
    val pop = remember(id) { Animatable(if (running || reduced) 1f else .3f) }
    LaunchedEffect(id, status, reduced) {
        if (running || reduced) pop.snapTo(1f)
        else {
            pop.snapTo(.3f)
            pop.animateTo(1f, tween(320, easing = CubicBezierEasing(.3f, 1.6f, .5f, 1f)))
        }
    }
    val breath = runningBreath(running, reduced)
    val tint = if (status == "failed") ChatPalette.failure else ChatPalette.muted
    Box(Modifier.size(size).graphicsLayer {
        scaleX = if (running) 1f else pop.value
        scaleY = if (running) 1f else pop.value
        alpha = if (running) breath else if (reduced) 1f else ((pop.value - .3f) / .7f).coerceIn(0f, 1f)
    }) {
        if (running) Canvas(Modifier.size(size)) {
            drawCircle(tint, radius = 2.dp.toPx())
        } else LineStatus(status, tint, size)
    }
}

@Composable
private fun LineStatus(status: String, tint: androidx.compose.ui.graphics.Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = 1.5.dp.toPx()
        when (status) {
            "failed" -> {
                drawLine(tint, Offset(w*.25f, h*.25f), Offset(w*.75f, h*.75f), stroke, StrokeCap.Round)
                drawLine(tint, Offset(w*.75f, h*.25f), Offset(w*.25f, h*.75f), stroke, StrokeCap.Round)
            }
            "interrupted", "declined" -> drawLine(tint, Offset(w*.25f, h*.5f), Offset(w*.75f, h*.5f), stroke, StrokeCap.Round)
            else -> {
                drawLine(tint, Offset(w*.15f, h*.5f), Offset(w*.4f, h*.75f), stroke, StrokeCap.Round)
                drawLine(tint, Offset(w*.4f, h*.75f), Offset(w*.85f, h*.25f), stroke, StrokeCap.Round)
            }
        }
    }
}

/** Preserve links, images, ordered lists and selection while replacing presentation spans. */
internal fun applyChatListAndWeightSpans(view: TextView, mediumTypeface: android.graphics.Typeface) {
    val source = view.text as? android.text.Spanned ?: return
    val text = SpannableStringBuilder(source)
    val density = view.resources.displayMetrics.density
    for (span in source.getSpans(0, source.length, Any::class.java)) {
        val replacement: Any? = when {
            span is LeadingMarginSpan && span.javaClass.simpleName == "BulletListItemSpan" ->
                ChatBulletSpan(span.getLeadingMargin(true), span.getLeadingMargin(false), density)
            span.javaClass.simpleName == "StrongEmphasisSpan" ||
                (span is StyleSpan && span.style == android.graphics.Typeface.BOLD) -> ChatMediumSpan(mediumTypeface)
            else -> null
        }
        if (replacement != null) {
            val start = source.getSpanStart(span)
            val end = source.getSpanEnd(span)
            val flags = source.getSpanFlags(span)
            text.removeSpan(span)
            text.setSpan(replacement, start, end, flags)
        }
    }
    view.text = text
}

private class ChatMediumSpan(private val mediumTypeface: android.graphics.Typeface) : MetricAffectingSpan() {
    private fun apply(paint: android.text.TextPaint) {
        paint.isFakeBoldText = false
        paint.typeface = if (paint.typeface?.isItalic == true)
            android.graphics.Typeface.create(mediumTypeface, android.graphics.Typeface.ITALIC) else mediumTypeface
    }
    override fun updateMeasureState(paint: android.text.TextPaint) = apply(paint)
    override fun updateDrawState(paint: android.text.TextPaint) = apply(paint)
}

private class ChatBulletSpan(private val first: Int, private val rest: Int, private val density: Float) : LeadingMarginSpan {
    override fun getLeadingMargin(firstLine: Boolean): Int = if (firstLine) first else rest
    override fun drawLeadingMargin(canvas: android.graphics.Canvas, paint: android.graphics.Paint, x: Int, dir: Int,
        top: Int, baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, firstLine: Boolean, layout: android.text.Layout) {
        val spans = text as? android.text.Spanned ?: return
        if (!firstLine || start != spans.getSpanStart(this)) return
        val bulletPaint = android.graphics.Paint(paint).apply { color = 0xFF8B8272.toInt(); style = android.graphics.Paint.Style.FILL }
        val centerY = baseline + (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f
        canvas.drawCircle(x + dir * 4f * density, centerY, 1.6f * density, bulletPaint)
    }
}

/** Observe presses without consuming touch events or replacing the existing click action. */
internal fun Modifier.chatPressFeedback(pressedScale: Float = .97f): Modifier = composed {
    val reduced = LocalReduceMotion.current
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed && !reduced) pressedScale else 1f,
        if (reduced) snap() else tween(85, easing = Ease), label = "chat-button-press")
    this.graphicsLayer { scaleX = scale; scaleY = scale }.then(
        if (reduced) Modifier else Modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                pressed = true
                try {
                    do { val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial) }
                    while (event.changes.any { it.pressed })
                } finally { pressed = false }
            }
        })
}


/** Only the active step breathes; completed rows have no perpetual animation. */
@Composable
private fun runningBreath(running: Boolean, reduced: Boolean): Float {
    if (!running || reduced) return 1f
    val transition = rememberInfiniteTransition(label = "active-step-breath")
    return transition.animateFloat(.55f, 1f,
        infiniteRepeatable(tween(800, easing = Ease), RepeatMode.Reverse), label = "breathing-opacity").value
}

@Composable
internal fun ProcessTimelinePoint(status: String) {
    val running = status == "inProgress" || status == "pending"
    val opacity = runningBreath(running, LocalReduceMotion.current)
    val color = if (status == "failed") ChatPalette.failure else ChatPalette.muted
    Canvas(Modifier.size(4.dp).offset(x = (-2).dp).graphicsLayer { alpha = opacity }) {
        drawCircle(color)
    }
}

/** Keep Markwon parsing, text selection, links and wrapping, with a solid rounded code surface. */
internal class ChatCodeBlockSpan(theme: io.noties.markwon.core.MarkwonTheme,
    private val background: Int, private val density: Float
) : io.noties.markwon.core.spans.CodeBlockSpan(theme), android.text.style.LineHeightSpan {
    private val blockPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = background; style = android.graphics.Paint.Style.FILL
    }
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, v: Int,
        fm: android.graphics.Paint.FontMetricsInt) {
        val spans = text as? android.text.Spanned ?: return
        val first = spans.getSpanStart(this)
        val last = spans.getSpanEnd(this)
        val padding = (9 * density).toInt()
        if (start <= first && first < end) { fm.ascent -= padding; fm.top -= padding }
        if (start < last && end >= last) { fm.descent += padding; fm.bottom += padding }
    }
    override fun drawLeadingMargin(canvas: android.graphics.Canvas, paint: android.graphics.Paint,
        x: Int, dir: Int, top: Int, baseline: Int, bottom: Int, text: CharSequence,
        start: Int, end: Int, first: Boolean, layout: android.text.Layout) {
        val spans = text as? android.text.Spanned ?: return
        val spanStart = spans.getSpanStart(this)
        val spanEnd = spans.getSpanEnd(this)
        if (spanStart < 0 || spanEnd <= spanStart) return
        val firstLine = layout.getLineForOffset(spanStart)
        val lastLine = layout.getLineForOffset(spanEnd - 1)
        val line = layout.getLineForOffset(start)
        val left = if (dir > 0) x.toFloat() else 0f
        val right = if (dir > 0) layout.width.toFloat() else x.toFloat()
        val lineTop = layout.getLineTop(line).toFloat()
        val lineBottom = layout.getLineBottom(line).toFloat()
        // Draw each visible line before its own text. A long code block stays solid
        // even when its first line is outside the viewport; later lines never paint over earlier text.
        if (line != firstLine && line != lastLine) {
            canvas.drawRect(left, lineTop, right, lineBottom, blockPaint)
        } else {
            val topRadius = if (line == firstLine) 16 * density else 0f
            val bottomRadius = if (line == lastLine) 16 * density else 0f
            val path = android.graphics.Path().apply {
                addRoundRect(android.graphics.RectF(left, lineTop, right, lineBottom),
                    floatArrayOf(topRadius, topRadius, topRadius, topRadius,
                        bottomRadius, bottomRadius, bottomRadius, bottomRadius), android.graphics.Path.Direction.CW)
            }
            canvas.drawPath(path, blockPaint)
        }
    }
}
