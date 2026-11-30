package com.codexserver.mobile

import java.text.BreakIterator
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/** One character per frame for normal chunks, with bounded catch-up after a burst. */
internal fun nextStreamText(visible: String, target: String): String {
    if (!target.startsWith(visible)) return target
    if (visible == target) return visible
    val pending = target.codePointCount(visible.length, target.length)
    val count = ((pending + 23) / 24).coerceAtLeast(1)
    val boundary = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(target) }
    var end = visible.length
    repeat(count) { end = boundary.following(end).takeIf { it != BreakIterator.DONE } ?: target.length }
    return target.substring(0, end)
}

internal fun chatBottomInset(composerHeight: Float, expanded: Boolean): Float =
    if (expanded) composerHeight + 18f + 24f else 56f + 18f + 24f

internal val ChatLine.isReasoningSummary: Boolean
    get() = role == "tool" && stage == "思考摘要"

// Keep empty protocol items for incoming deltas, but never allocate a visible row for them.
internal fun visibleChatLines(lines: List<ChatLine>): List<ChatLine> =
    visibleProcessItems(managerChatLines(lines))

/** Keep contiguous progress commentary together without changing execution order. */
internal data class ProcessTimelineEntry(
    val progress: Boolean,
    val items: List<ChatLine>
)

internal data class ProcessStepGroup(val type: String, val items: List<ChatLine>)

internal fun isInlineUserInputRequest(line: ChatLine): Boolean =
    line.role == "request" && line.stage == "等待你的回答"

internal fun nextRequestQuestionIndex(current: Int, count: Int, delta: Int): Int =
    if (count <= 0) 0 else (current + delta).coerceIn(0, count - 1)

internal fun updateRequestAnswer(answers: Map<String, String>, questionId: String, value: String): Map<String, String> =
    answers + (questionId to value)

internal fun requestQuestionsComplete(questions: JSONArray?, answers: Map<String, String>): Boolean {
    val count = questions?.length() ?: 0
    return count > 0 && (0 until count).all { index ->
        val id = questions?.optJSONObject(index)?.text("id").orEmpty()
        id.isNotBlank() && !answers[id].isNullOrBlank()
    }
}

internal fun requestAnswersResult(questions: JSONArray?, answers: Map<String, String>): JSONObject =
    JSONObject().put("answers", JSONObject().apply {
        val count = questions?.length() ?: 0
        for (index in 0 until count) {
            val id = questions?.optJSONObject(index)?.text("id").orEmpty()
            if (id.isNotBlank()) put(id, JSONObject().put("answers", JSONArray().put(answers[id].orEmpty())))
        }
    })

internal suspend fun <T> submitServerRequest(
    requestId: String,
    responding: MutableCollection<String>,
    errors: MutableMap<String, String>,
    action: suspend () -> T
): Result<T> {
    if (requestId !in responding) responding.add(requestId)
    errors.remove(requestId)
    return try {
        Result.success(action())
    } catch (error: kotlinx.coroutines.CancellationException) {
        throw error
    } catch (error: Exception) {
        errors[requestId] = "回复服务器请求失败：" + error.message
        Result.failure(error)
    } finally {
        while (responding.remove(requestId)) Unit
    }
}

/** Save the position when a request arrives, before a history refresh can omit it. */
internal fun anchorChatRequest(line: ChatLine, current: List<ChatLine>, fallbackTurnId: String = ""): ChatLine {
    val previous = current.firstOrNull { it.id == line.id }
    val anchorId = previous?.afterId?.takeIf(String::isNotBlank) ?: line.afterId
    val anchor = current.firstOrNull { it.id == anchorId && anchorId.isNotBlank() }
    val turnId = line.turnId.ifBlank { previous?.turnId.orEmpty() }
        .ifBlank { anchor?.turnId.orEmpty() }.ifBlank { fallbackTurnId }
    return line.copy(turnId = turnId, afterId = anchorId.ifBlank {
        current.lastOrNull { it.id != line.id && it.turnId == turnId && turnId.isNotBlank() }?.id.orEmpty()
    })
}

/** Native requests are local rows, absent from thread/read. Keep their execution anchors
 * instead of appending them after all the tools returned by a refreshed history page. */
