package com.cybermate.app.model

import kotlinx.serialization.Serializable

@Serializable
enum class TriggerType(val label: String) {
    ONE_SHOT_TIME("一次性定时"),
    DAILY_TIME("每日定时"),
    INTERVAL_HOURS("每隔 N 小时"),
    BATTERY_LOW("低电量触发"),
    CHARGING_CONNECTED("插电充电触发"),
    NOTIFICATION_RECEIVED("收到指定通知触发"),
    MANUAL("手动触发")
}

@Serializable
data class AutomationRule(
    val id: String,
    val name: String,
    val description: String = "",
    val triggerType: TriggerType,
    val triggerValue: String = "", // e.g. "08:30", "+30m", "2026-12-27 08:30", or "4"
    val scheduledTriggerAt: Long? = null,
    val actionPrompt: String,
    val enabled: Boolean = true,
    val archived: Boolean = false,
    val disabledReason: String = "",
    val maxRuns: Int = 0, // 0 = 不限制次数
    val stopOnSuccess: Boolean = false,
    val runCount: Int = 0,
    val maxRetries: Int = 2,
    val retryDelayMinutes: Int = 5,
    val cooldownMinutes: Int = 5,
    val consecutiveFailures: Int = 0,
    val lastRunAt: Long? = null,
    val lastResult: String? = null
)

@Serializable
data class ExecutionLog(
    val id: String,
    val ruleId: String,
    val ruleName: String,
    val timestamp: Long = System.currentTimeMillis(),
    val success: Boolean,
    val summary: String
)
