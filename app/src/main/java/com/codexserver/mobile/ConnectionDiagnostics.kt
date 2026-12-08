package com.codexserver.mobile

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.os.SystemClock
import android.net.NetworkCapabilities
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** Local JSONL evidence for SSH transport diagnosis. This does not affect connection decisions. */
internal object ConnectionDiagnostics {
    private const val TAG = "AndriConnection"
    private const val DIRECTORY = "connection-diagnostics"
    private const val FILE_NAME = "connection-events.jsonl"
    private const val MAX_BYTES = 512 * 1024L
    private val writer = Executors.newSingleThreadExecutor()
    @Volatile private var appContext: Context? = null
    private var lastDisconnectAt: Long? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
        event("diagnostics_initialized", network = networkSnapshot(context))
    }

    fun event(name: String, fields: JSONObject = JSONObject(), network: JSONObject? = null) {
        runCatching {
            val now = System.currentTimeMillis()
            val event = JSONObject(fields.toString())
                .put("ts", now)
                .put("time", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US).format(Date(now)))
                .put("event", name)
                .put("appVersion", BuildConfig.VERSION_NAME)
                .put("elapsedRealtimeMs", SystemClock.elapsedRealtime())
            network?.let { event.put("network", it) }
            synchronized(this) {
                if (name == "connection_lost" && lastDisconnectAt == null) lastDisconnectAt = SystemClock.elapsedRealtime()
                if (name == "connection_established") {
                    lastDisconnectAt?.let { event.put("reconnectElapsedMs", SystemClock.elapsedRealtime() - it) }
                    lastDisconnectAt = null
                }
            }
            val line = event.toString()
            android.util.Log.i(TAG, line)
            val context = appContext ?: return
            writer.execute {
                runCatching {
                    val file = logFile(context)
                    file.parentFile?.mkdirs()
                    if (file.exists() && file.length() >= MAX_BYTES) {
                        val retained = file.readLines(Charsets.UTF_8).takeLast(1500)
                        file.writeText(retained.joinToString("\n") + if (retained.isEmpty()) "" else "\n", Charsets.UTF_8)
                    }
                    file.appendText(line + "\n", Charsets.UTF_8)
                }.onFailure { android.util.Log.w(TAG, "写入本地连接诊断日志失败", it) }
            }
        }.onFailure { android.util.Log.w(TAG, "记录连接诊断事件失败", it) }
    }

    fun networkSnapshot(context: Context): JSONObject = runCatching {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager?.activeNetwork
        val capabilities = network?.let { manager.getNetworkCapabilities(it) }
        val transports = buildList {
            if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) add("wifi")
            if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true) add("cellular")
            if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true) add("ethernet")
            if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) add("vpn")
            if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) == true) add("bluetooth")
        }
        JSONObject()
            .put("type", transports.joinToString(",").ifBlank { "none" })
            .put("validated", capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true)
            .put("internet", capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true)
    }.getOrElse {
        android.util.Log.w(TAG, "读取网络诊断状态失败", it)
        JSONObject().put("type", "unknown")
    }

    fun logFile(context: Context): File = File(context.filesDir, "$DIRECTORY/$FILE_NAME")

    /** Call off the main thread. Flush queued events before the selected document is written. */
    fun export(context: Context, uri: Uri, fromMillis: Long? = null, toMillis: Long? = null) {
        require(fromMillis == null || toMillis == null || fromMillis <= toMillis) { "开始时间不能晚于结束时间" }
        writer.submit {
            val file = logFile(context)
            val selected = if (!file.exists()) emptyList() else file.useLines { lines ->
                lines.mapNotNull { line ->
                    runCatching { JSONObject(line) }.getOrNull()?.takeIf { event ->
                        val timestamp = event.optLong("ts", Long.MIN_VALUE)
                        (fromMillis == null || timestamp >= fromMillis) && (toMillis == null || timestamp <= toMillis)
                    }?.toString()
                }.toList()
            }
            val output = checkNotNull(context.contentResolver.openOutputStream(uri, "wt")) { "无法打开导出文件" }
            output.bufferedWriter(Charsets.UTF_8).use { out ->
                out.appendLine(JSONObject().put("event", "export_summary")
                    .put("fromTime", fromMillis?.let { SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US).format(Date(it)) } ?: "all")
                    .put("toTime", toMillis?.let { SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US).format(Date(it)) } ?: "all")
                    .put("eventCount", selected.size).toString())
                selected.forEach { out.appendLine(it) }
            }
        }.get()
    }
}

/** Fixed categories only: exception strings may include credentials, addresses, or server output. */
internal fun connectionErrorCategory(error: Throwable): String {
    val message = error.message.orEmpty().lowercase(Locale.ROOT)
    return when {
        message.contains("ssh/codex 通道已关闭") -> "websocket_closed"
        message.contains("连接已关闭") -> "client_close"
        message.contains("连接已取消") -> "cancelled"
        message.contains("网络已切换") -> "network_changed"
        message.contains("连接已失效") -> "connection_not_alive"
        error is kotlinx.coroutines.TimeoutCancellationException || error is java.net.SocketTimeoutException || message.contains("timed out") -> "timeout"
        message.contains("auth fail") || message.contains("authentication") -> "authentication_failed"
        message.contains("hostkey") || message.contains("host key") -> "host_key_error"
        message.contains("connection refused") -> "connection_refused"
        message.contains("connection reset") -> "connection_reset"
        message.contains("broken pipe") -> "broken_pipe"
        message.contains("channel is not opened") -> "channel_not_open"
        else -> "other"
    }
}