internal fun restoreQuestionPositions(merged: List<ChatLine>, previous: List<ChatLine>): List<ChatLine> {
    val questions = merged.filter(::isInlineUserInputRequest)
    if (questions.isEmpty()) return merged
    val byId = merged.filter { it.id.isNotBlank() }.associateBy { it.id }
    val previousAnchors = mutableMapOf<String, String>()
    val lastByTurn = mutableMapOf<String, String>()
    previous.forEach { line ->
        if (line.turnId.isNotBlank()) {
            if (isInlineUserInputRequest(line)) previousAnchors[line.id] = lastByTurn[line.turnId].orEmpty()
            if (line.id.isNotBlank()) lastByTurn[line.turnId] = line.id
        }
    }
    val placed = mutableMapOf<String, MutableList<ChatLine>>()
    val moved = mutableSetOf<String>()
    questions.forEach { question ->
        val anchorId = question.afterId.ifBlank { previousAnchors[question.id].orEmpty() }
        val anchor = byId[anchorId]
        if (anchor != null && anchor.id != question.id && anchor.turnId.isNotBlank() &&
            (question.turnId.isBlank() || question.turnId == anchor.turnId)) {
            placed.getOrPut(anchorId) { mutableListOf() }.add(question.copy(
                turnId = anchor.turnId, afterId = anchorId))
            moved += question.id
        }
    }
    // Guard malformed/self-referential cached anchors: every row must remain visible once.
    val emitted = mutableSetOf<String>()
    return buildList {
        fun emit(line: ChatLine) {
            if (line.id.isNotBlank() && !emitted.add(line.id)) return
            add(line)
            placed[line.id].orEmpty().forEach(::emit)
        }
        merged.filter { it.id !in moved }.forEach(::emit)
        questions.filter { it.id !in emitted }.forEach(::emit)
    }
}

internal fun processStepType(item: ChatLine): String {
    if (item.role == "assistant") return item.stage.ifBlank { "进度说明" }
    if (item.role != "tool") return item.stage.ifBlank { "执行步骤" }
    return when (item.toolType) {
        "commandExecution" -> commandExecutionCategory(item.stage)
        "fileChange" -> "文件变更"
        "mcpToolCall" -> item.stage.ifBlank { "MCP 工具" }
        "dynamicToolCall" -> item.stage.ifBlank { "动态工具" }
        "webSearch" -> "网页搜索"
        "plan" -> "执行计划"
        "reasoning" -> "思考摘要"
        else -> when {
            item.isReasoningSummary -> "思考摘要"
            item.stage == "文件变更" -> "文件变更"
            item.stage == "执行计划" -> "执行计划"
            item.stage == "工具进度" -> "工具进度"
            item.stage.startsWith("搜索：") -> "网页搜索"
            item.stage.isBlank() || item.stage.startsWith("{") || item.stage.contains('\n') -> "终端命令"
            else -> commandExecutionCategory(item.stage)
                .takeUnless { it == "终端命令" } ?: item.stage
        }
    }
}

internal fun commandExecutionCategory(command: String): String {
    val lowered = command.lowercase(Locale.ROOT)
    val tokens = lowered.split(Regex("[\\s;&|()]+"))
        .map { it.trim('"', '\'', '`').substringAfterLast('/') }
    fun hasCommand(vararg names: String) = tokens.any { it in names }
    val usesBuildTool = hasCommand("gradle", "gradlew", "mvn", "mvnw", "npm", "pnpm", "yarn", "cargo", "go", "make")
    val testTask = tokens.any { token ->
        val task = token.substringAfterLast(':')
        task in setOf("pytest", "tox", "unittest", "test", "check", "lint", "verify") ||
            task.startsWith("test") || task.startsWith("lint") || task.startsWith("check")
    }
    val buildTask = tokens.any { token ->
        val task = token.substringAfterLast(':')
        task in setOf("build", "assemble", "compile", "package", "bundle", "release") ||
            task.startsWith("build") || task.startsWith("assemble") || task.startsWith("compile")
    }
    return when {
        hasCommand("pytest", "tox", "unittest") || usesBuildTool && testTask -> "运行测试"
        usesBuildTool && buildTask -> "项目构建"
        hasCommand("git") -> "Git 操作"
        hasCommand("rg", "grep", "egrep", "fgrep", "ag") -> "搜索内容"
        hasCommand("find", "fd", "locate") -> "查找文件"
        hasCommand("docker", "podman", "kubectl", "helm") -> "容器操作"
        hasCommand("systemctl", "service", "pm2", "supervisorctl") -> "服务管理"
        hasCommand("curl", "wget", "http") -> "网络请求"
        hasCommand("cat", "sed", "awk", "head", "tail", "less", "bat") -> "读取文件"
        hasCommand("cp", "mv", "rm", "mkdir", "touch", "tee", "apply_patch") ||
            lowered.contains("write_text(") || lowered.contains("outputstream") -> "文件操作"
        hasCommand("ps", "top", "df", "du", "free", "hostname", "uptime", "ss", "lsblk") -> "系统检查"
        hasCommand("python", "python3", "node", "bash", "sh", "java") -> "运行脚本"
        command.isBlank() || command == "命令执行" -> "终端命令"
        else -> "终端命令"
    }
}

