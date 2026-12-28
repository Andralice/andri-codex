package com.codexserver.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun DotBridgeSettingsPage(vm: MobileViewModel, back: () -> Unit) {
    var pairingCode by remember { mutableStateOf("") }
    LaunchedEffect(vm.selectedProfileId) { vm.loadDotBridgeGrants() }
    SettingsFrame(back, "玖玖联动") {
        SettingsCard {
            Text("当前服务器：${vm.selectedProfile?.name ?: "未选择"}")
            Text("授权后，玖玖可以读取当前服务器的会话、提交文字任务和切换 Andri 内部页面。不会取得账号密码、SSH 私钥或其他应用的控制权。", fontSize = 13.sp)
            Text("只在手机前台、已连接对应服务器时处理请求；不自动重发结果未知的任务。不同服务器需单独授权。授权有效期 7 天。", fontSize = 13.sp)
            OutlinedTextField(value = pairingCode,
                onValueChange = { pairingCode = it.trim().lowercase().take(64) },
                modifier = Modifier.fillMaxWidth(), label = { Text("来自玖玖的配对码（64位）") },
                singleLine = true, enabled = !vm.dotBridgeBusy)
            Button(onClick = { vm.pairDotBridge(pairingCode); pairingCode = "" },
                enabled = vm.selectedProfileId.isNotBlank() && pairingCode.matches(Regex("[0-9a-f]{64}")) && !vm.dotBridgeBusy) {
                Text("授权读取、发送任务和页面操作")
            }
            if (vm.activeDotBridgeGrant != null) OutlinedButton(onClick = vm::pauseDotBridge) { Text("暂停联动") }
            TextButton(onClick = vm::loadDotBridgeGrants, enabled = !vm.dotBridgeBusy) { Text("刷新授权") }
            if (vm.dotBridgeMessage.isNotBlank()) Text(vm.dotBridgeMessage, fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        vm.dotBridgeGrants.forEach { grant ->
            val profileName = vm.authProfiles.firstOrNull { it.id == grant.profileId }?.name ?: grant.profileId
            SettingsCard {
                Text(profileName)
                Text(if (vm.activeDotBridgeGrant?.id == grant.id && grant.profileId == vm.selectedProfileId)
                    "手机已启用" else "已授权，手机尚未启用", fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.resumeDotBridge(grant) },
                        enabled = grant.profileId == vm.selectedProfileId && vm.activeDotBridgeGrant?.id != grant.id) { Text("启用") }
                    TextButton(onClick = { vm.revokeDotBridge(grant) }, enabled = !vm.dotBridgeBusy) { Text("撤销授权") }
                }
            }
        }
    }
}
