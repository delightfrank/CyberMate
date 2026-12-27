package com.cybermate.app.data

import android.content.Context
import com.cybermate.app.model.MemoryCategory
import com.cybermate.app.model.MemoryItem
import com.cybermate.app.model.ProfileAuditEntry
import com.cybermate.app.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MemoryRepository(private val dir: File) {
    constructor(context: Context) : this(context.filesDir)

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    private val memoryFile: File get() = File(dir, "memory.json")
    private val profileFile: File get() = File(dir, "user_profile.json")

    private val _memories = MutableStateFlow(loadMemories())
    val memories: StateFlow<List<MemoryItem>> = _memories.asStateFlow()

    private val _profile = MutableStateFlow(loadProfile())
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    private fun loadMemories(): List<MemoryItem> {
        if (!memoryFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<MemoryItem>>(memoryFile.readText())
        }.getOrDefault(emptyList())
    }

    private fun loadProfile(): UserProfile {
        if (!profileFile.exists()) return UserProfile()
        return runCatching {
            json.decodeFromString<UserProfile>(profileFile.readText())
        }.getOrDefault(UserProfile())
    }

    private fun persistMemories(list: List<MemoryItem>) {
        runCatching {
            dir.mkdirs()
            memoryFile.writeText(json.encodeToString(list))
        }
    }

    private fun persistProfile(profile: UserProfile) {
        runCatching {
            dir.mkdirs()
            profileFile.writeText(json.encodeToString(profile))
        }
    }

    @Synchronized
    fun addMemory(
        content: String,
        category: MemoryCategory = MemoryCategory.FACT,
        reason: String = ""
    ): MemoryItem {
        val item = MemoryItem(
            id = "mem_${UUID.randomUUID().toString().take(8)}",
            category = category,
            content = content.trim(),
            reason = reason.trim()
        )
        val updated = listOf(item) + _memories.value
        _memories.value = updated
        persistMemories(updated)
        return item
    }

    @Synchronized
    fun deleteMemory(id: String) {
        val updated = _memories.value.filterNot { it.id == id }
        _memories.value = updated
        persistMemories(updated)
    }

    @Synchronized
    fun deleteMemoryByIdOrKeyword(query: String): List<MemoryItem> {
        val q = query.trim()
        if (q.isBlank()) return emptyList()
        val current = _memories.value
        val byId = current.filter { it.id.equals(q, ignoreCase = true) }
        val toRemove = if (byId.isNotEmpty()) {
            byId
        } else {
            current.filter { it.content.contains(q, ignoreCase = true) }
        }
        if (toRemove.isEmpty()) return emptyList()
        val removeIds = toRemove.map { it.id }.toSet()
        val remaining = current.filterNot { it.id in removeIds }
        _memories.value = remaining
        persistMemories(remaining)
        return toRemove
    }

    @Synchronized
    fun updateProfile(transform: (UserProfile) -> UserProfile): UserProfile {
        val updated = transform(_profile.value).copy(updatedAt = System.currentTimeMillis())
        _profile.value = updated
        persistProfile(updated)
        return updated
    }

    @Synchronized
    fun updateProfileField(field: String, value: String, reason: String = ""): UserProfile {
        val cleanField = field.trim()
        val cleanValue = value.trim()
        val current = _profile.value
        val oldVal = readProfileFieldValue(current, cleanField)
        val next = writeProfileFieldValue(current, cleanField, cleanValue) ?: return current
        val entry = ProfileAuditEntry(
            field = cleanField,
            oldValue = oldVal,
            newValue = cleanValue,
            reason = reason.trim().ifBlank { "对话中识别更新" }
        )
        val trail = (listOf(entry) + current.auditTrail).take(30)
        val updated = next.copy(
            updatedAt = System.currentTimeMillis(),
            auditTrail = trail
        )
        _profile.value = updated
        persistProfile(updated)
        return updated
    }

    @Synchronized
    fun clearProfileField(field: String, reason: String = "用户要求清除"): UserProfile {
        val defaultVal = defaultFieldValue(field.trim())
        return updateProfileField(field, defaultVal, reason)
    }

    @Synchronized
    fun clearAll() {
        _memories.value = emptyList()
        _profile.value = UserProfile()
        if (memoryFile.exists()) memoryFile.delete()
        if (profileFile.exists()) profileFile.delete()
    }

    fun formatAuditSnapshot(): String {
        val p = _profile.value
        val mems = _memories.value
        val sdf = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
        return buildString {
            appendLine("【完整用户画像清单】")
            appendLine("- nickname (称呼): ${p.nickname}")
            appendLine("- sleepHabit (作息规律): ${p.sleepHabit}")
            appendLine("- interests (兴趣爱好): ${p.interests}")
            appendLine("- preferences (偏好习惯): ${p.preferences}")
            appendLine("- frequentPlaces (常驻环境): ${p.frequentPlaces}")
            appendLine("- communicationStyle (沟通风格): ${p.communicationStyle}")
            appendLine("- recentFocus (近期关注): ${p.recentFocus}")
            appendLine("- 最后更新: ${sdf.format(Date(p.updatedAt))}")

            if (p.auditTrail.isNotEmpty()) {
                appendLine("\n【画像变更审计日志 (${p.auditTrail.size})】")
                p.auditTrail.take(10).forEach { e ->
                    val reasonPart = if (e.reason.isNotBlank()) " | 原因: ${e.reason}" else ""
                    appendLine("- [${sdf.format(Date(e.timestamp))}] ${e.field}: 「${e.oldValue}」→「${e.newValue}」$reasonPart")
                }
            }

            appendLine("\n【长期记忆清单 (${mems.size}条)】")
            if (mems.isEmpty()) {
                appendLine("（暂无记忆条目）")
            } else {
                mems.forEach { m ->
                    val reasonPart = if (m.reason.isNotBlank()) " | 依据: ${m.reason}" else ""
                    appendLine("- id=${m.id} | ${sdf.format(Date(m.createdAt))} | [${m.category.label}] ${m.content}$reasonPart")
                }
            }
        }.trim()
    }

    fun buildContextBlock(): String {
        return formatContextBlock(_profile.value, _memories.value)
    }

    private fun readProfileFieldValue(p: UserProfile, field: String): String = when (field) {
        "nickname" -> p.nickname
        "sleepHabit" -> p.sleepHabit
        "interests" -> p.interests
        "preferences" -> p.preferences
        "frequentPlaces" -> p.frequentPlaces
        "communicationStyle" -> p.communicationStyle
        "recentFocus" -> p.recentFocus
        else -> ""
    }

    private fun writeProfileFieldValue(p: UserProfile, field: String, value: String): UserProfile? = when (field) {
        "nickname" -> p.copy(nickname = value)
        "sleepHabit" -> p.copy(sleepHabit = value)
        "interests" -> p.copy(interests = value)
        "preferences" -> p.copy(preferences = value)
        "frequentPlaces" -> p.copy(frequentPlaces = value)
        "communicationStyle" -> p.copy(communicationStyle = value)
        "recentFocus" -> p.copy(recentFocus = value)
        else -> null
    }

    private fun defaultFieldValue(field: String): String = when (field) {
        "nickname" -> "博士"
        "communicationStyle" -> "自然直接"
        "recentFocus" -> "暂无"
        else -> "待观察"
    }

    companion object {
        fun formatContextBlock(profile: UserProfile, memories: List<MemoryItem>): String {
            val sb = StringBuilder()
            sb.appendLine("【用户画像 (USER_PROFILE)】")
            sb.appendLine("- 称呼: ${profile.nickname}")
            sb.appendLine("- 作息习惯: ${profile.sleepHabit}")
            sb.appendLine("- 兴趣爱好: ${profile.interests}")
            sb.appendLine("- 偏好习惯: ${profile.preferences}")
            sb.appendLine("- 常驻地点/环境: ${profile.frequentPlaces}")
            sb.appendLine("- 沟通风格: ${profile.communicationStyle}")
            sb.appendLine("- 近期关注: ${profile.recentFocus}")
            if (memories.isNotEmpty()) {
                sb.appendLine("\n【长期记忆 (MEMORY)】")
                memories.take(25).forEach { item ->
                    sb.appendLine("- [${item.category.label}] ${item.content}")
                }
            }
            return sb.toString().trim()
        }
    }
}
