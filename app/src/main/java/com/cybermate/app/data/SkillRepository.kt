package com.cybermate.app.data

import android.content.Context
import com.cybermate.app.model.CustomSkill
import com.cybermate.app.model.SkillType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class SkillRepository(private val file: File) {
    constructor(context: Context) : this(File(context.filesDir, "custom_skills.json"))

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val _skills = MutableStateFlow<List<CustomSkill>>(loadInitial())
    val skills: StateFlow<List<CustomSkill>> = _skills.asStateFlow()

    private fun loadInitial(): List<CustomSkill> {
        if (!file.exists()) {
            val seeded = seedBuiltInSamples()
            persistToFile(seeded)
            return seeded
        }
        return runCatching {
            json.decodeFromString<List<CustomSkill>>(file.readText())
        }.getOrElse { emptyList() }
    }

    private fun seedBuiltInSamples(): List<CustomSkill> {
        val now = System.currentTimeMillis()
        return listOf(
            CustomSkill(
                id = "skill_weather_wttr",
                name = "城市实时天气速查",
                description = "通过 wttr.in 查询任意城市的实时天气、气温与风况摘要",
                type = SkillType.HTTP_TEMPLATE,
                parametersSchema = "city (城市拼音或英文，如 Beijing / Shanghai)",
                content = "https://wttr.in/{{city}}?format=3&lang=zh",
                sampleParamsJson = "{\"city\":\"Beijing\"}",
                expectedKeyword = "Beijing",
                runCount = 0,
                version = 1,
                createdAt = now,
                updatedAt = now,
                isBuiltInSample = true
            ),
            CustomSkill(
                id = "skill_tactful_reply",
                name = "高情商回复润色",
                description = "将生硬的消息草稿改写得自然、得体且有分寸",
                type = SkillType.PROMPT_TOOL,
                parametersSchema = "draft (原始草稿), tone (期望语气，如 礼貌委婉/轻松幽默)",
                content = "请将以下消息草稿按照「{{tone}}」的语气润色，给出 2 个可直接复制发送的精简版本并说明各自适用场合：\n草稿：{{draft}}",
                sampleParamsJson = "{\"draft\":\"我不去了\",\"tone\":\"礼貌委婉\"}",
                expectedKeyword = "我不去了",
                runCount = 0,
                version = 1,
                createdAt = now,
                updatedAt = now,
                isBuiltInSample = true
            )
        )
    }

    private fun persistToFile(list: List<CustomSkill>) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(list))
        }
    }

    @Synchronized
    private fun saveList(list: List<CustomSkill>) {
        _skills.value = list
        persistToFile(list)
    }

    @Synchronized
    fun createOrUpdateSkill(
        name: String,
        description: String,
        type: SkillType,
        parametersSchema: String,
        content: String,
        sampleParamsJson: String = "",
        expectedKeyword: String = "",
        existingId: String? = null
    ): CustomSkill {
        val trimmedName = name.trim()
        val current = _skills.value.toMutableList()
        val now = System.currentTimeMillis()
        val matchIdx = current.indexOfFirst {
            (!existingId.isNullOrBlank() && it.id == existingId) ||
                it.name.equals(trimmedName, ignoreCase = true)
        }
        val saved = if (matchIdx >= 0) {
            val prev = current[matchIdx]
            prev.copy(
                name = trimmedName.ifBlank { prev.name },
                description = description.trim().ifBlank { prev.description },
                type = type,
                parametersSchema = parametersSchema.trim(),
                content = content.trim(),
                sampleParamsJson = sampleParamsJson.trim().ifBlank { prev.sampleParamsJson },
                expectedKeyword = expectedKeyword.trim().ifBlank { prev.expectedKeyword },
                version = prev.version + 1,
                updatedAt = now,
                isBuiltInSample = false
            ).also { current[matchIdx] = it }
        } else {
            CustomSkill(
                id = "skill_${UUID.randomUUID().toString().take(8)}",
                name = trimmedName,
                description = description.trim(),
                type = type,
                parametersSchema = parametersSchema.trim(),
                content = content.trim(),
                sampleParamsJson = sampleParamsJson.trim(),
                expectedKeyword = expectedKeyword.trim(),
                runCount = 0,
                version = 1,
                createdAt = now,
                updatedAt = now,
                isBuiltInSample = false
            ).also { current.add(0, it) }
        }
        saveList(current)
        return saved
    }

    @Synchronized
    fun recordVerification(id: String, passed: Boolean) {
        val current = _skills.value.toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val prev = current[idx]
            current[idx] = prev.copy(
                lastVerifiedAt = System.currentTimeMillis(),
                lastVerifyPassed = passed
            )
            saveList(current)
        }
    }

    fun findByNameOrId(query: String): CustomSkill? {
        val q = query.trim()
        if (q.isBlank()) return null
        val list = _skills.value
        return list.firstOrNull { it.id.equals(q, ignoreCase = true) }
            ?: list.firstOrNull { it.name.equals(q, ignoreCase = true) }
            ?: list.firstOrNull { it.name.contains(q, ignoreCase = true) }
    }

    @Synchronized
    fun incrementRunCount(id: String) {
        val current = _skills.value.toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val prev = current[idx]
            current[idx] = prev.copy(runCount = prev.runCount + 1, updatedAt = System.currentTimeMillis())
            saveList(current)
        }
    }

    @Synchronized
    fun deleteSkill(id: String): Boolean {
        val current = _skills.value
        val updated = current.filterNot { it.id == id }
        if (updated.size == current.size) return false
        saveList(updated)
        return true
    }

    @Synchronized
    fun resetToDefaults() {
        saveList(seedBuiltInSamples())
    }

    fun buildSkillsSummary(maxItems: Int = 15): String {
        val list = _skills.value.take(maxItems)
        if (list.isEmpty()) return "（暂无自定义技能，可使用 create_skill 为用户打造并沉淀新技能）"
        return buildString {
            list.forEach { s ->
                append("- [${s.type.label}] ${s.name} (id=${s.id}, v${s.version}, 已运行${s.runCount}次): ${s.description}")
                if (s.parametersSchema.isNotBlank()) {
                    append(" | 参数: ${s.parametersSchema}")
                }
                append('\n')
            }
        }.trimEnd()
    }

    companion object {
        private val PLACEHOLDER_REGEX = Regex("\\{\\{\\s*([a-zA-Z0-9_\\-]+)\\s*\\}\\}")

        fun renderTemplate(template: String, params: Map<String, String>): String {
            return PLACEHOLDER_REGEX.replace(template) { match ->
                val key = match.groupValues[1]
                params[key] ?: params.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
                    ?: match.value
            }
        }
    }
}