/** Group adjacent steps of the same kind while preserving the original execution order. */
internal fun groupProcessSteps(items: List<ChatLine>): List<ProcessStepGroup> {
    val groups = mutableListOf<ProcessStepGroup>()
    visibleProcessItems(items).forEach { item ->
        val type = processStepType(item)
        val last = groups.lastOrNull()
        if (last?.type == type) groups[groups.lastIndex] = last.copy(items = last.items + item)
        else groups += ProcessStepGroup(type, listOf(item))
    }
    return groups
}

internal fun processTimelineEntries(items: List<ChatLine>): List<ProcessTimelineEntry> {
    val entries = mutableListOf<ProcessTimelineEntry>()
    visibleProcessItems(items).forEach { item ->
        val progress = item.role == "assistant"
        if (entries.lastOrNull()?.progress == progress) {
            val last = entries.removeAt(entries.lastIndex)
            entries += last.copy(items = last.items + item)
        } else {
            entries += ProcessTimelineEntry(progress, listOf(item))
        }
    }
    return entries
}

/** Collapse adjacent error rows with the same stage into one expandable record. */
internal fun groupChatErrors(lines: List<ChatLine>): List<ChatLine> {
    val result = mutableListOf<ChatLine>()
    lines.forEach { line ->
        if (line.role != "error") {
            result += line
            return@forEach
        }
        val previous = result.lastOrNull()
        if (previous?.role == "errorGroup" && previous.stage == line.stage) {
            result[result.lastIndex] = previous.copy(
                processItems = previous.processItems + line
            )
        } else if (previous?.role == "error" && previous.stage == line.stage) {
            result[result.lastIndex] = ChatLine(
                role = "errorGroup",
                text = "",
                id = "errorGroup:${previous.id}",
                turnId = previous.turnId,
                stage = previous.stage,
                processItems = listOf(previous, line)
            )
        } else {
            result += line
        }
    }
    return result
}

/** One expanded answer per turn; preceding commentary, tools and in-thread questions share a folded record.
 * Older servers omit phase, so their last non-commentary message is the answer. */
internal fun foldCompletedProcessLines(source: List<ChatLine>, activeTurnId: String?, threadRunning: Boolean): List<ChatLine> {
    val lines = visibleProcessItems(source)
    val turns = lines.withIndex().filter { it.value.turnId.isNotBlank() }.groupBy { it.value.turnId }
    val answers = turns.mapValues { (_, rows) ->
        val candidates = rows.filter { it.value.role == "assistant" &&
            (it.value.text.isNotBlank() || it.value.images.isNotEmpty() || it.value.questions.isNotEmpty()) }
        (candidates.lastOrNull { it.value.phase == "final_answer" }
            ?: candidates.lastOrNull { it.value.phase != "commentary" })?.index
    }
    fun fold(index: Int, line: ChatLine): Boolean = line.turnId.isNotBlank() &&
        (line.role == "tool" || isInlineUserInputRequest(line) ||
            line.role == "assistant" && line.questions.isEmpty() && answers[line.turnId] != index)
    val groups = lines.withIndex().filter { fold(it.index, it.value) }.groupBy { it.value.turnId }
    val firstIndices = groups.mapValues { (_, rows) -> rows.first().index }
    // Some server snapshots briefly report a running thread before the active turn
    // ID has caught up with the streamed items. In that window, the latest recorded
    // turn is the only safe candidate to show as active.
    val activeProcessTurnId = activeTurnId?.takeIf { it in groups }
        ?: if (threadRunning) groups.maxByOrNull { (_, rows) -> rows.last().index }?.key else null
    return lines.mapIndexedNotNull { index, line ->
        if (!fold(index, line)) line
        else if (firstIndices[line.turnId] == index) ChatLine(
            role = "thought", text = "", id = "thought:${line.turnId}", turnId = line.turnId,
            stage = "执行记录", status = when {
                threadRunning && line.turnId == activeProcessTurnId -> "inProgress"
                else -> groups.getValue(line.turnId).map { it.value.status }
                    .firstOrNull { it in setOf("failed", "interrupted", "declined") }
                    ?: if (groups.getValue(line.turnId).any { isInlineUserInputRequest(it.value) && it.value.status == "pending" }) "pending"
                    else "completed"
            },
            processItems = groups.getValue(line.turnId).map { it.value }
        ) else null
    }
}

