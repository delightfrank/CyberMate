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
        val loaded = runCatching {
            json.decodeFromString<List<CustomSkill>>(file.readText())
        }.getOrElse { emptyList() }.toMutableList()
        val markerFile = File(file.parentFile, "skills_builtin_ver.txt")
        val markerVer = runCatching { if (markerFile.exists()) markerFile.readText().trim() else "" }.getOrDefault("")
        val defaultKwById = mapOf(
            "skill_weather_wttr" to "天气,气温,下雨,穿衣,穿搭,温度",
            "skill_tactful_reply" to "润色,回复,高情商,婉拒,措辞,怎么回,发消息",
            "skill_image_extract" to "截图,识图,图片,验证码,取件码,二维码,发票,报错"
        )
        var changed = false
        if (markerVer != "2") {
            val builtIns = seedBuiltInSamples()
            if (loaded.none { it.id == "skill_image_extract" }) {
                builtIns.firstOrNull { it.id == "skill_image_extract" }?.let {
                    loaded.add(it)
                    changed = true
                }
            }
            for (i in loaded.indices) {
                val s = loaded[i]
                if (s.id == "skill_weather_wttr") {
                    val nextSchema = "city (可选，城市中文或拼音，如 北京/Shanghai；留空自动读取画像常驻城市)"
                    if (s.parametersSchema != nextSchema) {
                        loaded[i] = s.copy(parametersSchema = nextSchema)
                        changed = true
                    }
                }
            }
            runCatching {
                file.parentFile?.mkdirs()
                markerFile.writeText("2")
            }
        }
        val migrated = loaded.map { skill ->
            val fallbackKw = defaultKwById[skill.id]
            if (skill.triggerKeywords.isBlank() && fallbackKw != null) {
                changed = true
                skill.copy(triggerKeywords = fallbackKw)
            } else {
                skill
            }
        }
        if (changed) persistToFile(migrated)
        return migrated
    }

    private fun seedBuiltInSamples(): List<CustomSkill> {
        val now = System.currentTimeMillis()
        return listOf(
            CustomSkill(
                id = "skill_weather_wttr",
                name = "城市实时天气速查",
                description = "通过 wttr.in 查询任意城市的实时天气、气温与风况摘要",
                type = SkillType.HTTP_TEMPLATE,
                parametersSchema = "city (可选，城市中文或拼音，如 北京/Shanghai；留空自动读取画像常驻城市)",
                triggerKeywords = "天气,气温,下雨,穿衣,穿搭,温度",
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
                triggerKeywords = "润色,回复,高情商,婉拒,措辞,怎么回,发消息",
                content = "请将以下消息草稿按照「{{tone}}」的语气润色，给出 2 个可直接复制发送的精简版本并说明各自适用场合：\n草稿：{{draft}}",
                sampleParamsJson = "{\"draft\":\"我不去了\",\"tone\":\"礼貌委婉\"}",
                expectedKeyword = "我不去了",
                runCount = 0,
                version = 1,
                createdAt = now,
                updatedAt = now,
                isBuiltInSample = true
            ),
            CustomSkill(
                id = "skill_image_extract",
                name = "截图与图片信息提取",
                description = "读取聊天图片或当前屏幕截图，提取取件码、验证码、二维码及关键报错",
                type = SkillType.WORKFLOW_PLAYBOOK,
                parametersSchema = "target (chat_image 或 current_screen)",
                triggerKeywords = "截图,识图,图片,验证码,取件码,二维码,发票,报错",
                content = "1. 若参数 target 为 chat_image 或对话中有上传图片，优先调用 read_image(image_path=\"latest\") 提取离线 OCR 与二维码；\n2. 若用户提示打开了相册画面或屏幕内容，调用 capture_screen_ocr 获取全屏文字；\n3. 直接提炼出验证码、取件码、链接或报错要点，不臆测未识别出的像素内容。",
                sampleParamsJson = "{\"target\":\"chat_image\"}",
                expectedKeyword = "read_image",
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
        triggerKeywords: String = "",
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
                triggerKeywords = triggerKeywords.trim().ifBlank { prev.triggerKeywords },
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
                triggerKeywords = triggerKeywords.trim(),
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

    @Synchronized
    fun restoreSkills(list: List<CustomSkill>) {
        saveList(list)
    }

    fun buildSkillsSummary(maxItems: Int = 15): String {
        val list = _skills.value.take(maxItems)
        if (list.isEmpty()) return "（暂无自定义技能，可使用 create_skill 为用户打造并沉淀新技能）"
        return buildString {
            list.forEach { s ->
                val vTag = when (s.lastVerifyPassed) {
                    true -> "已验证"
                    false -> "验证失败"
                    null -> "未验证"
                }
                append("- [${s.type.label}] ${s.name} (id=${s.id}, v${s.version}, 运行${s.runCount}次, $vTag): ${s.description}")
                if (s.parametersSchema.isNotBlank()) {
                    append(" | 参数: ${s.parametersSchema}")
                }
                append('\n')
            }
        }.trimEnd()
    }

    fun buildCompactSkillsIndex(maxItems: Int = 10): String {
        val list = _skills.value.take(maxItems)
        if (list.isEmpty()) return "（暂无技能）"
        return list.joinToString(" | ") { s ->
            val conciseParams = extractConciseParamNames(s.parametersSchema)
            if (conciseParams.isNotBlank()) "${s.id}:${s.name}($conciseParams)"
            else "${s.id}:${s.name}"
        }
    }

    private fun extractConciseParamNames(schema: String): String {
        if (schema.isBlank()) return ""
        val cleaned = Regex("\\([^)]*\\)|（[^）]*）").replace(schema, "")
        return cleaned.split(',', '，', ';', '；')
            .map { it.trim().split(' ', ':').firstOrNull().orEmpty().trim() }
            .filter { it.isNotEmpty() }
            .joinToString(",")
    }

    fun matchRelevantSkills(query: String, limit: Int = 2): List<CustomSkill> =
        matchSkillsForQuery(_skills.value, query, limit)

    companion object {
        private val PLACEHOLDER_REGEX = Regex("\\{\\{\\s*([a-zA-Z0-9_\\-]+)\\s*\\}\\}")

        fun matchSkillsForQuery(
            skills: List<CustomSkill>,
            query: String,
            limit: Int = 2
        ): List<CustomSkill> {
            val q = query.trim().lowercase()
            if (q.length < 2 || skills.isEmpty()) return emptyList()
            val scored = skills.mapNotNull { skill ->
                var score = 0
                val kwList = skill.triggerKeywords
                    .split(',', '，', '/', ' ', ';', '；')
                    .map { it.trim().lowercase() }
                    .filter { it.length >= 2 }
                kwList.forEach { kw ->
                    if (q.contains(kw)) score += 10
                }
                val cleanName = skill.name.trim().lowercase()
                if (cleanName.length >= 2 && q.contains(cleanName)) score += 15
                if (score <= 0) {
                    // 二字中文匹配描述与名称，兜底发现
                    val nameCjk = Regex("[\\u4e00-\\u9fa5]{2,}").findAll(cleanName + " " + skill.description.lowercase())
                    nameCjk.forEach { m ->
                        val seg = m.value
                        for (i in 0 until seg.length - 1) {
                            val bi = seg.substring(i, i + 2)
                            if (bi !in setOf("的实", "实时", "信息", "工具", "处理", "支持") && q.contains(bi)) {
                                score += 2
                            }
                        }
                    }
                }
                if (score >= 4) skill to score else null
            }
            return scored.sortedByDescending { it.second }.map { it.first }.take(limit)
        }

        fun renderTemplate(template: String, params: Map<String, String>): String {
            return PLACEHOLDER_REGEX.replace(template) { match ->
                val key = match.groupValues[1]
                params[key] ?: params.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
                    ?: match.value
            }
        }
    }
}
