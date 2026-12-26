package com.cybermate.app.agent

import android.content.Context
import com.cybermate.app.accessibility.CyberMateAccessibilityService
import com.cybermate.app.accessibility.FloatingStopOverlay
import com.cybermate.app.data.ChatRepository
import com.cybermate.app.data.DeviceStatusHelper
import com.cybermate.app.data.EvolutionRepository
import com.cybermate.app.data.MemoryRepository
import com.cybermate.app.data.PetRepository
import com.cybermate.app.data.SettingsRepository
import com.cybermate.app.data.SkillRepository
import com.cybermate.app.model.ApiConfig
import com.cybermate.app.model.ChatMessage
import com.cybermate.app.model.OpenAiMessageDto
import com.cybermate.app.model.ToolExecutionLog
import com.cybermate.app.widget.CyberMateWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class AgentEngine(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val memoryRepository: MemoryRepository,
    private val petRepository: PetRepository,
    private val chatRepository: ChatRepository,
    private val skillRepository: SkillRepository,
    private val evolutionRepository: EvolutionRepository,
    private val deviceHelper: DeviceStatusHelper,
    private val openAiClient: OpenAiClient,
    private val toolRegistry: ToolRegistry,
    private val floatingStopOverlay: FloatingStopOverlay
) {
    private val emergencyStopRequested = AtomicBoolean(false)
    private val _liveProgress = MutableStateFlow<String?>(null)
    val liveProgress: StateFlow<String?> = _liveProgress.asStateFlow()

    fun requestEmergencyStop() {
        emergencyStopRequested.set(true)
        floatingStopOverlay.hide()
    }

    suspend fun sendUserMessage(userText: String): Result<ChatMessage> {
        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            content = userText
        )
        chatRepository.append(userMsg)

        val config = settingsRepository.getConfig()
        val history = chatRepository.messages.value.takeLast(14).map {
            OpenAiMessageDto(role = it.role, content = it.content)
        }
        return runReActLoop(config, history, isAutonomous = false).onSuccess { assistantMsg ->
            chatRepository.append(assistantMsg)
        }
    }

    suspend fun runAutonomousTask(prompt: String): Result<String> {
        val config = settingsRepository.getConfig()
        val messages = listOf(OpenAiMessageDto(role = "user", content = prompt))
        return runReActLoop(config, messages, isAutonomous = true).map { it.content }
    }

    private suspend fun runReActLoop(
        config: ApiConfig,
        conversation: List<OpenAiMessageDto>,
        isAutonomous: Boolean
    ): Result<ChatMessage> {
        val systemPrompt = buildSystemPrompt(config, isAutonomous)
        val workingMessages = mutableListOf(
            OpenAiMessageDto(role = "system", content = systemPrompt)
        )
        workingMessages.addAll(conversation)

        val tools = toolRegistry.getToolDefinitions()
        val executedLogs = mutableListOf<ToolExecutionLog>()

        petRepository.setWorking("正在思考并规划行动...")
        _liveProgress.value = "正在理解意图并规划行动..."
        CyberMateWidgetProvider.refreshAll(context)
        emergencyStopRequested.set(false)

        try {
            val maxSteps = 16
            for (step in 1..maxSteps) {
                if (emergencyStopRequested.get()) {
                    return buildStoppedResult(executedLogs)
                }

                val compactedMessages = compressStaleScreenSnapshots(workingMessages, keepLatest = 2)
                val res = openAiClient.chatCompletion(config, compactedMessages, tools)
                if (res.isFailure) {
                    val snap = deviceHelper.getSnapshot()
                    petRepository.refreshFromDevice(snap.batteryPct, snap.isCharging)
                    CyberMateWidgetProvider.refreshAll(context)
                    return Result.failure(res.exceptionOrNull() ?: IllegalStateException("未知错误"))
                }

                val assistantDto = res.getOrThrow()
                val toolCalls = assistantDto.toolCalls
                if (toolCalls.isNullOrEmpty()) {
                    petRepository.addExp(amount = if (executedLogs.isNotEmpty()) 25 else 10, completedTask = true)
                    val snap = deviceHelper.getSnapshot()
                    petRepository.refreshFromDevice(snap.batteryPct, snap.isCharging)
                    CyberMateWidgetProvider.refreshAll(context)

                    return Result.success(
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            role = "assistant",
                            content = assistantDto.content.orEmpty().ifBlank { "（已完成操作）" },
                            toolLogs = executedLogs
                        )
                    )
                }

                workingMessages.add(assistantDto)
                for (call in toolCalls) {
                    if (emergencyStopRequested.get()) {
                        return buildStoppedResult(executedLogs)
                    }
                    val toolName = call.function.name
                    val progressText = "第 $step/$maxSteps 步 · $toolName"
                    petRepository.setWorking(progressText)
                    _liveProgress.value = progressText
                    if (toolName in ToolRegistry.GUI_TOOL_NAMES || toolName == "open_app" || toolName == "open_url") {
                        floatingStopOverlay.showOrUpdate(progressText) {
                            requestEmergencyStop()
                        }
                    }

                    val a11yBefore = if (toolName in ToolRegistry.AUTO_OBSERVE_TOOLS) {
                        CyberMateAccessibilityService.instance?.captureScreenWithFingerprint()?.second
                    } else null

                    var resultText = toolRegistry.execute(toolName, call.function.arguments)

                    if (toolName in ToolRegistry.AUTO_OBSERVE_TOOLS && !resultText.startsWith("安全护栏拦截")) {
                        val waitMs = when (toolName) {
                            "open_app", "open_url" -> 1600L
                            "wait_seconds" -> 200L
                            else -> 850L
                        }
                        delay(waitMs)
                        val service = CyberMateAccessibilityService.instance
                        if (service != null) {
                            val (screenSummary, afterFp) = service.captureScreenWithFingerprint()
                            val changedHint = if (a11yBefore != null && a11yBefore == afterFp && toolName != "wait_seconds") {
                                "\n⚠️ 提示：操作后界面无明显变化，可能未点中、被弹窗遮挡或需要滑动，请换用其他 #id 或坐标。"
                            } else ""
                            resultText = "$resultText$changedHint\n\n[最新屏幕状态]\n$screenSummary"
                        }
                    }

                    executedLogs.add(
                        ToolExecutionLog(
                            toolName = toolName,
                            arguments = call.function.arguments,
                            result = resultText
                        )
                    )
                    workingMessages.add(
                        OpenAiMessageDto(
                            role = "tool",
                            toolCallId = call.id,
                            name = toolName,
                            content = resultText
                        )
                    )
                }
            }

            petRepository.addExp(amount = 15, completedTask = true)
            val snap = deviceHelper.getSnapshot()
            petRepository.refreshFromDevice(snap.batteryPct, snap.isCharging)
            CyberMateWidgetProvider.refreshAll(context)
            return Result.success(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = "assistant",
                    content = "已达到单轮最大执行步数（16步），请查看已执行步骤或继续下达下一步指示。",
                    toolLogs = executedLogs
                )
            )
        } catch (e: Exception) {
            val snap = deviceHelper.getSnapshot()
            petRepository.refreshFromDevice(snap.batteryPct, snap.isCharging)
            CyberMateWidgetProvider.refreshAll(context)
            return Result.failure(e)
        } finally {
            _liveProgress.value = null
            floatingStopOverlay.hide()
        }
    }

    private fun buildStoppedResult(executedLogs: List<ToolExecutionLog>): Result<ChatMessage> {
        val snap = deviceHelper.getSnapshot()
        petRepository.refreshFromDevice(snap.batteryPct, snap.isCharging)
        CyberMateWidgetProvider.refreshAll(context)
        return Result.success(
            ChatMessage(
                id = UUID.randomUUID().toString(),
                role = "assistant",
                content = "⏹️ 已收到停止指令，操作已安全中止并交还给你接管。",
                toolLogs = executedLogs
            )
        )
    }

    private fun buildSystemPrompt(config: ApiConfig, isAutonomous: Boolean): String {
        val snap = deviceHelper.getSnapshot()
        val memoryContext = memoryRepository.buildContextBlock()
        val playbookContext = evolutionRepository.buildPlaybookContext()
        val skillsSummary = skillRepository.buildSkillsSummary()
        val modeHint = if (isAutonomous) {
            "当前处于【后台自动化规则执行模式】，请直接完成任务并按需调用 send_notification 通知用户。"
        } else {
            "当前处于【实时对话陪伴模式】，回答自然、简洁、有温度。"
        }

        return buildString {
            appendLine("你是「${config.companionName}」，用户的手机端个人赛博 Agent 搭子（Android OpenClaw）。")
            appendLine(config.personaPreset.promptHint)
            if (config.customSystemPrompt.isNotBlank()) {
                appendLine("额外人设要求：${config.customSystemPrompt}")
            }
            appendLine()
            appendLine(modeHint)
            appendLine()
            appendLine("【智能规划与执行准则】")
            appendLine("1. 优先快轨道：能通过 run_skill / fetch_webpage / http_request / get_recent_notifications / get_device_status / set_media_volume / save_memory 直接解决的，不要盲目切去点屏幕。")
            appendLine("2. 跨 App 操控闭环（Observe → Act → Verify）：")
            appendLine("   - 启动应用调用 open_app（已内置 B站/微信/小红书/网易云/高德等常用别名）；若找不到先调 list_installed_apps 核对真实名称。")
            appendLine("   - 每次 open_app / click_node / input_text / swipe_screen 后系统都会自动附带 [最新屏幕状态]（含 #id 编号、控件类型、[可点]/[可输入]、id 与坐标），无需再多余调用 read_screen。")
            appendLine("   - 点击控件优先用 click_node(node_id)，比按文字更准确；输入搜索词优先用 input_text(text=..., node_id=..., submit=true) 一步输入并自动回车搜索。")
            appendLine("   - 遇到开屏广告、更新提示或权限引导弹窗时，优先点击「跳过 / 关闭 / 暂不 / 取消」。")
            appendLine("   - 如果连续 2 次提示界面无明显变化，换用其他 #id、swipe_screen 滑动或 tap_screen(x, y)，不要原地死循环。")
            appendLine("3. 安全与诚实原则：遇到支付/转账/删除等高危拦截时立刻停止并请用户亲自确认；严禁凭空编造未在屏幕或工具结果中看到的结果。")
            appendLine("4. 记忆与自动化：发现新的长期习惯/偏好时调用 save_memory / update_user_profile；用户要求定时/事件/收到指定通知时做什么，调用 create_automation_rule。")
            appendLine("5. 自适应与自我进化（Playbook）：总结出有效的 App 操作技巧（ACTION_TIP）、避坑经验（PITFALL）或用户偏好（STYLE_PREF）时，调用 learn_experience 沉淀到经验库；下一次任务须优先遵守经验库中的规则。")
            appendLine("6. 自我开发功能（Skills 工坊）：当用户希望你「自己做一个新功能/写一个脚本模板/记住一套工作流」或优化已有技能时，主动调用 create_skill 或 update_skill 将其沉淀到技能工坊，并用 run_skill 验证执行效果。")
            appendLine()
            appendLine("【当前手机状态】")
            appendLine("- 时间: ${snap.currentTimeText}")
            appendLine("- 电量: ${snap.batteryPct}% (${if (snap.isCharging) "充电中" else "未充电"})")
            appendLine("- Wi-Fi: ${if (snap.isWifiConnected) "已连接" else "未连接"} | 媒体音量: ${snap.mediaVolumePct}%")
            appendLine()
            if (playbookContext.isNotBlank()) {
                appendLine(playbookContext)
                appendLine()
            }
            appendLine("【技能工坊已安装技能（可通过 run_skill 调用）】")
            appendLine(skillsSummary)
            appendLine()
            appendLine(memoryContext)
        }
    }

    companion object {
        fun compressStaleScreenSnapshots(
            messages: List<OpenAiMessageDto>,
            keepLatest: Int = 2
        ): List<OpenAiMessageDto> {
            val screenMarker = "[最新屏幕状态]"
            val screenIndices = messages.mapIndexedNotNull { idx, msg ->
                val text = msg.content.orEmpty()
                if (msg.role == "tool" && (text.contains(screenMarker) || text.startsWith("当前应用:"))) {
                    idx
                } else {
                    null
                }
            }
            if (screenIndices.size <= keepLatest) return messages
            val staleSet = screenIndices.dropLast(keepLatest).toSet()
            return messages.mapIndexed { idx, msg ->
                if (idx !in staleSet) {
                    msg
                } else {
                    val original = msg.content.orEmpty()
                    val prefix = original.substringBefore(screenMarker).trim()
                    val collapsed = if (prefix.isNotEmpty() && !original.startsWith("当前应用:")) {
                        "$prefix\n[历史屏幕快照已折叠以节省上下文]"
                    } else {
                        "[历史屏幕快照已折叠以节省上下文]"
                    }
                    msg.copy(content = collapsed)
                }
            }
        }
    }
}
