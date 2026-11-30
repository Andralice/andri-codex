package com.codexserver.mobile

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class ConversationPreloadCheck {
    @Test fun arrivalsDuringSlowReadAreMergedAndLoadedSerially() = runBlocking {
        val target = Any()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val done = CompletableDeferred<Unit>()
        val loaded = mutableListOf<String>()
        var concurrent = 0
        var maximum = 0
        val queue = ConversationPreloadQueue<Any>(this, { it === target }) { _, id ->
            concurrent++
            maximum = maxOf(maximum, concurrent)
            if (id == "slow") { started.complete(Unit); release.await() }
            loaded += id
            concurrent--
            if (id == "new-b") done.complete(Unit)
        }
        try {
            queue.enqueue(target, listOf("slow"))
            withTimeout(2_000) { started.await() }
            queue.enqueue(target, listOf("new-a", "new-b"))
            queue.enqueue(target, listOf("new-a", "new-b"))
            release.complete(Unit)
            withTimeout(2_000) { done.await() }
            assertEquals(listOf("slow", "new-a", "new-b"), loaded)
            assertEquals(1, maximum)
        } finally { queue.cancel() }
    }

    @Test fun replacingConnectionCancelsOldReadsAndRejectsLateOldEnqueues() = runBlocking {
        val old = Any(); val replacement = Any()
        var current = old
        val started = CompletableDeferred<Unit>()
        val done = CompletableDeferred<Unit>()
        val loaded = mutableListOf<String>()
        var cancelled = false
        val queue = ConversationPreloadQueue<Any>(this, { it === current }) { target, id ->
            if (target === old) {
                started.complete(Unit)
                try { awaitCancellation() } finally { cancelled = true }
            }
            loaded += id; done.complete(Unit)
        }
        try {
            queue.enqueue(old, listOf("old", "old-pending"))
            withTimeout(2_000) { started.await() }
            current = replacement
            queue.enqueue(replacement, listOf("new"))
            queue.enqueue(old, listOf("stale"))
            withTimeout(2_000) { done.await() }
            assertTrue(cancelled)
            assertEquals(listOf("new"), loaded)
        } finally { queue.cancel() }
    }

    @Test fun serviceHeartbeatsDiscoverAnOlderNewRunWhileAnotherPreloadIsBusy() = runBlocking {
        val target = Any()
        var time = 0L
        var scans = 0
        val oldStarted = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val newLoaded = CompletableDeferred<Unit>()
        val loaded = mutableListOf<String>()
        val recovery = RunningConversationRecovery(emptySet()) { }
        val ready = mutableSetOf<String>()
        val queue = ConversationPreloadQueue<Any>(this, { it === target }) { _, id ->
            if (id !in ready) {
                if (id == "old-run") { oldStarted.complete(Unit); release.await() }
                loaded += id; ready += id
                if (id == "new-run") newLoaded.complete(Unit)
            }
        }
        val discovery = BackgroundThreadDiscovery<Any>(this, { time }, { it === target })
        fun heartbeat() = discovery.request(target) {
            scans++
            // Complete list includes a running conversation outside the newest five.
            val rows = (1..8).map { CodexThread("recent-$it", "") } +
                listOf(CodexThread("old-run", "", running = true)) +
                if (scans > 1) listOf(CodexThread("new-run", "", running = true)) else emptyList()
            recovery.remember(rows.filter { it.running }.map { it.id })
            queue.enqueue(target, recovery.candidates(rows, 5).filterNot { it in ready })
        }
        try {
            heartbeat()
            withTimeout(2_000) { oldStarted.await() }
            time = 15_000; heartbeat(); yield()
            assertEquals(1, scans)
            time = 30_000; heartbeat(); yield()
            assertEquals(2, scans)
            release.complete(Unit)
            withTimeout(2_000) { newLoaded.await() }
            assertTrue("No foreground callback or manual open is used", "new-run" in loaded)
        } finally { discovery.cancel(); queue.cancel() }
    }

    @Test fun discoveryDoesNotOverlapSlowScansAndContinuesOnLaterHeartbeat() = runBlocking {
        val target = Any(); var time = 0L; var scans = 0
        val started = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val discovery = BackgroundThreadDiscovery<Any>(this, { time }, { it === target })
        try {
            discovery.request(target) { scans++; started.complete(Unit); release.await() }
            withTimeout(2_000) { started.await() }
            time = 60_000
            discovery.request(target, force = true) { scans++ }
            yield(); assertEquals(1, scans)
            release.complete(Unit); yield()
            discovery.request(target) { scans++ }
            yield(); assertEquals(2, scans)
        } finally { discovery.cancel() }
    }

    @Test fun lastRunningConversationSurvivesRecreationEvenWhenFinishedOutsideRecentCache() {
        var saved = emptySet<String>()
        val beforeExit = RunningConversationRecovery(saved) { saved = it }
        beforeExit.remember(listOf("old-finished", "still-running"))
        beforeExit.hydrated("still-running", running = true)
        val afterRestart = RunningConversationRecovery(saved) { saved = it }
        val rows = (1..120).map { CodexThread("recent-$it", "") } +
            listOf(CodexThread("old-finished", "", running = false), CodexThread("still-running", "", running = true))
        val candidates = afterRestart.candidates(rows, 5)
        assertTrue("Finished while disconnected, now outside even the 100-row chat cache", "old-finished" in candidates)
        assertEquals("still-running", candidates.first())
        afterRestart.hydrated("old-finished", running = false)
        assertFalse("old-finished" in saved)
        assertTrue("still-running" in saved)
    }

    @Test fun failedRecoveryIsRetriedOnNextDiscoveryRatherThanAcknowledgedOrSpun() = runBlocking {
        val target = Any(); var time = 0L; var attempts = 0
        var saved = setOf("finished-offline")
        val recovery = RunningConversationRecovery(saved) { saved = it }
        val rows = listOf(CodexThread("finished-offline", ""))
        val attempted = CompletableDeferred<Unit>(); val done = CompletableDeferred<Unit>()
        val queue = ConversationPreloadQueue<Any>(this, { it === target }) { _, id ->
            try {
                attempts++
                if (attempts == 1) throw IOException("temporary read failure")
                recovery.hydrated(id, running = false); done.complete(Unit)
            } catch (_: IOException) { attempted.complete(Unit) }
        }
        val discovery = BackgroundThreadDiscovery<Any>(this, { time }, { it === target })
        fun heartbeat() = discovery.request(target) { queue.enqueue(target, recovery.candidates(rows, 0)) }
        try {
            heartbeat(); withTimeout(2_000) { attempted.await() }; yield()
            assertEquals(1, attempts); assertTrue("finished-offline" in saved)
            time = 30_000; heartbeat()
            withTimeout(2_000) { done.await() }
            assertEquals(2, attempts); assertTrue(saved.isEmpty())
        } finally { discovery.cancel(); queue.cancel() }
    }

    @Test fun completedBackgroundLoadDoesNotEraseLastLeaveRecoveryAfterProcessDeath() {
        var pending = emptySet<String>()
        val lastRunningAtLeave = setOf("completed-in-background")
        val beforeDeath = RunningConversationRecovery(pending) { pending = it }
        beforeDeath.remember(lastRunningAtLeave)
        beforeDeath.hydrated("completed-in-background", running = false)
        assertTrue(pending.isEmpty())
        // The last-leave snapshot lives separately from the acknowledged work queue.
        val recreated = RunningConversationRecovery(pending, lastRunningAtLeave) { pending = it }
        val rows = (1..120).map { CodexThread("recent-$it", "") } + CodexThread("completed-in-background", "")
        assertTrue("completed-in-background" in recreated.candidates(rows, 5))
    }

    @Test fun archivedAndNoLongerVisibleConversationsAreNotResurrected() {
        var saved = setOf("archived", "removed", "visible")
        val recovery = RunningConversationRecovery(saved) { saved = it }
        recovery.forget("archived")
        recovery.retainVisible(setOf("visible"))
        assertEquals(setOf("visible"), saved)
        assertEquals(listOf("visible"), recovery.candidates(listOf(CodexThread("visible", "")), 0))
    }

    @Test fun stoppingDiscoveryAndQueueLeavesNoBackgroundReadsOnDeadConnection() = runBlocking {
        val target = Any(); var connected = true; var scans = 0; var loads = 0
        val started = CompletableDeferred<Unit>(); val cancelled = CompletableDeferred<Unit>()
        val queue = ConversationPreloadQueue<Any>(this, { connected }) { _, _ ->
            loads++; started.complete(Unit)
            try { awaitCancellation() } finally { cancelled.complete(Unit) }
        }
        val discovery = BackgroundThreadDiscovery<Any>(this, { 0L }, { connected })
        queue.enqueue(target, listOf("a", "b")); withTimeout(2_000) { started.await() }
        connected = false; queue.cancel(); discovery.cancel()
        queue.enqueue(target, listOf("c")); discovery.request(target, force = true) { scans++ }
        withTimeout(2_000) { cancelled.await() }
        assertEquals(1, loads); assertEquals(0, scans)
    }
}
