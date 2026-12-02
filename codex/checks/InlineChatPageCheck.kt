package com.codexserver.mobile

import java.net.URLEncoder
import org.junit.Assert.*
import org.junit.Test

class InlineChatPageCheck {
    private val target = workspacePreviewTarget("codex/交互页面.html", "$WORKSPACE_ROOT/andri-codex")!!

    @Test fun promptRequiresUserGestureAndExactOriginRoute() {
        val text = "按这个方案继续：预算 500 元，A+B & C 🐻"
        val url = "$INLINE_CHAT_ORIGIN/__prompt?text=${URLEncoder.encode(text, "UTF-8")}"
        assertEquals(text, inlineChatPagePrompt(url, true))
        assertNull(inlineChatPagePrompt(url, false))
        for (bad in listOf(url.replace("https:", "http:"), url.replace("andri-inline.invalid", "example.com"),
            url.replace("andri-inline.invalid", "user@andri-inline.invalid"), "$url&extra=1", "$url#fragment",
            url.replace("/__prompt?", "/other?"), "$INLINE_CHAT_ORIGIN/__prompt?text=%00",
            "$INLINE_CHAT_ORIGIN/__prompt?text=%GG", "$INLINE_CHAT_ORIGIN/__prompt?text=+++",
            "$INLINE_CHAT_ORIGIN/__prompt?text=${"a".repeat(MAX_INLINE_PAGE_PROMPT + 1)}")) {
            assertNull(bad, inlineChatPagePrompt(bad, true))
        }
    }

    @Test fun pageResourcesStayWithinDocumentDirectoryAndSeparateOrigin() {
        val url = inlineChatPageUrl(target)
        assertEquals(target.source, inlineChatPageResource(url, target))
        val sibling = java.net.URI(url).resolve("assets/图%201.svg").toASCIIString()
        assertEquals(target.linkBase + "/assets/图 1.svg", inlineChatPageResource(sibling, target))
        for (bad in listOf("https://example.com/file.js", "file:///etc/passwd",
            "$INLINE_CHAT_ORIGIN/etc/passwd", "$INLINE_CHAT_ORIGIN${target.linkBase}/%2e%2e/secret.js",
            url.replace("andri-inline.invalid", "user@andri-inline.invalid"))) {
            assertNull(bad, inlineChatPageResource(bad, target))
        }
    }

    @Test fun stagingPreservesExistingDraftAndDoesNotCreateAnAutomaticSend() {
        assertEquals("选方案二", inlineChatPageDraft("", "选方案二"))
        assertEquals("原来没写完的消息\n\n选方案二", inlineChatPageDraft("原来没写完的消息  ", "选方案二"))
        val document = inlineChatPageDocument("<button data-andri-prompt=\"选方案二\">继续</button>")
        assertTrue(document.contains("window.sendPrompt"))
        assertTrue(document.contains("event.isTrusted"))
        assertTrue(document.contains("encodeURIComponent(text)"))
    }

    @Test fun sandboxBlocksNetworkFormsAndFramesWhileAllowingLocalInteraction() {
        assertTrue(INLINE_CHAT_CSP.startsWith("sandbox allow-scripts;"))
        for (permission in listOf("allow-same-origin", "allow-forms", "allow-popups", "unsafe-eval")) {
            assertFalse(INLINE_CHAT_CSP.contains(permission))
        }
        for (restriction in listOf("connect-src 'none'", "form-action 'none'", "frame-src 'none'", "worker-src 'none'")) {
            assertTrue(INLINE_CHAT_CSP.contains(restriction))
        }
    }
}
