package com.codexserver.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.util.Locale

internal data class ModelTokenUsage(
    val totalTokens: Long = 0,
    val inputTokens: Long = 0,
    val outputTokens: Long = 0,
    val cachedInputTokens: Long = 0,
    val conversations: Int = 0,
)

/** Reads the latest cumulative per-thread counters so duplicate notifications are harmless. */
internal fun tokenUsageSnapshot(params: JSONObject): JSONObject? {
    val threadId = params.optString("threadId").trim()
    val usage = params.optJSONObject("tokenUsage") ?: return null
    if (threadId.isBlank()) return null
    val counters = usage.optJSONObject("total") ?: return null
    val input = counters.long("inputTokens", "input_tokens")
    val output = counters.long("outputTokens", "output_tokens")
    val total = counters.long("totalTokens", "total_tokens").takeIf { it > 0 } ?: input + output
    if (input == 0L && output == 0L && total == 0L) return null
    return JSONObject()
        .put("threadId", threadId)
        .put("totalTokens", total)
        .put("inputTokens", input)
        .put("outputTokens", output)
        .put("cachedInputTokens", counters.long("cachedInputTokens", "cached_input_tokens"))
}

private fun JSONObject.long(vararg keys: String): Long = keys.firstNotNullOfOrNull { key ->
    if (!has(key) || isNull(key)) null else optLong(key, 0L).coerceAtLeast(0L)
} ?: 0L

internal fun aggregateTokenUsage(snapshots: JSONObject): ModelTokenUsage {
    var total = 0L
    var input = 0L
    var output = 0L
    var cached = 0L
    var conversations = 0
    val keys = snapshots.keys()
    while (keys.hasNext()) {
        val row = snapshots.optJSONObject(keys.next()) ?: continue
        total += row.optLong("totalTokens").coerceAtLeast(0L)
        input += row.optLong("inputTokens").coerceAtLeast(0L)
        output += row.optLong("outputTokens").coerceAtLeast(0L)
        cached += row.optLong("cachedInputTokens").coerceAtLeast(0L)
        conversations++
    }
    return ModelTokenUsage(total, input, output, cached, conversations)
}

@Composable
internal fun ModelUsagePage(vm: MobileViewModel, onBack: () -> Unit) {
    val usage = vm.modelTokenUsage()
    SettingsFrame(onBack, "模型使用情况") {
        SettingsCard {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("累计 token", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatTokenCount(usage.totalTokens), fontSize = 32.sp, fontWeight = FontWeight.Medium)
                }
                UsageRow("输入 token", usage.inputTokens)
                UsageRow("输出 token", usage.outputTokens)
                UsageRow("缓存输入（包含在输入中）", usage.cachedInputTokens)
                Text("已统计 ${usage.conversations} 个收到用量通知的对话。", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SettingsCard {
            Text("用量由 Codex 服务端通知，并按对话累计；同一对话的重复更新不会重复计数。成功请求返回的用量会自动计入。若请求失败且服务端没有返回用量，该次消耗无法统计。数据保存在本机，按登录账号和服务器配置隔离。", fontSize = 13.sp,
                lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun UsageRow(label: String, count: Long) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(formatTokenCount(count), fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

private fun formatTokenCount(count: Long): String = String.format(Locale.US, "%,d", count)
