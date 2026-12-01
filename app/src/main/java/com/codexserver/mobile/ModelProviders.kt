package com.codexserver.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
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
internal fun ModelProvidersDialog(vm: MobileViewModel, onDismiss: () -> Unit) {
    var id by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var baseUrl by rememberSaveable { mutableStateOf("") }
    var model by rememberSaveable { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("模型供应商") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("添加兼容 OpenAI API 的供应商。密钥通过 SSH 发送并只保存在服务器；保存后服务器会等当前任务结束再重启。")
                if (vm.modelProviders.isNotEmpty()) {
                    Text("已配置")
                    vm.modelProviders.forEach { provider ->
                        Column(Modifier.fillMaxWidth()) {
                            RowProvider(provider, vm)
                        }
                    }
                }
                OutlinedTextField(id, { id = it.take(40).lowercase() }, Modifier.fillMaxWidth(),
                    label = { Text("供应商标识（如 my-provider）") }, singleLine = true,
                    supportingText = { Text("仅限小写字母开头，可含数字、_ 和 -") })
                OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("显示名称") }, singleLine = true)
                OutlinedTextField(baseUrl, { baseUrl = it.take(500) }, Modifier.fillMaxWidth(),
                    label = { Text("API 地址（例如 https://api.example.com/v1）") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                OutlinedTextField(model, { model = it.take(120) }, Modifier.fillMaxWidth(),
                    label = { Text("模型名称（例如 example-chat）") }, singleLine = true)
                OutlinedTextField(apiKey, { apiKey = it.take(4096) }, Modifier.fillMaxWidth(),
                    label = { Text("API 密钥") }, singleLine = true,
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
                baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()) { Text("保存并切换") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
private fun RowProvider(provider: ModelProviderProfile, vm: MobileViewModel) {
    Column(Modifier.fillMaxWidth()) {
        Text(provider.name)
        Text("${provider.model} · ${provider.id}")
        TextButton(onClick = { vm.activateModelProvider(provider.id) }, enabled = !vm.modelProvidersBusy) {
            Text("切换")
        }
    }
}
