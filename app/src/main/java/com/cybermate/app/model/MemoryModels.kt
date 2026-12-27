package com.cybermate.app.model

import kotlinx.serialization.Serializable

@Serializable
enum class MemoryCategory(val label: String) {
    FACT("事实"),
    PREFERENCE("偏好"),
    EVENT("事件"),
    NOTE("随记")
}

@Serializable
data class MemoryItem(
    val id: String,
    val category: MemoryCategory = MemoryCategory.FACT,
    val content: String,
    val reason: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long? = null,
    val relatedRuleId: String? = null
) {
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean =
        expiresAt != null && expiresAt < nowMillis
}

@Serializable
data class ProfileAuditEntry(
    val field: String,
    val oldValue: String,
    val newValue: String,
    val reason: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class UserProfile(
    val nickname: String = "博士",
    val sleepHabit: String = "待观察",
    val interests: String = "待观察",
    val preferences: String = "待观察",
    val frequentPlaces: String = "待观察",
    val communicationStyle: String = "自然直接",
    val recentFocus: String = "暂无",
    val personality: String = "待观察",
    val customTags: String = "暂无",
    val updatedAt: Long = System.currentTimeMillis(),
    val auditTrail: List<ProfileAuditEntry> = emptyList()
)
