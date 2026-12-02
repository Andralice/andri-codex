package com.codexserver.mobile

import org.json.JSONObject
import java.io.File

internal fun parseReleaseHistory(value: JSONObject,
    releaseRoot: String = SshCodexClient.RELEASE_ROOT): List<UpdateInfo> {
    val rows = value.getJSONArray("releases")
    check(rows.length() <= 200) { "历史版本过多" }
    return (0 until rows.length()).map { parseUpdateInfo(rows.getJSONObject(it), releaseRoot) }
        .also { releases ->
            check(releases.map { it.versionCode }.distinct().size == releases.size) { "历史版本号重复" }
        }.sortedByDescending { it.versionCode }
}

/** A history selection is tied to its own release, even when a newer version is published. */
internal suspend fun downloadHistoricalRelease(
    directory: File,
    selected: UpdateInfo,
    readHistory: suspend () -> List<UpdateInfo>,
    download: suspend (UpdateInfo, File) -> Unit,
    verify: suspend (File, UpdateInfo) -> Unit
): DownloadedUpdate {
    suspend fun confirm() {
        if (readHistory().none { it.samePackage(selected) })
            throw InvalidUpdateTransfer("所选历史包已变更或下架，请刷新列表")
    }
    confirm()
    check(directory.isDirectory || directory.mkdirs()) { "无法创建下载目录" }
    val file = File(directory, "history-${selected.versionCode}-${selected.sha256}.apk")
    var verified = false
    try {
        if (file.isFile) {
            val valid = try { verify(file, selected); verified = true; true }
                catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (_: Exception) { false }
            if (valid) { confirm(); clearUpdatePartial(file); return DownloadedUpdate(selected, file) }
            file.delete()
        }
        download(selected, file)
        verify(file, selected)
        verified = true
        confirm()
        return DownloadedUpdate(selected, file)
    } catch (error: Exception) {
        if (error is InvalidUpdateTransfer || !verified && error !is kotlinx.coroutines.CancellationException) file.delete()
        if (error is InvalidUpdateTransfer) clearUpdatePartial(file)
        throw error
    }
}
