package com.codexserver.mobile

import org.junit.Assert.*
import org.junit.Test

class MarkdownRenderingCheck {
    private val project = "$WORKSPACE_ROOT/andri-codex"
    private val image = "$project/codex/example.png"

    @Test fun allCommonMarkCodeContainersProtectImagePaths() {
        val examples = listOf(
            "`$image`", "``$image``", "``a ` $image``", "`first\n$image`",
            "```text\n$image\n```", "~~~text\n$image\n~~~", "    $image", "\t$image",
            "> ~~~text\n> $image\n> ~~~", "- item\n\n  ```text\n  $image\n  ```",
            "````text\n```\n$image\n````", "```text\n$image"
        )
        for (source in examples) {
            assertTrue(source, isInsideMarkdownCode(source, source.indexOf(image)))
            assertTrue(source, plainWorkspaceImagePaths(source, project).isEmpty())
            assertEquals(source, source, removePlainWorkspaceImagePaths(source, listOf(image), project))
        }
    }

    @Test fun escapedAndUnmatchedBackticksDoNotHideRealAttachments() {
        for (source in listOf("\\` real image $image", "` unmatched\n\n$image", "`` unmatched $image", "code `ok` then $image")) {
            assertFalse(source, isInsideMarkdownCode(source, source.indexOf(image)))
            assertEquals(source, listOf(image), plainWorkspaceImagePaths(source, project))
        }
    }

    @Test fun transportDuplicatesDoNotAddGalleriesOrEraseRepeatedImageNodes() {
        val text = "![第一次](codex/example.png)\n\n![再次出现](codex/example.png)"
        assertTrue(extraChatImageSources(text, listOf(image, "file://$image"), project).isEmpty())
        val second = "$project/codex/second.png"
        assertEquals(listOf(second), extraChatImageSources(text, listOf(image, second), project))
        assertEquals(text, removePlainWorkspaceImagePaths(text, listOf(image), project))
    }

    @Test fun boldRepairsCannotChangeCodePayloadsOrHtml() {
        val typo = "**text. **next"
        val protected = listOf("`$typo`", "``$typo``", "```text\n$typo\n```", "~~~text\n$typo\n~~~",
            "    $typo", "> ```\n> $typo\n> ```", "<code>$typo</code>", "    <script>$typo</script>")
        for (source in protected) assertEquals(source, source, repairMarkdownProseSpacing(source))
        assertEquals("**角色：** 内容", repairMarkdownProseSpacing("**角色： **内容"))
        assertEquals("**text.** next", repairMarkdownProseSpacing(typo))
    }

    @Test fun richSyntaxAlwaysUsesTheInteractiveReader() {
        for (source in listOf("# 标题", "标题\n---", "> 引用", "`path`", "```kotlin\nx\n```", "    code", "      code", " \t code", "![图](codex/a.png)",
            "| A | B |\n|---|---|", "公式：\$x^2\$", "\\(x\\)", "<br>", "[^1]", "词\n: 定义", "==高亮==", "H~2~O", "x^2^")) {
            assertTrue(source, requiresRichMarkdown(source))
        }
        assertFalse(requiresRichMarkdown("普通文字，**粗体** 与 *斜体*。\n\n- 列表"))
    }

    @Test fun transferPreservesLongDocumentsAndSurrogatePairs() {
        val source = "# 长文\n" + ("一段内容😀\n".repeat(30_000)) + "THE_END"
        val chunks = markdownTransferChunks(source, 23)
        assertEquals(source, chunks.joinToString(""))
        assertTrue(chunks.size > 1)
        for (chunk in chunks) {
            assertFalse(chunk.last().isHighSurrogate())
            assertFalse(chunk.first().isLowSurrogate())
        }
    }

    @Test fun deltaTransferPreservesEmojiAndHandlesEditsAndShortening() {
        for ((old, next) in listOf("hello😀old" to "hello😀new", "hello😀" to "hello😁",
            "abcd" to "ab", "abc" to "abc", "" to "新增")) {
            val prefix = markdownSharedPrefix(old, next)
            assertEquals(next, old.substring(0, prefix) + next.substring(prefix))
            assertFalse(prefix > 0 && old[prefix - 1].isHighSurrogate())
        }
    }

    @Test fun remoteLinksRequireConfirmationAndLocalPreviewsKeepTheirRoute() {
        for (link in listOf("https://example.com", "http://example.com/a", "https://example.com/photo.png")) {
            assertTrue(link, markdownLinkNeedsConfirmation(link, project))
        }
        for (link in listOf("codex/example.png", image, "file://$image", "data:image/png;base64,AA==")) {
            assertFalse(link, markdownLinkNeedsConfirmation(link, project))
        }
        assertTrue(markdownLinkNeedsConfirmation("next.html", "https://example.com/docs/current.md"))
    }

    @Test fun documentPreviewCanContinueBeyondItsFirstWindow() {
        val folder = java.io.File("codex/markdown-renderer/check-fixtures").apply { mkdirs() }
        val file = java.io.File.createTempFile("long-markdown-", ".md", folder)
        try {
            val source = "# 长文\n" + "内容😀\n".repeat(40_000) + "THE_END"
            file.writeText(source)
            val first = readWorkspacePreviewText(file)
            assertTrue(first.truncated)
            assertFalse(first.text.last().isHighSurrogate())
            val rest = readWorkspacePreviewText(file, 384_000)
            assertFalse(rest.truncated)
            assertEquals(source, rest.text)
        } finally { file.delete() }
    }

    @Test fun readerAssetsAndImagesCannotReadArbitraryFilesOrCleartext() {
        assertEquals("markdown/reader.js", markdownAssetPath("/asset/reader.js"))
        assertEquals("markdown/fonts/KaTeX_Main-Regular.woff2", markdownAssetPath("/asset/fonts/KaTeX_Main-Regular.woff2"))
        for (path in listOf("/asset/../secret", "/asset//x.js", "/asset/./../secret", "/private", "/asset/%2e%2e/x")) assertNull(path, markdownAssetPath(path))
        assertEquals(image, markdownImageTarget("codex/example.png", project))
        assertEquals("https://example.org/image?id=1", markdownImageTarget("https://example.org/image?id=1", project))
        assertEquals("https://example.org/docs/a.png", markdownImageTarget("a.png", "https://example.org/docs/file.md"))
        for (source in listOf("http://example.org/a.png", "file:///etc/passwd", "/etc/passwd", "javascript:alert(1)", "../../../../etc/passwd")) assertNull(source, markdownImageTarget(source, project))
    }
}
