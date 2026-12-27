package com.cybermate.app.agent

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.cybermate.app.accessibility.ActionSafetyGuard
import com.cybermate.app.accessibility.CyberMateAccessibilityService
import com.cybermate.app.accessibility.RiskLevel
import com.cybermate.app.automation.AutomationScheduler
import com.cybermate.app.data.AttachmentHelper
import com.cybermate.app.data.AutomationDiagnostics
import com.cybermate.app.data.AutomationRepository
import com.cybermate.app.data.ChatRepository
import com.cybermate.app.data.DeviceStatusHelper
import com.cybermate.app.data.EvolutionRepository
import com.cybermate.app.data.MemoryRepository
import com.cybermate.app.data.NotificationRepository
import com.cybermate.app.data.PetRepository
import com.cybermate.app.data.PlanRepository
import com.cybermate.app.data.SettingsRepository
import com.cybermate.app.data.SkillRepository
import com.cybermate.app.data.SystemShortcutHelper
import com.cybermate.app.data.UsageRepository
import com.cybermate.app.model.AutomationRule
import com.cybermate.app.model.LessonCategory
import com.cybermate.app.model.MemoryCategory
import com.cybermate.app.model.OpenAiFunctionDefDto
import com.cybermate.app.model.OpenAiMessageDto
import com.cybermate.app.model.OpenAiToolDefDto
import com.cybermate.app.model.PlanStepStatus
import com.cybermate.app.model.SkillType
import com.cybermate.app.model.TriggerType
import com.cybermate.app.security.PrivacyGuard
import com.cybermate.app.vision.LocalVisionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class ToolRegistry(
    private val context: Context,
    private val deviceHelper: DeviceStatusHelper,
    private val settingsRepository: SettingsRepository,
    private val memoryRepository: MemoryRepository,
    private val petRepository: PetRepository,
    private val automationRepository: AutomationRepository,
    private val notificationRepository: NotificationRepository,
    private val chatRepository: ChatRepository,
    private val skillRepository: SkillRepository,
    private val evolutionRepository: EvolutionRepository,
    private val planRepository: PlanRepository,
    private val usageRepository: UsageRepository,
    private val scheduler: AutomationScheduler,
    private val openAiClient: OpenAiClient
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    fun getToolDefinitions(): List<OpenAiToolDefDto> = listOf(
        toolDef(
            name = "get_device_status",
            description = "读取手机电量、充电、Wi-Fi、音量、勿扰、亮度、系统下一闹钟与搭子状态。",
            properties = buildJsonObject {}
        ),
        toolDef(
            name = "fetch_webpage",
            description = "抓取指定 HTTP/HTTPS 网页可读正文。",
            properties = buildJsonObject {
                putJsonObject("url") {
                    put("type", "string")
                    put("description", "完整的 http 或 https 网页地址")
                }
            },
            required = listOf("url")
        ),
        toolDef(
            name = "http_request",
            description = "发送 HTTP GET/POST 请求。",
            properties = buildJsonObject {
                putJsonObject("url") { put("type", "string"); put("description", "请求地址") }
                putJsonObject("method") { put("type", "string"); put("description", "GET 或 POST，默认 GET") }
                putJsonObject("body") { put("type", "string"); put("description", "POST 的 JSON 请求体，可选") }
            },
            required = listOf("url")
        ),
        toolDef(
            name = "save_memory",
            description = "写入长期记忆（自动去重合并）；有时效事件(EVENT)传 expires_at 或 related_rule_id。",
            properties = buildJsonObject {
                putJsonObject("content") { put("type", "string"); put("description", "要记住的具体内容") }
                putJsonObject("category") { put("type", "string"); put("description", "FACT, PREFERENCE, EVENT, NOTE 之一") }
                putJsonObject("reason") { put("type", "string"); put("description", "可选：何时或因何记住该信息") }
                putJsonObject("expires_at") { put("type", "string"); put("description", "可选：EVENT 失效时间，如 2026-12-28 10:00 或 +24h") }
                putJsonObject("related_rule_id") { put("type", "string"); put("description", "可选：关联的自动化规则 id，规则结束或删除时记忆自动失效") }
            },
            required = listOf("content")
        ),
        toolDef(
            name = "deduplicate_memories",
            description = "扫描当前全部长期记忆并自动合并语义高度重复的条目，保留最完整表述并精简上下文占用。",
            properties = buildJsonObject {}
        ),
        toolDef(
            name = "update_user_profile",
            description = "更新用户画像字段并写审计日志。",
            properties = buildJsonObject {
                putJsonObject("field") {
                    put("type", "string")
                    put("description", "nickname, sleepHabit, interests, preferences, frequentPlaces, communicationStyle, recentFocus, personality(人格/MBTI), customTags(自定义标签) 之一")
                }
                putJsonObject("value") { put("type", "string"); put("description", "更新后的内容") }
                putJsonObject("reason") { put("type", "string"); put("description", "可选：此次画像修改依据") }
            },
            required = listOf("field", "value")
        ),
        toolDef(
            name = "list_memories_and_profile",
            description = "查看完整用户画像、变更审计日志与全部长期记忆条目。",
            properties = buildJsonObject {}
        ),
        toolDef(
            name = "delete_memory",
            description = "按 ID 或关键词删除长期记忆。",
            properties = buildJsonObject {
                putJsonObject("id_or_keyword") { put("type", "string"); put("description", "要删除的记忆 id 或关键词") }
            },
            required = listOf("id_or_keyword")
        ),
        toolDef(
            name = "clear_profile_field",
            description = "重置指定用户画像字段为默认值。",
            properties = buildJsonObject {
                putJsonObject("field") {
                    put("type", "string")
                    put("description", "nickname, sleepHabit, interests, preferences, frequentPlaces, communicationStyle, recentFocus, personality, customTags 之一")
                }
                putJsonObject("reason") { put("type", "string"); put("description", "清除原因，默认用户要求清除") }
            },
            required = listOf("field")
        ),
        toolDef(
            name = "open_app",
            description = "按名称启动已安装应用。",
            properties = buildJsonObject {
                putJsonObject("app_name") { put("type", "string"); put("description", "应用名称") }
            },
            required = listOf("app_name")
        ),
        toolDef(
            name = "set_media_volume",
            description = "调节媒体音量百分比 (0-100)。",
            properties = buildJsonObject {
                putJsonObject("percent") { put("type", "integer"); put("description", "0 到 100 的整数") }
            },
            required = listOf("percent")
        ),
        toolDef(
            name = "send_notification",
            description = "发送通知并返回投递回执（受安静时段与权限控制）。",
            properties = buildJsonObject {
                putJsonObject("title") { put("type", "string"); put("description", "通知标题") }
                putJsonObject("body") { put("type", "string"); put("description", "通知正文") }
                putJsonObject("bypass_quiet_hours") { put("type", "boolean"); put("description", "仅紧急告警传 true") }
            },
            required = listOf("title", "body")
        ),
        toolDef(
            name = "create_automation_rule",
            description = "创建自动化规则；ONE_SHOT_TIME 传精确 yyyy-MM-dd HH:mm 或 +Nm。",
            properties = buildJsonObject {
                putJsonObject("name") { put("type", "string"); put("description", "规则名称") }
                putJsonObject("trigger_type") {
                    put("type", "string")
                    put("description", "ONE_SHOT_TIME, DAILY_TIME, INTERVAL_HOURS, BATTERY_LOW, CHARGING_CONNECTED, NOTIFICATION_RECEIVED, MANUAL")
                }
                putJsonObject("trigger_value") {
                    put("type", "string")
                    put("description", "yyyy-MM-dd HH:mm / +30m / HH:mm / 小时数 / 关键词")
                }
                putJsonObject("action_prompt") {
                    put("type", "string")
                    put("description", "触发后自动执行的指令")
                }
                putJsonObject("max_runs") { put("type", "integer"); put("description", "最多次数，0不限") }
                putJsonObject("stop_on_success") { put("type", "boolean"); put("description", "成功一次即停") }
                putJsonObject("max_retries") { put("type", "integer"); put("description", "失败重试次数，默认 2") }
                putJsonObject("retry_delay_minutes") { put("type", "integer"); put("description", "重试延迟分钟数，默认 5") }
                putJsonObject("allow_duplicate") { put("type", "boolean"); put("description", "允许重叠保留") }
            },
            required = listOf("name", "trigger_type", "action_prompt")
        ),
        toolDef(
            name = "check_automation_health",
            description = "诊断通知、精准闹钟、后台防杀、网络与 API 配置状态。",
            properties = buildJsonObject {}
        ),
        toolDef(
            name = "list_automation_rules",
            description = "查看自动化规则（可选 include_archived=true 含归档）。",
            properties = buildJsonObject {
                putJsonObject("include_archived") { put("type", "boolean"); put("description", "是否含归档，默认 false") }
            }
        ),
        toolDef(
            name = "archive_automation_rule",
            description = "归档或恢复停用规则（可传 'all_disabled' 一键归档全部停用规则）。",
            properties = buildJsonObject {
                putJsonObject("rule_id_or_name") { put("type", "string"); put("description", "规则 ID/名称，或 'all_disabled'") }
                putJsonObject("archived") { put("type", "boolean"); put("description", "true 归档 / false 恢复") }
            },
            required = listOf("rule_id_or_name")
        ),
        toolDef(
            name = "update_quiet_hours",
            description = "调整安静免打扰时段与熬夜亮屏例外。",
            properties = buildJsonObject {
                putJsonObject("enabled") { put("type", "boolean"); put("description", "是否开启安静免打扰") }
                putJsonObject("start_hour") { put("type", "integer"); put("description", "开始小时 0-23") }
                putJsonObject("end_hour") { put("type", "integer"); put("description", "结束小时 0-23") }
                putJsonObject("bypass_when_screen_on") { put("type", "boolean"); put("description", "亮屏时是否例外放行") }
            }
        ),
        toolDef(
            name = "set_system_alarm",
            description = "调用手机系统原生闹钟响铃（防杀后台兜底，适合强叫醒刚需）。",
            properties = buildJsonObject {
                putJsonObject("hour") { put("type", "integer"); put("description", "小时 0-23") }
                putJsonObject("minute") { put("type", "integer"); put("description", "分钟 0-59") }
                putJsonObject("label") { put("type", "string"); put("description", "闹钟备注名") }
                putJsonObject("skip_ui") { put("type", "boolean"); put("description", "是否尝试静默设置不跳转时钟页，默认 false") }
            },
            required = listOf("hour", "minute")
        ),
        toolDef(
            name = "add_calendar_event",
            description = "写入手机系统日历日程（免日历读写危险权限）。",
            properties = buildJsonObject {
                putJsonObject("title") { put("type", "string"); put("description", "日程标题") }
                putJsonObject("start_time") { put("type", "string"); put("description", "开始时间，精确 yyyy-MM-dd HH:mm 或 +Nm/+Nh") }
                putJsonObject("duration_minutes") { put("type", "integer"); put("description", "持续分钟数，默认 30") }
                putJsonObject("description") { put("type", "string"); put("description", "可选日程备注") }
            },
            required = listOf("title", "start_time")
        ),
        toolDef(
            name = "update_automation_rule",
            description = "修改已有自动化规则开关、时间、指令或次数限制。",
            properties = buildJsonObject {
                putJsonObject("rule_id_or_name") { put("type", "string"); put("description", "规则 ID 或名称") }
                putJsonObject("enabled") { put("type", "boolean"); put("description", "true 启用 / false 停用") }
                putJsonObject("trigger_type") { put("type", "string"); put("description", "新触发类型") }
                putJsonObject("trigger_value") { put("type", "string"); put("description", "新触发值") }
                putJsonObject("action_prompt") { put("type", "string"); put("description", "新执行指令") }
                putJsonObject("max_runs") { put("type", "integer"); put("description", "新最大执行次数") }
                putJsonObject("stop_on_success") { put("type", "boolean"); put("description", "是否成功一次即停") }
            },
            required = listOf("rule_id_or_name")
        ),
        toolDef(
            name = "delete_automation_rule",
            description = "删除规则并取消闹钟及级联清理关联记忆。",
            properties = buildJsonObject {
                putJsonObject("rule_id_or_name") { put("type", "string"); put("description", "规则 ID 或名称") }
            },
            required = listOf("rule_id_or_name")
        ),
        toolDef(
            name = "get_automation_logs",
            description = "查询规则历史执行与停用日志。",
            properties = buildJsonObject {
                putJsonObject("rule_id_or_name") { put("type", "string"); put("description", "可选：按规则过滤") }
                putJsonObject("limit") { put("type", "integer"); put("description", "返回条数，默认 15") }
            }
        ),
        toolDef(
            name = "schedule_delayed_retry",
            description = "创建 N 分钟后触发的一次性延迟重试任务。",
            properties = buildJsonObject {
                putJsonObject("task_name") { put("type", "string"); put("description", "任务名称") }
                putJsonObject("delay_minutes") { put("type", "integer"); put("description", "延迟分钟数 1~1440") }
                putJsonObject("action_prompt") { put("type", "string"); put("description", "到期后执行指令") }
            },
            required = listOf("task_name", "delay_minutes", "action_prompt")
        ),
        toolDef(
            name = "read_screen",
            description = "读取当前屏幕控件树与 #id 坐标。",
            properties = buildJsonObject {}
        ),
        toolDef(
            name = "click_node",
            description = "按 #id 点击控件并自动回传新屏幕（受安全确认保护）。",
            properties = buildJsonObject {
                putJsonObject("node_id") { put("type", "integer"); put("description", "控件编号 #id") }
            },
            required = listOf("node_id")
        ),
        toolDef(
            name = "click_text",
            description = "按文字模糊查找并点击控件（受安全确认保护）。",
            properties = buildJsonObject {
                putJsonObject("text") { put("type", "string"); put("description", "控件文字或描述") }
            },
            required = listOf("text")
        ),
        toolDef(
            name = "tap_screen",
            description = "点击屏幕坐标 (x, y)。",
            properties = buildJsonObject {
                putJsonObject("x") { put("type", "integer"); put("description", "屏幕 X 坐标") }
                putJsonObject("y") { put("type", "integer"); put("description", "屏幕 Y 坐标") }
            },
            required = listOf("x", "y")
        ),
        toolDef(
            name = "input_text",
            description = "向屏幕输入框填入文字并默认自动提交。",
            properties = buildJsonObject {
                putJsonObject("text") { put("type", "string"); put("description", "文本内容") }
                putJsonObject("node_id") { put("type", "integer"); put("description", "可选输入框 #id") }
                putJsonObject("submit") { put("type", "boolean"); put("description", "是否自动回车提交，默认 true") }
            },
            required = listOf("text")
        ),
        toolDef(
            name = "swipe_screen",
            description = "向 up/down/left/right 滑动屏幕。",
            properties = buildJsonObject {
                putJsonObject("direction") { put("type", "string"); put("description", "up, down, left, right") }
            },
            required = listOf("direction")
        ),
        toolDef(
            name = "global_action",
            description = "执行系统返回/桌面/最近任务/通知栏操作。",
            properties = buildJsonObject {
                putJsonObject("action") { put("type", "string"); put("description", "back, home, recents, notifications") }
            },
            required = listOf("action")
        ),
        toolDef(
            name = "wait_seconds",
            description = "等待 1-5 秒并刷新屏幕状态。",
            properties = buildJsonObject {
                putJsonObject("seconds") { put("type", "integer"); put("description", "等待秒数 1-5") }
            }
        ),
        toolDef(
            name = "list_installed_apps",
            description = "列出已安装应用名称与包名。",
            properties = buildJsonObject {
                putJsonObject("keyword") { put("type", "string"); put("description", "可选筛选关键词") }
            }
        ),
        toolDef(
            name = "get_clipboard",
            description = "读取剪贴板最新文本。",
            properties = buildJsonObject {}
        ),
        toolDef(
            name = "set_clipboard",
            description = "复制文本到剪贴板。",
            properties = buildJsonObject {
                putJsonObject("text") { put("type", "string"); put("description", "要复制的文本") }
            },
            required = listOf("text")
        ),
        toolDef(
            name = "open_url",
            description = "打开网页 URL 或 App 深链。",
            properties = buildJsonObject {
                putJsonObject("url") { put("type", "string"); put("description", "目标链接") }
            },
            required = listOf("url")
        ),
        toolDef(
            name = "get_recent_notifications",
            description = "查询最近捕获的系统通知（含取件码、验证码、账单）。",
            properties = buildJsonObject {
                putJsonObject("keyword") { put("type", "string"); put("description", "可选过滤关键词") }
                putJsonObject("limit") { put("type", "integer"); put("description", "返回条数，默认 10") }
            }
        ),
        toolDef(
            name = "create_skill",
            description = "创建可复用技能保存到技能工坊。",
            properties = buildJsonObject {
                putJsonObject("name") { put("type", "string"); put("description", "技能名称") }
                putJsonObject("description") { put("type", "string"); put("description", "用途说明") }
                putJsonObject("type") { put("type", "string"); put("description", "HTTP_TEMPLATE, WORKFLOW_PLAYBOOK, PROMPT_TOOL") }
                putJsonObject("parameters_schema") { put("type", "string"); put("description", "参数说明") }
                putJsonObject("trigger_keywords") { put("type", "string"); put("description", "可选推荐关键词") }
                putJsonObject("content") { put("type", "string"); put("description", "模板正文（支持 {{参数名}}）") }
                putJsonObject("sample_params_json") { put("type", "string"); put("description", "可选验证样例 JSON") }
                putJsonObject("expected_keyword") { put("type", "string"); put("description", "可选验证预期关键词") }
            },
            required = listOf("name", "description", "type", "content")
        ),
        toolDef(
            name = "update_skill",
            description = "升级已有技能定义或模板，版本号自动递增。",
            properties = buildJsonObject {
                putJsonObject("skill_id_or_name") { put("type", "string"); put("description", "技能 id 或名称") }
                putJsonObject("name") { put("type", "string"); put("description", "新名称，可选") }
                putJsonObject("description") { put("type", "string"); put("description", "新描述，可选") }
                putJsonObject("parameters_schema") { put("type", "string"); put("description", "新参数说明，可选") }
                putJsonObject("content") { put("type", "string"); put("description", "新的模板正文") }
            },
            required = listOf("skill_id_or_name", "content")
        ),
        toolDef(
            name = "list_skills",
            description = "查看技能工坊全部技能、验证状态与运行次数。",
            properties = buildJsonObject {}
        ),
        toolDef(
            name = "run_skill",
            description = "执行指定技能；天气技能留空 city 时自动读取画像常驻城市。",
            properties = buildJsonObject {
                putJsonObject("skill_id_or_name") { put("type", "string"); put("description", "技能 id 或名称") }
                putJsonObject("params_json") { put("type", "string"); put("description", "参数 JSON，如 {\"city\":\"北京\"}") }
            },
            required = listOf("skill_id_or_name")
        ),
        toolDef(
            name = "learn_experience",
            description = "将避坑规律、技巧或偏好写入自我进化经验库。",
            properties = buildJsonObject {
                putJsonObject("category") { put("type", "string"); put("description", "ACTION_TIP, STYLE_PREF, PITFALL") }
                putJsonObject("content") { put("type", "string"); put("description", "精炼经验条目") }
            },
            required = listOf("category", "content")
        ),
        toolDef(
            name = "create_plan",
            description = "为多步复杂任务创建持久化步骤计划。",
            properties = buildJsonObject {
                putJsonObject("goal") { put("type", "string"); put("description", "总体目标") }
                putJsonObject("steps") { put("type", "string"); put("description", "步骤列表") }
            },
            required = listOf("goal", "steps")
        ),
        toolDef(
            name = "update_plan_step",
            description = "更新任务计划步骤状态与客观回执。",
            properties = buildJsonObject {
                putJsonObject("plan_id") { put("type", "string"); put("description", "可选计划 id") }
                putJsonObject("step_index") { put("type", "integer"); put("description", "从 1 开始的步骤序号") }
                putJsonObject("status") { put("type", "string"); put("description", "PENDING, IN_PROGRESS, DONE, FAILED, SKIPPED") }
                putJsonObject("evidence") { put("type", "string"); put("description", "客观证据或回执") }
            },
            required = listOf("step_index", "status")
        ),
        toolDef(
            name = "list_plans",
            description = "查看当前持久化多步任务计划与回执。",
            properties = buildJsonObject {}
        ),
        toolDef(
            name = "get_usage_stats",
            description = "查看今日与累计 Token 用量及估算费用。",
            properties = buildJsonObject {}
        ),
        toolDef(
            name = "get_app_capabilities",
            description = "检查当前客户端真实版本、桌面小组件挂载数、下拉快捷磁贴注册、系统分享直达、无障碍在线状态与备份支持情况。",
            properties = buildJsonObject {}
        ),
        toolDef(
            name = "verify_skill",
            description = "运行技能验证用例并记录通过/失败状态。",
            properties = buildJsonObject {
                putJsonObject("skill_id_or_name") { put("type", "string"); put("description", "技能 ID 或名称") }
            },
            required = listOf("skill_id_or_name")
        ),
        toolDef(
            name = "read_image",
            description = "读取聊天图片并执行离线中文 OCR/二维码及视觉解析（无需无障碍）。",
            properties = buildJsonObject {
                putJsonObject("image_path") { put("type", "string"); put("description", "可选：'latest'(默认)、文件名或路径") }
                putJsonObject("question") { put("type", "string"); put("description", "可选：重点分析的问题") }
                putJsonObject("use_vision_model") { put("type", "boolean"); put("description", "可选：是否调用视觉模型，默认 true") }
            }
        ),
        toolDef(
            name = "capture_screen_ocr",
            description = "实时截屏并离线 OCR/二维码识别（需无障碍权限）。",
            properties = buildJsonObject {
                putJsonObject("question") { put("type", "string"); put("description", "可选：希望重点识别或回答的问题") }
                putJsonObject("use_vision_model") { put("type", "boolean"); put("description", "可选：是否调用视觉模型，默认 true") }
            }
        )
    )

    fun getToolDefinitionsForContext(
        queryText: String,
        hasImagesInConversation: Boolean,
        hasGuiHistory: Boolean,
        isLiteMode: Boolean,
        isAutonomous: Boolean
    ): List<OpenAiToolDefDto> = selectToolsForContext(
        allTools = getToolDefinitions(),
        queryText = queryText,
        hasImagesInConversation = hasImagesInConversation,
        hasGuiHistory = hasGuiHistory,
        isLiteMode = isLiteMode,
        isAutonomous = isAutonomous
    )

    suspend fun execute(
        name: String,
        argumentsJson: String,
        confirmHighRisk: (suspend (String, String, String) -> ConfirmationDecision)? = null
    ): String {
        val args = runCatching {
            json.decodeFromString<JsonObject>(argumentsJson.ifBlank { "{}" })
        }.getOrDefault(buildJsonObject {})

        return when (name) {
            "get_device_status" -> {
                val snap = deviceHelper.getSnapshot()
                val pet = petRepository.petState.value
                "电量: ${snap.batteryPct}% (${if (snap.isCharging) "充电中" else "未充电"}), " +
                    "Wi-Fi: ${if (snap.isWifiConnected) "已连接" else "未连接"}, " +
                    "媒体音量: ${snap.mediaVolumePct}%, 响铃: ${snap.ringerModeLabel}, " +
                    "勿扰模式: ${snap.dndModeLabel}, 屏幕亮度: ${snap.screenBrightnessPct}%, " +
                    "系统下一闹钟: ${snap.nextAlarmLabel}, 时间: ${snap.currentTimeText}, " +
                    "搭子状态: Lv.${pet.level} ${pet.mood.label}"
            }
            "fetch_webpage" -> fetchWebpage(args.str("url"))
            "http_request" -> httpRequest(args.str("url"), args.str("method", "GET"), args.str("body"))
            "save_memory" -> {
                val content = args.str("content")
                val cat = runCatching { MemoryCategory.valueOf(args.str("category", "FACT").uppercase()) }
                    .getOrDefault(MemoryCategory.FACT)
                val reason = args.str("reason")
                val expRaw = args.str("expires_at")
                val relatedRuleId = args.str("related_rule_id").ifBlank { null }
                val expiresAt = if (expRaw.isNotBlank()) {
                    AutomationScheduler.parseOneShotTrigger(expRaw).triggerAtMillis
                } else {
                    null
                }
                if (content.isBlank()) "记忆内容不能为空" else {
                    val res = memoryRepository.addMemoryWithReceipt(content, cat, reason, expiresAt, relatedRuleId)
                    val expHint = res.item.expiresAt?.let {
                        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
                        "（时效至 ${sdf.format(Date(it))}，过期后自动休眠）"
                    }.orEmpty()
                    if (res.merged) {
                        "已去重合并记忆 [action=merged, merged=true, id=${res.item.id}, category=${cat.name}]: 原内容「${res.previousContent?.take(40)}」→ 合并后「${res.item.content}」$expHint"
                    } else {
                        "已新建长期记忆 [action=created, merged=false, id=${res.item.id}, category=${cat.name}]: ${res.item.content}$expHint"
                    }
                }
            }
            "update_user_profile" -> {
                val field = args.str("field")
                val value = args.str("value")
                val reason = args.str("reason")
                if (value.isBlank()) {
                    "更新值不能为空"
                } else {
                    memoryRepository.updateProfileField(field, value, reason)
                    "已更新用户画像字段 [$field] -> $value（已记录审计日志）"
                }
            }
            "list_memories_and_profile" -> memoryRepository.formatAuditSnapshot()
            "deduplicate_memories" -> {
                val merged = memoryRepository.deduplicateAndMergeMemories()
                val remaining = memoryRepository.memories.value.count { !it.isExpired() }
                if (merged > 0) {
                    "已完成记忆去重合并：共合并清理 $merged 条重复条目，当前保留 $remaining 条生效记忆。"
                } else {
                    "当前 $remaining 条生效记忆中没有发现高度重复的条目。"
                }
            }
            "delete_memory" -> {
                val q = args.str("id_or_keyword")
                val removed = memoryRepository.deleteMemoryByIdOrKeyword(q)
                if (removed.isEmpty()) {
                    "未找到包含「$q」的长期记忆条目。"
                } else {
                    "已真正从本地记忆库删除 ${removed.size} 条记忆：\n" +
                        removed.joinToString("\n") { "- [${it.id}] ${it.content}" }
                }
            }
            "clear_profile_field" -> {
                val field = args.str("field")
                val reason = args.str("reason", "用户要求清除")
                memoryRepository.clearProfileField(field, reason)
                "已将用户画像字段 [$field] 重置为默认值，并记录审计日志。"
            }
            "open_app" -> deviceHelper.openAppByName(args.str("app_name"))
            "set_media_volume" -> {
                val pct = args["percent"]?.jsonPrimitive?.content?.toIntOrNull() ?: 50
                deviceHelper.setMediaVolume(pct)
            }
            "send_notification" -> {
                val cfg = settingsRepository.getConfig()
                val title = args.str("title", "CyberMate 提醒")
                val body = args.str("body")
                val bypassQuiet = args["bypass_quiet_hours"]?.jsonPrimitive?.booleanOrNull ?: false
                deviceHelper.sendNotification(
                    title = title,
                    body = body,
                    quietEnabled = cfg.quietHoursEnabled,
                    quietStart = cfg.quietStartHour,
                    quietEnd = cfg.quietEndHour,
                    bypassQuietHours = bypassQuiet,
                    bypassWhenScreenOn = cfg.quietBypassWhenScreenOn
                ).toToolReceipt()
            }
            "check_automation_health" -> {
                val activeCount = automationRepository.rules.value.count { it.enabled }
                AutomationDiagnostics.runPreflight(context, settingsRepository.getConfig(), activeCount).summaryText
            }
            "create_automation_rule" -> {
                val ruleName = args.str("name", "自定义规则")
                val triggerType = runCatching {
                    TriggerType.valueOf(args.str("trigger_type", "MANUAL").uppercase())
                }.getOrDefault(TriggerType.MANUAL)
                val triggerVal = args.str("trigger_value")
                val actionPrompt = args.str("action_prompt")
                val maxRuns = args["max_runs"]?.jsonPrimitive?.content?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                val stopOnSuccess = args["stop_on_success"]?.jsonPrimitive?.booleanOrNull ?: false
                val maxRetries = args["max_retries"]?.jsonPrimitive?.content?.toIntOrNull()?.coerceIn(0, 5) ?: 2
                val retryDelay = args["retry_delay_minutes"]?.jsonPrimitive?.content?.toIntOrNull()?.coerceIn(1, 60) ?: 5
                val allowDup = args["allow_duplicate"]?.jsonPrimitive?.booleanOrNull ?: false

                if (triggerType == TriggerType.ONE_SHOT_TIME && AutomationScheduler.containsAmbiguousDateText(triggerVal)) {
                    "日期格式存在歧义（「$triggerVal」），请先与用户确认具体日期（例如 明天/后天 对应的 yyyy-MM-dd HH:mm），再传入精确格式或 +Nm 创建规则。"
                } else {
                    val parsedOneShot = if (triggerType == TriggerType.ONE_SHOT_TIME) {
                        AutomationScheduler.parseOneShotTrigger(triggerVal)
                    } else null

                    if (parsedOneShot?.error != null) {
                        "创建规则失败：${parsedOneShot.error}"
                    } else {
                        val finalTriggerVal = parsedOneShot?.normalizedValue ?: triggerVal
                        val rule = AutomationRule(
                            id = UUID.randomUUID().toString(),
                            name = ruleName,
                            description = "由对话创建 (${triggerType.label} $finalTriggerVal)",
                            triggerType = triggerType,
                            triggerValue = finalTriggerVal,
                            scheduledTriggerAt = parsedOneShot?.triggerAtMillis,
                            actionPrompt = actionPrompt,
                            enabled = true,
                            maxRuns = maxRuns,
                            stopOnSuccess = stopOnSuccess,
                            maxRetries = maxRetries,
                            retryDelayMinutes = retryDelay
                        )
                        val conflicts = automationRepository.detectConflicts(rule)
                        if (conflicts.isNotEmpty() && !allowDup) {
                            val names = conflicts.joinToString("、") { "「${it.name}」(id=${it.id}, ${it.triggerType.label} ${it.triggerValue})" }
                            "⚠️ 检测到相似或同时间重叠规则：$names。请询问用户是要调用 update_automation_rule 合并修改，还是传入 allow_duplicate=true 独立保留。"
                        } else {
                            automationRepository.addRule(rule)
                            scheduler.scheduleRule(rule)
                            val exactResolved = AutomationScheduler.formatExactResolvedDateTime(triggerType, finalTriggerVal)
                            val nextHint = if (exactResolved.isNotBlank()) "精确触发：$exactResolved"
                            else AutomationScheduler.formatNextTriggerLabel(triggerType, finalTriggerVal)
                            val condParts = buildList {
                                if (maxRuns > 0) add("最多执行${maxRuns}次")
                                if (stopOnSuccess) add("成功一次即停")
                                if (maxRetries > 0) add("失败重试${maxRetries}次")
                                if (nextHint.isNotBlank()) add(nextHint)
                            }.joinToString("，")
                            "已创建并启用规则「$ruleName」(id=${rule.id}, ${triggerType.label} $finalTriggerVal${if (condParts.isNotEmpty()) "；$condParts" else ""})"
                        }
                    }
                }
            }
            "list_automation_rules" -> {
                val includeArchived = args["include_archived"]?.jsonPrimitive?.booleanOrNull ?: false
                val allRules = automationRepository.rules.value
                val archivedCount = allRules.count { it.archived }
                val shown = if (includeArchived) allRules else allRules.filterNot { it.archived }
                if (shown.isEmpty()) {
                    if (archivedCount > 0) {
                        "当前没有活跃/待用自动化规则（另有 $archivedCount 条已归档历史规则，传入 include_archived=true 可查看）。"
                    } else {
                        "当前没有任何自动化规则"
                    }
                } else {
                    val body = shown.joinToString("\n") { r ->
                        val lim = if (r.maxRuns > 0) "/上限${r.maxRuns}" else ""
                        val stopTag = if (r.stopOnSuccess) " | 成功即停" else ""
                        val archTag = if (r.archived) " | 已归档" else ""
                        val reasonTag = if (!r.enabled && r.disabledReason.isNotBlank()) " | 停用原因: ${r.disabledReason}" else ""
                        val resultTag = if (!r.lastResult.isNullOrBlank()) " | 回执: ${r.lastResult.take(40)}" else ""
                        val nextLabel = if (r.enabled && !r.archived) {
                            val l = AutomationScheduler.formatNextTriggerLabel(r.triggerType, r.triggerValue)
                            if (l.isNotBlank()) " | $l" else ""
                        } else ""
                        "- ${r.name} (id=${r.id}) [${if (r.enabled) "启用" else "停用"}$archTag] (${r.triggerType.label} ${r.triggerValue}$nextLabel, 已运行${r.runCount}次$lim$stopTag$reasonTag$resultTag)"
                    }
                    if (!includeArchived && archivedCount > 0) {
                        "$body\n（另有 $archivedCount 条已归档历史规则未展示）"
                    } else {
                        body
                    }
                }
            }
            "archive_automation_rule" -> {
                val target = args.str("rule_id_or_name")
                val archived = args["archived"]?.jsonPrimitive?.booleanOrNull ?: true
                if (target.equals("all_disabled", ignoreCase = true) && archived) {
                    val cnt = automationRepository.archiveAllDisabled()
                    "已一键归档 $cnt 条停用规则。"
                } else {
                    val existing = automationRepository.findRuleByNameOrId(target)
                    if (existing == null) {
                        "未找到规则：$target"
                    } else {
                        if (archived) scheduler.cancelRule(existing.id)
                        automationRepository.archiveRule(existing.id, archived)
                        if (archived) {
                            memoryRepository.expireMemoriesForRule(existing.id, existing.name)
                            "已归档规则「${existing.name}」并同步休眠关联记忆。"
                        } else {
                            "已从归档恢复规则「${existing.name}」（保持停用态，可在规则页开启）。"
                        }
                    }
                }
            }
            "update_quiet_hours" -> {
                val cur = settingsRepository.getConfig()
                val nextEnabled = args["enabled"]?.jsonPrimitive?.booleanOrNull ?: cur.quietHoursEnabled
                val nextStart = args["start_hour"]?.jsonPrimitive?.content?.toIntOrNull()?.coerceIn(0, 23) ?: cur.quietStartHour
                val nextEnd = args["end_hour"]?.jsonPrimitive?.content?.toIntOrNull()?.coerceIn(0, 23) ?: cur.quietEndHour
                val nextScreenOn = args["bypass_when_screen_on"]?.jsonPrimitive?.booleanOrNull ?: cur.quietBypassWhenScreenOn
                settingsRepository.saveConfig(
                    cur.copy(
                        quietHoursEnabled = nextEnabled,
                        quietStartHour = nextStart,
                        quietEndHour = nextEnd,
                        quietBypassWhenScreenOn = nextScreenOn
                    )
                )
                val range = com.cybermate.app.security.QuietHoursGuard.formatQuietRange(nextStart, nextEnd)
                "已更新免打扰设置：${if (nextEnabled) "开启 $range" else "已关闭"} | 熬夜亮屏例外=${if (nextScreenOn) "开启（亮屏时不静默）" else "关闭"}"
            }
            "set_system_alarm" -> {
                val hour = args["hour"]?.jsonPrimitive?.content?.toIntOrNull()
                val minute = args["minute"]?.jsonPrimitive?.content?.toIntOrNull()
                val label = args.str("label", "CyberMate 叫醒")
                val skipUi = args["skip_ui"]?.jsonPrimitive?.booleanOrNull ?: false
                if (hour == null || minute == null || hour !in 0..23 || minute !in 0..59) {
                    "[ok=false, target=system_alarm] 请传入有效的 hour (0-23) 与 minute (0-59)"
                } else {
                    deviceHelper.setSystemAlarm(hour, minute, label, skipUi)
                }
            }
            "add_calendar_event" -> {
                val title = args.str("title")
                val startRaw = args.str("start_time")
                val durationMin = (args["duration_minutes"]?.jsonPrimitive?.content?.toIntOrNull() ?: 30).coerceIn(5, 1440)
                val desc = args.str("description")
                if (title.isBlank() || startRaw.isBlank()) {
                    "[ok=false, target=system_calendar] 请提供 title 与 start_time（格式 yyyy-MM-dd HH:mm 或 +Nm）"
                } else if (AutomationScheduler.containsAmbiguousDateText(startRaw)) {
                    "[ok=false, target=system_calendar] 开始时间存在歧义（$startRaw），请先折算为精确 yyyy-MM-dd HH:mm 再写入"
                } else {
                    val parsed = AutomationScheduler.parseOneShotTrigger(startRaw)
                    val startMs = parsed.triggerAtMillis
                    if (startMs == null || parsed.error != null) {
                        "[ok=false, target=system_calendar] ${parsed.error ?: "无法解析开始时间：$startRaw"}"
                    } else {
                        deviceHelper.addCalendarEvent(title, startMs, startMs + durationMin * 60_000L, desc)
                    }
                }
            }
            "update_automation_rule" -> {
                val target = args.str("rule_id_or_name")
                val existing = automationRepository.findRuleByNameOrId(target)
                if (existing == null) {
                    "未找到自动化规则：$target"
                } else {
                    val nextEnabled = args["enabled"]?.jsonPrimitive?.booleanOrNull ?: existing.enabled
                    val nextType = args.str("trigger_type").takeIf { it.isNotBlank() }?.let { raw ->
                        runCatching { TriggerType.valueOf(raw.uppercase()) }.getOrNull()
                    } ?: existing.triggerType
                    val rawNextVal = args.str("trigger_value").ifBlank { existing.triggerValue }
                    val parsedOneShot = if (nextType == TriggerType.ONE_SHOT_TIME && nextEnabled) {
                        AutomationScheduler.parseOneShotTrigger(rawNextVal)
                    } else null

                    if (parsedOneShot?.error != null) {
                        "更新规则失败：${parsedOneShot.error}"
                    } else {
                        val nextVal = parsedOneShot?.normalizedValue ?: rawNextVal
                        val nextPrompt = args.str("action_prompt").ifBlank { existing.actionPrompt }
                        val nextMaxRuns = args["max_runs"]?.jsonPrimitive?.content?.toIntOrNull()?.coerceAtLeast(0)
                            ?: existing.maxRuns
                        val nextStopOnSuccess = args["stop_on_success"]?.jsonPrimitive?.booleanOrNull
                            ?: existing.stopOnSuccess
                        val updated = automationRepository.updateRule(existing.id) {
                            it.copy(
                                enabled = nextEnabled,
                                disabledReason = if (!nextEnabled) "对话指令停用" else "",
                                consecutiveFailures = if (nextEnabled) 0 else it.consecutiveFailures,
                                triggerType = nextType,
                                triggerValue = nextVal,
                                scheduledTriggerAt = if (nextType == TriggerType.ONE_SHOT_TIME) parsedOneShot?.triggerAtMillis else null,
                                actionPrompt = nextPrompt,
                                maxRuns = nextMaxRuns,
                                stopOnSuccess = nextStopOnSuccess
                            )
                        }
                        if (updated != null) {
                            scheduler.scheduleRule(updated)
                            if (!updated.enabled) {
                                memoryRepository.expireMemoriesForRule(updated.id, updated.name)
                            }
                            "已更新规则「${updated.name}」[${if (updated.enabled) "启用" else "停用"}] (${updated.triggerType.label} ${updated.triggerValue})"
                        } else {
                            "更新规则失败"
                        }
                    }
                }
            }
            "delete_automation_rule" -> {
                val target = args.str("rule_id_or_name")
                val existing = automationRepository.findRuleByNameOrId(target)
                if (existing == null) {
                    "未找到要删除的规则：$target"
                } else {
                    scheduler.cancelRule(existing.id)
                    automationRepository.deleteRule(existing.id)
                    val expCount = memoryRepository.expireMemoriesForRule(existing.id, existing.name)
                    val memNote = if (expCount > 0) "，并同步使 $expCount 条关联日程记忆失效。" else "。"
                    "已彻底删除规则「${existing.name}」并取消了对应的闹钟/调度$memNote"
                }
            }
            "get_automation_logs" -> {
                val filter = args.str("rule_id_or_name")
                val limit = args["limit"]?.jsonPrimitive?.content?.toIntOrNull() ?: 15
                val logs = automationRepository.queryLogs(filter, limit)
                if (logs.isEmpty()) {
                    "暂无自动化规则执行记录。"
                } else {
                    val sdf = SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA)
                    logs.joinToString("\n") { log ->
                        val icon = if (log.success) "✅" else "❌"
                        "- $icon [${sdf.format(Date(log.timestamp))}] ${log.ruleName}: ${log.summary}"
                    }
                }
            }
            "schedule_delayed_retry" -> {
                val taskName = args.str("task_name", "延迟重试任务")
                val delayMin = (args["delay_minutes"]?.jsonPrimitive?.content?.toIntOrNull() ?: 10).coerceIn(1, 1440)
                val prompt = args.str("action_prompt")
                if (prompt.isBlank()) {
                    "延迟任务的 action_prompt 不能为空"
                } else {
                    val rule = AutomationRule(
                        id = UUID.randomUUID().toString(),
                        name = taskName,
                        description = "一次性延迟重试 (${delayMin}分钟后)",
                        triggerType = TriggerType.ONE_SHOT_TIME,
                        triggerValue = "+${delayMin}m",
                        actionPrompt = prompt,
                        enabled = true,
                        maxRuns = 1,
                        stopOnSuccess = true
                    )
                    automationRepository.addRule(rule)
                    scheduler.scheduleRule(rule)
                    val label = AutomationScheduler.formatNextTriggerLabel(TriggerType.ONE_SHOT_TIME, rule.triggerValue)
                    "已排入一次性延迟重试队列「$taskName」，$label（执行后自动停用）。"
                }
            }
            "read_screen" -> {
                val cfg = settingsRepository.getConfig()
                if (!cfg.allowAgentReadScreen) {
                    "隐私设置已禁止读取屏幕内容，可在「设置 → 隐私安全」中重新开启。"
                } else {
                    val raw = withAccessibility { it.captureScreenSummary() }
                    if (cfg.privacyMaskEnabled) PrivacyGuard.maskSensitiveText(raw) else raw
                }
            }
            "click_node" -> {
                val cfg = settingsRepository.getConfig()
                if (!cfg.allowAgentReadScreen) {
                    "隐私设置已禁止跨应用屏幕操控，可在「权限中心 → 隐私授权」中重新开启。"
                } else {
                    val id = args["node_id"]?.jsonPrimitive?.content?.toIntOrNull() ?: -1
                    if (id <= 0) {
                        "请提供有效的正整数 node_id"
                    } else {
                        withAccessibility { svc ->
                            val info = svc.describeNodeForRisk(id)
                            val label = info?.first ?: "#$id"
                            val pkg = info?.second ?: svc.currentActivePackage()
                            val (level, msg) = ActionSafetyGuard.classifyActionRisk(label, pkg)
                            when (level) {
                                RiskLevel.HARD_BLOCK -> msg ?: "安全硬拦截"
                                RiskLevel.REQUIRE_CONFIRMATION -> {
                                    val trustKey = ActionSafetyGuard.buildActionTrustKey(label, pkg)
                                    val decision = if (trustKey in cfg.trustedActionKeys) {
                                        ConfirmationDecision.ALLOW_ALWAYS
                                    } else {
                                        confirmHighRisk?.invoke(
                                            "高危操作确认：点击「$label」",
                                            "目标应用：$pkg\n$msg\n\n请选择仅本次允许，或加入白名单以后都允许。",
                                            trustKey
                                        ) ?: ConfirmationDecision.DENY
                                    }
                                    if (decision == ConfirmationDecision.ALLOW_ONCE || decision == ConfirmationDecision.ALLOW_ALWAYS) {
                                        svc.clickByNodeId(id, bypassConfirmation = true)
                                    } else {
                                        "用户未授权执行「$label」，已安全暂停并交还博士手动确认。"
                                    }
                                }
                                RiskLevel.SAFE -> svc.clickByNodeId(id)
                            }
                        }
                    }
                }
            }
            "click_text" -> {
                val cfg = settingsRepository.getConfig()
                if (!cfg.allowAgentReadScreen) {
                    "隐私设置已禁止跨应用屏幕操控，可在「权限中心 → 隐私授权」中重新开启。"
                } else {
                    val query = args.str("text")
                    withAccessibility { svc ->
                        val pkg = svc.currentActivePackage()
                        val (level, msg) = ActionSafetyGuard.classifyActionRisk(query, pkg)
                        when (level) {
                            RiskLevel.HARD_BLOCK -> msg ?: "安全硬拦截"
                            RiskLevel.REQUIRE_CONFIRMATION -> {
                                val trustKey = ActionSafetyGuard.buildActionTrustKey(query, pkg)
                                val decision = if (trustKey in cfg.trustedActionKeys) {
                                    ConfirmationDecision.ALLOW_ALWAYS
                                } else {
                                    confirmHighRisk?.invoke(
                                        "高危操作确认：点击「$query」",
                                        "目标应用：$pkg\n$msg\n\n请选择仅本次允许，或加入白名单以后都允许。",
                                        trustKey
                                    ) ?: ConfirmationDecision.DENY
                                }
                                if (decision == ConfirmationDecision.ALLOW_ONCE || decision == ConfirmationDecision.ALLOW_ALWAYS) {
                                    svc.clickByText(query, bypassConfirmation = true)
                                } else {
                                    "用户未授权执行「$query」，已安全暂停并交还博士手动确认。"
                                }
                            }
                            RiskLevel.SAFE -> svc.clickByText(query)
                        }
                    }
                }
            }
            "tap_screen" -> {
                if (!settingsRepository.getConfig().allowAgentReadScreen) {
                    "隐私设置已禁止跨应用屏幕操控，可在「设置 → 隐私安全」中重新开启。"
                } else {
                    val x = args["x"]?.jsonPrimitive?.content?.toFloatOrNull() ?: 0f
                    val y = args["y"]?.jsonPrimitive?.content?.toFloatOrNull() ?: 0f
                    if (x <= 0f || y <= 0f) {
                        "请提供有效的正数坐标 (x, y)"
                    } else {
                        withAccessibility { svc ->
                            val pkg = svc.currentActivePackage()
                            val (level, msg) = ActionSafetyGuard.classifyActionRisk("tap($x,$y)", pkg)
                            if (level == RiskLevel.HARD_BLOCK) {
                                msg ?: "安全硬拦截"
                            } else {
                                svc.tapAt(x, y)
                            }
                        }
                    }
                }
            }
            "input_text" -> {
                if (!settingsRepository.getConfig().allowAgentReadScreen) {
                    "隐私设置已禁止跨应用屏幕操控，可在「设置 → 隐私安全」中重新开启。"
                } else {
                    val text = args.str("text")
                    val nodeId = args["node_id"]?.jsonPrimitive?.content?.toIntOrNull()
                    val submit = args["submit"]?.jsonPrimitive?.booleanOrNull ?: true
                    withAccessibility { it.inputText(text, nodeId, submit) }
                }
            }
            "swipe_screen" -> {
                if (!settingsRepository.getConfig().allowAgentReadScreen) {
                    "隐私设置已禁止跨应用屏幕操控，可在「设置 → 隐私安全」中重新开启。"
                } else {
                    withAccessibility { it.swipe(args.str("direction", "up")) }
                }
            }
            "global_action" -> {
                if (!settingsRepository.getConfig().allowAgentReadScreen) {
                    "隐私设置已禁止跨应用屏幕操控，可在「设置 → 隐私安全」中重新开启。"
                } else {
                    withAccessibility { it.performGlobal(args.str("action", "back")) }
                }
            }
            "wait_seconds" -> {
                val sec = (args["seconds"]?.jsonPrimitive?.content?.toIntOrNull() ?: 2).coerceIn(1, 5)
                delay(sec * 1000L)
                "已等待 $sec 秒"
            }
            "list_installed_apps" -> deviceHelper.listInstalledApps(args.str("keyword"))
            "get_clipboard" -> {
                val cfg = settingsRepository.getConfig()
                if (!cfg.allowAgentReadClipboard) {
                    "隐私设置已禁止读取剪贴板，可在「设置 → 隐私安全」中重新开启。"
                } else {
                    val raw = deviceHelper.getClipboardText()
                    if (cfg.privacyMaskEnabled) PrivacyGuard.maskSensitiveText(raw) else raw
                }
            }
            "set_clipboard" -> deviceHelper.setClipboardText(args.str("text"))
            "open_url" -> deviceHelper.openUrl(args.str("url"))
            "get_recent_notifications" -> {
                val cfg = settingsRepository.getConfig()
                if (!cfg.allowAgentReadNotifications) {
                    "隐私设置已禁止读取系统通知记录，可在「设置 → 隐私安全」中重新开启。"
                } else {
                    val kw = args.str("keyword")
                    val limit = args["limit"]?.jsonPrimitive?.content?.toIntOrNull() ?: 10
                    val list = notificationRepository.query(limit, kw)
                    if (list.isEmpty()) {
                        "暂无捕获到的通知（请确认已在「权限中心」开启通知使用权）"
                    } else {
                        val joined = list.joinToString("\n") { item ->
                            val codePart = item.extractedCode?.let { " [提取: $it]" }.orEmpty()
                            "- ${item.tag.emoji} [${item.appLabel}] ${item.title}: ${item.text}$codePart"
                        }
                        if (cfg.privacyMaskEnabled) PrivacyGuard.maskSensitiveText(joined) else joined
                    }
                }
            }
            "create_skill" -> {
                val skillName = args.str("name")
                val skillDesc = args.str("description")
                val skillType = runCatching {
                    SkillType.valueOf(args.str("type", "PROMPT_TOOL").uppercase())
                }.getOrDefault(SkillType.PROMPT_TOOL)
                val schema = args.str("parameters_schema")
                val triggerKw = args.str("trigger_keywords")
                val content = args.str("content")
                val sampleParams = args.str("sample_params_json")
                val expectedKw = args.str("expected_keyword")
                if (skillName.isBlank() || content.isBlank()) {
                    "创建技能失败：name 和 content 不能为空"
                } else {
                    val created = skillRepository.createOrUpdateSkill(
                        name = skillName,
                        description = skillDesc.ifBlank { skillName },
                        type = skillType,
                        parametersSchema = schema,
                        content = content,
                        sampleParamsJson = sampleParams,
                        expectedKeyword = expectedKw,
                        triggerKeywords = triggerKw
                    )
                    "已创建/更新自定义技能「${created.name}」(id=${created.id}, 类型=${created.type.label}, v${created.version})"
                }
            }
            "update_skill" -> {
                val target = args.str("skill_id_or_name")
                val existing = skillRepository.findByNameOrId(target)
                if (existing == null) {
                    "未找到要更新的技能：$target"
                } else {
                    val updated = skillRepository.createOrUpdateSkill(
                        name = args.str("name").ifBlank { existing.name },
                        description = args.str("description").ifBlank { existing.description },
                        type = existing.type,
                        parametersSchema = args.str("parameters_schema").ifBlank { existing.parametersSchema },
                        content = args.str("content").ifBlank { existing.content },
                        existingId = existing.id
                    )
                    "已迭代升级技能「${updated.name}」至 v${updated.version}"
                }
            }
            "list_skills" -> skillRepository.buildSkillsSummary(maxItems = 30)
            "run_skill" -> executeCustomSkill(args)
            "learn_experience" -> {
                val cat = runCatching {
                    LessonCategory.valueOf(args.str("category", "ACTION_TIP").uppercase())
                }.getOrDefault(LessonCategory.ACTION_TIP)
                val content = args.str("content")
                if (content.isBlank()) {
                    "经验内容不能为空"
                } else {
                    evolutionRepository.addLesson(cat, content, source = "agent")
                    "已写入自我进化经验库：[${cat.label}] $content"
                }
            }
            "create_plan" -> {
                val goal = args.str("goal")
                val stepsRaw = args["steps"]
                val stepList = when (stepsRaw) {
                    is JsonArray -> stepsRaw.mapNotNull { (it as? JsonPrimitive)?.content?.trim() }.filter { it.isNotEmpty() }
                    else -> args.str("steps").lines().map {
                        it.trim().removePrefix("- ").removePrefix("* ").replace(Regex("^\\d+[.)、]\\s*"), "")
                    }.filter { it.isNotEmpty() }
                }
                if (goal.isBlank() || stepList.isEmpty()) {
                    "创建计划失败：goal 和 steps 不能为空"
                } else {
                    val plan = planRepository.createPlan(goal, stepList)
                    "已建立持久化任务计划「${plan.goal}」(id=${plan.id}, 共 ${plan.steps.size} 步)，每完成一步请调用 update_plan_step 附带客观证据。"
                }
            }
            "update_plan_step" -> {
                val planId = args.str("plan_id").ifBlank { null }
                val stepIdx = args["step_index"]?.jsonPrimitive?.content?.toIntOrNull() ?: -1
                val status = runCatching {
                    PlanStepStatus.valueOf(args.str("status", "DONE").uppercase())
                }.getOrDefault(PlanStepStatus.DONE)
                val evidence = args.str("evidence")
                if (stepIdx <= 0) {
                    "请提供有效的 step_index (>=1)"
                } else {
                    val updated = planRepository.updateStep(planId, stepIdx, status, evidence)
                    if (updated == null) {
                        "未找到可更新的任务计划或步骤"
                    } else {
                        "已更新计划「${updated.goal}」第 $stepIdx 步 -> ${status.label}（计划总状态：${updated.status}）"
                    }
                }
            }
            "list_plans" -> planRepository.formatPlansSummary()
            "get_usage_stats" -> usageRepository.formatSummary(settingsRepository.getConfig().modelName)
            "get_app_capabilities" -> SystemShortcutHelper.getCapabilitiesSnapshot(context).formatSummary()
            "verify_skill" -> verifySkillById(args.str("skill_id_or_name"))
            "read_image" -> executeReadChatImage(
                imagePathArg = args.str("image_path", "latest"),
                question = args.str("question"),
                useVisionModel = args["use_vision_model"]?.jsonPrimitive?.booleanOrNull ?: true
            )
            "capture_screen_ocr" -> executeScreenCaptureAndOcr(
                question = args.str("question"),
                useVisionModel = args["use_vision_model"]?.jsonPrimitive?.booleanOrNull ?: true
            )
            else -> "未知工具: $name"
        }
    }

    suspend fun verifySkillById(skillIdOrName: String): String {
        val skill = skillRepository.findByNameOrId(skillIdOrName)
            ?: return "❌ 未找到要验证的技能：$skillIdOrName"
        val sampleJson = skill.sampleParamsJson.ifBlank { "{}" }
        val result = executeCustomSkill(
            buildJsonObject {
                put("skill_id_or_name", skill.id)
                put("params_json", sampleJson)
            }
        )
        val hasHttpError = result.contains("异常") || result.contains("失败") ||
            Regex("HTTP (4\\d\\d|5\\d\\d)").containsMatchIn(result)
        val expectedOk = skill.expectedKeyword.isBlank() ||
            result.contains(skill.expectedKeyword, ignoreCase = true)
        val passed = !hasHttpError && expectedOk && result.isNotBlank()
        skillRepository.recordVerification(skill.id, passed)
        return if (passed) {
            "✅ 技能「${skill.name}」验证用例通过：${result.take(140)}"
        } else {
            "❌ 技能「${skill.name}」验证失败（未满足关键词「${skill.expectedKeyword}」或请求出错）：${result.take(140)}"
        }
    }

    private suspend inline fun withAccessibility(block: suspend (CyberMateAccessibilityService) -> String): String {
        val service = CyberMateAccessibilityService.instance
            ?: return "未开启 CyberMate 无障碍服务，请引导用户前往「权限中心」开启无障碍服务后再试。"
        return block(service)
    }

    companion object {
        val GUI_TOOL_NAMES = setOf(
            "read_screen", "click_node", "click_text", "tap_screen",
            "input_text", "swipe_screen", "global_action", "wait_seconds"
        )

        val AUTO_OBSERVE_TOOLS = setOf(
            "open_app", "open_url", "click_node", "click_text",
            "tap_screen", "input_text", "swipe_screen", "global_action", "wait_seconds"
        )

        private val CORE_TOOL_NAMES = setOf(
            "get_device_status", "save_memory", "update_user_profile", "delete_memory",
            "list_memories_and_profile", "send_notification", "create_automation_rule",
            "list_automation_rules", "run_skill", "list_skills", "get_usage_stats"
        )

        private val AUDIT_KEYWORDS = listOf(
            "检查", "排查", "盘点", "状态", "自检", "诊断", "清单", "全部", "问题", "反馈",
            "版本", "磁贴", "小组件", "分享", "备份", "能力"
        )
        private val AUTOMATION_KEYWORDS = listOf("定时", "闹钟", "叫醒", "规则", "提醒", "归档", "免打扰", "安静", "熬夜", "重试", "日志", "停用", "删", "日历", "日程")
        val GUI_INTENT_KEYWORDS = listOf("打开", "点击", "点一下", "点开", "点选", "搜索", "滑动", "下滑", "上滑", "返回", "屏幕", "应用", "app", "微信", "b站", "网易云", "抖音", "淘宝", "小红书", "高德", "设置", "网址", "链接")
        private val VISION_KEYWORDS = listOf("图", "照", "相册", "截屏", "截图", "ocr", "二维码", "验证码", "取件码", "发票", "报错", "看下", "识图")
        private val WEB_DEVICE_KEYWORDS = listOf("网页", "新闻", "早报", "抓取", "api", "http", "天气", "通知", "快递", "账单", "剪贴板", "复制", "音量")
        private val SKILL_MEM_KEYWORDS = listOf("技能", "工坊", "验证", "经验", "进化", "计划", "步骤", "合并", "去重", "清空", "重置", "画像")

        fun selectToolsForContext(
            allTools: List<OpenAiToolDefDto>,
            queryText: String,
            hasImagesInConversation: Boolean,
            hasGuiHistory: Boolean,
            isLiteMode: Boolean,
            isAutonomous: Boolean
        ): List<OpenAiToolDefDto> {
            val q = queryText.trim().lowercase()
            val allowed = linkedSetOf<String>()
            allowed.addAll(CORE_TOOL_NAMES)

            if (isAutonomous) {
                allowed.addAll(
                    listOf(
                        "fetch_webpage", "http_request", "get_recent_notifications",
                        "set_media_volume", "check_automation_health", "get_automation_logs"
                    )
                )
                if (GUI_INTENT_KEYWORDS.any { q.contains(it) }) {
                    allowed.addAll(GUI_TOOL_NAMES)
                    allowed.addAll(listOf("open_app", "list_installed_apps", "open_url"))
                }
            } else {
                val matchAudit = AUDIT_KEYWORDS.any { q.contains(it) }
                val matchAuto = AUTOMATION_KEYWORDS.any { q.contains(it) }
                val matchGui = hasGuiHistory || GUI_INTENT_KEYWORDS.any { q.contains(it) }
                val matchVision = hasImagesInConversation || VISION_KEYWORDS.any { q.contains(it) }
                val matchWeb = WEB_DEVICE_KEYWORDS.any { q.contains(it) }
                val matchSkillMem = SKILL_MEM_KEYWORDS.any { q.contains(it) }

                if (matchAudit) {
                    allowed.addAll(
                        listOf(
                            "update_automation_rule", "delete_automation_rule", "archive_automation_rule",
                            "get_automation_logs", "check_automation_health", "schedule_delayed_retry",
                            "update_quiet_hours", "set_system_alarm", "add_calendar_event",
                            "deduplicate_memories", "clear_profile_field",
                            "list_plans", "verify_skill", "get_recent_notifications",
                            "get_app_capabilities"
                        )
                    )
                }
                if (matchAuto) {
                    allowed.addAll(
                        listOf(
                            "update_automation_rule", "delete_automation_rule", "archive_automation_rule",
                            "get_automation_logs", "check_automation_health", "schedule_delayed_retry",
                            "update_quiet_hours", "set_system_alarm", "add_calendar_event"
                        )
                    )
                }
                if (matchGui) {
                    allowed.addAll(GUI_TOOL_NAMES)
                    allowed.addAll(listOf("open_app", "list_installed_apps", "open_url"))
                }
                if (matchVision) {
                    allowed.addAll(listOf("read_image", "capture_screen_ocr"))
                }
                if (matchWeb) {
                    allowed.addAll(
                        listOf(
                            "fetch_webpage", "http_request", "get_recent_notifications",
                            "get_clipboard", "set_clipboard", "set_media_volume"
                        )
                    )
                }
                if (matchSkillMem) {
                    allowed.addAll(
                        listOf(
                            "create_skill", "update_skill", "verify_skill", "learn_experience",
                            "create_plan", "update_plan_step", "list_plans",
                            "deduplicate_memories", "clear_profile_field"
                        )
                    )
                }
            }

            return allTools.filter { it.function.name in allowed }.distinctBy { it.function.name }
        }

        fun extractCityFromFrequentPlaces(frequentPlaces: String): String? {
            var cleaned = frequentPlaces.trim()
            if (cleaned.isEmpty() || cleaned in setOf("待观察", "暂无", "未知", "无")) {
                return null
            }
            for (prefix in listOf("常驻", "位于", "居住在", "住在", "在")) {
                if (cleaned.startsWith(prefix)) {
                    cleaned = cleaned.removePrefix(prefix).trim()
                }
            }
            val token = cleaned.split(',', '，', '/', '·', '|', ' ', '、')
                .map { it.trim() }
                .firstOrNull { it.length in 2..20 }
            return token?.takeUnless { it in setOf("待观察", "暂无", "未知", "无", "家里", "公司", "学校") }
        }
    }

    private suspend fun executeCustomSkill(args: JsonObject): String {
        val target = args.str("skill_id_or_name")
        val skill = skillRepository.findByNameOrId(target)
            ?: return "未找到技能：$target。可先调用 list_skills 查看可用技能。"

        val paramsObj = when (val nested = args["params"]) {
            is JsonObject -> nested
            else -> runCatching {
                json.decodeFromString<JsonObject>(args.str("params_json", "{}").ifBlank { "{}" })
            }.getOrDefault(buildJsonObject {})
        }
        val paramMap = paramsObj.mapValues { (_, v) ->
            (v as? JsonPrimitive)?.content ?: v.toString()
        }.toMutableMap()

        if (skill.content.contains("{{city}}") && paramMap["city"].isNullOrBlank()) {
            val inferredCity = extractCityFromFrequentPlaces(memoryRepository.profile.value.frequentPlaces)
            if (inferredCity != null) {
                paramMap["city"] = inferredCity
            } else {
                return "执行「${skill.name}」需要城市参数，且画像「常驻环境 (frequentPlaces)」尚未填写。请告知城市名，或调用 update_user_profile(field=\"frequentPlaces\", value=\"你的城市\") 记住常驻城市后即可一键查询。"
            }
        }

        val renderParams = if (skill.type == SkillType.HTTP_TEMPLATE) {
            paramMap.mapValues { (_, v) -> java.net.URLEncoder.encode(v, "UTF-8").replace("+", "%20") }
        } else {
            paramMap
        }
        val rendered = SkillRepository.renderTemplate(skill.content, renderParams).trim()
        skillRepository.incrementRunCount(skill.id)

        return when (skill.type) {
            SkillType.HTTP_TEMPLATE -> {
                val lines = rendered.lines()
                val firstLine = lines.firstOrNull().orEmpty().trim()
                val (method, url) = when {
                    firstLine.startsWith("POST ", ignoreCase = true) ->
                        "POST" to firstLine.substring(5).trim()
                    firstLine.startsWith("GET ", ignoreCase = true) ->
                        "GET" to firstLine.substring(4).trim()
                    else -> "GET" to firstLine
                }
                val safeUrl = url.replace(" ", "%20")
                val bodyIdx = rendered.indexOf("BODY:", ignoreCase = true)
                val body = if (bodyIdx >= 0) rendered.substring(bodyIdx + 5).trim() else ""
                val resp = httpRequest(safeUrl, method, body)
                "技能「${skill.name}」执行结果：\n$resp"
            }
            SkillType.WORKFLOW_PLAYBOOK, SkillType.PROMPT_TOOL -> {
                "【已激活自建技能「${skill.name}」(v${skill.version}, ${skill.type.label})】\n" +
                    "请严格按下列已渲染模板/操作步骤执行并给出最终结果：\n\n$rendered"
            }
        }
    }

    private suspend fun executeReadChatImage(
        imagePathArg: String,
        question: String,
        useVisionModel: Boolean
    ): String {
        val cfg = settingsRepository.getConfig()
        val recentImages = chatRepository.findRecentImageAttachments(limit = 6)
        if (recentImages.isEmpty()) {
            return "当前对话里还没有收到任何图片附件，请博士先点击输入框左侧「+ -> 拍照识图 / 相册图片」发送图片后再试。"
        }
        val cleanArg = imagePathArg.trim()
        val attachmentsDirCanonical = File(context.cacheDir, "attachments").canonicalPath

        val matchedAttachment = when {
            cleanArg.isBlank() || cleanArg.equals("latest", ignoreCase = true) -> recentImages.firstOrNull()
            else -> recentImages.firstOrNull {
                it.localPath == cleanArg || it.name.contains(cleanArg, ignoreCase = true)
            }
        }
        val resolvedPath = matchedAttachment?.localPath ?: cleanArg
        if (resolvedPath.isBlank()) {
            return "当前会话中还没有上传图片。可请博士点击输入框左侧「+ -> 拍照识图 / 相册图片」发送图片后再试。"
        }

        val targetFile = File(resolvedPath)
        val targetCanonical = runCatching { targetFile.canonicalPath }.getOrDefault("")
        if (matchedAttachment == null && !targetCanonical.startsWith(attachmentsDirCanonical)) {
            return if (cleanArg.contains("..") || cleanArg.startsWith("/")) {
                "安全限制：不允许读取会话附件目录之外的任意路径（请传入 'latest' 或附件文件名）。"
            } else {
                val names = recentImages.joinToString("、") { it.name }
                "当前对话里未找到名为「$cleanArg」的图片附件（可用图片：$names；请传入 'latest' 或上述文件名，或请博士重新发图）。"
            }
        }
        if (!targetFile.exists()) {
            return "未找到图片缓存文件（${targetFile.name} 可能已被系统清理），请博士重新发送该图片。"
        }

        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bmp = BitmapFactory.decodeFile(targetFile.absolutePath, opts)
            ?: return "无法解码图片文件：${matchedAttachment?.name ?: targetFile.name}"

        return try {
            val ocrResult = LocalVisionHelper.analyzeBitmap(bmp)
            val ocrSummary = LocalVisionHelper.formatVisionSummary(
                result = ocrResult,
                includeCoords = true,
                maskSensitive = cfg.privacyMaskEnabled,
                maskOtpAndPhone = !cfg.exemptUserImageOtpMask
            )
            val sb = StringBuilder()
            val label = matchedAttachment?.name ?: targetFile.name
            sb.appendLine("读取聊天图片: $label (path=${targetFile.absolutePath})")
            sb.appendLine(ocrSummary)

            val visionCfg = if (useVisionModel) AttachmentHelper.resolveVisionApiConfig(cfg) else null
            if (visionCfg != null) {
                val dataUrl = LocalVisionHelper.encodeBitmapToDataUrl(bmp, maxDim = 1024, quality = 78)
                val prompt = question.ifBlank {
                    "请完整准确描述这张图片中的所有文字、数值、界面元素、报错信息或核心内容。"
                }
                val res = openAiClient.chatCompletion(
                    config = visionCfg,
                    messages = listOf(
                        OpenAiMessageDto(
                            role = "user",
                            content = prompt,
                            imageDataUrls = listOf(dataUrl)
                        )
                    ),
                    tools = null
                )
                res.onSuccess { msg ->
                    val rawVision = msg.content.orEmpty().trim()
                    if (rawVision.isNotEmpty()) {
                        val safeVision = if (cfg.privacyMaskEnabled) {
                            PrivacyGuard.maskSensitiveText(rawVision, maskOtpAndPhone = !cfg.exemptUserImageOtpMask)
                        } else rawVision
                        sb.appendLine("\n【视觉模型画面解析 (${visionCfg.modelName})】")
                        sb.appendLine(safeVision)
                    }
                }.onFailure { err ->
                    sb.appendLine("\n【视觉模型调用异常】${err.message ?: "未知错误"}（已保留本地离线 OCR 结果）")
                }
            } else if (AttachmentHelper.isLikelyTextOnlyModel(cfg.modelName)) {
                sb.appendLine("\n（提示：当前主模型 ${cfg.modelName} 为纯文本模型，未配置辅助视觉模型，以上结果来自本地离线中文 OCR 与二维码识别引擎。）")
            }

            if (recentImages.size > 1) {
                val others = recentImages.drop(1).take(4).joinToString("、") { it.name }
                sb.appendLine("\n会话中更早的图片：$others")
            }
            sb.toString().trim()
        } finally {
            bmp.recycle()
        }
    }

    private suspend fun executeScreenCaptureAndOcr(question: String, useVisionModel: Boolean): String {
        val cfg = settingsRepository.getConfig()
        if (!cfg.allowAgentReadScreen) {
            return "隐私设置已禁止读取屏幕内容，可在「权限中心 → 隐私分项授权」中重新开启。"
        }
        val service = CyberMateAccessibilityService.instance
            ?: return "无障碍服务尚未开启，无法实时截屏；请前往「权限中心」开启无障碍服务，或直接在聊天栏点击「+ -> 相册/拍照」发图。"

        val (bmp, info) = service.captureScreenshotBitmap()
        if (bmp == null) {
            return info.ifBlank { "无法捕获屏幕图像" }
        }
        return try {
            val ocrResult = LocalVisionHelper.analyzeBitmap(bmp)
            val ocrSummary = LocalVisionHelper.formatVisionSummary(
                result = ocrResult,
                includeCoords = true,
                maskSensitive = cfg.privacyMaskEnabled,
                maskOtpAndPhone = !cfg.exemptUserImageOtpMask
            )
            val sb = StringBuilder()
            if (info.isNotBlank()) sb.appendLine("当前前景应用: $info")
            sb.appendLine(ocrSummary)

            val visionCfg = if (useVisionModel) AttachmentHelper.resolveVisionApiConfig(cfg) else null
            if (visionCfg != null) {
                val dataUrl = LocalVisionHelper.encodeBitmapToDataUrl(bmp, maxDim = 1024, quality = 75)
                val prompt = question.ifBlank {
                    "请简洁准确描述当前手机屏幕上的核心画面、文字、弹窗提示、报错原因以及可操作区域。"
                }
                val res = openAiClient.chatCompletion(
                    config = visionCfg,
                    messages = listOf(
                        OpenAiMessageDto(
                            role = "user",
                            content = prompt,
                            imageDataUrls = listOf(dataUrl)
                        )
                    ),
                    tools = null
                )
                res.onSuccess { msg ->
                    val rawVision = msg.content.orEmpty().trim()
                    if (rawVision.isNotEmpty()) {
                        val safeVision = if (cfg.privacyMaskEnabled) {
                            PrivacyGuard.maskSensitiveText(rawVision, maskOtpAndPhone = !cfg.exemptUserImageOtpMask)
                        } else rawVision
                        sb.appendLine("\n【视觉模型画面解析 (${visionCfg.modelName})】")
                        sb.appendLine(safeVision)
                    }
                }.onFailure { err ->
                    sb.appendLine("\n【视觉模型调用异常】${err.message ?: "未知错误"}（已保留本地 OCR 与坐标结果）")
                }
            }
            sb.toString().trim()
        } finally {
            bmp.recycle()
        }
    }

    private suspend fun fetchWebpage(url: String): String = withContext(Dispatchers.IO) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return@withContext "URL 必须以 http:// 或 https:// 开头"
        }
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) CyberMate/1.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use "网页抓取失败: HTTP ${resp.code}"
                val raw = resp.body?.string().orEmpty()
                HtmlTextExtractor.extractReadableText(raw).ifBlank { "网页正文为空" }
            }
        }.getOrElse { "网页抓取异常: ${it.message}" }
    }

    private suspend fun httpRequest(url: String, method: String, body: String): String = withContext(Dispatchers.IO) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return@withContext "URL 必须以 http:// 或 https:// 开头"
        }
        runCatching {
            val builder = Request.Builder().url(url)
            if (method.equals("POST", ignoreCase = true)) {
                builder.post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
            } else {
                builder.get()
            }
            httpClient.newCall(builder.build()).execute().use { resp ->
                val text = resp.body?.string().orEmpty().take(3000)
                "HTTP ${resp.code}: $text"
            }
        }.getOrElse { "HTTP 请求异常: ${it.message}" }
    }

    private fun JsonObject.str(key: String, default: String = ""): String =
        this[key]?.jsonPrimitive?.content ?: default

    private fun toolDef(
        name: String,
        description: String,
        properties: JsonObject,
        required: List<String> = emptyList()
    ): OpenAiToolDefDto {
        val params = buildJsonObject {
            put("type", "object")
            put("properties", properties)
            if (required.isNotEmpty()) {
                put("required", buildJsonArray { required.forEach { add(JsonPrimitive(it)) } })
            }
        }
        return OpenAiToolDefDto(
            function = OpenAiFunctionDefDto(
                name = name,
                description = description,
                parameters = params
            )
        )
    }
}
