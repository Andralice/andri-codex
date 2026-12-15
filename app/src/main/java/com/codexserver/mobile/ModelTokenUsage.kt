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
    val byModel: List<ModelTokenUsageByModel> = emptyList(),
)

internal data class ModelTokenUsageByModel(
    val provider: String,
    val model: String,
    val totalTokens: Long,
    val inputTokens: Long,
    val outputTokens: Long,
    val cachedInputTokens: Long,
    val conversations: Int,
)

/** Reads the latest cumulative per-thread counters so duplicate notifications are harmless. */
internal fun tokenUsageSnapshot(params: JSONObject, model: String, provider: String): JSONObject? {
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
        .put("provider", provider.ifBlank { "未知供应商" })
        .put("model", model.ifBlank { "未知模型" })
        .put("totalTokens", total)
        .put("inputTokens", input)
        .put("outputTokens", output)
        .put("cachedInputTokens", counters.long("cachedInputTokens", "cached_input_tokens"))
}

private fun JSONObject.long(vararg keys: String): Long = keys.firstNotNullOfOrNull { key ->
    if (!has(key) || isNull(key)) null else optLong(key, 0L).coerceAtLeast(0L)
} ?: 0L

internal data class ModelUsageIdentity(val model: String, val provider: String)

internal fun aggregateTokenUsage(snapshots: JSONObject, identityForThread: (String) -> ModelUsageIdentity = { ModelUsageIdentity("未知模型", "未知供应商") }): ModelTokenUsage {
    var total = 0L
    var input = 0L
    var output = 0L
    var cached = 0L
    var conversations = 0
    val byModel = linkedMapOf<String, LongArray>()
    val keys = snapshots.keys()
    while (keys.hasNext()) {
        val threadId = keys.next()
        val row = snapshots.optJSONObject(threadId) ?: continue
        val identity = identityForThread(threadId)
        val model = row.optString("model").ifBlank { identity.model.ifBlank { "未知模型" } }
        val provider = row.optString("provider").ifBlank { identity.provider.ifBlank { "未知供应商" } }
        total += row.optLong("totalTokens").coerceAtLeast(0L)
        input += row.optLong("inputTokens").coerceAtLeast(0L)
        output += row.optLong("outputTokens").coerceAtLeast(0L)
        cached += row.optLong("cachedInputTokens").coerceAtLeast(0L)
        conversations++
        val values = byModel.getOrPut(provider + "\u0000" + model) { LongArray(5) }
        values[0] += row.optLong("totalTokens").coerceAtLeast(0L)
        values[1] += row.optLong("inputTokens").coerceAtLeast(0L)
        values[2] += row.optLong("outputTokens").coerceAtLeast(0L)
        values[3] += row.optLong("cachedInputTokens").coerceAtLeast(0L)
        values[4]++
    }
    return ModelTokenUsage(total, input, output, cached, conversations,
        byModel.map { (key, values) ->
            val (provider, model) = key.split("\u0000", limit = 2)
            ModelTokenUsageByModel(provider, model, values[0], values[1], values[2], values[3], values[4].toInt())
        }
            .sortedByDescending { it.totalTokens })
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
        if (usage.byModel.isNotEmpty()) {
            SettingsCard {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("按模型", fontSize = 17.sp, fontWeight = FontWeight.Medium)
                    usage.byModel.forEach { row ->
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                val providerName = vm.modelProviders.firstOrNull { it.id == row.provider }?.name ?: row.provider
                                Text("$providerName · ${row.model}", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(formatTokenCount(row.totalTokens), fontSize = 15.sp)
                            }
                            Text("输入 ${formatTokenCount(row.inputTokens)} · 输出 ${formatTokenCount(row.outputTokens)} · 缓存 ${formatTokenCount(row.cachedInputTokens)}",
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        SettingsCard {
            Text("用量由 Codex 服务端通知，并按对话累计；同一对话的重复更新不会重复计数。按模型和供应商分别统计，即使模型名称相同也会分开显示。成功请求返回的用量会自动计入。若请求失败且服务端没有返回用量，该次消耗无法统计。数据保存在本机，按登录账号和服务器配置隔离。", fontSize = 13.sp,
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
