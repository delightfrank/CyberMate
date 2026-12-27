package com.cybermate.app.model

import kotlinx.serialization.Serializable

@Serializable
enum class SkillType(val label: String, val hint: String) {
    HTTP_TEMPLATE("API / 联网模板", "配置带 {{参数}} 的 URL 或 GET/POST 模板，可直接联网执行"),
    WORKFLOW_PLAYBOOK("自动化操作剧本", "沉淀一套可复用的手机端多步操作 SOP"),
    PROMPT_TOOL("提示词专精工具", "封装结构化分析/写作/翻译指令模板")
}

@Serializable
data class CustomSkill(
    val id: String,
    val name: String,
    val description: String,
    val type: SkillType,
    val parametersSchema: String = "",
    val triggerKeywords: String = "",
    val content: String,
    val sampleParamsJson: String = "",
    val expectedKeyword: String = "",
    val lastVerifiedAt: Long? = null,
    val lastVerifyPassed: Boolean? = null,
    val runCount: Int = 0,
    val version: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isBuiltInSample: Boolean = false
)

@Serializable
enum class LessonCategory(val label: String) {
    ACTION_TIP("操控技巧"),
    STYLE_PREF("交互偏好"),
    PITFALL("避坑指南")
}

@Serializable
data class EvolutionLesson(
    val id: String,
    val category: LessonCategory,
    val content: String,
    val source: String = "agent",
    val hitCount: Int = 1,
    val createdAt: Long = System.currentTimeMillis()
)
