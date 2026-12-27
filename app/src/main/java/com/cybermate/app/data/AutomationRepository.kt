package com.cybermate.app.data

import android.content.Context
import com.cybermate.app.automation.AutomationScheduler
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
import kotlin.math.abs

data class FailureOutcome(
    val shouldRetry: Boolean,
    val retryDelayMinutes: Int,
    val autoDisabled: Boolean,
    val attemptNumber: Int,
    val maxRetries: Int
)

class AutomationRepository(private val fileDir: File) {
    constructor(context: Context) : this(context.filesDir)

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    private val rulesFile: File get() = File(fileDir, "rules.json")
    private val logsFile: File get() = File(fileDir, "logs.json")

    private val _rules = MutableStateFlow(loadRules())
    val rules: StateFlow<List<AutomationRule>> = _rules.asStateFlow()

    private val _logs = MutableStateFlow(loadLogs())
    val logs: StateFlow<List<ExecutionLog>> = _logs.asStateFlow()

    private val inFlightRuleIds = mutableSetOf<String>()

    var onRulesChanged: ((List<AutomationRule>) -> Unit)? = null

    private fun commitRules(list: List<AutomationRule>) {
        _rules.value = list
        persistRules(list)
        onRulesChanged?.invoke(list)
    }

    private fun prependLog(ruleId: String, ruleName: String, success: Boolean, summary: String) {
        val log = ExecutionLog(
            id = UUID.randomUUID().toString(),
            ruleId = ruleId,
            ruleName = ruleName,
            timestamp = System.currentTimeMillis(),
            success = success,
            summary = summary
        )
        val updatedLogs = (listOf(log) + _logs.value).take(60)
        _logs.value = updatedLogs
        persistLogs(updatedLogs)
    }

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
                    enabled = false,
                    disabledReason = "系统默认模板（初始未启用，按需开启）"
                ),
                AutomationRule(
                    id = "default_battery_care",
                    name = "低电量温柔提醒",
                    description = "电量低于 15% 时提醒充电并记录状态",
                    triggerType = TriggerType.BATTERY_LOW,
                    triggerValue = "15",
                    actionPrompt = "读取当前设备状态，用搭子的口吻发送一条提醒我及时充电的贴心通知。",
                    enabled = false,
                    disabledReason = "系统默认模板（初始未启用，按需开启）"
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
        commitRules(updated)
        return rule
    }

    @Synchronized
    fun restoreRules(list: List<AutomationRule>) {
        commitRules(list)
    }

    @Synchronized
    fun updateRule(id: String, transform: (AutomationRule) -> AutomationRule): AutomationRule? {
        val current = _rules.value
        val idx = current.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val updatedRule = transform(current[idx])
        val updatedList = current.toMutableList().also { it[idx] = updatedRule }
        commitRules(updatedList)
        return updatedRule
    }

    @Synchronized
    fun toggleRule(id: String, enabled: Boolean, reason: String = "") {
        val cleanReason = if (!enabled) reason.ifBlank { "手动停用" } else ""
        val updated = updateRule(id) {
            it.copy(
                enabled = enabled,
                disabledReason = cleanReason,
                consecutiveFailures = if (enabled) 0 else it.consecutiveFailures
            )
        }
        if (updated != null && !enabled) {
            prependLog(updated.id, updated.name, true, "规则已停用：$cleanReason")
        }
    }

    @Synchronized
    fun deleteRule(id: String): Boolean {
        val current = _rules.value
        val updated = current.filterNot { it.id == id }
        if (updated.size == current.size) return false
        commitRules(updated)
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

    fun detectConflicts(candidate: AutomationRule, ignoreRuleId: String? = null): List<AutomationRule> {
        return _rules.value.filter { existing ->
            if (!existing.enabled || existing.archived) return@filter false
            if (ignoreRuleId != null && existing.id == ignoreRuleId) return@filter false
            if (existing.name.equals(candidate.name, ignoreCase = true)) return@filter true

            when {
                (existing.triggerType == TriggerType.DAILY_TIME || existing.triggerType == TriggerType.ONE_SHOT_TIME) &&
                    (candidate.triggerType == TriggerType.DAILY_TIME || candidate.triggerType == TriggerType.ONE_SHOT_TIME) -> {
                    val t1 = if (existing.triggerType == TriggerType.DAILY_TIME) {
                        AutomationScheduler.computeNextDailyTriggerMillis(existing.triggerValue)
                    } else {
                        existing.scheduledTriggerAt
                            ?: AutomationScheduler.computeOneShotTriggerMillis(existing.triggerValue)
                    }
                    val t2 = if (candidate.triggerType == TriggerType.DAILY_TIME) {
                        AutomationScheduler.computeNextDailyTriggerMillis(candidate.triggerValue)
                    } else {
                        candidate.scheduledTriggerAt
                            ?: AutomationScheduler.computeOneShotTriggerMillis(candidate.triggerValue)
                    }
                    t1 > 0L && t2 > 0L && abs(t1 - t2) <= 5 * 60_000L
                }
                existing.triggerType == TriggerType.NOTIFICATION_RECEIVED &&
                    candidate.triggerType == TriggerType.NOTIFICATION_RECEIVED -> {
                    existing.triggerValue.trim().equals(candidate.triggerValue.trim(), ignoreCase = true)
                }
                else -> false
            }
        }
    }

    @Synchronized
    fun tryBeginExecution(
        ruleId: String,
        isTestRun: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): AutomationRule? {
        if (!inFlightRuleIds.add(ruleId)) return null
        val rule = _rules.value.find { it.id == ruleId }
        if (rule == null) {
            inFlightRuleIds.remove(ruleId)
            return null
        }
        if (!isTestRun) {
            if (!rule.enabled) {
                inFlightRuleIds.remove(ruleId)
                return null
            }
            if (rule.maxRuns > 0 && rule.runCount >= rule.maxRuns) {
                updateRule(ruleId) {
                    it.copy(
                        enabled = false,
                        disabledReason = "已达到最大执行次数 (${rule.maxRuns}次)，自动停用"
                    )
                }
                inFlightRuleIds.remove(ruleId)
                return null
            }
            if ((rule.triggerType == TriggerType.ONE_SHOT_TIME || rule.triggerType == TriggerType.DAILY_TIME) &&
                rule.lastRunAt != null &&
                nowMillis - rule.lastRunAt < 60_000L
            ) {
                inFlightRuleIds.remove(ruleId)
                return null
            }
            if ((rule.triggerType == TriggerType.NOTIFICATION_RECEIVED ||
                    rule.triggerType == TriggerType.BATTERY_LOW ||
                    rule.triggerType == TriggerType.CHARGING_CONNECTED) &&
                rule.lastRunAt != null &&
                rule.cooldownMinutes > 0 &&
                nowMillis - rule.lastRunAt < rule.cooldownMinutes * 60_000L
            ) {
                inFlightRuleIds.remove(ruleId)
                return null
            }
            if (rule.triggerType == TriggerType.ONE_SHOT_TIME) {
                val current = _rules.value
                val idx = current.indexOfFirst { it.id == ruleId }
                if (idx >= 0) {
                    val updatedList = current.toMutableList().also {
                        it[idx] = it[idx].copy(enabled = false, disabledReason = "一次性定时触发执行中")
                    }
                    _rules.value = updatedList
                    persistRules(updatedList)
                }
            }
        }
        return rule
    }

    @Synchronized
    fun finishExecution(ruleId: String) {
        inFlightRuleIds.remove(ruleId)
    }

    @Synchronized
    fun markExpiredIfPast(ruleId: String) {
        val updated = updateRule(ruleId) {
            it.copy(
                enabled = false,
                disabledReason = "设定时间已过期，自动停用",
                lastResult = "⏰ 设定时间已过期，未触发并自动停用"
            )
        }
        if (updated != null) {
            prependLog(updated.id, updated.name, false, "⏰ 设定时间已过期，未触发并自动停用")
        }
    }

    @Synchronized
    fun recordTestExecution(ruleId: String, ruleName: String, success: Boolean, summary: String) {
        val now = System.currentTimeMillis()
        val updatedRules = _rules.value.map { rule ->
            if (rule.id != ruleId) rule
            else rule.copy(lastResult = "[试跑] $summary".take(120))
        }
        commitRules(updatedRules)

        val log = ExecutionLog(
            id = UUID.randomUUID().toString(),
            ruleId = ruleId,
            ruleName = ruleName,
            timestamp = now,
            success = success,
            summary = "[试跑验证] $summary"
        )
        val updatedLogs = (listOf(log) + _logs.value).take(60)
        _logs.value = updatedLogs
        persistLogs(updatedLogs)
    }

    fun buildActiveRulesPromptBlock(nowMillis: Long = System.currentTimeMillis()): String {
        val active = _rules.value.filter { it.enabled && !it.archived }
        if (active.isEmpty()) {
            return "当前没有任何处于启用状态的自动化规则。"
        }
        return active.joinToString("\n") { r ->
            val nextLabel = AutomationScheduler.formatNextTriggerLabel(r.triggerType, r.triggerValue, nowMillis)
            val lim = if (r.maxRuns > 0) "剩余${(r.maxRuns - r.runCount).coerceAtLeast(0)}/${r.maxRuns}次" else "已执行${r.runCount}次"
            val hint = if (nextLabel.isNotBlank()) " | $nextLabel" else ""
            "- 「${r.name}」(id=${r.id}) [${r.triggerType.label} ${r.triggerValue}$hint | $lim]"
        }
    }

    @Synchronized
    fun archiveRule(id: String, archived: Boolean): AutomationRule? {
        return updateRule(id) { rule ->
            rule.copy(
                archived = archived,
                enabled = if (archived) false else rule.enabled,
                disabledReason = if (archived) rule.disabledReason.ifBlank { "已归档收纳" } else rule.disabledReason
            )
        }
    }

    @Synchronized
    fun archiveAllDisabled(): Int {
        var count = 0
        val updated = _rules.value.map { rule ->
            if (!rule.enabled && !rule.archived) {
                count += 1
                rule.copy(archived = true)
            } else {
                rule
            }
        }
        if (count > 0) {
            commitRules(updated)
        }
        return count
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
                        hitOneShot -> if (success) "一次性定时已执行，自动停用并归档" else "一次性定时已执行，自动停用"
                        hitMaxRuns -> "已达到最大执行次数 (${rule.maxRuns}次)，自动停用"
                        else -> "已达成成功一次即止条件，自动停用"
                    }
                }
                rule.copy(
                    runCount = nextCount,
                    consecutiveFailures = if (success) 0 else rule.consecutiveFailures + 1,
                    enabled = if (shouldDisable) false else rule.enabled,
                    archived = if (hitOneShot && success) true else rule.archived,
                    disabledReason = if (shouldDisable) termReason.orEmpty() else rule.disabledReason,
                    lastRunAt = now,
                    lastResult = summary.take(120)
                )
            }
        }
        commitRules(updatedRules)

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

    @Synchronized
    fun recordFailureWithRetryPolicy(
        ruleId: String,
        ruleName: String,
        errorSummary: String
    ): FailureOutcome {
        val now = System.currentTimeMillis()
        var outcome = FailureOutcome(
            shouldRetry = false,
            retryDelayMinutes = 5,
            autoDisabled = false,
            attemptNumber = 1,
            maxRetries = 0
        )

        val updatedRules = _rules.value.map { rule ->
            if (rule.id != ruleId) {
                rule
            } else {
                val failures = rule.consecutiveFailures + 1
                val maxR = rule.maxRetries.coerceAtLeast(0)
                val shouldRetry = failures <= maxR
                val autoDisable = !shouldRetry
                outcome = FailureOutcome(
                    shouldRetry = shouldRetry,
                    retryDelayMinutes = rule.retryDelayMinutes.coerceIn(1, 60),
                    autoDisabled = autoDisable,
                    attemptNumber = failures,
                    maxRetries = maxR
                )
                val statusNote = if (shouldRetry) {
                    "第 $failures/${maxR + 1} 次失败，将在 ${outcome.retryDelayMinutes} 分钟后重试"
                } else {
                    "连续失败 $failures 次超过重试上限，已自动停用"
                }
                rule.copy(
                    consecutiveFailures = failures,
                    enabled = if (autoDisable) false else if (shouldRetry) true else rule.enabled,
                    disabledReason = if (autoDisable) "连续失败 $failures 次超过重试上限，自动停用" else rule.disabledReason,
                    lastRunAt = now,
                    lastResult = "❌ $statusNote：$errorSummary".take(120)
                )
            }
        }
        commitRules(updatedRules)

        val logSummary = if (outcome.shouldRetry) {
            "$errorSummary [将在 ${outcome.retryDelayMinutes} 分钟后进行第 ${outcome.attemptNumber}/${outcome.maxRetries} 次失败重试]"
        } else {
            "$errorSummary [连续失败达到上限 (${outcome.maxRetries}次重试均失败)，规则已自动停用]"
        }
        val log = ExecutionLog(
            id = UUID.randomUUID().toString(),
            ruleId = ruleId,
            ruleName = ruleName,
            timestamp = now,
            success = false,
            summary = logSummary
        )
        val updatedLogs = (listOf(log) + _logs.value).take(60)
        _logs.value = updatedLogs
        persistLogs(updatedLogs)
        return outcome
    }
}
