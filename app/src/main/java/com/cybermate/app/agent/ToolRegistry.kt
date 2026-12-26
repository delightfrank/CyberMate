package com.cybermate.app.agent

import com.cybermate.app.automation.AutomationScheduler
import com.cybermate.app.data.AutomationRepository
import com.cybermate.app.data.DeviceStatusHelper
import com.cybermate.app.data.MemoryRepository
import com.cybermate.app.data.PetRepository
import com.cybermate.app.model.AutomationRule
import com.cybermate.app.model.MemoryCategory
import com.cybermate.app.model.OpenAiFunctionDefDto
import com.cybermate.app.model.OpenAiToolDefDto
import com.cybermate.app.model.TriggerType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
    private val memoryRepository: MemoryRepository,
    private val petRepository: PetRepository,
    private val automationRepository: AutomationRepository,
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
                    put("description", "DAILY_TIME(每日定时), INTERVAL_HOURS(每隔N小时), BATTERY_LOW(低电量), CHARGING_CONNECTED(插电充电), MANUAL(手动)")
                }
                putJsonObject("trigger_value") {
                    put("type", "string")
                    put("description", "DAILY_TIME填HH:mm如08:30；INTERVAL_HOURS填小时数如4；其他可空")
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
            else -> "未知工具: $name"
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