/** Keep a live execution record at the reading edge when a newer message was queued.
 *
 * A queued submission is a newer user action, but it has not started a turn yet.
 * The live record is still the thing currently happening, so it belongs at the
 * reading edge until completion.
 */
internal fun placeActiveProcessAtReadingEdge(
    lines: List<ChatLine>, activeTurnId: String?, threadRunning: Boolean
): List<ChatLine> {
    if (!threadRunning) return lines
    val index = lines.indexOfLast {
        it.role == "thought" && it.status == "inProgress" &&
            (activeTurnId.isNullOrBlank() || it.turnId == activeTurnId)
    }
    if (index < 0 || index == lines.lastIndex) return lines
    return lines.toMutableList().apply { add(removeAt(index)) }
}

/** Called after folding: progress, streaming and interactive questions have no copy action. */
internal fun assistantReplyCanCopy(line: ChatLine, activeTurnId: String?, threadRunning: Boolean): Boolean =
    line.role == "assistant" && line.phase != "commentary" && !line.streaming && line.questions.isEmpty() &&
        line.text.isNotBlank() && !(threadRunning && (activeTurnId.isNullOrBlank() || line.turnId == activeTurnId))

internal fun reasoningSummaryActive(line: ChatLine, activeTurnId: String?): Boolean =
    line.isReasoningSummary && line.turnId.isNotBlank() && line.turnId == activeTurnId

internal fun requestChatLine(request: JSONObject): ChatLine {
    val params = request.optJSONObject("params") ?: JSONObject()
    val input = request.text("method") == "item/tool/requestUserInput"
    val questions = params.optJSONArray("questions") ?: JSONArray()
    val text = if (input) (0 until questions.length()).mapNotNull { i -> questions.optJSONObject(i)?.text("question") }.joinToString("\n\n")
        else listOf(params.text("command"), params.text("reason"), params.text("cwd")).filter { it.isNotBlank() }.joinToString("\n")
    val parsedQuestions = if (input) (0 until questions.length()).mapNotNull { i ->
        val question = questions.optJSONObject(i) ?: return@mapNotNull null
        val options = question.optJSONArray("options") ?: JSONArray()
        ChatQuestion(question.text("question"),
            (0 until options.length()).mapNotNull { options.optJSONObject(it)?.text("label") },
            (0 until options.length()).mapNotNull { options.optJSONObject(it)?.text("description") },
            question.optBoolean("isSecret"))
    } else emptyList()
    return ChatLine("request", text, "request:" + request.opt("id"), params.text("turnId"),
        afterId = params.text("itemId").takeIf(String::isNotBlank)?.let { "tool:$it" }.orEmpty(),
        stage = if (input) "等待你的回答" else "请求执行审批", status = "pending", questions = parsedQuestions)
}

