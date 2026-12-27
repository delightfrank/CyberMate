package com.cybermate.app.data

import android.content.Context
import com.cybermate.app.model.AutomationRule
import com.cybermate.app.model.ExecutionLog
import com.cybermate.app.model.TriggerType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class AutomationRepository(private val fileDir: File) {
    constructor(context: Context) : this(context.filesDir)

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    private val rulesFile: File get() = File(fileDir, "rules.json")
    private val logsFile: File get() = File(fileDir, "logs.json")

    private val _rules = MutableStateFlow(loadRules())
    val rules: StateFlow<List<AutomationRule>> = _rules.asStateFlow()

    private val _logs = MutableStateFlow(loadLogs())
    val logs: StateFlow<List<ExecutionLog>> = _logs.asStateFlow()

    private fun loadRules(): List<AutomationRule> {
        if (!rulesFile.exists()) {
            val defaults = listOf(
                AutomationRule(
                    id = "default_morning_brief",
                    name = "每日科技早报",
                    description = "每天早上 8:30 自动抓取科技资讯并发送简报通知",
                    triggerType = TriggerType.DAILY_TIME,
                    triggerValue = "08:30",
                    actionPrompt = "请抓取 Hacker News 或 36Kr 首页最新 3 条科技动态，用简短中文总结后调用 send_notification 发给我。",
                    enabled = false
                ),
                AutomationRule(
                    id = "default_battery_care",
                    name = "低电量温柔提醒",
                    description = "电量低于 15% 时提醒充电并记录状态",
                    triggerType = TriggerType.BATTERY_LOW,
                    triggerValue = "15",
                    actionPrompt = "读取当前设备状态，用搭子的口吻发送一条提醒我及时充电的贴心通知。",
                    enabled = false
                )
            )
            persistRules(defaults)
            return defaults
        }
        return runCatching { json.decodeFromString<List<AutomationRule>>(rulesFile.readText()) }.getOrDefault(emptyList())
    }

    private fun loadLogs(): List<ExecutionLog> {
        if (!logsFile.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<ExecutionLog>>(logsFile.readText()) }.getOrDefault(emptyList())
    }

    private fun persistRules(list: List<AutomationRule>) {
        runCatching {
            fileDir.mkdirs()
            rulesFile.writeText(json.encodeToString(list))
        }
    }

    private fun persistLogs(list: List<ExecutionLog>) {
        runCatching {
            fileDir.mkdirs()
            logsFile.writeText(json.encodeToString(list))
        }
    }

    @Synchronized
    fun addRule(rule: AutomationRule): AutomationRule {
        val updated = listOf(rule) + _rules.value
        _rules.value = updated
        persistRules(updated)
        return rule
    }

    @Synchronized
    fun updateRule(id: String, transform: (AutomationRule) -> AutomationRule): AutomationRule? {
        val current = _rules.value
        val idx = current.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val updatedRule = transform(current[idx])
        val updatedList = current.toMutableList().also { it[idx] = updatedRule }
        _rules.value = updatedList
        persistRules(updatedList)
        return updatedRule
    }

    @Synchronized
    fun toggleRule(id: String, enabled: Boolean) {
        updateRule(id) { it.copy(enabled = enabled) }
    }

    @Synchronized
    fun deleteRule(id: String): Boolean {
        val current = _rules.value
        val updated = current.filterNot { it.id == id }
        if (updated.size == current.size) return false
        _rules.value = updated
        persistRules(updated)
        return true
    }

    fun getRule(id: String): AutomationRule? = _rules.value.find { it.id == id }

    fun findRuleByNameOrId(query: String): AutomationRule? {
        val q = query.trim()
        if (q.isBlank()) return null
        val list = _rules.value
        return list.firstOrNull { it.id.equals(q, ignoreCase = true) }
            ?: list.firstOrNull { it.name.equals(q, ignoreCase = true) }
            ?: list.firstOrNull { it.name.contains(q, ignoreCase = true) }
    }

    fun queryLogs(ruleIdOrName: String = "", limit: Int = 15): List<ExecutionLog> {
        val q = ruleIdOrName.trim()
        val list = _logs.value
        val filtered = if (q.isBlank()) {
            list
        } else {
            list.filter {
                it.ruleId.equals(q, ignoreCase = true) || it.ruleName.contains(q, ignoreCase = true)
            }
        }
        return filtered.take(limit.coerceIn(1, 50))
    }

    @Synchronized
    fun recordExecution(ruleId: String, ruleName: String, success: Boolean, summary: String): Boolean {
        val now = System.currentTimeMillis()
        var autoDisabled = false
        var termReason: String? = null

        val updatedRules = _rules.value.map { rule ->
            if (rule.id != ruleId) {
                rule
            } else {
                val nextCount = rule.runCount + 1
                val hitOneShot = rule.triggerType == TriggerType.ONE_SHOT_TIME
                val hitMaxRuns = rule.maxRuns > 0 && nextCount >= rule.maxRuns
                val hitStopOnSuccess = rule.stopOnSuccess && success
                val shouldDisable = hitOneShot || hitMaxRuns || hitStopOnSuccess
                if (shouldDisable) {
                    autoDisabled = true
                    termReason = when {
                        hitOneShot -> "一次性定时已执行，自动停用"
                        hitMaxRuns -> "已达到最大执行次数 (${rule.maxRuns}次)，自动停用"
                        else -> "已达成成功一次即止条件，自动停用"
                    }
                }
                rule.copy(
                    runCount = nextCount,
                    enabled = if (shouldDisable) false else rule.enabled,
                    lastRunAt = now,
                    lastResult = summary.take(120)
                )
            }
        }
        _rules.value = updatedRules
        persistRules(updatedRules)

        val finalSummary = if (termReason != null) "$summary [$termReason]" else summary
        val log = ExecutionLog(
            id = UUID.randomUUID().toString(),
            ruleId = ruleId,
            ruleName = ruleName,
            timestamp = now,
            success = success,
            summary = finalSummary
        )
        val updatedLogs = (listOf(log) + _logs.value).take(60)
        _logs.value = updatedLogs
        persistLogs(updatedLogs)
        return autoDisabled
    }
}
