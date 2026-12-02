package com.codexserver.mobile

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class UpdateTransferCheck {
    private fun bytes(size: Int = 512 * 1024) = ByteArray(size) { (it * 31 + it / 251).toByte() }
    private fun info(data: ByteArray) = UpdateInfo(110, "0.1.109", SshCodexClient.RELEASE_ROOT + "fixture.apk",
        MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }, "", data.size.toLong())
    private fun directory() = Files.createTempDirectory(File("codex").toPath(), "update-transfer-").toFile()
    private fun source(data: ByteArray): UpdateRangeSource = { offset, length, output, progress ->
        output.write(data, offset.toInt(), length.toInt()); progress(length)
    }

    @Test fun rangesAreBoundedContiguousAndOnlyLargeFilesUseThreeConnections() {
        assertEquals(listOf(UpdateByteRange(0, 100)), updateByteRanges(100))
        val size = 4L * 1024 * 1024 + 7
        val ranges = updateByteRanges(size)
        assertEquals(3, ranges.size)
        assertEquals(0L, ranges.first().start)
        ranges.zipWithNext().forEach { (a, b) -> assertEquals(a.start + a.length, b.start) }
        assertEquals(size, ranges.sumOf { it.length })
        assertTrue(runCatching { updateByteRanges(0) }.isFailure)
        assertTrue(runCatching { updateByteRanges(SshCodexClient.MAX_UPDATE_BYTES + 1) }.isFailure)
    }

    @Test fun largePackageTransfersThreeRangesConcurrentlyAndMergesExactBytes() = runBlocking {
        val dir = directory()
        try {
            val data = bytes(4 * 1024 * 1024 + 7)
            val ready = AtomicInteger()
            val allReady = CompletableDeferred<Unit>()
            val calls = Collections.synchronizedList(mutableListOf<UpdateByteRange>())
            val events = Collections.synchronizedList(mutableListOf<MediaTransferProgress>())
            val file = File(dir, "update.apk")
            withTimeout(5000) {
                downloadResumableUpdate(info(data), file, { offset, length, output, progress ->
                    calls.add(UpdateByteRange(offset, length))
                    if (ready.incrementAndGet() == 3) allReady.complete(Unit)
                    allReady.await()
                    source(data)(offset, length, output, progress)
                }, { events.add(it) })
            }
            assertEquals(updateByteRanges(data.size.toLong()), calls.sortedBy { it.start })
            assertArrayEquals(data, file.readBytes())
            assertFalse(File(file.path + ".parts").exists())
            assertTrue(events.all { it.downloaded in 0..data.size.toLong() })
            assertEquals(data.size.toLong(), events.last().downloaded)
        } finally { dir.deleteRecursively() }
    }

    @Test fun networkFailuresKeepExactOffsetsAndRetryNeverRedownloadsRetainedBytes() = runBlocking {
        val dir = directory()
        try {
            val data = bytes()
            val file = File(dir, "update.apk")
            val offsets = mutableListOf<Long>()
            val error = runCatching {
                downloadResumableUpdate(info(data), file, { offset, _, output, progress ->
                    offsets.add(offset)
                    output.write(data, offset.toInt(), 65536)
                    progress(65536)
                    throw IOException("Network dropped")
                })
            }.exceptionOrNull()
            assertTrue(error is IOException)
            assertEquals(listOf(0L, 65536L, 131072L), offsets)
            assertFalse(file.exists())
            assertEquals(196608L, File(file.path + ".parts/0.part").length())
            var resumedAt = -1L
            val events = mutableListOf<MediaTransferProgress>()
            downloadResumableUpdate(info(data), file, { offset, length, output, progress ->
                resumedAt = offset
                source(data)(offset, length, output, progress)
            }, { events.add(it) })
            assertEquals(196608L, resumedAt)
            assertEquals(196608L, events.first().downloaded)
            assertArrayEquals(data, file.readBytes())
        } finally { dir.deleteRecursively() }
    }

    @Test fun cancellationKeepsPartialAndFreshInvocationResumesFromDisk() = runBlocking {
        val dir = directory()
        try {
            val data = bytes()
            val file = File(dir, "update.apk")
            val ready = CompletableDeferred<Unit>()
            val job = launch {
                downloadResumableUpdate(info(data), file, { _, _, output, progress ->
                    output.write(data, 0, 77777); progress(77777)
                    ready.complete(Unit); awaitCancellation()
                })
            }
            withTimeout(3000) { ready.await() }
            job.cancelAndJoin()
            assertFalse(file.exists())
            assertEquals(77777L, File(file.path + ".parts/0.part").length())
            downloadResumableUpdate(info(data), file, { offset, length, output, progress ->
                assertEquals(77777L, offset)
                source(data)(offset, length, output, progress)
            })
            assertArrayEquals(data, file.readBytes())
        } finally { dir.deleteRecursively() }
    }

    @Test fun changedReleaseIdentityCannotReuseOldPartsEvenWithSameHash() = runBlocking {
        val dir = directory()
        try {
            val data = bytes()
            val file = File(dir, "update.apk")
            val ready = CompletableDeferred<Unit>()
            val job = launch { downloadResumableUpdate(info(data), file, { _, _, output, _ ->
                output.write(data, 0, 1000); ready.complete(Unit); awaitCancellation()
            }) }
            ready.await(); job.cancelAndJoin()
            downloadResumableUpdate(info(data).copy(versionName = "changed"), file, { offset, length, output, progress ->
                assertEquals(0L, offset)
                source(data)(offset, length, output, progress)
            })
            assertArrayEquals(data, file.readBytes())
        } finally { dir.deleteRecursively() }
    }

    @Test fun corruptPayloadIsRejectedAndCannotBecomeInstallable() = runBlocking {
        val dir = directory()
        try {
            val data = bytes()
            val file = File(dir, "update.apk")
            val corrupted = data.copyOf().apply { this[33] = (this[33] + 1).toByte() }
            val failure = runCatching { downloadResumableUpdate(info(data), file, source(corrupted)) }.exceptionOrNull()
            assertTrue(failure is InvalidUpdateTransfer)
            assertFalse(file.exists())
            assertFalse(File(file.path + ".parts").exists())
            assertFalse(File(file.path + ".assembling").exists())
        } finally { dir.deleteRecursively() }
    }

    @Test fun oversizedSourceIsStoppedBeforeWritingAndClearsItsPartial() = runBlocking {
        val dir = directory()
        try {
            val file = File(dir, "update.apk")
            val failure = runCatching { downloadResumableUpdate(info(byteArrayOf(1)), file,
                { _, _, output, _ -> output.write(byteArrayOf(1, 2)) }) }.exceptionOrNull()
            assertTrue(failure is InvalidUpdateTransfer)
            assertFalse(file.exists())
            assertFalse(File(file.path + ".parts").exists())
        } finally { dir.deleteRecursively() }
    }

    @Test fun shortSourceNeverProducesCompletedApk() = runBlocking {
        val dir = directory()
        try {
            val file = File(dir, "update.apk")
            val failure = runCatching { downloadResumableUpdate(info(bytes()), file,
                { _, _, output, _ -> output.write(1) }) }.exceptionOrNull()
            assertTrue(failure is IOException)
            assertFalse(file.exists())
            assertEquals(3L, File(file.path + ".parts/0.part").length())
        } finally { dir.deleteRecursively() }
    }

    @Test fun immediateCancelAndRetryCannotWriteSamePartialConcurrently() = runBlocking {
        val dir = directory()
        try {
            val data = bytes()
            val file = File(dir, "update.apk")
            val active = AtomicInteger()
            val ready = CompletableDeferred<Unit>()
            val job = launch { downloadResumableUpdate(info(data), file, { _, _, output, _ ->
                assertEquals(1, active.incrementAndGet())
                try { output.write(data, 0, 321); ready.complete(Unit); awaitCancellation() }
                finally { withContext(NonCancellable) { delay(80); active.decrementAndGet() } }
            }) }
            ready.await(); job.cancel()
            downloadResumableUpdate(info(data), file, { offset, length, output, progress ->
                assertEquals(0, active.get())
                assertEquals(321L, offset)
                source(data)(offset, length, output, progress)
            })
            job.join()
            assertArrayEquals(data, file.readBytes())
        } finally { dir.deleteRecursively() }
    }

    @Test fun watchdogUnblocksStalledReadEvenWhenConnectionIsAlive() = runBlocking {
        val disconnected = CountDownLatch(1)
        val started = System.nanoTime()
        val failure = withContext(Dispatchers.IO) {
            runCatching { withUpdateReadWatchdog(80, { disconnected.countDown() }) {
                disconnected.await(3, TimeUnit.SECONDS)
                throw IOException("Socket closed")
            } }.exceptionOrNull()
        }
        assertTrue(failure is IOException)
        assertEquals(0L, disconnected.count)
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) < 2000)
    }

    @Test fun watchdogDoesNotInterruptSlowButAdvancingTransfer() = runBlocking {
        var disconnected = false
        val value = withUpdateReadWatchdog(80, { disconnected = true }) { received ->
            repeat(20) { delay(15); received() }
            "complete"
        }
        assertEquals("complete", value)
        assertFalse(disconnected)
    }
}
