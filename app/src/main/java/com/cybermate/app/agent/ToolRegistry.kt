package com.cybermate.app.agent

import com.cybermate.app.accessibility.ActionSafetyGuard
import com.cybermate.app.accessibility.CyberMateAccessibilityService
import com.cybermate.app.automation.AutomationScheduler
import com.cybermate.app.data.AutomationRepository
import com.cybermate.app.data.DeviceStatusHelper
import com.cybermate.app.data.EvolutionRepository
import com.cybermate.app.data.MemoryRepository
import com.cybermate.app.data.NotificationRepository
import com.cybermate.app.data.PetRepository
import com.cybermate.app.data.SettingsRepository
import com.cybermate.app.data.SkillRepository
import com.cybermate.app.model.AutomationRule
import com.cybermate.app.model.LessonCategory
import com.cybermate.app.model.MemoryCategory
import com.cybermate.app.model.OpenAiFunctionDefDto
import com.cybermate.app.model.OpenAiToolDefDto
import com.cybermate.app.model.SkillType
import com.cybermate.app.model.TriggerType
import com.cybermate.app.security.PrivacyGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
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
import java.util.UUID
import java.util.concurrent.TimeUnit

class ToolRegistry(
    private val deviceHelper: DeviceStatusHelper,
    private val settingsRepository: SettingsRepository,
    private val memoryRepository: MemoryRepository,
    private val petRepository: PetRepository,
    private val automationRepository: AutomationRepository,
    private val notificationRepository: NotificationRepository,
    private val skillRepository: SkillRepository,
    private val evolutionRepository: EvolutionRepository,
    private val scheduler: AutomationScheduler
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    fun getToolDefinitions(): List<OpenAiToolDefDto> = listOf(
        toolDef(
            name = "get_device_status",
            description = "读取手机当前真实状态：电量百分比、是否充电、Wi-Fi连接状态、媒体音量、当前时间以及赛博搭子状态。",
            properties = buildJsonObject {}
        ),
        toolDef(
            name = "fetch_webpage",
            description = "抓取指定 URL 网页的可读正文内容（适合查新闻、RSS、文章、天气网页等）。",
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
            description = "发送通用 HTTP GET/POST 请求，可用于调用外部 API 或 Webhook。",
            properties = buildJsonObject {
                putJsonObject("url") { put("type", "string"); put("description", "请求地址") }
                putJsonObject("method") { put("type", "string"); put("description", "GET 或 POST，默认 GET") }
                putJsonObject("body") { put("type", "string"); put("description", "POST 时的 JSON 字符串请求体，可选") }
            },
            required = listOf("url")
        ),
        toolDef(
            name = "save_memory",
            description = "将用户的重要事实、偏好、待办或事件写入长期记忆，以便未来跨对话记住。",
            properties = buildJsonObject {
                putJsonObject("content") { put("type", "string"); put("description", "要记住的具体内容") }
                putJsonObject("category") { put("type", "string"); put("description", "FACT, PREFERENCE, EVENT, NOTE 之一") }
            },
            required = listOf("content")
        ),
        toolDef(
            name = "update_user_profile",
            description = "更新动态用户画像字段（当从对话中发现用户的作息、兴趣、偏好、常驻地点、近期关注变化时调用）。",
            properties = buildJsonObject {
                putJsonObject("field") {
                    put("type", "string")
                    put("description", "nickname, sleepHabit, interests, preferences, frequentPlaces, communicationStyle, recentFocus 之一")
                }
                putJsonObject("value") { put("type", "string"); put("description", "更新后的内容") }
            },
            required = listOf("field", "value")
        ),
        toolDef(
            name = "open_app",
            description = "按名称打开手机上已安装的应用（例如 微信、B站、网易云音乐、支付宝、设置 等）。",
            properties = buildJsonObject {
                putJsonObject("app_name") { put("type", "string"); put("description", "应用名称") }
            },
            required = listOf("app_name")
        ),
        toolDef(
            name = "set_media_volume",
            description = "调节手机媒体音量百分比（0 到 100）。",
            properties = buildJsonObject {
                putJsonObject("percent") { put("type", "integer"); put("description", "0 到 100 的整数") }
            },
            required = listOf("percent")
        ),
        toolDef(
            name = "send_notification",
            description = "向手机通知栏发送一条提醒通知。",
            properties = buildJsonObject {
                putJsonObject("title") { put("type", "string"); put("description", "通知标题") }
                putJsonObject("body") { put("type", "string"); put("description", "通知正文") }
            },
            required = listOf("title", "body")
        ),
        toolDef(
            name = "create_automation_rule",
            description = "根据用户需求创建一条手机本地自动化规则并立即启用调度。",
            properties = buildJsonObject {
                putJsonObject("name") { put("type", "string"); put("description", "规则名称") }
                putJsonObject("trigger_type") {
                    put("type", "string")
                    put("description", "DAILY_TIME(每日定时), INTERVAL_HOURS(每隔N小时), BATTERY_LOW(低电量), CHARGING_CONNECTED(插电充电), NOTIFICATION_RECEIVED(收到指定通知), MANUAL(手动)")
                }
                putJsonObject("trigger_value") {
                    put("type", "string")
                    put("description", "DAILY_TIME填HH:mm如08:30；INTERVAL_HOURS填小时数如4；NOTIFICATION_RECEIVED填通知关键词如取件码/快递/消费；其他可空")
                }
                putJsonObject("action_prompt") {
                    put("type", "string")
                    put("description", "触发时让 Agent 自动执行的指令")
                }
            },
            required = listOf("name", "trigger_type", "action_prompt")
        ),
        toolDef(
            name = "list_automation_rules",
            description = "查看当前已创建的所有自动化规则及其开关状态。",
            properties = buildJsonObject {}
        ),
        toolDef(
            name = "read_screen",
            description = "读取当前屏幕控件树，返回带 #id 编号的控件列表、resourceId 与坐标（执行操作后系统通常已自动回传最新屏幕，仅在需要手动刷新时调用）。",
            properties = buildJsonObject {}
        ),
        toolDef(
            name = "click_node",
            description = "【推荐首选】按屏幕返回的 #id 编号精准点击控件（受高危安全护栏保护），执行后会自动等待并返回最新屏幕状态。",
            properties = buildJsonObject {
                putJsonObject("node_id") { put("type", "integer"); put("description", "控件编号 #id（如 5）") }
            },
            required = listOf("node_id")
        ),
        toolDef(
            name = "click_text",
            description = "按文字或描述模糊查找并点击屏幕控件（受支付/删除等安全护栏保护），若无文字请改用 click_node。",
            properties = buildJsonObject {
                putJsonObject("text") { put("type", "string"); put("description", "要点击的控件文字或描述") }
            },
            required = listOf("text")
        ),
        toolDef(
            name = "tap_screen",
            description = "点击屏幕上指定坐标 (x, y)，适合纯坐标点选。",
            properties = buildJsonObject {
                putJsonObject("x") { put("type", "integer"); put("description", "屏幕 X 坐标") }
                putJsonObject("y") { put("type", "integer"); put("description", "屏幕 Y 坐标") }
            },
            required = listOf("x", "y")
        ),
        toolDef(
            name = "input_text",
            description = "向屏幕输入框填入文字，可指定目标输入框 #id，并默认自动触发搜索/提交。",
            properties = buildJsonObject {
                putJsonObject("text") { put("type", "string"); put("description", "要输入的文本内容") }
                putJsonObject("node_id") { put("type", "integer"); put("description", "可选，目标输入框编号 #id") }
                putJsonObject("submit") { put("type", "boolean"); put("description", "输入后是否自动回车搜索/提交，默认 true") }
            },
            required = listOf("text")
        ),
        toolDef(
            name = "swipe_screen",
            description = "在当前屏幕上下左右滑动（常用于浏览列表或翻页）。",
            properties = buildJsonObject {
                putJsonObject("direction") { put("type", "string"); put("description", "up, down, left, right 之一") }
            },
            required = listOf("direction")
        ),
        toolDef(
            name = "global_action",
            description = "执行系统级全局导航操作：back(返回), home(回桌面), recents(最近任务), notifications(下拉通知栏)。",
            properties = buildJsonObject {
                putJsonObject("action") { put("type", "string"); put("description", "back, home, recents, notifications 之一") }
            },
            required = listOf("action")
        ),
        toolDef(
            name = "wait_seconds",
            description = "等待页面加载指定秒数（1-5秒）并自动读取最新屏幕状态，适合开屏广告或网络加载中。",
            properties = buildJsonObject {
                putJsonObject("seconds") { put("type", "integer"); put("description", "等待秒数（1-5）") }
            }
        ),
        toolDef(
            name = "list_installed_apps",
            description = "列出手机上已安装的应用名称与包名（当不确定应用准确名称时调用）。",
            properties = buildJsonObject {
                putJsonObject("keyword") { put("type", "string"); put("description", "可选筛选关键词") }
            }
        ),
        toolDef(
            name = "get_clipboard",
            description = "读取手机剪贴板中的最新文本。",
            properties = buildJsonObject {}
        ),
        toolDef(
            name = "set_clipboard",
            description = "将文本复制到手机剪贴板，方便用户直接粘贴使用。",
            properties = buildJsonObject {
                putJsonObject("text") { put("type", "string"); put("description", "要复制的文本") }
            },
            required = listOf("text")
        ),
        toolDef(
            name = "open_url",
            description = "使用系统打开网页 URL 或 App 深链（如 https://... 或 snssdk1128://...）。",
            properties = buildJsonObject {
                putJsonObject("url") { put("type", "string"); put("description", "要打开的链接") }
            },
            required = listOf("url")
        ),
        toolDef(
            name = "get_recent_notifications",
            description = "查询最近捕获的系统通知（包含自动识别的快递取件码、验证码、消费账单与消息）。",
            properties = buildJsonObject {
                putJsonObject("keyword") { put("type", "string"); put("description", "可选过滤关键词，如 取件码、快递、微信、消费") }
                putJsonObject("limit") { put("type", "integer"); put("description", "返回条数，默认 10") }
            }
        ),
        toolDef(
            name = "create_skill",
            description = "【自我开发】创建一个可复用的新技能并持久保存到技能工坊，支持 HTTP_TEMPLATE（带 {{参数}} 的联网模板）、WORKFLOW_PLAYBOOK（手机操作剧本）或 PROMPT_TOOL（专精提示词模板）。",
            properties = buildJsonObject {
                putJsonObject("name") { put("type", "string"); put("description", "技能名称，简洁明了") }
                putJsonObject("description") { put("type", "string"); put("description", "技能用途说明") }
                putJsonObject("type") { put("type", "string"); put("description", "HTTP_TEMPLATE, WORKFLOW_PLAYBOOK, PROMPT_TOOL 之一") }
                putJsonObject("parameters_schema") { put("type", "string"); put("description", "参数说明，如 city (城市名), keyword (关键词)") }
                putJsonObject("content") { put("type", "string"); put("description", "技能模板正文（可用 {{参数名}} 占位；HTTP_TEMPLATE 可写 URL 或 'POST https://...\\nBODY:{...}'）") }
            },
            required = listOf("name", "description", "type", "content")
        ),
        toolDef(
            name = "update_skill",
            description = "【自我迭代】按名称或 ID 升级已有技能的定义、参数或模板内容，版本号会自动递增。",
            properties = buildJsonObject {
                putJsonObject("skill_id_or_name") { put("type", "string"); put("description", "已有技能的 id 或名称") }
                putJsonObject("name") { put("type", "string"); put("description", "新名称，不改可留空") }
                putJsonObject("description") { put("type", "string"); put("description", "新描述，不改可留空") }
                putJsonObject("parameters_schema") { put("type", "string"); put("description", "新参数说明，不改可留空") }
                putJsonObject("content") { put("type", "string"); put("description", "新的模板或剧本正文") }
            },
            required = listOf("skill_id_or_name", "content")
        ),
        toolDef(
            name = "list_skills",
            description = "查看「技能工坊」里当前所有已沉淀的自定义技能列表、参数与运行次数。",
            properties = buildJsonObject {}
        ),
        toolDef(
            name = "run_skill",
            description = "调用执行「技能工坊」中指定的自定义技能（支持传参替换 {{占位符}}）。",
            properties = buildJsonObject {
                putJsonObject("skill_id_or_name") { put("type", "string"); put("description", "技能的 id 或名称") }
                putJsonObject("params_json") { put("type", "string"); put("description", "JSON 对象字符串形式的参数，如 {\"city\":\"Beijing\"}") }
            },
            required = listOf("skill_id_or_name")
        ),
        toolDef(
            name = "learn_experience",
            description = "【自我进化】将执行中发现的 App 避坑规律、高效操作技巧或用户偏好写入自我进化经验库，后续任务会自动优先遵守。",
            properties = buildJsonObject {
                putJsonObject("category") { put("type", "string"); put("description", "ACTION_TIP(操控技巧), STYLE_PREF(交互偏好), PITFALL(避坑指南) 之一") }
                putJsonObject("content") { put("type", "string"); put("description", "精炼可执行的经验条目") }
            },
            required = listOf("category", "content")
        )
    )

    suspend fun execute(name: String, argumentsJson: String): String {
        val args = runCatching {
            json.decodeFromString<JsonObject>(argumentsJson.ifBlank { "{}" })
        }.getOrDefault(buildJsonObject {})

        return when (name) {
            "get_device_status" -> {
                val snap = deviceHelper.getSnapshot()
                val pet = petRepository.petState.value
                "电量: ${snap.batteryPct}% (${if (snap.isCharging) "充电中" else "未充电"}), " +
                    "Wi-Fi: ${if (snap.isWifiConnected) "已连接" else "未连接"}, " +
                    "媒体音量: ${snap.mediaVolumePct}%, 时间: ${snap.currentTimeText}, " +
                    "搭子状态: Lv.${pet.level} ${pet.mood.label}"
            }
            "fetch_webpage" -> fetchWebpage(args.str("url"))
            "http_request" -> httpRequest(args.str("url"), args.str("method", "GET"), args.str("body"))
            "save_memory" -> {
                val content = args.str("content")
                val cat = runCatching { MemoryCategory.valueOf(args.str("category", "FACT").uppercase()) }
                    .getOrDefault(MemoryCategory.FACT)
                if (content.isBlank()) "记忆内容不能为空" else {
                    memoryRepository.addMemory(content, cat)
                    "已写入长期记忆：[${cat.label}] $content"
                }
            }
            "update_user_profile" -> {
                val field = args.str("field")
                val value = args.str("value")
                if (value.isBlank()) "更新值不能为空" else {
                    memoryRepository.updateProfile { p ->
                        when (field) {
                            "nickname" -> p.copy(nickname = value)
                            "sleepHabit" -> p.copy(sleepHabit = value)
                            "interests" -> p.copy(interests = value)
                            "preferences" -> p.copy(preferences = value)
                            "frequentPlaces" -> p.copy(frequentPlaces = value)
                            "communicationStyle" -> p.copy(communicationStyle = value)
                            "recentFocus" -> p.copy(recentFocus = value)
                            else -> p
                        }
                    }
                    "已更新用户画像字段 [$field] -> $value"
                }
            }
            "open_app" -> deviceHelper.openAppByName(args.str("app_name"))
            "set_media_volume" -> {
                val pct = args["percent"]?.jsonPrimitive?.content?.toIntOrNull() ?: 50
                deviceHelper.setMediaVolume(pct)
            }
            "send_notification" -> {
                val title = args.str("title", "CyberMate 提醒")
                val body = args.str("body")
                deviceHelper.sendNotification(title, body)
                "已发送系统通知：$title - $body"
            }
            "create_automation_rule" -> {
                val ruleName = args.str("name", "自定义规则")
                val triggerType = runCatching {
                    TriggerType.valueOf(args.str("trigger_type", "MANUAL").uppercase())
                }.getOrDefault(TriggerType.MANUAL)
                val triggerVal = args.str("trigger_value")
                val actionPrompt = args.str("action_prompt")
                val rule = AutomationRule(
                    id = UUID.randomUUID().toString(),
                    name = ruleName,
                    description = "由对话自动创建 (${triggerType.label} ${triggerVal})",
                    triggerType = triggerType,
                    triggerValue = triggerVal,
                    actionPrompt = actionPrompt,
                    enabled = true
                )
                automationRepository.addRule(rule)
                scheduler.scheduleRule(rule)
                "已创建并启用自动化规则「$ruleName」（触发方式: ${triggerType.label} $triggerVal）"
            }
            "list_automation_rules" -> {
                val rules = automationRepository.rules.value
                if (rules.isEmpty()) "当前没有任何自动化规则" else rules.joinToString("\n") {
                    "- ${it.name} [${if (it.enabled) "启用" else "停用"}] (${it.triggerType.label} ${it.triggerValue})"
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
                if (!settingsRepository.getConfig().allowAgentReadScreen) {
                    "隐私设置已禁止跨应用屏幕操控，可在「设置 → 隐私安全」中重新开启。"
                } else {
                    val id = args["node_id"]?.jsonPrimitive?.content?.toIntOrNull() ?: -1
                    if (id <= 0) "请提供有效的正整数 node_id" else withAccessibility { it.clickByNodeId(id) }
                }
            }
            "click_text" -> {
                if (!settingsRepository.getConfig().allowAgentReadScreen) {
                    "隐私设置已禁止跨应用屏幕操控，可在「设置 → 隐私安全」中重新开启。"
                } else {
                    withAccessibility { it.clickByText(args.str("text")) }
                }
            }
            "tap_screen" -> {
                if (!settingsRepository.getConfig().allowAgentReadScreen) {
                    "隐私设置已禁止跨应用屏幕操控，可在「设置 → 隐私安全」中重新开启。"
                } else {
                    val x = args["x"]?.jsonPrimitive?.content?.toFloatOrNull() ?: 0f
                    val y = args["y"]?.jsonPrimitive?.content?.toFloatOrNull() ?: 0f
                    if (x <= 0f || y <= 0f) "请提供有效的正数坐标 (x, y)" else {
                        ActionSafetyGuard.isHighRiskAction("tap($x,$y)") ?: withAccessibility { it.tapAt(x, y) }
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
                val content = args.str("content")
                if (skillName.isBlank() || content.isBlank()) {
                    "创建技能失败：name 和 content 不能为空"
                } else {
                    val created = skillRepository.createOrUpdateSkill(
                        name = skillName,
                        description = skillDesc.ifBlank { skillName },
                        type = skillType,
                        parametersSchema = schema,
                        content = content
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
            else -> "未知工具: $name"
        }
    }

    private inline fun withAccessibility(block: (CyberMateAccessibilityService) -> String): String {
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
        }

        val rendered = SkillRepository.renderTemplate(skill.content, paramMap).trim()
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
