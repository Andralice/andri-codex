package com.codexserver.mobile

import org.commonmark.node.AbstractVisitor
import org.commonmark.node.Code
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.parser.Parser

private val markdownScopeParser = Parser.builder().build()
private val markdownScopeCache = object : LinkedHashMap<String, MutableMap<Int, Boolean>>(8, .75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MutableMap<Int, Boolean>>): Boolean = size > 8
}

/** Ask CommonMark about the source position, including container fences, escapes and code spans.
 * The neutral word probe preserves the surrounding delimiters and indentation at content offsets.
 * CommonMark 0.13 has no source spans; do not approximate these positions by counting backticks.
 */
internal fun isInsideMarkdownCode(markdown: String, offset: Int): Boolean {
    if (offset !in 0..markdown.length) return false
    return synchronized(markdownScopeCache) {
        val positions = markdownScopeCache.getOrPut(markdown) { mutableMapOf() }
        positions[offset] ?: run {
            var probe = "ANDRI_CODE_SCOPE_PROBE"
            while (probe in markdown) probe += "_"
            val marked = markdown.substring(0, offset) + probe + markdown.substring(offset)
            var code = false
            markdownScopeParser.parse(marked).accept(object : AbstractVisitor() {
                override fun visit(node: Code) { if (probe in node.literal) code = true }
                override fun visit(node: FencedCodeBlock) { if (probe in node.literal) code = true }
                override fun visit(node: IndentedCodeBlock) { if (probe in node.literal) code = true }
            })
            if (positions.size >= 128) positions.clear()
            positions[offset] = code
            code
        }
    }
}

/** Repair the known generated bold-label typo in prose only. Code and HTML remain literal. */
internal fun repairMarkdownProseSpacing(markdown: String): String {
    if ('<' in markdown || "**" !in markdown) return markdown
    fun repair(input: String, pattern: Regex, replacement: (MatchResult) -> String): String =
        pattern.replace(input) { match ->
            if ('`' in match.value || isInsideMarkdownCode(input, match.range.first) ||
                isInsideMarkdownCode(input, match.range.last)) match.value else replacement(match)
        }
    val labels = repair(markdown, Regex("(\\*\\*[^*\\n]+?[：:])[ \\t]+\\*\\*(?=\\S)")) {
        it.groupValues[1] + "** "
    }
    return repair(labels, Regex("(\\*\\*[^*\\n]+?)([ \\t]+)(\\*\\*)")) {
        it.groupValues[1] + it.groupValues[3] + it.groupValues[2]
    }
}

internal fun markdownTransferChunks(value: String, size: Int = 16_000): List<String> {
    require(size > 1)
    val chunks = mutableListOf<String>()
    var start = 0
    while (start < value.length) {
        var end = (start + size).coerceAtMost(value.length)
        if (end < value.length && value[end - 1].isHighSurrogate() && value[end].isLowSurrogate()) end++
        chunks += value.substring(start, end)
        start = end
    }
    return chunks
}

/** JavaScript and Kotlin use the same UTF-16 offsets; never split an emoji in the bridge. */
internal fun markdownSharedPrefix(previous: String, next: String): Int {
    var end = 0
    val limit = minOf(previous.length, next.length)
    while (end < limit && previous[end] == next[end]) end++
    if (end > 0 && previous[end - 1].isHighSurrogate()) end--
    return end
}

internal fun markdownLinkNeedsConfirmation(value: String, base: String): Boolean =
    workspacePreviewTarget(value, base)?.remote == true

/** Legacy syntax classifier. Current chat keeps one reader for the entire message lifetime. */
private val richMarkdownBlocks = Regex("(?m)^ {0,3}#{1,6}(?:\\s|$)|^ {0,3}>|^ {0,3}[-=]{2,}[ \\t]*$|^ {4}|^ {0,3}\\t|^[ \\t]*:[ \\t]+\\S")

internal fun requiresRichMarkdown(value: String): Boolean =
    value.any { it in "`~$<|[^=" } ||
        richMarkdownBlocks.containsMatchIn(value) || "\\(" in value || "\\[" in value

internal const val MARKDOWN_ORIGIN = "https://andri-markdown.invalid"
internal const val MARKDOWN_CSP = "default-src 'none'; script-src $MARKDOWN_ORIGIN; " +
    "style-src 'unsafe-inline' $MARKDOWN_ORIGIN; img-src $MARKDOWN_ORIGIN data: blob:; " +
    "font-src $MARKDOWN_ORIGIN; connect-src 'none'; frame-src 'none'; object-src 'none'; " +
    "base-uri 'none'; form-action 'none'"

/** Untrusted destinations never become file:// or network requests in the reader. */
internal fun markdownImageTarget(source: String, base: String): String? {
    if (source.startsWith("data:image/", true)) return source.takeIf { it.length <= 14 * 1024 * 1024 }
    val target = workspacePreviewTarget(source, base) ?: return null
    if (target.source.startsWith("https://", true)) return target.source
    return target.source.takeIf { !target.remote && isReadableWorkspacePath(it) }
}

internal fun markdownAssetPath(path: String): String? {
    if (!path.startsWith("/asset/")) return null
    val relative = path.removePrefix("/asset/")
    if (!relative.matches(Regex("[A-Za-z0-9_./-]+")) || relative.split('/').any { it == ".." || it.isBlank() }) return null
    return "markdown/$relative"
}
