package com.codexserver.mobile

import org.json.JSONObject
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.runBlocking

class QuestionTimelineCheck {
    @Test fun multipleRequestQuestionsCanBeNavigatedInBothDirections() {
        assertEquals(0, nextRequestQuestionIndex(0, 3, -1))
        assertEquals(1, nextRequestQuestionIndex(0, 3, 1))
        assertEquals(2, nextRequestQuestionIndex(1, 3, 1))
        assertEquals(2, nextRequestQuestionIndex(2, 3, 1))
        assertEquals(1, nextRequestQuestionIndex(2, 3, -1))
    }

    @Test fun changingQuestionsRetainsPreviouslyEnteredAnswers() {
        val first = updateRequestAnswer(emptyMap(), "first", "选项 A")
        val both = updateRequestAnswer(first, "second", "自由回答")
        assertEquals("选项 A", both["first"])
        assertEquals("自由回答", both["second"])
        assertTrue(first["second"].isNullOrBlank())
    }

    @Test fun submissionRequiresEveryQuestionAndCarriesEveryAnswer() {
        val questions = JSONArray("""[
            {"id":"first","question":"第一题"},
            {"id":"second","question":"第二题"}
        ]""")
        val partial = mapOf("first" to "选项 A")
        assertFalse(requestQuestionsComplete(questions, partial))
        val answers = partial + ("second" to "自由回答")
        assertTrue(requestQuestionsComplete(questions, answers))
        val result = requestAnswersResult(questions, answers).getJSONObject("answers")
        assertEquals("选项 A", result.getJSONObject("first").getJSONArray("answers").getString(0))
        assertEquals("自由回答", result.getJSONObject("second").getJSONArray("answers").getString(0))
    }

    @Test fun requestSubmissionClearsBusyStateAfterSuccess() = runBlocking {
        val responding = mutableListOf("req")
        val errors = mutableMapOf("req" to "旧错误")
        val result = submitServerRequest("req", responding, errors) { "accepted" }
        assertEquals("accepted", result.getOrThrow())
        assertFalse("繁忙标记应在成功后清除", "req" in responding)
        assertEquals("重复的繁忙标记也必须清除", 0, responding.count { it == "req" })
        assertFalse("旧错误应在重试开始时清除", "req" in errors)
    }

    @Test fun requestSubmissionClearsBusyStateAndKeepsErrorAfterFailure() = runBlocking {
        val responding = mutableListOf("req")
        val errors = mutableMapOf<String, String>()
        val result = submitServerRequest<String>("req", responding, errors) {
            throw IllegalStateException("模拟服务器响应失败")
        }
        assertTrue(result.isFailure)
        assertFalse("繁忙标记应在失败后清除", "req" in responding)
        assertEquals("重复的繁忙标记也必须清除", 0, responding.count { it == "req" })
        assertEquals("回复服务器请求失败：模拟服务器响应失败", errors["req"])
    }

    private fun tool(id: String, turn: String = "turn") =
        ChatLine("tool", "output", "tool:$id", turn, stage = "运行脚本", status = "completed")

    private fun question(id: String = "q", turn: String = "turn") = ChatLine(
        "request", "选择风格？", "request:$id", turn, stage = "等待你的回答", status = "answered",
        questions = listOf(ChatQuestion("选择风格？", listOf("手绘", "写实"))), answers = listOf("手绘"))

    @Test fun historyRefreshKeepsAnsweredQuestionBetweenItsOriginalSteps() {
        val before = tool("before")
        val after = tool("after")
        val q = question()
        val current = listOf(before, q, after)
        val refreshed = mergeHistory(listOf(before, after), current, latestPage = true, activeTurnId = "turn")
        assertEquals(current.map { it.id }, refreshed.map { it.id })
        val rows = foldCompletedProcessLines(refreshed, "turn", true)
        assertEquals(listOf("thought", "request", "thought"), rows.map { it.role })
        assertEquals(listOf(before), rows.first().processItems)
        assertEquals(q.copy(afterId = before.id), rows[1])
        assertEquals(q.answers, rows[1].answers)
        assertEquals(listOf(after), rows.last().processItems)

    }

