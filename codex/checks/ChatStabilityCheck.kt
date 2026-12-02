package com.codexserver.mobile

import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject

class ChatStabilityCheck {
    @Test fun sparseSnapshotsNeverRemoveTheProgressLabelOrAlreadyVisibleImages() {
        val progress = ChatLine("assistant", "正在读取图片并检查细节", "progress", "turn",
            phase = "commentary", images = listOf("codex/scene.png"))
        var current = listOf(progress)
        repeat(4) { index ->
            val sparse = if (index % 2 == 0) progress.copy(phase = "", images = emptyList()) else progress
            current = mergeHistory(listOf(sparse), current, latestPage = true)
            assertEquals("commentary", current.single().phase)
            assertEquals(progress.images, current.single().images)
        }
    }

    @Test fun completionWithoutAttachmentMetadataKeepsAnAlreadyVisibleImage() {
        val current = listOf(ChatLine("assistant", "检查图片", "progress", "turn", phase = "commentary",
            images = listOf("codex/scene.png"), streaming = true))
        val item = JSONObject().put("id", "progress").put("type", "agentMessage").put("text", "检查图片")
        val result = applyChatNotification(current, "item/completed", JSONObject().put("turnId", "turn").put("item", item))
        assertEquals(current.single().images, result.single().images)
        assertEquals("commentary", result.single().phase)
    }

    @Test fun temporarilyOmittedProgressStaysBetweenItsOriginalNeighbours() {
        val user = ChatLine("user", "检查图片", "user", "turn")
        val progress = ChatLine("assistant", "正在检查", "progress", "turn", phase = "commentary")
        val tool = ChatLine("tool", "完成读取", "tool:read", "turn", toolType = "commandExecution")
        val answer = ChatLine("assistant", "最终总结", "answer", "turn", phase = "final_answer")
        val expected = listOf(user, progress, tool, answer)
        var current = expected
        repeat(4) { index ->
            current = mergeHistory(if (index % 2 == 0) listOf(user, tool, answer) else expected, current, latestPage = true)
            assertEquals(expected.map { it.id }, current.map { it.id })
        }
    }

    @Test fun lateHistoryItemsStayAfterAnAlreadyShownProgressTail() {
        val user = ChatLine("user", "处理", "user", "turn")
        val progress = ChatLine("assistant", "检查已完成，整理结果", "progress", "turn", phase = "commentary")
        val answer = ChatLine("assistant", "总结", "answer", "turn", phase = "final_answer")
        assertEquals(listOf("user", "progress", "answer"),
            mergeHistory(listOf(user, answer), listOf(user, progress), latestPage = true).map { it.id })
    }

    @Test fun loadingAnOlderPageDoesNotMoveProgressPastItsToolOrLaterTurns() {
        val user = ChatLine("user", "处理", "user", "old-turn")
        val progress = ChatLine("assistant", "检查中", "progress", "old-turn", phase = "commentary")
        val tool = ChatLine("tool", "读取", "tool:read", "old-turn", toolType = "commandExecution")
        val later = ChatLine("assistant", "后续回复", "later", "new-turn", phase = "final_answer")
        assertEquals(listOf("user", "progress", "tool:read", "later"),
            mergeHistory(listOf(user, tool), listOf(user, progress, tool, later)).map { it.id })
    }

    @Test fun automaticScrollAndRemeasurementDoNotLookLikeHistoryReading() {
        var reading = false
        for ((atBottom, scrolling) in listOf(true to false, false to true, false to false, true to false)) {
            reading = chatReadingHistory(reading, userDragging = false, atBottom, scrolling)
            assertFalse(reading)
        }
    }

    @Test fun userDragOptsOutAndFlingKeepsReadingUntilSettledAtBottom() {
        var reading = chatReadingHistory(false, userDragging = true, atBottom = false, scrolling = true)
        assertTrue(reading)
        reading = chatReadingHistory(reading, userDragging = false, atBottom = false, scrolling = true)
        assertTrue(reading)
        reading = chatReadingHistory(reading, userDragging = false, atBottom = false, scrolling = false)
        assertTrue(reading)
        assertFalse(chatReadingHistory(reading, userDragging = false, atBottom = true, scrolling = false))
    }

    @Test fun streamingCompletionAndHistoryRefreshKeepTheSameSummaryRowAndText() {
        val summary = "# 总结\n\n已完成修复。\n\n改动见：\napp/example.kt\n\n验证通过。"
        val item = JSONObject().put("id", "answer").put("type", "agentMessage").put("phase", "final_answer")
        val params = JSONObject().put("turnId", "turn").put("itemId", "answer").put("item", item)
        var lines = applyChatNotification(emptyList(), "item/started", params)
        summary.chunked(5).forEach { delta ->
            lines = applyChatNotification(lines, "item/agentMessage/delta", params.put("delta", delta))
        }
        fun visible() = foldCompletedProcessLines(visibleChatLines(lines), "turn", true)
        assertEquals(listOf("answer"), visible().map { it.id })
        assertEquals(summary, visible().single().text)
        lines = applyChatNotification(lines, "item/completed", params.put("item", item.put("text", summary)))
        repeat(3) {
            lines = mergeHistory(lines.map { it.copy(streaming = false, status = "completed") }, lines, latestPage = true)
            assertEquals(listOf("answer"), visible().map { it.id })
            assertEquals(summary, visible().single().text)
            assertFalse(visible().single().streaming)
        }
    }
}
