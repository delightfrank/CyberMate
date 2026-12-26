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

class AutomationRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    private val rulesFile: File get() = File(context.filesDir, "rules.json")
    private val logsFile: File get() = File(context.filesDir, "logs.json")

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
        runCatching { rulesFile.writeText(json.encodeToString(list)) }
    }

    private fun persistLogs(list: List<ExecutionLog>) {
        runCatching { logsFile.writeText(json.encodeToString(list)) }
    }

    fun addRule(rule: AutomationRule): AutomationRule {
        val updated = listOf(rule) + _rules.value
        _rules.value = updated
        persistRules(updated)
        return rule
    }

    fun toggleRule(id: String, enabled: Boolean) {
        val updated = _rules.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
        _rules.value = updated
        persistRules(updated)
    }

    fun deleteRule(id: String) {
        val updated = _rules.value.filterNot { it.id == id }
        _rules.value = updated
        persistRules(updated)
    }

    fun getRule(id: String): AutomationRule? = _rules.value.find { it.id == id }

    fun recordExecution(ruleId: String, ruleName: String, success: Boolean, summary: String) {
        val now = System.currentTimeMillis()
        val updatedRules = _rules.value.map {
            if (it.id == ruleId) it.copy(lastRunAt = now, lastResult = summary.take(120)) else it
        }
        _rules.value = updatedRules
        persistRules(updatedRules)

        val log = ExecutionLog(
            id = UUID.randomUUID().toString(),
            ruleId = ruleId,
            ruleName = ruleName,
            timestamp = now,
            success = success,
            summary = summary
        )
        val updatedLogs = (listOf(log) + _logs.value).take(50)
        _logs.value = updatedLogs
        persistLogs(updatedLogs)
    }
}
