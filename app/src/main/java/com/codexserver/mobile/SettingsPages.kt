package com.codexserver.mobile

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/** The single window hosts a route at a time, retaining each page's scroll/form state. */
@Composable
internal fun SettingsPageHost(page: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    val states = rememberSaveableStateHolder()
    SettingsWindow(onBack) { states.SaveableStateProvider(page, content) }
}

@Composable
internal fun SettingsHost(vm: MobileViewModel, homeOpen: Boolean, dismiss: () -> Unit, install: (File) -> Unit) {
    var page by rememberSaveable { mutableStateOf("设置") }
    val context = LocalContext.current
    val updateVisible = vm.updateDialog && vm.visibleRequestId == null && vm.connected
    val current = when {
        vm.historyDialog -> "历史版本与恢复下载"
        updateVisible -> "应用更新"
        else -> page
    }
    val back: () -> Unit = {
        when {
            vm.historyDialog -> vm.dismissHistory()
            updateVisible -> vm.dismissUpdate()
            page != "设置" && homeOpen -> page = "设置"
            else -> dismiss()
        }
    }
    SettingsPageHost(current, back) {
        when (current) {
            "设置" -> SettingsFrame(back) {
                SettingsMenu(vm) { name ->
                    page = name
                    if (name == "模型网络路线" && vm.connected) vm.changeModelRoute("status")
                    if (name == "模型供应商") vm.refreshModelProviders()
                    if (name == "模型使用情况" && vm.connected) vm.refreshModelProviders()
                    if (name == "全局指令" && vm.globalInstructionsDocument == null) vm.loadGlobalInstructions()
                }
            }
            "后台连接" -> BackgroundConnectionSettingsPage(back)
            "玖玖联动" -> DotBridgeSettingsPage(vm, back)
            "模型网络路线" -> ModelRoutePage(vm, back)
            "模型供应商" -> ModelProvidersPage(vm, back)
            "模型使用情况" -> ModelUsagePage(vm, back)
            "全局指令" -> GlobalInstructionsPage(vm, back)
            "服务器与 SSH" -> SettingsDetail(back, "服务器与 SSH", text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("服务器地址：${vm.host}")
                    Text("端口：${vm.port}")
                    Text("用户名：${vm.username}")
                    Text("工作目录：${vm.cwd}")
                    Text(if (vm.privateKey.isBlank()) "SSH 私钥：未导入" else "SSH 私钥：已导入")
                    Text("要修改连接信息或更换私钥，请断开连接后在连接页面操作。", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            })
            "任务通知" -> SettingsDetail(back, "任务通知", text = {
                Text("通知权限与横幅提醒在手机系统中管理。")
            }, confirmButton = {
                OutlinedButton(onClick = {
                    runCatching { context.startActivity(TaskNotifications.settingsIntent(context)) }
                        .onFailure { Toast.makeText(context, "无法打开通知设置，请在手机系统设置中开启 Andri 的通知和横幅提醒。", Toast.LENGTH_LONG).show() }
                }) { Text("打开系统通知设置") }
            })
            "关于与更新" -> SettingsDetail(back, "关于与更新", text = {
                Text("Andri", fontFamily = rememberChatTitleFamily(), fontSize = 24.sp)
                Text("当前版本 ${BuildConfig.VERSION_NAME}")
                Text("查看版本信息、更新记录及恢复下载选项。", fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = vm::openHistory) { ActionLabel("history", "历史版本与恢复下载") }
            }, confirmButton = { OutlinedButton(onClick = vm::openUpdates) { ActionLabel("refresh", "检查更新") } })
            "历史版本与恢复下载" -> ReleaseHistoryPage(vm, back, install)
            "应用更新" -> UpdatePage(vm, back, install)
        }
    }
}

@Composable
private fun SettingsMenu(vm: MobileViewModel, open: (String) -> Unit) {
    val entries = listOf(
        "后台连接" to "管理后台保活、自动重连与连接诊断",
        "服务器与 SSH" to "查看服务器、密钥与工作目录",
        "任务通知" to "管理任务提醒和系统通知",
        "玖玖联动" to "按服务器授权查看会话、发送任务和打开 Andri 页面",
        "模型网络路线" to "查看与切换模型网络路线",
        "模型供应商" to "配置兼容 OpenAI Responses 的模型接口",
        "模型使用情况" to "查看累计消耗的 token 数量",
        "全局指令" to "管理默认工作约束",
        "关于与更新" to "查看版本信息与更新记录"
    ).filterNot { (name, _) ->
        (name in setOf("模型网络路线", "玖玖联动") && vm.authUser?.isOwner != true) ||
            (name == "服务器与 SSH" && vm.authUser?.role == "member")
    }
    SettingsCard(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 2.dp), spacing = 0.dp) {
        entries.forEach { (name, description) ->
            Row(Modifier.fillMaxWidth().clickable { open(name) }.heightIn(min = 74.dp).padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(name, fontWeight = FontWeight.Normal, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text(description, fontSize = 13.sp, lineHeight = 18.sp,
                        color = LocalMarkdownChatTheme.current?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LineIcon("chevron", Modifier.size(17.dp),
                    (LocalMarkdownChatTheme.current?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = .7f))
            }
        }
    }
}