/** Shared by the live event path and regression checks; history uses parseChatItem. */
internal fun applyChatNotification(current: List<ChatLine>, method: String, params: JSONObject): List<ChatLine> {
    val turnId = params.text("turnId")
    val itemId = params.text("itemId")
    fun put(line: ChatLine): List<ChatLine> {
        val source = params.optJSONObject("andriOrigin")
        val previous = current.firstOrNull { it.id == line.id }
            ?: current.firstOrNull { it.turnId == turnId && it.isMonitorActivity && line.role != "user" }
        return upsertChat(current, line.copy(turnId = turnId,
            origin = line.origin.ifBlank { source?.text("kind").orEmpty().ifBlank { previous?.origin.orEmpty() } },
            originSummary = line.originSummary.ifBlank { source?.text("summary").orEmpty().ifBlank { previous?.originSummary.orEmpty() } },
            monitorEventId = line.monitorEventId.ifBlank { source?.text("eventId").orEmpty().ifBlank { previous?.monitorEventId.orEmpty() } }))
    }
    return when (method) {
        "item/started", "item/completed" -> {
            val item = params.optJSONObject("item") ?: return current
            val line = parseChatItem(item) ?: return current
            val existing = current.firstOrNull { it.id == line.id }
            put(line.copy(streaming = line.role == "assistant" && method == "item/started",
                status = item.text("status").ifBlank { if (method == "item/started") "inProgress" else "completed" },
                text = toolEventDisplayText(item, line, existing),
                phase = line.phase.ifBlank { existing?.phase.orEmpty() }))
        }
        "item/agentMessage/delta" -> {
            if (itemId.isBlank()) return current
            val previous = current.firstOrNull { it.id == itemId } ?: ChatLine("assistant", "", itemId)
            put(previous.copy(text = previous.text + params.text("delta"), streaming = true))
        }
        "item/commandExecution/outputDelta", "item/fileChange/outputDelta",
        "item/reasoning/summaryTextDelta", "item/plan/delta", "item/mcpToolCall/progress" -> {
            if (itemId.isBlank()) return current
            val roleTitle = when (method) {
                "item/reasoning/summaryTextDelta" -> "思考摘要"
                "item/plan/delta" -> "执行计划"
                "item/mcpToolCall/progress" -> "工具进度"
                "item/fileChange/outputDelta" -> "文件变更"
                else -> "命令执行"
            }
            val previous = current.firstOrNull { it.id == "tool:$itemId" }
                ?: ChatLine("tool", "", "tool:$itemId", stage = roleTitle, toolType = when (method) {
                    "item/commandExecution/outputDelta" -> "commandExecution"
                    "item/fileChange/outputDelta" -> "fileChange"
                    "item/reasoning/summaryTextDelta" -> "reasoning"
                    "item/plan/delta" -> "plan"
                    else -> "mcpToolCall"
                })
            val delta = if (method == "item/mcpToolCall/progress") params.text("message") + "\n" else params.text("delta")
            val part = if (method == "item/reasoning/summaryTextDelta") params.optInt("summaryIndex", 0) else 0
            // summaryPartAdded itself has no text; use its index only when text arrives.
            val commandOutput = method == "item/commandExecution/outputDelta"
            val separator = when {
                commandOutput && previous.afterId != "command-output" && previous.text.isNotEmpty() -> "\n"
                part > 0 && previous.afterId != part.toString() && previous.text.isNotEmpty() -> "\n\n"
                else -> ""
            }
            put(previous.copy(text = previous.text + separator + delta, status = "inProgress",
                afterId = if (commandOutput) "command-output" else part.toString()))
        }
        "turn/plan/updated" -> {
            val plan = params.optJSONArray("plan") ?: JSONArray()
            val text = (0 until plan.length()).mapNotNull { index -> plan.optJSONObject(index)?.let { step ->
                val state = when (step.text("status")) { "completed" -> "✓"; "inProgress" -> "●"; else -> "○" }
                "$state ${step.text("step")}"
            } }.joinToString("\n")
            put(ChatLine("tool", listOf(params.text("explanation"), text).filter { it.isNotBlank() }.joinToString("\n"),
                "plan:$turnId", stage = "执行计划", status = "inProgress", toolType = "plan"))
        }
        "turn/completed" -> current.map { line ->
            val turn = params.optJSONObject("turn")
            val source = params.optJSONObject("andriOrigin") ?: turn?.optJSONObject("andriOrigin")
            if (line.turnId == turn?.text("id")) line.copy(streaming = false,
                status = if (line.status == "inProgress") turn.text("status") else line.status,
                origin = line.origin.ifBlank { if (line.role != "user") source?.text("kind").orEmpty() else "" },
                originSummary = line.originSummary.ifBlank { if (line.role != "user") source?.text("summary").orEmpty() else "" },
                monitorEventId = line.monitorEventId.ifBlank { if (line.role != "user") source?.text("eventId").orEmpty() else "" }) else line
        }
        else -> current
    }
}
