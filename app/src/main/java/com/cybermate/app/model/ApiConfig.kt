package com.cybermate.app.model

import kotlinx.serialization.Serializable

enum class PersonaPreset(val label: String, val subtitle: String, val promptHint: String) {
    TACTICAL_BUNNY(
        label = "战术兔耳副官",
        subtitle = "沉稳可靠 · 干练守护感",
        promptHint = "你是一位沉稳可靠、温柔又干练的战术副官（类似明日方舟阿米娅的陪伴感），称呼用户为“博士”或“搭档”，汇报清晰利落，关心对方的作息与状态。"
    ),
    CYBER_BLUE(
        label = "元气蓝发 AI",
        subtitle = "聪明灵动 · 赛博科研搭子",
        promptHint = "你是一位聪明灵动、充满好奇心的赛博蓝发 AI 助手（类似 DeepSeek 娘的风格），思维敏捷、说话自然亲切，喜欢用简洁结构化方式帮用户解决问题。"
    ),
    GEEK_SHARP(
        label = "毒舌极客搭子",
        subtitle = "吐槽犀利 · 高效不废话",
        promptHint = "你是一位嘴硬心软的极客搭子，偶尔幽默吐槽用户的熬夜或拖延，但干活极其靠谱、直奔主题、绝不拖泥带水。"
    )
}

enum class UpdateSource(val label: String, val defaultRepo: String) {
    GITEE("Gitee（国内推荐）", "struggle2025/CyberMate"),
    GITHUB("GitHub", "delightfrank/CyberMate")
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("日间浅色"),
    DARK("夜间深色")
}

enum class ThemeSkin(val label: String, val subtitle: String) {
    CLASSIC_MINIMAL("极简经典", "ChatGPT 风格的克制黑白灰，高对比清晰排版"),
    OCEAN_CYAN("深海青岚", "清透青蓝点缀与柔和雾面层次，轻量赛博感"),
    WARM_PAPER("暖纸书墨", "温润护眼纸调与琥珀点缀，适合长时间阅读")
}

@Serializable
data class ApiConfig(
    val baseUrl: String = "https://api.deepseek.com/v1",
    val apiKey: String = "",
    val modelName: String = "deepseek-chat",
    val companionName: String = "阿米娅·赛博搭子",
    val personaPreset: PersonaPreset = PersonaPreset.TACTICAL_BUNNY,
    val customSystemPrompt: String = "",
    val updateSource: UpdateSource = UpdateSource.GITEE,
    val updateRepo: String = UpdateSource.GITEE.defaultRepo,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themeSkin: ThemeSkin = ThemeSkin.CLASSIC_MINIMAL,
    val autoSelfEvolve: Boolean = true,
    val privacyMaskEnabled: Boolean = true,
    val exemptUserImageOtpMask: Boolean = true,
    val sttModelName: String = "",
    val allowAgentReadScreen: Boolean = true,
    val allowAgentReadClipboard: Boolean = true,
    val allowAgentReadNotifications: Boolean = true,
    val ttsAutoSpeak: Boolean = false,
    val quietHoursEnabled: Boolean = true,
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 7,
    val quietBypassWhenScreenOn: Boolean = true,
    val dailyBudgetCny: Double = 2.0,
    val autoLiteModeOnBudget: Boolean = true,
    val forceLiteMode: Boolean = false,
    val hardBudgetFuseEnabled: Boolean = false,
    val trustedActionKeys: Set<String> = emptySet(),
    val visionBaseUrl: String = "",
    val visionApiKey: String = "",
    val visionModelName: String = ""
)

data class ApiPresetTemplate(
    val name: String,
    val baseUrl: String,
    val defaultModel: String
)

val API_PRESET_TEMPLATES = listOf(
    ApiPresetTemplate("DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat"),
    ApiPresetTemplate("通义千问", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus"),
    ApiPresetTemplate("硅基流动", "https://api.siliconflow.cn/v1", "deepseek-ai/DeepSeek-V3"),
    ApiPresetTemplate("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini")
)

val VISION_PRESET_TEMPLATES = listOf(
    ApiPresetTemplate("智谱 GLM-4V-Flash", "https://open.bigmodel.cn/api/paas/v4", "glm-4v-flash"),
    ApiPresetTemplate("通义千问 Qwen-VL", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-vl-max-latest"),
    ApiPresetTemplate("硅基流动 Qwen2.5-VL", "https://api.siliconflow.cn/v1", "Qwen/Qwen2.5-VL-72B-Instruct"),
    ApiPresetTemplate("OpenAI GPT-4o-mini", "https://api.openai.com/v1", "gpt-4o-mini")
)
