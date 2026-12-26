package com.cybermate.app.model

import kotlinx.serialization.Serializable

@Serializable
enum class NotificationTag(val label: String, val emoji: String) {
    PICKUP_CODE("取件码", "📦"),
    VERIFICATION("验证码", "🔐"),
    PAYMENT("消费账单", "💳"),
    MESSAGE("消息", "💬"),
    GENERAL("通知", "🔔")
}

@Serializable
data class CapturedNotification(
    val id: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val tag: NotificationTag = NotificationTag.GENERAL,
    val extractedCode: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)
