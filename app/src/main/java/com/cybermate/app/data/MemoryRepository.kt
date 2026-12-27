package com.cybermate.app.data

import android.content.Context
import com.cybermate.app.model.AutomationRule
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

data class MemorySaveResult(
    val item: MemoryItem,
    val merged: Boolean,
    val mergedFromId: String? = null,
    val previousContent: String? = null
)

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
        reason: String = "",
        expiresAt: Long? = null,
        relatedRuleId: String? = null
    ): MemoryItem = addMemoryWithReceipt(content, category, reason, expiresAt, relatedRuleId).item

    @Synchronized
    fun addMemoryWithReceipt(
        content: String,
        category: MemoryCategory = MemoryCategory.FACT,
        reason: String = "",
        expiresAt: Long? = null,
        relatedRuleId: String? = null
    ): MemorySaveResult {
        val cleanContent = content.trim()
        val cleanReason = reason.trim()
        val cleanRuleId = relatedRuleId?.takeIf { it.isNotBlank() }
        val resolvedExpiry = expiresAt ?: inferEventExpiryMillis(cleanContent)
        val current = _memories.value

        val dupIdx = current.indexOfFirst { existing ->
            !existing.isExpired() &&
                ((existing.relatedRuleId.isNullOrBlank() && cleanRuleId == null) || existing.relatedRuleId == cleanRuleId) &&
                computeTextOverlapScore(existing.content, cleanContent) >= 0.55
        }
        if (dupIdx >= 0) {
            val existing = current[dupIdx]
            val mergedContent = if (cleanContent.length >= existing.content.length) cleanContent else existing.content
            val mergedReason = mergeReasonStrings(existing.reason, cleanReason)
            val mergedExpiry = resolvedExpiry ?: existing.expiresAt
            val mergedItem = existing.copy(
                category = category,
                content = mergedContent,
                reason = mergedReason,
                createdAt = System.currentTimeMillis(),
                expiresAt = mergedExpiry,
                relatedRuleId = cleanRuleId ?: existing.relatedRuleId
            )
            val updated = listOf(mergedItem) + current.filterIndexed { i, _ -> i != dupIdx }
            _memories.value = updated
            persistMemories(updated)
            return MemorySaveResult(
                item = mergedItem,
                merged = true,
                mergedFromId = existing.id,
                previousContent = existing.content
            )
        }

        val item = MemoryItem(
            id = "mem_${UUID.randomUUID().toString().take(8)}",
            category = category,
            content = cleanContent,
            reason = cleanReason,
            expiresAt = resolvedExpiry,
            relatedRuleId = cleanRuleId
        )
        val updated = listOf(item) + current
        _memories.value = updated
        persistMemories(updated)
        return MemorySaveResult(item = item, merged = false)
    }

    @Synchronized
    fun deduplicateAndMergeMemories(nowMillis: Long = System.currentTimeMillis()): Int {
        val current = _memories.value
        val activeSorted = current.filterNot { it.isExpired(nowMillis) }.sortedByDescending { it.createdAt }
        val expired = current.filter { it.isExpired(nowMillis) }
        if (activeSorted.size <= 1) return 0

        val kept = mutableListOf<MemoryItem>()
        var mergedCount = 0
        for (candidate in activeSorted) {
            val matchIdx = kept.indexOfFirst { existing ->
                val sameRuleScope = (existing.relatedRuleId.isNullOrBlank() && candidate.relatedRuleId.isNullOrBlank()) ||
                    existing.relatedRuleId == candidate.relatedRuleId
                sameRuleScope && computeTextOverlapScore(existing.content, candidate.content) >= 0.55
            }
            if (matchIdx >= 0) {
                mergedCount += 1
                val existing = kept[matchIdx]
                val richerContent = if (existing.content.length >= candidate.content.length) existing.content else candidate.content
                val combinedReason = mergeReasonStrings(existing.reason, candidate.reason)
                kept[matchIdx] = existing.copy(
                    content = richerContent,
                    reason = combinedReason,
                    expiresAt = listOfNotNull(existing.expiresAt, candidate.expiresAt).maxOrNull(),
                    relatedRuleId = existing.relatedRuleId ?: candidate.relatedRuleId
                )
            } else {
                kept.add(candidate)
            }
        }
        if (mergedCount > 0) {
            val updated = kept + expired
            _memories.value = updated
            persistMemories(updated)
        }
        return mergedCount
    }

    @Synchronized
    fun expireMemoriesForRule(
        ruleId: String,
        ruleName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        val cleanName = ruleName.trim()
        val alarmKeywords = listOf("叫醒", "闹钟", "起床", "提醒", "定时")
        val ruleIsAlarmLike = alarmKeywords.any { cleanName.contains(it) }
        var expiredCount = 0
        val updated = _memories.value.map { item ->
            if (item.isExpired(nowMillis)) {
                item
            } else {
                val idMatch = ruleId.isNotBlank() && item.relatedRuleId == ruleId
                val nameMatch = cleanName.length >= 2 && item.content.contains(cleanName, ignoreCase = true)
                val semanticAlarmMatch = ruleIsAlarmLike &&
                    item.content.contains("已设") &&
                    alarmKeywords.any { item.content.contains(it) }
                if (idMatch || nameMatch || semanticAlarmMatch) {
                    expiredCount += 1
                    item.copy(expiresAt = nowMillis - 1000L)
                } else {
                    item
                }
            }
        }
        if (expiredCount > 0) {
            _memories.value = updated
            persistMemories(updated)
        }
        return expiredCount
    }

    @Synchronized
    fun reconcileWithActiveRules(
        rules: List<AutomationRule>,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        val activeIds = rules.filter { it.enabled && !it.archived }.map { it.id }.toSet()
        val scheduleClaims = listOf("当前已设", "已设叫醒", "已设闹钟", "已设提醒", "已设一次性")
        val cascadeTag = "[关联规则已删除/停用，自动降级]"
        var expiredCount = 0
        val updated = _memories.value.map { item ->
            if (item.isExpired(nowMillis)) {
                item
            } else {
                val orphanRuleRef = !item.relatedRuleId.isNullOrBlank() && item.relatedRuleId !in activeIds
                val staleScheduleClaim = activeIds.isEmpty() && scheduleClaims.any { item.content.contains(it) }
                if (orphanRuleRef || staleScheduleClaim) {
                    expiredCount += 1
                    val nextReason = if (item.reason.contains(cascadeTag)) {
                        item.reason
                    } else if (item.reason.isBlank()) {
                        cascadeTag
                    } else {
                        "${item.reason} $cascadeTag"
                    }
                    item.copy(
                        expiresAt = nowMillis - 1000L,
                        reason = nextReason
                    )
                } else {
                    item
                }
            }
        }
        if (expiredCount > 0) {
            _memories.value = updated
            persistMemories(updated)
        }
        return expiredCount
    }

    @Synchronized
    fun pruneExpiredMemories(nowMillis: Long = System.currentTimeMillis()): Int {
        val current = _memories.value
        val active = current.filterNot { it.isExpired(nowMillis) }
        val removedCount = current.size - active.size
        if (removedCount > 0) {
            _memories.value = active
            persistMemories(active)
        }
        return removedCount
    }

    @Synchronized
    fun clearMemoriesOnly() {
        _memories.value = emptyList()
        if (memoryFile.exists()) memoryFile.delete()
    }

    fun exportAsMarkdown(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
        val p = _profile.value
        return buildString {
            appendLine("# CyberMate 用户画像与长期记忆导出")
            appendLine()
            appendLine("## 用户画像")
            appendLine("- 称呼: ${p.nickname}")
            appendLine("- 作息规律: ${p.sleepHabit}")
            appendLine("- 兴趣爱好: ${p.interests}")
            appendLine("- 偏好习惯: ${p.preferences}")
            appendLine("- 常驻环境: ${p.frequentPlaces}")
            appendLine("- 沟通风格: ${p.communicationStyle}")
            appendLine("- 近期关注: ${p.recentFocus}")
            appendLine("- 人格特征: ${p.personality}")
            appendLine("- 自定义标签: ${p.customTags}")
            appendLine()
            appendLine("## 长期记忆 (${_memories.value.size} 条)")
            _memories.value.forEach { m ->
                val exp = m.expiresAt?.let { " | 过期时间: ${sdf.format(Date(it))}${if (m.isExpired()) "(已过期)" else ""}" }.orEmpty()
                val r = if (m.reason.isNotBlank()) " | 依据: ${m.reason}" else ""
                appendLine("- [${m.category.label}] ${m.content} (${sdf.format(Date(m.createdAt))}$r$exp)")
            }
        }.trim()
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

    @Synchronized
    fun restoreFromBackup(profile: UserProfile, memories: List<MemoryItem>) {
        val restoredProfile = profile.copy(updatedAt = System.currentTimeMillis())
        _profile.value = restoredProfile
        _memories.value = memories
        persistProfile(restoredProfile)
        persistMemories(memories)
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
            appendLine("- personality (人格/MBTI): ${p.personality}")
            appendLine("- customTags (自定义标签): ${p.customTags}")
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

    fun buildTieredContextBlock(
        queryText: String,
        maxMemories: Int = 8,
        nowMillis: Long = System.currentTimeMillis()
    ): String = formatTieredContextBlock(_profile.value, _memories.value, queryText, maxMemories, nowMillis)

    private fun readProfileFieldValue(p: UserProfile, field: String): String = when (field) {
        "nickname" -> p.nickname
        "sleepHabit" -> p.sleepHabit
        "interests" -> p.interests
        "preferences" -> p.preferences
        "frequentPlaces" -> p.frequentPlaces
        "communicationStyle" -> p.communicationStyle
        "recentFocus" -> p.recentFocus
        "personality" -> p.personality
        "customTags" -> p.customTags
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
        "personality" -> p.copy(personality = value)
        "customTags" -> p.copy(customTags = value)
        else -> null
    }

    private fun defaultFieldValue(field: String): String = when (field) {
        "nickname" -> "博士"
        "communicationStyle" -> "自然直接"
        "recentFocus" -> "暂无"
        "customTags" -> "暂无"
        else -> "待观察"
    }

    companion object {
        private val MBTI_REGEX = Regex(
            "(?<![a-z])(intj|intp|entj|entp|infj|infp|enfj|enfp|istj|isfj|estj|esfj|istp|isfp|estp|esfp)(?![a-z])"
        )
        private val NON_ALNUM_CJK_REGEX = Regex("[^a-z0-9\\u4e00-\\u9fa5]")
        private val PROFILE_DEFAULTS = setOf("", "待观察", "暂无", "自然直接", "博士")

        private fun normalizeForOverlap(text: String): String =
            NON_ALNUM_CJK_REGEX.replace(text.trim().lowercase(), "")

        private fun mergeReasonStrings(first: String, second: String): String {
            val parts = (first.split('|') + second.split('|'))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            return parts.joinToString(" | ")
        }

        fun computeTextOverlapScore(a: String, b: String): Double {
            val normA = normalizeForOverlap(a)
            val normB = normalizeForOverlap(b)
            if (normA.isBlank() || normB.isBlank()) return 0.0
            val shorterLen = minOf(normA.length, normB.length)
            if (shorterLen >= 4 && (normA.contains(normB) || normB.contains(normA))) {
                return 1.0
            }
            val mbtiA = MBTI_REGEX.findAll(a.lowercase()).map { it.value }.toSet()
            val mbtiB = MBTI_REGEX.findAll(b.lowercase()).map { it.value }.toSet()
            if (mbtiA.isNotEmpty() && mbtiA.intersect(mbtiB).isNotEmpty()) {
                return 0.9
            }
            if (normA.length < 2 || normB.length < 2) return 0.0
            val biA = (0 until normA.length - 1).map { normA.substring(it, it + 2) }.toSet()
            val biB = (0 until normB.length - 1).map { normB.substring(it, it + 2) }.toSet()
            val unionSize = biA.union(biB).size
            if (unionSize == 0) return 0.0
            return biA.intersect(biB).size.toDouble() / unionSize.toDouble()
        }

        fun inferEventExpiryMillis(
            content: String,
            nowMillis: Long = System.currentTimeMillis()
        ): Long? {
            val clean = content.trim()
            val fullRegex = Regex("(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})\\s+(\\d{1,2}):(\\d{2})")
            fullRegex.find(clean)?.let { m ->
                val cal = java.util.Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(java.util.Calendar.YEAR, m.groupValues[1].toInt())
                    set(java.util.Calendar.MONTH, m.groupValues[2].toInt().coerceIn(1, 12) - 1)
                    set(java.util.Calendar.DAY_OF_MONTH, m.groupValues[3].toInt().coerceIn(1, 31))
                    set(java.util.Calendar.HOUR_OF_DAY, m.groupValues[4].toInt().coerceIn(0, 23))
                    set(java.util.Calendar.MINUTE, m.groupValues[5].toInt().coerceIn(0, 59))
                    set(java.util.Calendar.SECOND, 0)
                    add(java.util.Calendar.HOUR_OF_DAY, 2)
                }
                return cal.timeInMillis
            }
            val mdRegex = Regex("(\\d{1,2})[-/月](\\d{1,2})日?\\s+(\\d{1,2}):(\\d{2})")
            mdRegex.find(clean)?.let { m ->
                val cal = java.util.Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(java.util.Calendar.MONTH, m.groupValues[1].toInt().coerceIn(1, 12) - 1)
                    set(java.util.Calendar.DAY_OF_MONTH, m.groupValues[2].toInt().coerceIn(1, 31))
                    set(java.util.Calendar.HOUR_OF_DAY, m.groupValues[3].toInt().coerceIn(0, 23))
                    set(java.util.Calendar.MINUTE, m.groupValues[4].toInt().coerceIn(0, 59))
                    set(java.util.Calendar.SECOND, 0)
                    add(java.util.Calendar.HOUR_OF_DAY, 2)
                }
                return cal.timeInMillis
            }
            return null
        }

        fun formatContextBlock(
            profile: UserProfile,
            memories: List<MemoryItem>,
            nowMillis: Long = System.currentTimeMillis()
        ): String {
            val sb = StringBuilder()
            sb.appendLine("【用户画像 (USER_PROFILE)】")
            sb.appendLine("- 称呼: ${profile.nickname}")
            sb.appendLine("- 作息习惯: ${profile.sleepHabit}")
            sb.appendLine("- 兴趣爱好: ${profile.interests}")
            sb.appendLine("- 偏好习惯: ${profile.preferences}")
            sb.appendLine("- 常驻地点/环境: ${profile.frequentPlaces}")
            sb.appendLine("- 沟通风格: ${profile.communicationStyle}")
            sb.appendLine("- 近期关注: ${profile.recentFocus}")
            sb.appendLine("- 人格/MBTI: ${profile.personality}")
            sb.appendLine("- 自定义标签: ${profile.customTags}")
            val activeMemories = memories.filterNot { it.isExpired(nowMillis) }
            if (activeMemories.isNotEmpty()) {
                sb.appendLine("\n【长期记忆 (MEMORY)】")
                activeMemories.take(25).forEach { item ->
                    sb.appendLine("- [${item.category.label}] ${item.content}")
                }
            }
            return sb.toString().trim()
        }

        fun formatTieredContextBlock(
            profile: UserProfile,
            memories: List<MemoryItem>,
            queryText: String,
            maxMemories: Int = 8,
            nowMillis: Long = System.currentTimeMillis()
        ): String {
            val sb = StringBuilder()
            sb.appendLine("【用户画像摘要】")
            sb.appendLine(
                "称呼:${profile.nickname} | 作息:${profile.sleepHabit} | 人格:${profile.personality} | 沟通:${profile.communicationStyle}"
            )
            sb.appendLine(
                "兴趣:${profile.interests} | 偏好:${profile.preferences} | 环境:${profile.frequentPlaces} | 关注:${profile.recentFocus} | 标签:${profile.customTags}"
            )

            val active = memories.filterNot { it.isExpired(nowMillis) }
            val profileFields = listOf(
                profile.sleepHabit,
                profile.interests,
                profile.preferences,
                profile.frequentPlaces,
                profile.communicationStyle,
                profile.recentFocus,
                profile.personality,
                profile.customTags
            ).map { it.trim() }.filter { it !in PROFILE_DEFAULTS }
            val profileDigest = profileFields.joinToString(" ")
            val normDigest = normalizeForOverlap(profileDigest)

            val nonDuplicateActive = if (profileDigest.isBlank()) {
                active
            } else {
                active.filter { m ->
                    if (m.category == MemoryCategory.EVENT) {
                        true
                    } else {
                        val normMem = normalizeForOverlap(m.content)
                        val digestOverlap = computeTextOverlapScore(profileDigest, m.content) >= 0.65 ||
                            (normMem.length >= 4 && normDigest.contains(normMem))
                        val fieldOverlap = profileFields.any { f ->
                            computeTextOverlapScore(f, m.content) >= 0.60
                        }
                        !(digestOverlap || fieldOverlap)
                    }
                }
            }

            if (nonDuplicateActive.isNotEmpty() && maxMemories > 0) {
                val events = nonDuplicateActive.filter { it.category == MemoryCategory.EVENT }.take(3)
                val qLower = queryText.trim().lowercase()
                val tokens = buildSet {
                    Regex("[a-z0-9_\\-]{2,}").findAll(qLower).forEach { add(it.value) }
                    Regex("[\\u4e00-\\u9fa5]+").findAll(qLower).forEach { m ->
                        val s = m.value
                        for (i in 0 until s.length - 1) add(s.substring(i, i + 2))
                    }
                }
                val others = nonDuplicateActive
                    .filterNot { it.category == MemoryCategory.EVENT }
                    .sortedWith(
                        compareByDescending<MemoryItem> { item ->
                            val text = item.content.lowercase()
                            var score = if (item.category == MemoryCategory.PREFERENCE) 2 else 0
                            tokens.forEach { tok -> if (text.contains(tok)) score += 4 }
                            score
                        }.thenByDescending { it.createdAt }
                    )
                val selected = mutableListOf<MemoryItem>()
                selected.addAll(events)
                for (item in others) {
                    if (selected.size >= maxMemories) break
                    if (selected.none { it.id == item.id }) selected.add(item)
                }
                sb.appendLine("\n【分层长期记忆 (生效共${active.size}条，去重按相关度注入${selected.size}条)】")
                selected.forEach { item ->
                    sb.appendLine("- [${item.category.label}] ${item.content}")
                }
            }
            return sb.toString().trim()
        }
    }
}
