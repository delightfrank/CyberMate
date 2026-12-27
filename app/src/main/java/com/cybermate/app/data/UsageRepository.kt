package com.cybermate.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
data class UsageStats(
    val todayDate: String = "",
    val todayRequests: Int = 0,
    val todayPromptTokens: Long = 0,
    val todayCompletionTokens: Long = 0,
    val totalRequests: Int = 0,
    val totalPromptTokens: Long = 0,
    val totalCompletionTokens: Long = 0,
    val lastUpdatedAt: Long = System.currentTimeMillis()
) {
    val todayTotalTokens: Long get() = todayPromptTokens + todayCompletionTokens
    val totalTokens: Long get() = totalPromptTokens + totalCompletionTokens
}

class UsageRepository(private val file: File) {
    constructor(context: Context) : this(File(context.filesDir, "usage_stats.json"))

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    private val _stats = MutableStateFlow(loadInitial())
    val stats: StateFlow<UsageStats> = _stats.asStateFlow()

    private fun loadInitial(): UsageStats {
        val loaded = if (file.exists()) {
            runCatching { json.decodeFromString<UsageStats>(file.readText()) }.getOrDefault(UsageStats())
        } else {
            UsageStats()
        }
        return rolloverIfNewDay(loaded, currentDateKey())
    }

    private fun persistToFile(stats: UsageStats) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(stats))
        }
    }

    @Synchronized
    fun recordUsage(
        promptTokens: Int,
        completionTokens: Int,
        dateKey: String = currentDateKey()
    ): UsageStats {
        val base = rolloverIfNewDay(_stats.value, dateKey)
        val pTok = promptTokens.coerceAtLeast(0).toLong()
        val cTok = completionTokens.coerceAtLeast(0).toLong()
        val next = base.copy(
            todayDate = dateKey,
            todayRequests = base.todayRequests + 1,
            todayPromptTokens = base.todayPromptTokens + pTok,
            todayCompletionTokens = base.todayCompletionTokens + cTok,
            totalRequests = base.totalRequests + 1,
            totalPromptTokens = base.totalPromptTokens + pTok,
            totalCompletionTokens = base.totalCompletionTokens + cTok,
            lastUpdatedAt = System.currentTimeMillis()
        )
        _stats.value = next
        persistToFile(next)
        return next
    }

    @Synchronized
    fun reset() {
        val fresh = UsageStats(todayDate = currentDateKey())
        _stats.value = fresh
        persistToFile(fresh)
    }

    fun getTodaySnapshot(nowMillis: Long = System.currentTimeMillis()): UsageStats =
        rolloverIfNewDay(_stats.value, currentDateKey(nowMillis))

    fun formatSummary(modelName: String): String {
        val s = getTodaySnapshot()
        val todayCost = estimateCostCny(modelName, s.todayPromptTokens, s.todayCompletionTokens)
        val totalCost = estimateCostCny(modelName, s.totalPromptTokens, s.totalCompletionTokens)
        return """
            【API 用量与估算成本 ($modelName)】
            - 今日 (${s.todayDate}): 请求 ${s.todayRequests} 次 | Token ${s.todayTotalTokens} (输入 ${s.todayPromptTokens} + 输出 ${s.todayCompletionTokens}) | 约 ¥${formatCny(todayCost)}
            - 累计总计: 请求 ${s.totalRequests} 次 | Token ${s.totalTokens} | 约 ¥${formatCny(totalCost)}
            注：实际扣费以模型服务商控制台为准，本统计仅作本地参考。
        """.trimIndent()
    }

    companion object {
        fun currentDateKey(nowMillis: Long = System.currentTimeMillis()): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(nowMillis))

        fun snapshotForToday(stats: UsageStats, nowMillis: Long = System.currentTimeMillis()): UsageStats =
            rolloverIfNewDay(stats, currentDateKey(nowMillis))

        private fun rolloverIfNewDay(stats: UsageStats, todayKey: String): UsageStats {
            if (stats.todayDate == todayKey) return stats
            return stats.copy(
                todayDate = todayKey,
                todayRequests = 0,
                todayPromptTokens = 0,
                todayCompletionTokens = 0
            )
        }

        /**
         * Coarse per-million-token CNY rates for popular Chinese/OpenAI endpoints so cost is transparent.
         */
        fun estimateCostCny(modelName: String, promptTokens: Long, completionTokens: Long): Double {
            val lower = modelName.trim().lowercase(Locale.ROOT)
            val (inPerMillion, outPerMillion) = when {
                lower.contains("gpt-4o-mini") -> 1.1 to 4.4
                lower.contains("gpt-4o") || lower.contains("gpt-4.1") -> 18.0 to 72.0
                lower.contains("qwen-plus") -> 0.8 to 2.0
                lower.contains("qwen-max") -> 2.4 to 9.6
                lower.contains("reasoner") || lower.contains("r1") -> 4.0 to 16.0
                else -> 2.0 to 8.0 // DeepSeek-V3 / default mainstream rates
            }
            return (promptTokens / 1_000_000.0) * inPerMillion +
                (completionTokens / 1_000_000.0) * outPerMillion
        }

        fun formatCny(amount: Double): String = when {
            amount <= 0.0 -> "0.00"
            amount < 0.01 -> String.format(Locale.US, "%.4f", amount)
            else -> String.format(Locale.US, "%.2f", amount)
        }
    }
}
