package com.codexserver.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.isActive

@Composable
internal fun ExecutionSettingsDialog(vm: MobileViewModel, dismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val active = remember { vm.activeId }
    var path by remember { mutableStateOf(vm.currentExecution.cwd) }
    var mode by remember { mutableStateOf(vm.currentExecution.mode) }
    var browsing by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var folderName by remember { mutableStateOf("") }
    val saving = (active ?: "__defaults__") in vm.executionSaving
    val editable = vm.connected && !saving && !vm.workspaceCreating
    val listing = vm.workspaceListing
    val selectedPath = if (browsing) listing?.path ?: path else path
    LaunchedEffect(vm.activeId) { if (vm.activeId != active) dismiss() }
    // The workspace browser is shared with other screens. Ignore its previous result
    // until the user asks to browse, and never show an earlier save's success message.
    LaunchedEffect(Unit) { vm.clearWorkspaceError() }

    AlertDialog(
        onDismissRequest = { if (!saving && !vm.workspaceCreating) dismiss() },
        title = { Text("工作区与权限") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        LineIcon("folder", Modifier.size(20.dp), MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text("工作区", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(selectedPath, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton({
                            if (browsing && !vm.workspaceBusy && listing != null && vm.workspaceError.isBlank()) path = listing.path
                            browsing = !browsing
                            creating = false
                            if (browsing) vm.browseWorkspace(path)
                        }, enabled = editable) { Text(if (browsing) "收起" else "更换", fontSize = 13.sp) }
                    }
                }
                if (browsing) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ vm.browseWorkspace(vm.workspaceRoot) }, enabled = editable && !vm.workspaceBusy) {
                            ActionLabel("folder", "项目目录", fontSize = 12.sp)
                        }
                        IconButton({ vm.browseWorkspace(listing!!.path.substringBeforeLast('/').ifBlank { "/" }) },
                            enabled = editable && !vm.workspaceBusy && listing != null && listing.path != "/",
                            modifier = Modifier.semantics { contentDescription = "上一级目录" }) { LineIcon("arrow-up") }
                        Spacer(Modifier.weight(1f))
                        IconButton({ creating = !creating }, enabled = editable && !vm.workspaceBusy,
                            modifier = Modifier.semantics { contentDescription = "新建项目文件夹" }) { LineIcon("folder-plus") }
                    }
                    if (creating) Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(folderName, { folderName = it }, Modifier.weight(1f), singleLine = true,
                            enabled = editable, label = { Text("文件夹名称") }, textStyle = MaterialTheme.typography.bodySmall)
                        TextButton({
                            vm.createWorkspaceFolder(folderName) { created ->
                                if (scope.isActive) {
                                    path = created
                                    browsing = false
                                    creating = false
                                    folderName = ""
                                }
                            }
                        }, enabled = editable && !vm.workspaceBusy && folderName.isNotBlank()) { Text("创建") }
                    }
                    if (vm.workspaceBusy || vm.workspaceCreating) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Column(Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
                        if (listing != null && !vm.workspaceBusy && listing.children.isEmpty()) MutedText("此目录没有子文件夹")
                        listing?.children?.forEach { child ->
                            Surface(onClick = { vm.browseWorkspace(listing.path.trimEnd('/') + "/" + child) },
                                enabled = editable && !vm.workspaceBusy, color = Color.Transparent,
                                shape = RoundedCornerShape(10.dp)) {
                                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    LineIcon("folder", Modifier.size(18.dp))
                                    Text(child, Modifier.weight(1f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    LineIcon("chevron", Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    MutedText("进入目标文件夹，点完成即可选用。")
                }
                Text("权限", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column {
                    ExecutionMode.entries.forEach { option ->
                        Surface(onClick = { mode = option }, enabled = editable,
                            color = if (mode == option) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                            shape = RoundedCornerShape(12.dp)) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(mode == option, onClick = null, modifier = Modifier.padding(horizontal = 12.dp))
                                Text(option.label, fontSize = 14.sp)
                            }
                        }
                    }
                }
                MutedText(mode.description)
                MutedText(if (active == null) "作为新对话的默认设置。" else "用于当前对话的下一次发送或排队任务。")
                if (vm.workspaceError.isNotBlank()) Text(vm.workspaceError, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton({
                val submitted = vm.currentExecution.copy(cwd = selectedPath, mode = mode)
                path = selectedPath
                browsing = false
                creating = false
                vm.saveExecution(submitted) { if (scope.isActive && vm.activeId == active) dismiss() }
            }, enabled = editable && selectedPath.startsWith("/") &&
                (!browsing || (!vm.workspaceBusy && listing != null && vm.workspaceError.isBlank()))) {
                Text(if (saving) "保存中…" else "完成")
            }
        },
        dismissButton = { TextButton(dismiss, enabled = !saving && !vm.workspaceCreating) { Text("取消") } }
    )
}
