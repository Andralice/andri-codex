package com.codexserver.mobile

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class TurnAcceptanceCheck {
    @Test fun acceptedTurnIsNotLostWhenConcurrentReadAdvancesRevision() {
        val reads = ThreadReadState()
        val startRevision = reads.revision("thread")
        reads.changed("thread")

        assertFalse(reads.accepts("thread", startRevision))
        assertTrue(TurnAcceptanceState().accept("thread", "accepted-turn", ""))
    }

    @Test fun completionBeforeStartResponsePreventsResurrectingTheTurn() {
        val state = TurnAcceptanceState()
        state.rememberCompleted("thread", "short-turn")

        assertFalse(state.accept("thread", "short-turn", ""))
        assertTrue(state.accept("thread", "next-turn", ""))
    }

    @Test fun acceptedTurnDoesNotReplaceAnotherTurnAlreadyRunning() {
        assertFalse(TurnAcceptanceState().accept("thread", "new-turn", "other-active-turn"))
        assertTrue(TurnAcceptanceState().accept("thread", "same-turn", "same-turn"))
        assertFalse(TurnAcceptanceState().accept("thread", "", "other-active-turn"))
        assertFalse(TurnAcceptanceState().accept("thread", "", ""))
    }

    @Test fun automaticAndManualQueueStartsShareTheAcceptedTurnTransition() {
        val source = File("app/src/main/java/com/codexserver/mobile/MobileViewModel.kt").readText()
        val automaticQueue = source.substringAfter("private fun startNativeQueueIfIdle")
            .substringBefore("fun startQueuedTask")
        val manualQueue = source.substringAfter("fun startQueuedTask")
            .substringBefore("fun stop()")

        assertTrue(automaticQueue.contains("confirmStartedTurn(id, turnId, startRevision)"))
        assertTrue(manualQueue.contains("confirmStartedTurn(id, turnId, startRevision)"))
        assertTrue(TurnAcceptanceState().accept("thread", "queued-turn", ""))
    }

    @Test fun bottomHintCoversSendingQueuedAndAcceptedWaitingStates() {
        assertEquals("正在发送消息…", chatBottomProgressLabel(true, false, false, false, ""))
        assertEquals("正在启动排队任务…", chatBottomProgressLabel(false, true, false, false, ""))
        assertEquals("已接收，等待 Andri 开始处理…", chatBottomProgressLabel(false, false, true, false, ""))
        assertEquals("读取 app-server 状态", chatBottomProgressLabel(false, false, true, false, "读取 app-server 状态"))
        assertEquals("", chatBottomProgressLabel(false, false, true, true, "当前步骤"))
        assertEquals("", chatBottomProgressLabel(false, false, false, false, ""))
    }
}
