package com.codexserver.mobile

import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class InvalidUpdateTransfer(message: String) : IOException(message)
internal data class UpdateByteRange(val start: Long, val length: Long)
internal typealias UpdateRangeSource = suspend (Long, Long, OutputStream, suspend (Long) -> Unit) -> Unit

// A single update needs at most three independent connections, not one connection per chunk.
internal fun updateByteRanges(size: Long): List<UpdateByteRange> {
    require(size in 1..SshCodexClient.MAX_UPDATE_BYTES) { "更新包大小无效" }
    val count = if (size >= 4L * 1024 * 1024) 3 else 1
    return (0 until count).map { index ->
        val start = size * index / count
        UpdateByteRange(start, size * (index + 1) / count - start)
    }
}

internal fun clearUpdatePartial(file: File) {
    File(file.path + ".parts").deleteRecursively()
    File(file.path + ".assembling").delete()
}

private val updateTransferLocks = ConcurrentHashMap<String, Mutex>()

/** Resume each immutable range; only a complete SHA-256 verified file becomes installable. */
internal suspend fun downloadResumableUpdate(info: UpdateInfo, file: File,
    readRange: UpdateRangeSource, onProgress: suspend (MediaTransferProgress) -> Unit = {}
): Unit = withContext(Dispatchers.IO) {
    updateTransferLocks.getOrPut(file.canonicalPath) { Mutex() }.withLock {
        val ranges = updateByteRanges(info.sizeBytes)
        val directory = File(file.path + ".parts")
        val identity = listOf(info.versionCode, info.versionName, info.apkPath, info.sha256, info.sizeBytes).joinToString("\n")
        val marker = File(directory, "identity")
        if (runCatching { marker.readText() }.getOrNull() != identity) {
            clearUpdatePartial(file)
            check(directory.mkdirs()) { "无法创建更新断点目录" }
            marker.writeText(identity)
        }
        val parts = ranges.indices.map { File(directory, "$it.part") }
        parts.forEachIndexed { index, part -> if (part.length() > ranges[index].length) check(part.delete()) }
        val downloaded = LongArray(ranges.size) { parts[it].length() }
        val progressMutex = Mutex()
        var lastReport = System.nanoTime()
        var lastBytes = downloaded.sum()
        var speed = 0L
        suspend fun report(index: Int = -1, bytes: Long = 0, stage: String = "正在下载", force: Boolean = false) {
            progressMutex.withLock {
                if (index >= 0) downloaded[index] = bytes
                val total = downloaded.sum()
                val now = System.nanoTime()
                val elapsed = now - lastReport
                if (force || elapsed >= 250_000_000L || total == info.sizeBytes) {
                    if (elapsed >= 250_000_000L) speed = ((total - lastBytes).coerceAtLeast(0) * 1_000_000_000.0 / elapsed).toLong()
                    onProgress(MediaTransferProgress(stage, total, info.sizeBytes, if (stage == "正在下载") speed else 0))
                    lastReport = now
                    lastBytes = total
                }
            }
        }
        report(stage = if (lastBytes > 0) "正在从断点继续" else "正在连接下载", force = true)
        try {
            coroutineScope {
                ranges.mapIndexed { index, range -> async {
                    val part = parts[index]
                    for (attempt in 0..2) {
                        currentCoroutineContext().ensureActive()
                        val retained = part.length()
                        if (retained == range.length) break
                        try {
                            part.outputStreamAppend().use { output ->
                                val bounded = UpdateRangeOutput(output, range.length - retained)
                                readRange(range.start + retained, range.length - retained, bounded) { copied ->
                                    if (copied !in 0..(range.length - retained)) throw InvalidUpdateTransfer("更新包分段大小异常")
                                    report(index, retained + copied)
                                }
                            }
                            if (part.length() != range.length) throw IOException("更新包分段尚未下载完整")
                            report(index, range.length)
                            break
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            if (error is InvalidUpdateTransfer || error !is IOException && error !is com.jcraft.jsch.JSchException && error !is com.jcraft.jsch.SftpException) throw error
                            if (attempt == 2) throw IOException("下载中断，进度已保留，请重试继续下载", error)
                            report(index, part.length(), "连接中断，正在续传", force = true)
                            delay(700L * (attempt + 1))
                        }
                    }
                } }.awaitAll()
            }
            report(stage = "正在合并并校验", force = true)
            val staging = File(file.path + ".assembling")
            val digest = MessageDigest.getInstance("SHA-256")
            try {
                staging.outputStream().buffered(128 * 1024).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    parts.forEach { part -> part.inputStream().use { input ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                        }
                    } }
                }
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (staging.length() != info.sizeBytes || !actual.equals(info.sha256, ignoreCase = true))
                    throw InvalidUpdateTransfer("更新包校验失败，请重新下载")
                currentCoroutineContext().ensureActive()
                check(staging.renameTo(file)) { "无法保存更新包" }
            } finally { staging.delete() }
            report(stage = "正在验证应用签名", force = true)
            directory.deleteRecursively()
        } catch (error: InvalidUpdateTransfer) {
            clearUpdatePartial(file)
            throw error
        }
    }
}

