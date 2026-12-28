package com.codexserver.mobile

/** Presentation only: protocol/storage items are never reordered or rewritten. */
internal fun isToolStep(item: ChatLine): Boolean = item.role == "tool" &&
    !item.isReasoningSummary && item.toolType !in setOf("reasoning", "plan") &&
    item.stage != "执行计划" && !item.id.startsWith("history-truncated:")

internal fun toolStepStatus(item: ChatLine): String =
    if (item.status == "completed" && item.toolType == "commandExecution" &&
        toolStepExitCode(item)?.toIntOrNull()?.let { it != 0 } == true) "failed" else item.status

internal data class ToolGroupProgress(val finished: Int, val total: Int, val failed: Int, val running: Boolean)

internal fun toolGroupProgress(items: List<ChatLine>): ToolGroupProgress {
    val tools = items.filter(::isToolStep)
    return ToolGroupProgress(
        finished = tools.count { it.status in setOf("completed", "failed", "interrupted", "declined") },
        total = tools.size,
        failed = tools.count { toolStepStatus(it) == "failed" },
        running = tools.any { it.status in setOf("inProgress", "pending") }
    )
}

/** A snapshot of only the received tool calls, not a forecast of how much work remains. */
internal data class ToolGroupSummary(
    val total: Int,
    val completed: Int,
    val failed: Int,
    val running: Int,
    val pending: Int,
    val interrupted: Int,
    val declined: Int,
    val unknown: Int,
    val activeTitle: String?,
) {
    val finished: Int get() = completed + failed + interrupted + declined
    val state: String get() = when {
        running > 0 -> "执行中"
        pending > 0 -> "等待执行"
        failed > 0 -> "有失败步骤"
        interrupted > 0 -> "已中断"
        declined > 0 -> "有拒绝步骤"
        unknown > 0 || total == 0 -> "状态待同步"
        else -> "步骤已完成"
    }
}

internal fun toolGroupSummary(items: List<ChatLine>): ToolGroupSummary {
    val tools = items.filter(::isToolStep)
    val counts = tools.groupingBy(::toolStepStatus).eachCount()
    fun count(status: String) = counts[status] ?: 0
    val active = tools.lastOrNull { it.status == "inProgress" }
        ?: tools.lastOrNull { it.status == "pending" }
    return ToolGroupSummary(
        total = tools.size,
        completed = count("completed"),
        failed = count("failed"),
        running = count("inProgress"),
        pending = count("pending"),
        interrupted = count("interrupted"),
        declined = count("declined"),
        unknown = tools.size - listOf("completed", "failed", "inProgress", "pending", "interrupted", "declined").sumOf(::count),
        activeTitle = active?.let(::toolStepTitle),
    )
}

internal fun toolStepStateLabel(status: String): String = when (status) {
    "inProgress" -> "执行中"
    "pending" -> "等待"
    "completed" -> "完成"
    "failed" -> "失败"
    "interrupted" -> "中断"
    "declined" -> "拒绝"
    else -> "待同步"
}

/** Describe the active call, even while its group is folded. Queued calls do not
 * replace an actually running call; a later completed call is not current work. */
internal fun toolGroupStatusLabel(items: List<ChatLine>): String {
    val summary = toolGroupSummary(items)
    return when {
        summary.running > 0 -> summary.activeTitle.orEmpty()
        summary.pending > 0 -> "等待执行：${summary.activeTitle.orEmpty()}"
        summary.failed > 0 -> "有失败步骤"
        summary.interrupted > 0 -> "已中断"
        summary.declined > 0 -> "有拒绝步骤"
        summary.unknown > 0 || summary.total == 0 -> "状态待同步"
        else -> "已完成"
    }
}

internal fun toolStepExitCode(item: ChatLine): String? =
    Regex("(?m)^\\s*\\[?退出码\\s*[:：]?\\s*(-?\\d+)\\]?\\s*$")
        .findAll(item.text).lastOrNull()?.groupValues?.get(1)

/** Shell text is detail, never a task label. No protocol or stored messages are rewritten. */
internal fun toolStepTitle(item: ChatLine): String {
    if (item.toolType == "commandExecution") {
        val command = unwrapToolShell(item.stage)
        val category = commandExecutionCategory(command)
        val scriptName = shellDisplayWords(command).drop(1).firstOrNull {
            it.endsWith(".py") || it.endsWith(".sh") || it.endsWith(".js") || it.endsWith(".cjs")
        }?.substringAfterLast('/').orEmpty().lowercase()
        return when {
            category == "运行测试" -> "运行测试与检查"
            category == "项目构建" -> "构建项目"
            category == "Git 操作" -> "检查或更新 Git 仓库"
            category == "搜索内容" -> "搜索项目内容"
            category == "查找文件" -> "查找项目文件"
            category == "读取文件" -> "读取文件内容"
            category == "文件操作" -> "更新项目文件"
            category == "系统检查" -> "检查系统与运行状态"
            category == "网络请求" -> "请求网络资源"
            category == "容器操作" -> "检查或管理容器"
            category == "服务管理" -> "检查或管理服务"
            scriptName.contains("publish") -> "运行发布脚本"
            scriptName.contains("verify") || scriptName.contains("check") -> "运行校验脚本"
            scriptName.contains("test") -> "运行测试脚本"
            category == "运行脚本" -> "运行项目脚本"
            else -> "执行终端任务"
        }
    }
    if (item.toolType == "fileChange") return "修改项目文件"
    if (item.toolType == "webSearch") return "搜索网页资料"
    val tool = item.stage.lowercase()
    return when {
        "apply_patch" in tool || "edit_file" in tool || "write_file" in tool -> "修改项目文件"
        "read_file" in tool || "read_resource" in tool -> "读取文件内容"
        "search" in tool -> "搜索相关资料"
        "browser" in tool || "workspace_open" in tool -> "查看与检查页面"
        "image" in tool -> "处理图片任务"
        "wait" in tool -> "等待任务完成"
        else -> "执行工具任务"
    }
}

