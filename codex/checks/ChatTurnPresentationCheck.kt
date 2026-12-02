package com.codexserver.mobile

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ChatTurnPresentationCheck {
    private fun prose(id: String, phase: String = "commentary", turn: String = "turn") =
        ChatLine("assistant", "正文 $id", id, turn, phase = phase)
    private fun tool(id: String, turn: String = "turn", status: String = "completed") =
        ChatLine("tool", "输出 $id", id, turn, stage = "git status", toolType = "commandExecution", status = status)

    @Test fun commentarySplitsContiguousToolsAndAlwaysRemainsPublicProse() {
        val source = listOf(prose("intro"), tool("a"), tool("b"), prose("middle"), tool("c"), prose("answer", "final_answer"))
        val rows = foldCompletedProcessLines(source, null, false)
        assertEquals(listOf("intro", "tools:turn:a", "middle", "tools:turn:c", "answer"), rows.map { it.id })
        assertEquals(listOf("a", "b"), rows[1].processItems.map { it.id })
        assertEquals(listOf("c"), rows[3].processItems.map { it.id })
        assertEquals(source, rows.flatMap { if (it.role == "thought") it.processItems else listOf(it) })
        assertTrue(rows.filter { it.role == "thought" }.all { group -> group.processItems.all(::isToolStep) })
    }

    @Test fun finalAnswerDoesNotSwallowLateCommentaryOrLegacyProse() {
        val source = listOf(prose("legacy", ""), prose("answer", "final_answer"), prose("late"))
        assertEquals(source, foldCompletedProcessLines(source, null, false))
        assertEquals(listOf("answer"), source.filter { assistantReplyCanCopy(it, null, false) && it.phase == "final_answer" }.map { it.id })
    }

    @Test fun groupsNeverCrossTurnBoundariesAndIdsRemainStableAsCallsArrive() {
        val a = tool("a", "one")
        val b = tool("b", "two")
        val rows = foldCompletedProcessLines(listOf(a, b), null, false)
        assertEquals(2, rows.size)
        val next = foldCompletedProcessLines(listOf(a, tool("later", "one")), null, false)
        assertEquals(rows.first().id, next.single().id)
        assertEquals(listOf(a, b), rows.flatMap { it.processItems })
    }

    @Test fun questionsApprovalsImagesAndErrorsAreIndependentRows() {
        val question = ChatLine("request", "选择？", "q", "turn", stage = "等待你的回答", status = "pending")
        val approval = question.copy(id = "approval", stage = "请求批准")
        val image = prose("image").copy(images = listOf("preview.png"))
        val error = ChatLine("error", "中断", "error", "turn")
        val source = listOf(tool("a"), question, tool("b"), approval, image, error)
        val rows = foldCompletedProcessLines(source, "turn", true)
        assertEquals(listOf("thought", "request", "thought", "request", "assistant", "error"), rows.map { it.role })
        assertEquals(source, rows.flatMap { if (it.role == "thought") it.processItems else listOf(it) })
        assertEquals(image.images, rows[4].images)
    }

    @Test fun reasoningAndPlansAreNotToolSteps() {
        val reason = ChatLine("tool", "公开思考摘要", "r", "turn", stage = "思考摘要", toolType = "reasoning")
        val plan = reason.copy(id = "p", stage = "执行计划", toolType = "plan")
        assertFalse(isToolStep(reason)); assertFalse(isToolStep(plan))
        val rows = foldCompletedProcessLines(listOf(tool("a"), reason, plan, tool("b")), null, false)
        assertEquals(listOf("thought", "tool", "tool", "thought"), rows.map { it.role })
    }

    @Test fun queuedMessagesNeverReorderPublicProseOrTools() {
        val source = listOf(prose("intro"), tool("running", status = "inProgress"), ChatLine("user", "稍后", "queued"))
        val rows = foldCompletedProcessLines(source, "turn", true)
        assertEquals(rows, placeActiveProcessAtReadingEdge(rows, "turn", true))
        assertEquals(listOf("intro", "tools:turn:running", "queued"), rows.map { it.id })
    }

    @Test fun historyAndLiveNotificationsProduceTheSamePublicRows() {
        val items = listOf(
            JSONObject().put("id", "p").put("type", "agentMessage").put("phase", "commentary").put("text", "检查中"),
            JSONObject().put("id", "t").put("type", "commandExecution").put("command", "git status").put("status", "completed"),
            JSONObject().put("id", "a").put("type", "agentMessage").put("phase", "final_answer").put("text", "完成"))
        val history = parseMessages(JSONObject().put("turns", org.json.JSONArray().put(JSONObject()
            .put("id", "turn").put("status", "completed").put("items", org.json.JSONArray(items)))))
        var live = emptyList<ChatLine>()
        items.forEach { live = applyChatNotification(live, "item/completed", JSONObject().put("turnId", "turn").put("item", it)) }
        val expected = foldCompletedProcessLines(history, null, false)
        assertEquals(expected.map { it.id }, foldCompletedProcessLines(live, null, false).map { it.id })
        assertEquals(listOf("assistant", "thought", "assistant"), expected.map { it.role })
    }

    @Test fun livePhasesSurviveCompletionAndCommentaryHasNoFinalCopyAction() {
        val params = JSONObject().put("turnId", "turn").put("itemId", "reply")
        var lines = applyChatNotification(emptyList(), "item/started", params.put("item",
            JSONObject().put("id", "reply").put("type", "agentMessage").put("phase", "commentary")))
        lines = applyChatNotification(lines, "item/agentMessage/delta", params.put("delta", "正在验证"))
        lines = applyChatNotification(lines, "item/completed", params.put("item",
            JSONObject().put("id", "reply").put("type", "agentMessage").put("text", "验证中")))
        assertEquals("commentary", lines.single().phase)
        assertFalse(assistantReplyCanCopy(lines.single(), null, false))
        val answer = prose("answer", "final_answer")
        assertTrue(assistantReplyCanCopy(answer, null, false))
        assertFalse(assistantReplyCanCopy(answer.copy(streaming = true), null, false))
        assertFalse(assistantReplyCanCopy(answer, "turn", true))
    }
}