    @Test fun explicitAnchorRepairsTailPositionAndSurvivesRepeatedHistoryRefresh() {
        val before = tool("before")
        val after = tool("after")
        val q = question().copy(afterId = before.id)
        val history = listOf(before, after)
        var current = history + q // A previous refresh already moved it to the tail.
        repeat(3) {
            current = mergeHistory(history, current, latestPage = true)
            assertEquals(listOf(before.id, q.id, after.id), current.map { it.id })
            assertEquals(q, current[1])
        }
    }

    @Test fun multipleQuestionsSharingAnAnchorKeepTheirOrderAndTheirAnswers() {
        val before = tool("before")
        val after = tool("after")
        val first = question("one").copy(afterId = before.id)
        val second = question("two").copy(afterId = before.id, answers = listOf("其他回答"))
        val merged = mergeHistory(listOf(before, after), listOf(before, first, second, after))
        assertEquals(listOf(before.id, first.id, second.id, after.id), merged.map { it.id })
        assertEquals(second.answers, merged[2].answers)
    }

    @Test fun questionAnchorsStayInTheirOwnTurnEvenWithQueuedMessages() {
        val first = tool("first", "old")
        val q = question(turn = "old").copy(afterId = first.id)
        val last = tool("last", "old")
        val active = tool("active", "new")
        val queued = ChatLine("user", "稍后执行", "queued")
        val refreshed = mergeHistory(listOf(first, last, active), listOf(first, q, last, active, queued),
            latestPage = true, activeTurnId = "new")
        assertEquals(listOf(first.id, q.id, last.id, active.id, queued.id), refreshed.map { it.id })
        val rows = placeActiveProcessAtReadingEdge(foldCompletedProcessLines(refreshed, "new", true), "new", true)
        assertEquals(listOf("thought", "request", "thought", "thought", "user"), rows.map { it.role })
        assertEquals(q, rows[1])
        assertEquals(listOf(first, q, last, active, queued), rows.flatMap { if (it.role == "thought") it.processItems else listOf(it) })
    }

    @Test fun liveRequestUsesToolItemAnchorAndRetainsItAfterReply() {
        val before = tool("call")
        val request = JSONObject("""{"id":42,"method":"item/tool/requestUserInput","params":{"itemId":"call","questions":[{"id":"style","question":"选择风格？"}]}}""")
        val pending = anchorChatRequest(requestChatLine(request), listOf(before))
        assertEquals(before.id, pending.afterId)
        assertEquals(before.turnId, pending.turnId)
        assertEquals("pending", pending.status)
        val answered = anchorChatRequest(requestChatLine(request), listOf(before, pending, tool("later")))
            .copy(status = "answered", answers = listOf("手绘"))
        assertEquals(before.id, answered.afterId)
        assertEquals(before.turnId, answered.turnId)
    }

    @Test fun legacyUnscopedRequestCanRecoverTurnFromAnExactAnchor() {
        val before = tool("before")
        val after = tool("after")
        val q = question(turn = "").copy(afterId = before.id)
        val merged = mergeHistory(listOf(before, after), listOf(before, after, q), latestPage = true)
        assertEquals("turn", merged[1].turnId)
        assertEquals(listOf(before.id, q.id, after.id), foldCompletedProcessLines(merged, "turn", true)
            .flatMap { if (it.role == "thought") it.processItems else listOf(it) }.map { it.id })
    }

    @Test fun missingOrCrossTurnAnchorsNeverMoveAQuestionIntoAnotherTurn() {
        val other = tool("other", "other")
        val missing = question("missing").copy(afterId = "not-loaded")
        val wrong = question("wrong").copy(afterId = other.id)
        val current = listOf(other, missing, wrong)
        assertEquals(current, restoreQuestionPositions(current, emptyList()))
    }

    @Test fun malformedAnchorCycleLosesNoQuestionsAndDoesNotDuplicateThem() {
        val first = question("one").copy(afterId = "request:two")
        val second = question("two").copy(afterId = first.id)
        val current = listOf(first, second)
        val restored = restoreQuestionPositions(current, current)
        assertEquals(current.map { it.id }.toSet(), restored.map { it.id }.toSet())
        assertEquals(2, restored.size)
    }

}