internal fun toolGroupTitle(items: List<ChatLine>): String = items.filter(::isToolStep)
    .map(::toolStepTitle).distinct().let { titles ->
        if (titles.size <= 1) titles.joinToString("") else titles.take(2).joinToString("、") { title ->
            when (title) {
                "运行测试与检查", "运行测试脚本" -> "测试检查"
                "构建项目" -> "项目构建"
                "检查或更新 Git 仓库" -> "Git 操作"
                "搜索项目内容", "搜索相关资料" -> "内容搜索"
                "查找项目文件" -> "文件查找"
                "读取文件内容" -> "文件读取"
                "更新项目文件", "修改项目文件" -> "文件修改"
                "检查系统与运行状态" -> "系统检查"
                "请求网络资源" -> "网络请求"
                "检查或管理容器" -> "容器管理"
                "检查或管理服务" -> "服务管理"
                "运行发布脚本" -> "发布任务"
                "运行校验脚本" -> "校验任务"
                "运行项目脚本" -> "项目脚本"
                "执行终端任务" -> "终端任务"
                "搜索网页资料" -> "网页搜索"
                "查看与检查页面" -> "页面检查"
                "处理图片任务" -> "图片处理"
                "等待任务完成" -> "等待任务"
                else -> "工具任务"
            }
        } + if (titles.size > 2) "等" else ""
    }.ifBlank { "工具任务" }

/** An optional filename helps distinguish repeated reads, without exposing a shell fragment. */
internal fun toolStepSubject(item: ChatLine): String? {
    if (item.toolType != "commandExecution") return null
    val command = unwrapToolShell(item.stage)
    if (commandExecutionCategory(command) !in setOf("读取文件", "搜索内容", "查找文件", "文件操作")) return null
    val path = shellDisplayWords(command).drop(1).lastOrNull { word ->
        !word.startsWith('-') && word.length <= 180 &&
            Regex("^[\\p{L}\\p{N}_./@ +:-]+$").matches(word) &&
            (word.contains('/') || Regex(".+\\.(kt|java|py|js|ts|tsx|json|md|txt|xml|yml|yaml|kts|gradle|sh)$").matches(word))
    } ?: return null
    return path.trimEnd('/').substringAfterLast('/').take(44).takeIf { it.isNotBlank() && it != "." }
}

/** A small shell lexer for display classification only: never execute, expand or interpret input. */
internal fun shellDisplayWords(value: String, maxChars: Int = 16_384): List<String> {
    val words = mutableListOf<String>()
    val token = StringBuilder()
    var quote: Char? = null
    var escape = false
    fun flush() { if (token.isNotEmpty()) { words += token.toString(); token.setLength(0) } }
    value.take(maxChars).forEach { char ->
        when {
            escape -> { token.append(char); escape = false }
            char == '\\' && quote != '\'' -> escape = true
            quote != null -> if (char == quote) quote = null else token.append(char)
            char == '\'' || char == '"' -> quote = char
            char.isWhitespace() -> flush()
            else -> token.append(char)
        }
    }
    if (escape) token.append('\\')
    flush()
    return words
}

internal fun unwrapToolShell(value: String): String {
    var command = value
    repeat(3) {
        // This path supplies the actual command viewer as well as labels. Its parser must
        // not silently shorten a long script inside a bash/sh wrapper.
        val words = shellDisplayWords(command, maxChars = command.length)
        val shell = words.firstOrNull()?.substringAfterLast('/').orEmpty()
        val commandFlag = words.indexOfFirst { it in setOf("-c", "-lc", "-cl", "--command") }
        if (shell in setOf("bash", "sh", "zsh", "dash") && commandFlag in 1 until words.lastIndex) {
            command = words[commandFlag + 1]
        } else return command
    }
    return command
}

internal fun toolStepOutput(item: ChatLine): String {
    val command = item.stage.takeIf { item.toolType == "commandExecution" && it != "命令执行" }.orEmpty()
    return if (command.isNotBlank() && item.text.startsWith(command + "\n"))
        item.text.removePrefix(command).trimStart('\r', '\n') else item.text
}

/** All lines remain reachable. Bound pathological text rows without dropping content or
 * splitting a UTF-16 surrogate pair; lazy rendering keeps large logs out of text layout. */
internal fun toolOutputDisplayLines(text: String): List<String> = buildList {
    text.lineSequence().forEach { line ->
        var start = 0
        while (line.length - start > 4096) {
            var end = start + 4096
            if (line[end - 1].isHighSurrogate() && line[end].isLowSurrogate()) end--
            add(line.substring(start, end))
            start = end
        }
        add(line.substring(start))
    }
}

internal fun displayedToolSteps(items: List<ChatLine>, expanded: Boolean, failedOnly: Boolean): List<ChatLine> = when {
    !expanded -> emptyList()
    failedOnly -> items.filter { isToolStep(it) && toolStepStatus(it) == "failed" }
    else -> items.filter(::isToolStep)
}
