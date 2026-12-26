package com.cybermate.app.model

import kotlinx.serialization.Serializable

@Serializable
enum class TriggerType(val label: String) {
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
    val triggerValue: String = "", // e.g. "08:30" or "4"
    val actionPrompt: String,
    val enabled: Boolean = true,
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
