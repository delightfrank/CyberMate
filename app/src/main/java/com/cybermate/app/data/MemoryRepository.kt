package com.cybermate.app.data

import android.content.Context
import com.cybermate.app.model.MemoryCategory
import com.cybermate.app.model.MemoryItem
import com.cybermate.app.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class MemoryRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    private val memoryFile: File get() = File(context.filesDir, "memory.json")
    private val profileFile: File get() = File(context.filesDir, "user_profile.json")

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
        runCatching { memoryFile.writeText(json.encodeToString(list)) }
    }

    private fun persistProfile(profile: UserProfile) {
        runCatching { profileFile.writeText(json.encodeToString(profile)) }
    }

    fun addMemory(content: String, category: MemoryCategory = MemoryCategory.FACT): MemoryItem {
        val item = MemoryItem(
            id = UUID.randomUUID().toString(),
            category = category,
            content = content.trim()
        )
        val updated = listOf(item) + _memories.value
        _memories.value = updated
        persistMemories(updated)
        return item
    }

    fun deleteMemory(id: String) {
        val updated = _memories.value.filterNot { it.id == id }
        _memories.value = updated
        persistMemories(updated)
    }

    fun updateProfile(transform: (UserProfile) -> UserProfile): UserProfile {
        val updated = transform(_profile.value).copy(updatedAt = System.currentTimeMillis())
        _profile.value = updated
        persistProfile(updated)
        return updated
    }

    fun clearAll() {
        _memories.value = emptyList()
        _profile.value = UserProfile()
        if (memoryFile.exists()) memoryFile.delete()
        if (profileFile.exists()) profileFile.delete()
    }

    fun buildContextBlock(): String {
        return formatContextBlock(_profile.value, _memories.value)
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
