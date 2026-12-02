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

    private fun request(connection: String = "connection", thread: String = "thread", turn: String = "turn",
        item: String = "call", wireId: Any = "gateway-server:1"): JSONObject = JSONObject()
        .put("id", wireId).put("method", "item/tool/requestUserInput")
        .put("andriRequestNamespace", connection)
        .put("params", JSONObject().put("threadId", thread).put("turnId", turn).put("itemId", item)
            .put("questions", JSONArray().put(JSONObject().put("id", "style").put("question", "选择角色图形式？"))))

    @Test fun reusedWireIdAfterReconnectCannotOverwriteThePreviousTurnsAnsweredQuestion() {
        val oldStep = tool("old-call", "old")
        val oldRequest = request("old-connection", turn = "old", item = "old-call")
        val oldCard = anchorChatRequest(requestChatLine(oldRequest), listOf(oldStep))
            .copy(status = "answered", answers = listOf("已保存的旧回答"))
        val oldSummary = ChatLine("assistant", "上一轮的总结", "old-summary", "old")
        val newUser = ChatLine("user", "不做场景图了，做角色图", "new-user", "new")
        val newStep = tool("new-call", "new")
        val current = listOf(oldStep, oldCard, oldSummary, newUser, newStep)
        val newRequest = request("new-connection", turn = "new", item = "new-call")
        val pending = anchorChatRequest(requestChatLine(newRequest), current, "new")
        var updated = upsertChat(current, pending)
        assertEquals(current + pending, updated)
        assertNotEquals(oldCard.id, pending.id)
        assertEquals(newStep.id, pending.afterId)
        assertEquals("new", pending.turnId)
        assertEquals(oldCard, updated[1])
        assertFalse(requestMatchesChatLine(newRequest, oldCard))
        assertTrue(requestMatchesChatLine(newRequest, pending))
        val history = listOf(oldStep, oldSummary, newUser, newStep)
        repeat(3) {
            updated = mergeHistory(history, updated, latestPage = true, activeTurnId = "new")
            assertEquals((current + pending).map { it.id }, updated.map { it.id })
            assertEquals(oldCard.answers, updated[1].answers)
        }
        val answered = anchorChatRequest(requestChatLine(newRequest), updated)
            .copy(status = "answered", answers = listOf("新回答"))
        updated = upsertChat(updated, answered)
        assertEquals(oldCard, updated[1])
        assertEquals(answered, updated.last())
        assertEquals("gateway-server:1", newRequest.get("id")) // Routing ID is unchanged.
    }

    @Test fun threadTurnAndItemDetermineTheDurableQuestionIdentity() {
        val original = request()
        val variants = listOf(request(thread = "another-thread"),
            request(turn = "another-turn"), request(item = "another-item"),
            request().put("method", "item/commandExecution/requestApproval"))
        val ids = (listOf(original) + variants).map(::requestChatLineId)
        assertEquals(ids.size, ids.toSet().size)
        variants.forEach { assertFalse(sameChatRequest(original, it)) }
    }

    @Test fun reconnectReplaysTheSameQuestionInPlaceButOnlyTheNewRequestCanSubmit() {
        val step = tool("call")
        val original = request("old")
        val replay = request("new", wireId = "gateway-server:9")
        val oldCard = anchorChatRequest(requestChatLine(original), listOf(step))
        val later = tool("later")
        val current = listOf(step, oldCard, later)
        val replayedCard = anchorChatRequest(requestChatLine(replay), current)
        assertEquals(oldCard, replayedCard)
        assertEquals(current, upsertChat(current, replayedCard))
        assertFalse(sameChatRequest(original, replay))
        assertTrue(requestMatchesChatLine(replay, oldCard))
        assertEquals("gateway-server:9", replay.get("id"))
    }

    @Test fun unscopedAndApprovalRequestsCannotReuseAnotherConnectionsCard() {
        val old = request("old", item = "")
        val next = request("new", item = "")
        assertNotEquals(requestChatLineId(old), requestChatLineId(next))
        assertNotEquals(requestChatLineId(request(item = "", wireId = 1)),
            requestChatLineId(request(item = "", wireId = "1")))
        val approval = request("old").put("method", "item/commandExecution/requestApproval")
        val laterApproval = request("new").put("method", "item/commandExecution/requestApproval")
        assertNotEquals(requestChatLineId(approval), requestChatLineId(laterApproval))
        approval.getJSONObject("params").put("approvalId", "approval")
        laterApproval.getJSONObject("params").put("approvalId", "approval")
        assertEquals(requestChatLineId(approval), requestChatLineId(laterApproval))
        assertFalse(sameChatRequest(approval, laterApproval))
    }

    @Test fun lateCardFromPreviousConnectionCannotSubmitToReusedRoutingId() {
        val stale = request("disconnected")
        val active = request("active")
        assertEquals(stale.get("id"), active.get("id"))
        assertFalse(listOf(active).any { sameChatRequest(it, stale) })
        assertTrue(listOf(active).any { sameChatRequest(it, JSONObject(active.toString())) })
        assertFalse(requestMatchesChatLine(active, question("gateway-server:1")))
    }

    @Test fun missingTurnAndItemStillStaySeparateAcrossConnections() {
        val old = request("old", turn = "", item = "")
        val next = request("new", turn = "", item = "")
        assertNotEquals(requestChatLineId(old), requestChatLineId(next))
        val current = listOf(tool("old", "old"), question(turn = "old"), tool("new", "new"))
        val card = anchorChatRequest(requestChatLine(next), current, "new")
        assertEquals("new", card.turnId)
        assertEquals("tool:new", card.afterId)
        assertEquals(card, anchorChatRequest(requestChatLine(next), current + card))
    }

    @Test fun untaggedRequestsGetStableLocalIdentityWithoutTrustingTheWireId() {
        val first = request(item = "").apply { remove("andriRequestNamespace") }
        val second = JSONObject(first.toString())
        val id = requestChatLineId(first)
        assertEquals(id, requestChatLineId(first))
        assertEquals(id, requestChatLineId(JSONObject(first.toString())))
        assertNotEquals(id, requestChatLineId(second))
    }

    @Test fun explicitNewTurnAndItemNeverInheritAnOldCardsAnchor() {
        val oldStep = tool("old", "old")
        val oldCard = question("collision", "old").copy(afterId = oldStep.id)
        val newStep = tool("new", "new")
        val updated = anchorChatRequest(oldCard.copy(turnId = "new", afterId = newStep.id),
            listOf(oldStep, oldCard, newStep), "new")
        assertEquals("new", updated.turnId)
        assertEquals(newStep.id, updated.afterId)
        val withoutTurn = anchorChatRequest(oldCard.copy(turnId = "", afterId = newStep.id),
            listOf(oldStep, oldCard, newStep))
        assertEquals(updated, withoutTurn)
        val withoutItem = anchorChatRequest(oldCard.copy(turnId = "", afterId = ""),
            listOf(oldStep, oldCard, newStep), "new")
        assertEquals(updated, withoutItem)
        val invalidItem = anchorChatRequest(oldCard.copy(turnId = ""),
            listOf(oldStep, oldCard, newStep), "new")
        assertEquals(updated, invalidItem)
    }

    @Test fun incomingItemAnchorTakesPriorityOverCachedAnchorWithinTheSameTurn() {
        val before = tool("before")
        val actual = tool("actual")
        val cached = question().copy(afterId = before.id)
        val updated = anchorChatRequest(cached.copy(afterId = actual.id), listOf(before, cached, actual))
        assertEquals(actual.id, updated.afterId)
    }

    @Test fun oldCachedCrossTurnCardReturnsToItsKnownTurnWithoutLosingItsAnswer() {
        val oldStep = tool("old", "old")
        val oldSummary = ChatLine("assistant", "上一轮总结", "summary", "old")
        val newStep = tool("new", "new")
        val misplaced = question("gateway-server:1", "new").copy(afterId = oldStep.id)
        val current = listOf(oldStep, misplaced, oldSummary, newStep)
        val restored = restoreQuestionPositions(current, current)
        assertEquals(listOf(oldStep.id, oldSummary.id, newStep.id, misplaced.id), restored.map { it.id })
        assertEquals(misplaced.copy(afterId = newStep.id), restored.last())
        assertEquals(restored, restoreQuestionPositions(restored, current))
    }

    @Test fun replayAfterUpgradeReplacesOneLegacyPendingCardWithoutDuplicatingIt() {
        val step = tool("call")
        val later = tool("later")
        val replay = request("new")
        val pending = anchorChatRequest(requestChatLine(replay), listOf(step))
        val legacy = pending.copy(id = "request:gateway-server:1")
        val restored = upsertChatRequest(listOf(step, legacy, later), pending)
        assertEquals(listOf(step, pending, later), restored)
        assertEquals(restored, upsertChatRequest(restored, pending))
    }

    @Test fun replayAfterUpgradeAlsoRepairsTheMisplacedLegacyPendingCard() {
        val oldStep = tool("old", "old")
        val oldSummary = ChatLine("assistant", "上一轮总结", "summary", "old")
        val newStep = tool("call")
        val pending = anchorChatRequest(requestChatLine(request()), listOf(newStep))
        val legacy = pending.copy(id = "request:gateway-server:1", afterId = oldStep.id)
        val restored = upsertChatRequest(listOf(oldStep, legacy, oldSummary, newStep), pending)
        assertEquals(listOf(oldStep, oldSummary, newStep, pending), restored)
    }

    @Test fun upgradeDoesNotGuessAnAmbiguousCardOrDeleteStoredAnswers() {
        val step = tool("call")
        val pending = anchorChatRequest(requestChatLine(request()), listOf(step))
        val legacy = pending.copy(id = "request:gateway-server:1")
        val cases = listOf(listOf(legacy.copy(status = "answered", answers = listOf("保存的回答"))),
            listOf(legacy.copy(turnId = "")), listOf(legacy.copy(afterId = "missing")),
            listOf(legacy, legacy.copy(id = "request:gateway-server:2")))
        cases.forEach { cards ->
            val current = listOf(step) + cards
            assertEquals(current + pending, upsertChatRequest(current, pending))
        }
    }
}
