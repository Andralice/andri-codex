package com.codexserver.mobile

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

/** Actual JSch SFTP offset reads, using a loopback fixture with its own pinned host key. */
class UpdateSftpTransportCheck {
    @Test fun realSftpOffsetsParallelMergeAndPathChecks() = runBlocking {
        val configPath = System.getenv("CODEX_UPDATE_SFTP_FIXTURE")
        assumeTrue(!configPath.isNullOrBlank())
        val config = JSONObject(File(configPath!!).readText())
        val root = config.getString("root") + "/"
        val data = File(root, "fixture.apk").readBytes()
        val info = UpdateInfo(110, "fixture", root + "fixture.apk", MessageDigest.getInstance("SHA-256")
            .digest(data).joinToString("") { "%02x".format(it) }, "", data.size.toLong())
        suspend fun <T> connection(action: suspend (ChannelSftp) -> T): T = withContext(Dispatchers.IO) {
            val jsch = JSch()
            jsch.setKnownHosts(config.getString("knownHosts"))
            jsch.addIdentity(config.getString("clientKey"))
            val session = jsch.getSession("fixture", "127.0.0.1", config.getInt("port"))
            session.setConfig("StrictHostKeyChecking", "yes")
            session.setConfig("PreferredAuthentications", "publickey")
            session.connect(5000)
            try {
                val channel = session.openChannel("sftp") as ChannelSftp
                channel.connect(5000)
                try { action(channel) } finally { channel.disconnect() }
            } finally { session.disconnect() }
        }
        val dir = Files.createTempDirectory(File("codex").toPath(), "sftp-update-check-").toFile()
        try {
            connection { channel ->
                val output = ByteArrayOutputStream()
                copySftpUpdateRange(channel, root, info, 12345, 78901, output) {}
                assertArrayEquals(data.copyOfRange(12345, 12345 + 78901), output.toByteArray())
            }
            val file = File(dir, "update.apk")
            val ready = CompletableDeferred<Unit>()
            val job = launch { downloadResumableUpdate(info, file, { offset, length, output, progress ->
                connection { channel ->
                    copySftpUpdateRange(channel, root, info, offset, minOf(length, 65536), output) { copied ->
                        progress(copied)
                    }
                }
                ready.complete(Unit); awaitCancellation()
            }) }
            ready.await(); job.cancelAndJoin()
            assertFalse(file.exists())
            val retained = File(file.path + ".parts").listFiles()!!.filter { it.extension == "part" }.sumOf { it.length() }
            assertTrue(retained > 0)
            var transferred = 0L
            val lock = kotlinx.coroutines.sync.Mutex()
            downloadResumableUpdate(info, file, { offset, length, output, progress ->
                connection { channel -> copySftpUpdateRange(channel, root, info, offset, length, output) { copied ->
                    progress(copied)
                } }
                lock.lock()
                try { transferred += length } finally { lock.unlock() }
            })
            assertEquals(data.size.toLong() - retained, transferred)
            assertArrayEquals(data, file.readBytes())
            connection { channel ->
                for (bad in listOf(info.copy(apkPath = root + "link.apk"), info.copy(sizeBytes = info.sizeBytes + 1),
                    info.copy(apkPath = root + "../outside.apk"))) {
                    val failure = runCatching { copySftpUpdateRange(channel, root, bad, 0, 10, ByteArrayOutputStream()) {} }.exceptionOrNull()
                    assertTrue("Must reject symlink, wrong size or traversal", failure is InvalidUpdateTransfer)
                }
            }
        } finally { dir.deleteRecursively() }
    }
}
