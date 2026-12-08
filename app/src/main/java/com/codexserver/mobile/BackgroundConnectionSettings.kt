package com.codexserver.mobile

import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
internal fun BackgroundConnectionSettingsButton() {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { ActionLabel("settings", "后台连接设置") }
    if (open) BackgroundConnectionSettingsPage { open = false }
}

@Composable
internal fun BackgroundConnectionSettingsPage(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val powerManager = remember(context) { context.getSystemService(PowerManager::class.java) }
    val scope = rememberCoroutineScope()
    var unrestricted by remember { mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName)) }
    var fromMillis by remember { mutableStateOf(System.currentTimeMillis() - 60 * 60 * 1000L) }
    var toMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    val formatter = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-ndjson")) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            runCatching { ConnectionDiagnostics.export(context, uri, fromMillis, toMillis) }
                .onSuccess { withContext(Dispatchers.Main) { Toast.makeText(context, "所选时间段的连接与对话诊断日志已导出", Toast.LENGTH_SHORT).show() } }
                .onFailure { error -> withContext(Dispatchers.Main) { Toast.makeText(context, "导出失败：${error.message}", Toast.LENGTH_LONG).show() } }
        }
    }
    fun pickDateTime(initialMillis: Long, onSelected: (Long) -> Unit) {
        val calendar = Calendar.getInstance().apply { timeInMillis = initialMillis }
        DatePickerDialog(context, { _, year, month, day ->
            calendar.set(year, month, day)
            TimePickerDialog(context, { _, hour, minute ->
                calendar.set(Calendar.HOUR_OF_DAY, hour)
                calendar.set(Calendar.MINUTE, minute)
                calendar.set(Calendar.SECOND, 0)
                calendar.set(Calendar.MILLISECOND, 0)
                onSelected(calendar.timeInMillis)
            }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true).show()
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show()
    }
    val exportAllLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-ndjson")) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            runCatching { ConnectionDiagnostics.export(context, uri) }
                .onSuccess { withContext(Dispatchers.Main) { Toast.makeText(context, "全部连接与对话诊断日志已导出", Toast.LENGTH_SHORT).show() } }
                .onFailure { error -> withContext(Dispatchers.Main) { Toast.makeText(context, "导出失败：${error.message}", Toast.LENGTH_LONG).show() } }
        }
    }
    DisposableEffect(lifecycle, powerManager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                unrestricted = powerManager.isIgnoringBatteryOptimizations(context.packageName)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    fun openSettings(battery: Boolean) {
        val appSettings = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        val intent = if (battery) Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) else appSettings
        if (runCatching { context.startActivity(intent) }.isFailure &&
            runCatching { context.startActivity(appSettings) }.isFailure) {
            Toast.makeText(context, "请在系统设置中打开 Andri 的电池与后台运行权限", Toast.LENGTH_LONG).show()
        }
    }
    SettingsDetail(
        onDismissRequest = onDismiss,
        title = "后台连接",
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("连接后，Andri 会通过常驻通知维持连接，并在连接中断后自动重试。长时间后台连接会增加耗电。")
                Text(if (unrestricted) "系统电池优化：已允许不优化。" else "系统电池优化：仍有限制。请在省电设置中找到 Andri，选择不优化或允许后台运行。")
                Text("部分手机还需要在应用设置中开启自启动，并将电池策略设为无限制。")
                Text("断网、系统强行停止或手动强制停止应用，仍会中断连接。")
                Text("可按问题发生的起止时间筛选。日志会记录连接阶段、聊天请求及响应状态，不保存聊天正文或密钥。")
                TextButton(onClick = { pickDateTime(fromMillis) { if (it <= toMillis) fromMillis = it else Toast.makeText(context, "开始时间不能晚于结束时间", Toast.LENGTH_SHORT).show() } }) {
                    ActionLabel("schedule", "开始：${formatter.format(Date(fromMillis))}")
                }
                TextButton(onClick = { pickDateTime(toMillis) { if (it >= fromMillis) toMillis = it else Toast.makeText(context, "结束时间不能早于开始时间", Toast.LENGTH_SHORT).show() } }) {
                    ActionLabel("schedule", "结束：${formatter.format(Date(toMillis))}")
                }
                TextButton(onClick = {
                    val name = "andri-connection-events-${fromMillis}-${toMillis}.jsonl"
                    exportLauncher.launch(name)
                }) { ActionLabel("download", "导出所选时间段") }
                TextButton(onClick = { exportAllLauncher.launch("andri-connection-events-all.jsonl") }) {
                    ActionLabel("download", "导出全部连接诊断日志")
                }
            }
        },
        confirmButton = { TextButton(onClick = { openSettings(true) }) { ActionLabel("bolt", "打开省电设置") } },
        dismissButton = { TextButton(onClick = { openSettings(false) }) { ActionLabel("settings", "应用系统设置") } }
    )
}
