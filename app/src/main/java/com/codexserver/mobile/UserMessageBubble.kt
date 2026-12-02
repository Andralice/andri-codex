package com.codexserver.mobile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.sp
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.node.AbstractVisitor
import org.commonmark.node.CustomBlock
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.HtmlBlock
import org.commonmark.parser.Parser

private val userBubbleParser = Parser.builder().extensions(listOf(TablesExtension.create())).build()
internal data class UserBubbleBlocks(val code: Boolean, val wide: Boolean)

/** Container fences and indented code need the same toolbar space as ordinary fences. */
internal fun userBubbleBlocks(source: String): UserBubbleBlocks {
    var code = false
    var wide = false
    userBubbleParser.parse(source).accept(object : AbstractVisitor() {
        override fun visit(node: FencedCodeBlock) { code = true }
        override fun visit(node: IndentedCodeBlock) { code = true }
        override fun visit(node: HtmlBlock) { wide = true }
        override fun visit(node: CustomBlock) {
            if (node is TableBlock) wide = true else visitChildren(node)
        }
    })
    return UserBubbleBlocks(code, wide)
}

/** Measure before the first web frame. Full-width readers and attachment cards then
 * fill the chosen content width, rather than dictating the bubble's maximum width.
 * The measuring text is never placed or drawn; visible Markdown keeps one renderer. */
@Composable
internal fun UserBubbleContent(
    measurementText: String,
    minimumContentWidth: Dp = 0.dp,
    useMaximumWidth: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Layout(modifier = modifier.padding(horizontal = 14.dp, vertical = 9.dp), content = {
        Box {
            if (!useMaximumWidth && measurementText.isNotBlank()) NativeMarkdownMessage(measurementText, {}, selectable = false,
                textSize = 16.sp, lineSpacing = 1.65f, measurementOnly = true)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }) { measurables, constraints ->
        val natural = measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity))
        // A small allowance avoids a rounding difference between native and web font metrics.
        val textWidth = if (measurementText.isBlank()) 0 else natural.width + 2.dp.roundToPx()
        val desiredWidth = if (useMaximumWidth) constraints.maxWidth
            else maxOf(textWidth, minimumContentWidth.roundToPx(), 1)
        val width = constraints.constrainWidth(desiredWidth)
        val body = measurables[1].measure(constraints.copy(minWidth = width, maxWidth = width))
        layout(width, body.height) { body.placeRelative(0, 0) }
    }
}
