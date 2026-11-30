package com.codexserver.mobile

import org.junit.Assert.*
import org.junit.Test

class ChatImagePathIntegrityCheck {
    private val project = "$WORKSPACE_ROOT/andri-codex"
    private val image = "$project/codex/previews/manager-sidebar-minimal-preview.png"
    private val duplicate = "$project/codex/codex/previews/manager-sidebar-minimal-preview.png"

    @Test fun screenshotMarkdownSurvivesTheEntireChatMarkdownImagePipeline() {
        val markdown = "晚晚，图片预览如下。\n\n![侧栏预览]($image)"
        val paths = plainWorkspaceImagePaths(markdown, project)
        assertTrue("Markdown image must not become a bare attachment: $paths", paths.isEmpty())
        val compacted = removePlainWorkspaceImagePaths(markdown, paths, project)
        assertEquals(markdown, compacted)
        assertEquals(listOf(image), distinctChatImageSources(markdownImageDestinations(compacted), project))
        assertEquals(WorkspacePreviewKind.IMAGE, workspacePreviewTarget(markdownImageDestinations(compacted).single(), project)?.kind)
    }

    @Test fun markdownLinksNeverProduceRelativeSuffixAttachments() {
        val links = listOf(image, "file://$image", workspaceFileLink(image),
            "codex/previews/manager-sidebar-minimal-preview.png",
            "./codex/previews/manager-sidebar-minimal-preview.png")
        for (link in links) for (prefix in listOf("!", "")) {
            val markdown = "$prefix[侧栏预览]($link)"
            assertEquals(markdown, emptyList<String>(), plainWorkspaceImagePaths(markdown, project))
            assertEquals(markdown, removePlainWorkspaceImagePaths(markdown, listOf(image, duplicate), project))
        }
    }

    @Test fun bareAttachmentsCanCoexistWithLinksEvenWhenTheirPathsAreIdentical() {
        val other = "$project/codex/previews/another.png"
        val markdown = "![侧栏预览]($image)\n\n$image\n$other"
        val paths = plainWorkspaceImagePaths(markdown, project)
        assertEquals(listOf(image, other), paths)
        val compacted = removePlainWorkspaceImagePaths(markdown, paths, project)
        assertEquals("![侧栏预览]($image)", compacted)
        assertEquals(listOf(image), markdownImageDestinations(compacted))
        assertEquals(listOf(image, other), userMessageImageSources(markdown, listOf(image), project))
    }

    @Test fun rejectedWholePathsCannotReappearAsCodexSuffixes() {
        val paths = listOf("/tmp/andri-codex/codex/private.png", "other-codex/private.png",
            "https://example.invalid/andri-codex/codex/private.png",
            "![外部](/tmp/andri-codex/codex/private.png)")
        for (text in paths) assertTrue(text, plainWorkspaceImagePaths(text, project).isEmpty())
    }

    @Test fun ordinaryPathsAndCodeExamplesKeepTheirExistingBehavior() {
        val plain = "请检查图片：$image\nfile://$image\ncodex/previews/manager-sidebar-minimal-preview.png"
        assertEquals(listOf(image), plainWorkspaceImagePaths(plain, project))
        val code = "`$image`\n```markdown\n![示例]($image)\n$image\n```"
        assertTrue(plainWorkspaceImagePaths(code, project).isEmpty())
        assertEquals(code, removePlainWorkspaceImagePaths(code, listOf(image, duplicate), project))
    }
}
