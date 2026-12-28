package com.codexserver.mobile

import org.junit.Assert.*
import org.junit.Test

class ToolStepPresentationCheck {
    private fun tool(id: String, status: String) = ChatLine("tool", "output\n退出码：${if (status == "failed") 2 else 0}", id, "turn",
        stage = "./gradlew check\nsecond command", status = status, toolType = "commandExecution")

    @Test fun countsUseOnlyRealCallsAndNeverInventUnreceivedSteps() {
        val items = listOf(tool("ok", "completed"), tool("bad", "failed"), tool("live", "inProgress"),
            tool("wait", "pending"), ChatLine("assistant", "解释", "p"),
            tool("reason", "completed").copy(toolType = "reasoning"))
        assertEquals(ToolGroupProgress(2, 4, 1, true), toolGroupProgress(items))
        assertEquals(ToolGroupProgress(0, 0, 0, false), toolGroupProgress(emptyList()))
    }

    @Test fun foldedGroupHidesAllRowsIncludingCurrentCallsAndFailures() {
        val items = listOf(tool("bad", "failed"), tool("ok", "completed"), tool("live", "inProgress"))
        assertTrue(displayedToolSteps(items, false, false).isEmpty())
        assertTrue(displayedToolSteps(items, false, true).isEmpty())
        assertTrue(displayedToolSteps(items.dropLast(1), false, false).isEmpty())
    }

    @Test fun foldedSummaryDescribesRunningWorkAheadOfQueuedOrCompletedCalls() {
        val reading = tool("reading", "inProgress").copy(stage = "cat README.md")
        val queued = tool("queued", "pending").copy(stage = "./gradlew assembleDebug")
        val completed = tool("done", "completed").copy(stage = "git status")
        assertEquals("读取文件内容", toolGroupStatusLabel(listOf(reading, queued, completed)))
        assertEquals("等待执行：构建项目", toolGroupStatusLabel(listOf(queued, completed)))
        assertEquals("已完成", toolGroupStatusLabel(listOf(completed)))
        assertEquals("已中断", toolGroupStatusLabel(listOf(reading.copy(status = "interrupted"))))
    }

    @Test fun summaryDistinguishesReceivedStepsFromAnEstimateAndPreservesFailures() {
        val items = listOf(
            tool("ok", "completed"),
            tool("exit", "completed").copy(text = "error\n退出码：2"),
            tool("live", "inProgress").copy(stage = "cat README.md"),
            tool("wait", "pending").copy(stage = "git status"),
            tool("interrupted", "interrupted"),
            tool("declined", "declined"),
            tool("unknown", ""),
            ChatLine("assistant", "解释", "narration"),
        )
        val summary = toolGroupSummary(items)
        assertEquals(7, summary.total)
        assertEquals(4, summary.finished)
        assertEquals(1, summary.completed)
        assertEquals(1, summary.failed)
        assertEquals(1, summary.running)
        assertEquals(1, summary.pending)
        assertEquals(1, summary.interrupted)
        assertEquals(1, summary.declined)
        assertEquals(1, summary.unknown)
        assertEquals("执行中", summary.state)
        assertEquals("读取文件内容", summary.activeTitle)
        assertEquals("completed", items[1].status)
    }

    @Test fun terminalAndUnknownStatesNeverPretendToBeSuccessful() {
        assertEquals("有失败步骤", toolGroupSummary(listOf(tool("bad", "failed"))).state)
        assertEquals("有拒绝步骤", toolGroupSummary(listOf(tool("no", "declined"))).state)
        assertEquals("已中断", toolGroupSummary(listOf(tool("stop", "interrupted"))).state)
        assertEquals("状态待同步", toolGroupSummary(listOf(tool("unknown", ""))).state)
        assertEquals("状态待同步", toolGroupSummary(emptyList()).state)
        assertEquals("步骤已完成", toolGroupSummary(listOf(tool("done", "completed"))).state)
        assertEquals("有失败步骤", toolGroupStatusLabel(listOf(tool("bad", "failed"))))
        assertEquals("待同步", toolStepStateLabel("unrecognized"))
    }

    @Test fun queuedStepIsNotClaimedToBeExecuting() {
        val summary = toolGroupSummary(listOf(tool("wait", "pending").copy(stage = "git status")))
        assertEquals(0, summary.finished)
        assertEquals(0, summary.running)
        assertEquals("等待执行", summary.state)
        assertEquals("检查或更新 Git 仓库", summary.activeTitle)
    }

    @Test fun failureFilterPreservesChronologicalOrderAndOriginalData() {
        val items = listOf(tool("ok", "completed"), tool("bad1", "failed"), tool("live", "inProgress"), tool("bad2", "failed"))
        assertEquals(items, displayedToolSteps(items, true, false))
        assertEquals(listOf(items[1], items[3]), displayedToolSteps(items, true, true))
        assertEquals(listOf("ok", "bad1", "live", "bad2"), items.map { it.id })
    }

