package com.codexserver.mobile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.time.LocalDate

private val workbookKinds = listOf("all" to "全部", "task" to "待办", "daily" to "日记", "note" to "记录", "review" to "复盘", "template" to "模板")
private val workbookCategoryOrder = mapOf(
    "项目基础信息" to 0,
    "项目总结" to 1,
    "资源管理" to 2,
    "流程与信息展示" to 3,
    "动环专项" to 4
)

@Composable
internal fun WorkbookScreen(vm: MobileViewModel, modifier: Modifier = Modifier) {
    var filter by rememberSaveable { mutableStateOf("all") }
    var showNew by rememberSaveable { mutableStateOf(false) }
    val visible = vm.workbookItems
        .filter { filter == "all" || it.kind == filter }
        .sortedWith(compareBy<WorkbookItem> { if (it.kind == "task") 0 else 1 }
            .thenBy { workbookCategoryOrder[it.data.optString("wb-category")] ?: Int.MAX_VALUE }
            .thenBy { it.data.optInt("wb-order", Int.MAX_VALUE) }
            .thenByDescending { it.updatedAt })
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.refreshWorkbook() }
    Column(modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("知晚的工作簿", fontSize = 22.sp, fontWeight = FontWeight.Medium)
                Text("计划、记录和复盘保存在账号云端工作簿", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = vm::refreshWorkbook, enabled = !vm.workbookBusy) { LineIcon("refresh", Modifier.size(19.dp)) }
            Button(onClick = { showNew = true }, enabled = !vm.workbookBusy, shape = RoundedCornerShape(13.dp),
                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp)) { Text("新建") }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            workbookKinds.forEach { (kind, label) -> FilterChip(selected = filter == kind, onClick = { filter = kind }, label = { Text(label) }) }
        }
        vm.workbookError.takeIf { it.isNotBlank() }?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
        if (vm.workbookBusy && vm.workbookItems.isEmpty()) {
            Text("正在加载工作簿…", color = Color(0xFF929789), fontSize = 12.sp)
        }
        Surface(
            Modifier.weight(1f).fillMaxWidth(),
            shape = RoundedCornerShape(13.dp),
            color = Color(0xFFFFFEFB),
            border = BorderStroke(1.dp, Color(0xFFE9E6DD))
        ) {
            LazyColumn(contentPadding = PaddingValues(horizontal = 15.dp, vertical = 5.dp)) {
                if (visible.isEmpty() && !vm.workbookBusy) item {
                    Text("还没有内容，先留下一件小事。", Modifier.padding(vertical = 26.dp), color = Color(0xFF929789), fontSize = 13.sp)
                }
                items(visible, key = { it.id }) { item -> WorkbookItemRow(vm, item) }
            }
        }
    }
    if (showNew) NewWorkbookItemDialog(vm, { showNew = false })
}

@Composable
private fun WorkbookItemRow(vm: MobileViewModel, item: WorkbookItem) {
    val data = item.data
    val isTask = item.kind == "task"
    val done = isTask && data.optString("wb-done") == "yes"
    val title = when (item.kind) {
        "task" -> data.optString("wb-label").ifBlank { "未命名待办" }
        "daily" -> "日记 · " + data.optString("title").ifBlank { "今天" }
        "note" -> data.optString("title").ifBlank { "未命名记录" }
        "review" -> "复盘 · " + data.optString("wb-week").ifBlank { "本周" }
        else -> data.optString("title").ifBlank { "模板" }
    }
    val detail = data.optString("text").ifBlank { data.optString("description") }
    val category = data.optString("wb-category").ifBlank { item.kindLabel() }
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            if (isTask) {
                Checkbox(
                    checked = done,
                    onCheckedChange = { checked ->
                        val next = JSONObject(data.toString())
                            .put("wb-done", if (checked) "yes" else "no")
                            .put("wb-completed", if (checked) LocalDate.now().toString() else "")
                        vm.updateWorkbookItem(item, next)
                    },
                    enabled = !vm.workbookBusy,
                    colors = CheckboxDefaults.colors(
                        checkedColor = Color(0xFF7E916B),
                        uncheckedColor = Color(0xFF9DA391),
                        checkmarkColor = Color.White
                    )
                )
            } else {
                Box(Modifier.size(48.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (done) Color(0xFFA2A895) else Color(0xFF4D5646),
                    textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None
                )
                if (detail.isNotBlank()) Text(detail, fontSize = 12.sp, color = Color(0xFF858B7D), lineHeight = 18.sp)
                val meta = listOf(category, data.optString("wb-due").takeIf { it.isNotBlank() })
                    .filterNotNull().joinToString(" · ")
                Text(meta, fontSize = 10.sp, color = Color(0xFFA0A095))
            }
            if (item.kind == "template") TextButton(onClick = {
                vm.createWorkbookItem("note", JSONObject().put("title", data.optString("title") + "（副本）")
                    .put("text", data.optString("text")).put("wb-category", "随记"))
            }, enabled = !vm.workbookBusy, contentPadding = PaddingValues(horizontal = 5.dp)) { Text("使用", fontSize = 11.sp) }
            TextButton(onClick = { vm.archiveWorkbookItem(item) }, enabled = !vm.workbookBusy,
                contentPadding = PaddingValues(horizontal = 5.dp)) { Text("归档", fontSize = 11.sp, color = Color(0xFF939B88)) }
        }
        Box(Modifier.fillMaxWidth().padding(start = if (isTask) 48.dp else 0.dp).height(1.dp).background(Color(0xFFF0EEE8)))
    }
}

private fun WorkbookItem.kindLabel() = when (kind) { "task" -> "待办"; "daily" -> "日记"; "note" -> "记录"; "review" -> "复盘"; else -> "模板" }

@Composable
private fun NewWorkbookItemDialog(vm: MobileViewModel, onDismiss: () -> Unit) {
    var kind by rememberSaveable { mutableStateOf("task") }
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var due by rememberSaveable { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("新建工作簿内容") }, text = {
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("task" to "待办", "note" to "记录", "daily" to "日记", "review" to "复盘", "template" to "模板").forEach { (value, label) ->
                FilterChip(selected = kind == value, onClick = { kind = value }, label = { Text(label) })
            } }
            OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(),
                label = { Text(when (kind) { "task" -> "事项"; "daily" -> "日期（YYYY-MM-DD）"; else -> "标题" }) }, singleLine = true)
            if (kind == "task") OutlinedTextField(due, { due = it }, Modifier.fillMaxWidth(), label = { Text("日期（YYYY-MM-DD，可空）") }, singleLine = true)
            OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth(), label = { Text("内容") }, minLines = 4)
        }
    }, confirmButton = { TextButton(enabled = title.isNotBlank() && !vm.workbookBusy, onClick = {
        val data = JSONObject().put(if (kind == "task") "wb-label" else "title", title.trim()).put("text", body)
            .put("wb-done", "no").put("wb-due", due.trim())
        if (kind == "daily") data.put("wb-kind", "daily")
        vm.createWorkbookItem(kind, data); onDismiss()
    }) { Text("保存") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}
