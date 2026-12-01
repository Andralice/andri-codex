package com.codexserver.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

internal fun modelRouteCommand(action: String): String {
    require(action in setOf("status", "direct", "relay")) { "无效的网络路线" }
    return "sudo -n /usr/local/sbin/codex-model-route $action"
}

internal fun parseModelRoute(result: RemoteCommandOutput): String {
    check(result.exitCode == 0) { (result.stderr + result.stdout).trim().ifBlank { "服务器命令执行失败 (${result.exitCode})" } }
    val routes = result.stdout.lineSequence().map { it.trim() }
        .filter { it == "route=direct" || it == "route=relay" }.toList()
    check(routes.size == 1) { "服务器没有返回有效的路线状态" }
    return routes.single().substringAfter('=')
}

@Composable
internal fun ModelRouteDialog(vm: MobileViewModel, onDismiss: () -> Unit) {
    SettingsDetail(
        onDismissRequest = onDismiss,
        title = { Text("模型网络路线") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("当前：" + when (vm.modelRoute) { "direct" -> "直连"; "relay" -> "82 中转"; else -> "未知" })
                Text("切换影响这台服务器上的所有用户，并会重启 Codex 服务，可能中断正在进行的任务。")
                if (vm.modelRouteMessage.isNotBlank()) Text(vm.modelRouteMessage)
                TextButton(onClick = { vm.changeModelRoute("status") }, enabled = vm.connected && !vm.modelRouteBusy) { Text("刷新状态") }
                TextButton(onClick = { vm.changeModelRoute("direct") }, enabled = vm.connected && !vm.modelRouteBusy && vm.modelRoute != "direct") { Text("切换为直连（默认）") }
                TextButton(onClick = { vm.changeModelRoute("relay") }, enabled = vm.connected && !vm.modelRouteBusy && vm.modelRoute != "relay") { Text("切换为 82 中转") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}
