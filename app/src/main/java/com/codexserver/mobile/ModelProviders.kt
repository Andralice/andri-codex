package com.codexserver.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
internal fun ModelProvidersPage(vm: MobileViewModel, onDismiss: () -> Unit) {
    var id by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var baseUrl by rememberSaveable { mutableStateOf("") }
    var model by rememberSaveable { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    SettingsDetail(
        onDismissRequest = onDismiss,
        title = "模型供应商",
        text = {
            Column(Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("添加兼容 OpenAI Responses API 的模型。添加后可在列表中单独切换或删除；密钥只保存在服务器。")
                if (vm.modelProviders.isNotEmpty()) {
                    Text("已配置")
                    vm.modelProviders.forEach { provider ->
                        Column(Modifier.fillMaxWidth()) {
                            RowProvider(provider, vm)
                        }
                    }
                }
                Text("添加模型")
                OutlinedTextField(id, { id = it.take(40).lowercase() }, Modifier.fillMaxWidth(),
                    label = { Text("供应商标识") }, placeholder = { Text("my-provider") }, singleLine = true, shape = RoundedCornerShape(50), colors = settingsFieldColors(),
                    supportingText = { Text("仅限小写字母开头，可含数字、_ 和 -") })
                OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("显示名称") }, singleLine = true, shape = RoundedCornerShape(50), colors = settingsFieldColors())
                OutlinedTextField(baseUrl, { baseUrl = it.take(500) }, Modifier.fillMaxWidth(),
                    label = { Text("API 地址") }, placeholder = { Text("https://api.example.com/v1") }, singleLine = true, shape = RoundedCornerShape(50), colors = settingsFieldColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                OutlinedTextField(model, { model = it.take(120) }, Modifier.fillMaxWidth(),
                    label = { Text("模型名称") }, placeholder = { Text("example-chat") }, singleLine = true, shape = RoundedCornerShape(50), colors = settingsFieldColors())
                OutlinedTextField(apiKey, { apiKey = it.take(4096) }, Modifier.fillMaxWidth(),
                    label = { Text("API 密钥") }, singleLine = true, shape = RoundedCornerShape(50), colors = settingsFieldColors(),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                Text("接口格式：Responses（当前 Codex 不支持 Chat Completions）")
                if (vm.modelProvidersMessage.isNotBlank()) Text(vm.modelProvidersMessage)
                TextButton(onClick = vm::refreshModelProviders, enabled = !vm.modelProvidersBusy) { Text("刷新配置状态") }
            }
        },
        confirmButton = {
            Button(onClick = {
                vm.saveModelProvider(ModelProviderProfile(id.trim(), name.trim(), baseUrl.trim().trimEnd('/'), "responses", model.trim()), apiKey)
                apiKey = ""
            }, enabled = vm.connected && !vm.modelProvidersBusy && id.isNotBlank() && name.isNotBlank() &&
                baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()) { Text("添加模型") }
        }
    )
}

@Composable
private fun RowProvider(provider: ModelProviderProfile, vm: MobileViewModel) {
    var confirmDelete by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Text(provider.name)
        Text("${provider.model} · ${provider.id}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { vm.activateModelProvider(provider.id) }, enabled = !vm.modelProvidersBusy) {
                Text("切换")
            }
            TextButton(onClick = { confirmDelete = true }, enabled = !vm.modelProvidersBusy) {
                Text("删除")
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("删除模型？") },
        text = { Text("将从服务器删除 ${provider.name} 的配置和 API 密钥。") },
        confirmButton = {
            Button(onClick = { confirmDelete = false; vm.deleteModelProvider(provider.id) }) { Text("删除") }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } }
    )
}