private fun File.outputStreamAppend() = java.io.FileOutputStream(this, true).buffered(128 * 1024)

private class UpdateRangeOutput(private val target: OutputStream, private val limit: Long) : OutputStream() {
    private var written = 0L
    override fun write(value: Int) {
        if (written >= limit) throw InvalidUpdateTransfer("更新包分段超过预期大小")
        target.write(value)
        written++
    }
    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        if (length < 0 || written + length > limit) throw InvalidUpdateTransfer("更新包分段超过预期大小")
        target.write(bytes, offset, length)
        written += length
    }
    override fun flush() = target.flush()
}

/** Keepalives are not download progress. Break even a live SSH socket if reads stall. */
internal suspend fun <T> withUpdateReadWatchdog(
    idleTimeoutMillis: Long = 30_000,
    disconnect: () -> Unit,
    block: suspend (received: () -> Unit) -> T,
): T = coroutineScope {
    require(idleTimeoutMillis > 0)
    val lastByte = java.util.concurrent.atomic.AtomicLong(System.nanoTime())
    val watcher = launch(Dispatchers.IO) {
        while (true) {
            delay(minOf(1_000, idleTimeoutMillis))
            if (System.nanoTime() - lastByte.get() >= idleTimeoutMillis * 1_000_000) {
                disconnect()
                throw IOException("下载长时间没有进度，正在重新连接")
            }
        }
    }
    try { block { lastByte.set(System.nanoTime()) } }
    finally { watcher.cancel() }
}

/** The same validated offset reader is exercised against a local SFTP fixture. */
internal suspend fun copySftpUpdateRange(
    channel: com.jcraft.jsch.ChannelSftp, releaseRoot: String, info: UpdateInfo,
    offset: Long, length: Long, output: OutputStream, onBytes: suspend (Long) -> Unit,
) {
    require(offset >= 0 && length > 0 && offset <= info.sizeBytes && length <= info.sizeBytes - offset)
    val root = releaseRoot.trimEnd('/') + "/"
    val targetRoot = channel.realpath(root).trimEnd('/') + "/"
    if (targetRoot != root || !info.apkPath.startsWith(targetRoot) ||
        !info.apkPath.substring(targetRoot.length).matches(Regex("[A-Za-z0-9._-]+\\.apk")) ||
        channel.realpath(info.apkPath) != info.apkPath)
        throw InvalidUpdateTransfer("更新包路径不在当前账号发布目录内")
    val attrs = channel.lstat(info.apkPath)
    if (!attrs.isReg || attrs.isLink || attrs.size != info.sizeBytes)
        throw InvalidUpdateTransfer("更新包大小或文件类型与清单不一致")
    channel.setBulkRequests(64)
    channel.get(info.apkPath, null, offset).use { input ->
        val buffer = ByteArray(128 * 1024)
        var copied = 0L
        while (copied < length) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer, 0, minOf(buffer.size.toLong(), length - copied).toInt())
            if (count < 0) throw IOException("更新包下载中断")
            if (count == 0) continue
            output.write(buffer, 0, count)
            copied += count
            onBytes(copied)
        }
    }
}