    @Test fun taskLabelDescribesTheActionAndExitCodeIsNeverFabricated() {
        val item = tool("bad", "failed")
        assertEquals("运行测试与检查", toolStepTitle(item))
        assertEquals("2", toolStepExitCode(item))
        assertEquals("-1", toolStepExitCode(item.copy(text = "log\n[退出码 -1]")))
        assertNull(toolStepExitCode(item.copy(text = "退出码也许是2，但没有真实状态")))
        assertNull(toolStepExitCode(item.copy(text = "failed")))
    }

    @Test fun wrappedCommandsAreDescribedWithoutLeakingShellOrCode() {
        val commands = mapOf(
            "/bin/bash -lc \"rg -n '65|0.65|18.dp' app/src/MainActivity.kt\"" to "搜索项目内容",
            "/bin/bash -lc \"ps -eo pid,etime,stat,comm\"" to "检查系统与运行状态",
            "/bin/bash -lc \"cat codex/verification.json\"" to "读取文件内容",
            "/bin/bash -lc './gradlew :app:assembleRelease'" to "构建项目",
            "python3 codex/publish-0.1.112.py" to "运行发布脚本",
            "unknown-command --token secret" to "执行终端任务"
        )
        commands.forEach { (command, title) ->
            val item = tool("command", "completed").copy(stage = command)
            assertEquals(command, title, toolStepTitle(item))
            assertEquals(command, item.stage)
        }
        assertEquals("修改项目文件", toolStepTitle(tool("file", "completed").copy(toolType = "fileChange")))
        assertEquals("执行工具任务", toolStepTitle(tool("mcp", "completed").copy(toolType = "mcpToolCall", stage = "functions · exec")))
    }

    @Test fun groupLabelStaysReadableAndNeverIncludesRawCommands() {
        val items = listOf(tool("1", "completed").copy(stage = "rg foo ."),
            tool("2", "completed").copy(stage = "cat build.gradle.kts"),
            tool("3", "completed").copy(stage = "git status"))
        assertEquals("内容搜索、文件读取等", toolGroupTitle(items))
        assertEquals("工具任务", toolGroupTitle(emptyList()))
    }

    @Test fun expandedOutputRetainsEveryLineIncludingCrLfAndTrailingBlankLines() {
        val log = (1..100).joinToString("\r\n") { "line $it" } + "\r\n"
        assertEquals((1..100).map { "line $it" } + "", toolOutputDisplayLines(log))
        assertEquals(listOf("", "", ""), toolOutputDisplayLines("\n\n"))
        assertEquals(listOf("single"), toolOutputDisplayLines("single"))
        assertEquals(listOf(""), toolOutputDisplayLines(""))
    }

    @Test fun longRowsRetainAllContentAndCopySource() {
        val log = "}".repeat(100000) + "\nactual error\n退出码：2"
        val item = tool("bad", "failed").copy(text = log)
        val rows = toolOutputDisplayLines(toolStepOutput(item))
        assertEquals("}".repeat(100000), rows.dropLast(2).joinToString(""))
        assertEquals(listOf("actual error", "退出码：2"), rows.takeLast(2))
        assertTrue(rows.all { it.length <= 4096 })
        assertEquals(log, toolStepOutput(item))
        assertEquals(log.length, item.text.length)
    }

    @Test fun splittingLongRowsKeepsEmojiIntactAtChunkBoundaries() {
        val line = "a".repeat(4095) + "😀" + "b".repeat(4096)
        val rows = toolOutputDisplayLines(line)
        assertEquals(line, rows.joinToString(""))
        assertTrue(rows.all { it.length <= 4096 })
        assertFalse(rows.any { it.lastOrNull()?.isHighSurrogate() == true || it.firstOrNull()?.isLowSurrogate() == true })
    }

    @Test fun longWrappedCommandsRetainTheirFinalCodeAndClosingMarker() {
        val script = "cat > sample.kt <<EOF\n" + "val value = 1\n".repeat(2000) + "EOF\nexit 0"
        assertEquals(script, unwrapToolShell("/bin/bash -lc '$script'"))
        assertEquals(script, unwrapToolShell(script))
    }

    @Test fun completedCommandsWithNonzeroExitAreFailuresInPresentationOnly() {
        val raw = tool("exit", "completed").copy(text = "error\n退出码：2")
        assertEquals("failed", toolStepStatus(raw))
        assertEquals(ToolGroupProgress(1, 1, 1, false), toolGroupProgress(listOf(raw)))
        assertEquals("completed", raw.status)
    }

    @Test fun outputRemovesOnlyAnExactLeadingCommandAndRetainsExitMetadata() {
        val item = tool("bad", "failed").copy(stage = "git status", text = "git status\nerror\n退出码：2")
        assertEquals("error\n退出码：2", toolStepOutput(item))
        assertEquals("git status is an output", toolStepOutput(item.copy(text = "git status is an output")))
    }
}
