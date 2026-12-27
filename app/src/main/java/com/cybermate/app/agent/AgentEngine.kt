package com.cybermate.app.agent

import android.content.Context
import com.cybermate.app.accessibility.CyberMateAccessibilityService
import com.cybermate.app.accessibility.FloatingStopOverlay
import com.cybermate.app.data.AttachmentHelper
import com.cybermate.app.data.AutomationRepository
import com.cybermate.app.data.ChatRepository
import com.cybermate.app.data.DeviceStatusHelper
import com.cybermate.app.data.EvolutionRepository
import com.cybermate.app.data.MemoryRepository
import com.cybermate.app.data.PetRepository
import com.cybermate.app.data.PlanRepository
import com.cybermate.app.data.PreparedFile
import com.cybermate.app.data.PreparedImage
import com.cybermate.app.data.SettingsRepository
import com.cybermate.app.data.SkillRepository
import com.cybermate.app.data.UsageRepository
import com.cybermate.app.model.ApiConfig
import com.cybermate.app.model.AttachmentKind
import com.cybermate.app.model.ChatAttachment
import com.cybermate.app.model.ChatMessage
import com.cybermate.app.model.LessonCategory
import com.cybermate.app.model.OpenAiMessageDto
import com.cybermate.app.model.ToolExecutionLog
import com.cybermate.app.security.PrivacyGuard
import com.cybermate.app.security.QuietHoursGuard
import com.cybermate.app.vision.LocalVisionHelper
import com.cybermate.app.widget.CyberMateWidgetProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

enum class ConfirmationDecision {
    DENY,
    ALLOW_ONCE,
    ALLOW_ALWAYS
}

data class PendingConfirmation(
    val id: String,
    val actionTitle: String,
    val detail: String,
    val actionKey: String = ""
)

class AgentEngine(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val memoryRepository: MemoryRepository,
    private val petRepository: PetRepository,
    private val chatRepository: ChatRepository,
    private val automationRepository: AutomationRepository,
    private val skillRepository: SkillRepository,
    private val evolutionRepository: EvolutionRepository,
    private val planRepository: PlanRepository,
    private val usageRepository: UsageRepository,
    private val deviceHelper: DeviceStatusHelper,
    private val openAiClient: OpenAiClient,
    private val toolRegistry: ToolRegistry,
    private val floatingStopOverlay: FloatingStopOverlay
) {
    private val emergencyStopRequested = AtomicBoolean(false)
    private val reflectionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _liveProgress = MutableStateFlow<String?>(null)
    val liveProgress: StateFlow<String?> = _liveProgress.asStateFlow()

    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _streamingReasoning = MutableStateFlow("")
    val streamingReasoning: StateFlow<String> = _streamingReasoning.asStateFlow()

    private val _latestEvolutionNotice = MutableStateFlow<String?>(null)
    val latestEvolutionNotice: StateFlow<String?> = _latestEvolutionNotice.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    @Volatile
    private var confirmationDeferred: CompletableDeferred<ConfirmationDecision>? = null

    fun resolveConfirmation(decision: ConfirmationDecision) {
        val currentPending = _pendingConfirmation.value
        if (decision == ConfirmationDecision.ALLOW_ALWAYS &&
            currentPending != null &&
            currentPending.actionKey.isNotBlank() &&
            currentPending.actionKey != "dry_run_demo"
        ) {
            reflectionScope.launch {
                settingsRepository.addTrustedActionKey(currentPending.actionKey)
            }
        }
        confirmationDeferred?.complete(decision)
        confirmationDeferred = null
        _pendingConfirmation.value = null
    }

    suspend fun testConfirmationCard(): String {
        val decision = requestInteractiveConfirmation(
            title = "安全确认卡片演练（模拟高危操作）",
            detail = "目标应用：模拟演示页面\n检测到敏感关键词「立即支付」。\n\n本次为安全机制演练，不会执行任何真实点击，也不会写入永久白名单。",
            actionKey = "dry_run_demo"
        )
        return when (decision) {
            ConfirmationDecision.DENY -> "演练结果：已拒绝（确认卡片拦截生效）"
            ConfirmationDecision.ALLOW_ONCE -> "演练结果：已选择「这次允许」（确认卡片单次放行生效）"
            ConfirmationDecision.ALLOW_ALWAYS -> "演练结果：已选择「以后都允许」（演示未写入白名单，功能正常）"
        }
    }

    private suspend fun requestInteractiveConfirmation(
        title: String,
        detail: String,
        actionKey: String
    ): ConfirmationDecision {
        val deferred = CompletableDeferred<ConfirmationDecision>()
        confirmationDeferred = deferred
        _pendingConfirmation.value = PendingConfirmation(
            id = UUID.randomUUID().toString(),
            actionTitle = title,
            detail = detail,
            actionKey = actionKey
        )
        return try {
            withTimeoutOrNull(45_000L) { deferred.await() } ?: ConfirmationDecision.DENY
        } finally {
            if (confirmationDeferred === deferred) {
                confirmationDeferred = null
            }
            _pendingConfirmation.value = null
        }
    }

    fun dismissEvolutionNotice() {
        _latestEvolutionNotice.value = null
    }

    fun requestEmergencyStop() {
        emergencyStopRequested.set(true)
        floatingStopOverlay.hide()
    }

    suspend fun sendUserMessage(
        userText: String,
        images: List<PreparedImage> = emptyList(),
        files: List<PreparedFile> = emptyList()
    ): Result<ChatMessage> {
        val attachments = buildList {
            images.forEach { img ->
                add(ChatAttachment(AttachmentKind.IMAGE, img.name, localPath = img.localPath))
            }
            files.forEach { f ->
                add(ChatAttachment(AttachmentKind.FILE, f.name, previewText = f.content.take(80)))
            }
        }
        val cleanText = userText.trim().ifBlank {
            when {
                images.isNotEmpty() -> "请结合附带的图片回答或帮我处理。"
                files.isNotEmpty() -> "请阅读并分析附带的文件内容。"
                else -> ""
            }
        }
        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            content = cleanText,
            attachments = attachments
        )
        chatRepository.append(userMsg)

        val config = settingsRepository.getConfig()
        val isLiteMode = isLiteModeActive(config, currentTodayCost(config))
        val visionAugmentations = if (images.isNotEmpty()) {
            val (augText, enrichedAttachments) = analyzeAttachedImages(config, cleanText, images, attachments)
            chatRepository.updateMessageAttachments(userMsg.id, enrichedAttachments)
            augText
        } else {
            ""
        }
        val primarySupportsVision = !AttachmentHelper.isLikelyTextOnlyModel(config.modelName)
        val recent = chatRepository.messages.value.takeLast(if (isLiteMode) 4 else 8)
        val history = compactHistoryMessages(
            recent = recent,
            currentUserMsgId = userMsg.id,
            visionAugmentations = visionAugmentations,
            currentFiles = files,
            currentImages = images,
            primarySupportsVision = primarySupportsVision,
            isLiteMode = isLiteMode
        )
        return runReActLoop(config, history, isAutonomous = false).onSuccess { assistantMsg ->
            chatRepository.append(assistantMsg)
        }
    }

    private suspend fun analyzeAttachedImages(
        config: ApiConfig,
        userQuestion: String,
        images: List<PreparedImage>,
        existingAttachments: List<ChatAttachment>
    ): Pair<String, List<ChatAttachment>> {
        _liveProgress.value = "正在离线识别图片文字与二维码..."
        val sb = StringBuilder()
        val primarySupportsVision = !AttachmentHelper.isLikelyTextOnlyModel(config.modelName)
        val visionCfg = if (!primarySupportsVision) AttachmentHelper.resolveVisionApiConfig(config) else null
        var visionAnalysisText = ""

        if (!primarySupportsVision && visionCfg != null) {
            _liveProgress.value = "正在调用视觉模型 (${visionCfg.modelName}) 解析图片画面..."
            val visionRes = openAiClient.chatCompletion(
                config = visionCfg,
                messages = listOf(
                    OpenAiMessageDto(
                        role = "user",
                        content = "请完整且准确地描述这些图片中的所有文字、数值、界面元素、报错信息或核心内容，以便回答用户的问题：${userQuestion.take(200)}",
                        imageDataUrls = images.map { it.dataUrl }
                    )
                ),
                tools = null
            )
            visionRes.onSuccess { msg ->
                val text = msg.content.orEmpty().trim()
                if (text.isNotEmpty()) {
                    visionAnalysisText = if (config.privacyMaskEnabled) {
                        PrivacyGuard.maskSensitiveText(text, maskOtpAndPhone = !config.exemptUserImageOtpMask)
                    } else text
                    sb.appendLine("\n\n【辅助视觉模型画面解析 (${visionCfg.modelName})】")
                    sb.appendLine(visionAnalysisText)
                }
            }.onFailure { err ->
                val errMsg = err.message ?: "未知错误"
                sb.appendLine("\n\n【辅助视觉模型调用失败】$errMsg（已降级为本地离线 OCR）")
            }
        }

        val perImageSummaries = linkedMapOf<String, String>()
        images.forEachIndexed { idx, img ->
            val summary = runCatching { LocalVisionHelper.analyzeImageFile(img.localPath) }.fold(
                onSuccess = { localRes ->
                    if (localRes == null) {
                        "无法解码本地图片文件：${img.localPath}"
                    } else {
                        LocalVisionHelper.formatVisionSummary(
                            result = localRes,
                            includeCoords = false,
                            maskSensitive = config.privacyMaskEnabled,
                            maskOtpAndPhone = !config.exemptUserImageOtpMask
                        )
                    }
                },
                onFailure = { err ->
                    "离线识图异常：${err.message ?: err::class.java.simpleName}"
                }
            )
            val fullSummary = if (visionAnalysisText.isNotBlank() && images.size == 1) {
                "$summary\n\n[视觉解析]\n$visionAnalysisText"
            } else {
                summary
            }
            perImageSummaries[img.localPath] = fullSummary.take(3000)
            sb.appendLine("\n\n【图片${idx + 1} (${img.name}, path=${img.localPath}) 本地离线 OCR 与二维码识别】")
            sb.appendLine(summary)
        }

        if (!primarySupportsVision && visionCfg == null) {
            sb.appendLine("\n（提示：当前主模型 ${config.modelName} 为纯文本模型，以上内容由本地离线中文 OCR 与二维码识别引擎提取；若遇到无文字的纯照片细节需要理解，可在「设置」中选填辅助视觉模型。）")
        }

        val updatedAttachments = existingAttachments.map { att ->
            if (att.kind == AttachmentKind.IMAGE && att.localPath in perImageSummaries) {
                att.copy(previewText = perImageSummaries[att.localPath].orEmpty())
            } else {
                att
            }
        }
        return sb.toString() to updatedAttachments
    }

    suspend fun regenerateLastReply(): Result<ChatMessage> {
        chatRepository.removeLastAssistantAndGetLastUserPrompt()
            ?: return Result.failure(IllegalStateException("没有可重试的上一条提问"))
        val config = settingsRepository.getConfig()
        val isLiteMode = isLiteModeActive(config, currentTodayCost(config))
        val recent = chatRepository.messages.value.takeLast(if (isLiteMode) 4 else 8)
        val history = compactHistoryMessages(
            recent = recent,
            currentUserMsgId = null,
            visionAugmentations = "",
            currentFiles = emptyList(),
            currentImages = emptyList(),
            primarySupportsVision = false,
            isLiteMode = isLiteMode
        )
        return runReActLoop(config, history, isAutonomous = false).onSuccess { assistantMsg ->
            chatRepository.append(assistantMsg)
        }
    }

    suspend fun runAutonomousTask(prompt: String): Result<String> {
        val config = settingsRepository.getConfig()
        val messages = listOf(OpenAiMessageDto(role = "user", content = prompt))
        return runReActLoop(config, messages, isAutonomous = true).map { it.content }
    }

    private fun currentTodayCost(config: ApiConfig): Double {
        val todayStats = usageRepository.getTodaySnapshot()
        return UsageRepository.estimateCostCny(
            config.modelName,
            todayStats.todayPromptTokens,
            todayStats.todayCompletionTokens
        )
    }

    private suspend fun runReActLoop(
        config: ApiConfig,
        conversation: List<OpenAiMessageDto>,
        isAutonomous: Boolean
    ): Result<ChatMessage> {
        val todayCost = currentTodayCost(config)
        if (isHardBudgetFuseTripped(config, todayCost)) {
            return Result.failure(
                IllegalStateException(
                    "⛔ 已触发每日预算硬熔断（今日估算 ¥${UsageRepository.formatCny(todayCost)} / 预算 ¥${UsageRepository.formatCny(config.dailyBudgetCny)}）。如需继续请在「设置 → API 用量」调高预算或关闭硬熔断。"
                )
            )
        }
        val latestUserQuery = conversation.lastOrNull { it.role == "user" }?.content.orEmpty()
        val isLiteMode = isLiteModeActive(config, todayCost)
        val hasImagesInConversation = conversation.any {
            it.imageDataUrls.isNotEmpty() ||
                it.content.orEmpty().contains("【图片") ||
                it.content.orEmpty().contains("【历史附带图片")
        }
        val hasGuiHistory = !isAutonomous && chatRepository.messages.value.takeLast(4).any { msg ->
            msg.toolLogs.any { it.toolName in ToolRegistry.GUI_TOOL_NAMES || it.toolName == "open_app" }
        }
        val hasGuiTools = hasGuiHistory || ToolRegistry.GUI_INTENT_KEYWORDS.any {
            latestUserQuery.lowercase().contains(it)
        }
        val systemPrompt = buildSystemPrompt(
            config = config,
            isAutonomous = isAutonomous,
            latestUserQuery = latestUserQuery,
            isLiteMode = isLiteMode,
            hasGuiTools = hasGuiTools
        )
        val workingMessages = mutableListOf(
            OpenAiMessageDto(role = "system", content = systemPrompt)
        )
        workingMessages.addAll(conversation)

        val tools = toolRegistry.getToolDefinitionsForContext(
            queryText = latestUserQuery,
            hasImagesInConversation = hasImagesInConversation,
            hasGuiHistory = hasGuiHistory,
            isLiteMode = isLiteMode,
            isAutonomous = isAutonomous
        )
        val executedLogs = mutableListOf<ToolExecutionLog>()

        petRepository.setWorking("正在思考并规划行动...")
        _liveProgress.value = "正在理解意图并规划行动..."
        CyberMateWidgetProvider.refreshAll(context)
        emergencyStopRequested.set(false)

        try {
            val maxSteps = if (isLiteMode) 8 else 16
            val maxResponseTokens = if (isLiteMode) 750 else null
            var lastToolSig: String? = null
            var sameSigCount = 0
            var consecutiveUnchangedScreen = 0
            var hadToolFailure = false

            for (step in 1..maxSteps) {
                if (emergencyStopRequested.get()) {
                    return buildStoppedResult(executedLogs)
                }

                _streamingText.value = ""
                _streamingReasoning.value = ""
                val compactedMessages = compressStaleScreenSnapshots(workingMessages, keepLatest = 1)
                val res = if (isAutonomous) {
                    openAiClient.chatCompletion(config, compactedMessages, tools, maxTokens = maxResponseTokens)
                } else {
                    openAiClient.chatCompletionStream(
                        config = config,
                        messages = compactedMessages,
                        tools = tools,
                        maxTokens = maxResponseTokens,
                        onContentDelta = { delta -> _streamingText.value += delta },
                        onReasoningDelta = { delta -> _streamingReasoning.value += delta }
                    )
                }
                if (res.isFailure) {
                    val snap = deviceHelper.getSnapshot()
                    petRepository.refreshFromDevice(snap.batteryPct, snap.isCharging)
                    CyberMateWidgetProvider.refreshAll(context)
                    return Result.failure(res.exceptionOrNull() ?: IllegalStateException("未知错误"))
                }

                val assistantDto = res.getOrThrow()
                val usage = assistantDto.usage
                val promptTok = usage?.promptTokens?.takeIf { it > 0 }
                    ?: (compactedMessages.sumOf { it.content?.length ?: 0 } / 3).coerceAtLeast(1)
                val compTok = usage?.completionTokens?.takeIf { it > 0 }
                    ?: (((assistantDto.content?.length ?: 0) + (assistantDto.reasoningContent?.length ?: 0)) / 3).coerceAtLeast(1)
                usageRepository.recordUsage(promptTok, compTok)

                val toolCalls = assistantDto.toolCalls
                if (toolCalls.isNullOrEmpty()) {
                    petRepository.addExp(amount = if (executedLogs.isNotEmpty()) 25 else 10, completedTask = true)
                    val snap = deviceHelper.getSnapshot()
                    petRepository.refreshFromDevice(snap.batteryPct, snap.isCharging)
                    CyberMateWidgetProvider.refreshAll(context)

                    val finalAnswer = assistantDto.content.orEmpty().ifBlank { "（已完成操作）" }
                    if (!isAutonomous && !isLiteMode && config.autoSelfEvolve && (executedLogs.size >= 3 || hadToolFailure)) {
                        scheduleAutoReflection(config, executedLogs, finalAnswer)
                    }

                    return Result.success(
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            role = "assistant",
                            content = finalAnswer,
                            reasoning = assistantDto.reasoningContent?.takeIf { it.isNotBlank() },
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

                    val sig = "$toolName:${call.function.arguments}"
                    if (sig == lastToolSig) {
                        sameSigCount += 1
                    } else {
                        lastToolSig = sig
                        sameSigCount = 1
                    }

                    val a11yBefore = if (toolName in ToolRegistry.AUTO_OBSERVE_TOOLS) {
                        CyberMateAccessibilityService.instance?.captureScreenWithFingerprint()?.second
                    } else null

                    val confirmCallback: (suspend (String, String, String) -> ConfirmationDecision)? = if (!isAutonomous) {
                        { title, detail, actionKey -> requestInteractiveConfirmation(title, detail, actionKey) }
                    } else {
                        null
                    }
                    val toolStartMs = System.currentTimeMillis()
                    var resultText = toolRegistry.execute(toolName, call.function.arguments, confirmCallback)
                    val toolDurationMs = (System.currentTimeMillis() - toolStartMs).coerceAtLeast(0L)
                    val toolSucceeded = !(
                        resultText.startsWith("安全") ||
                            resultText.startsWith("未找到") ||
                            resultText.startsWith("隐私设置") ||
                            resultText.startsWith("用户未授权") ||
                            resultText.startsWith("未知工具") ||
                            resultText.contains("失败") ||
                            resultText.contains("异常")
                        )
                    if (!toolSucceeded) {
                        hadToolFailure = true
                    }

                    if (toolName in ToolRegistry.AUTO_OBSERVE_TOOLS &&
                        !resultText.startsWith("安全") &&
                        !resultText.startsWith("隐私设置") &&
                        !resultText.startsWith("用户未授权")
                    ) {
                        val waitMs = when (toolName) {
                            "open_app", "open_url" -> 1600L
                            "wait_seconds" -> 200L
                            else -> 850L
                        }
                        delay(waitMs)
                        val service = CyberMateAccessibilityService.instance
                        if (service != null) {
                            val (rawSummary, afterFp) = service.captureScreenWithFingerprint(
                                maxItems = if (isLiteMode) 30 else 45
                            )
                            val screenUnchanged = a11yBefore != null && a11yBefore == afterFp && toolName != "wait_seconds"
                            if (screenUnchanged) {
                                consecutiveUnchangedScreen += 1
                                resultText = "$resultText\n⚠️ 屏幕状态与上一步完全一致（未重复回传控件树以节省 Token），可能未点中、被弹窗遮挡或需要滑动，请换用其他 #id、swipe_screen 或 tap_screen。"
                            } else {
                                consecutiveUnchangedScreen = 0
                                val screenSummary = if (config.privacyMaskEnabled) {
                                    PrivacyGuard.maskSensitiveText(rawSummary)
                                } else {
                                    rawSummary
                                }
                                resultText = "$resultText\n\n[最新屏幕状态]\n$screenSummary"
                            }
                        }
                    } else {
                        consecutiveUnchangedScreen = 0
                    }

                    if (sameSigCount >= 2 || consecutiveUnchangedScreen >= 2) {
                        resultText += "\n⚠️ 策略纠偏提示：检测到连续重复动作或界面连续未变化，请立刻切换其他策略（如 swipe_screen 滑动、global_action(\"back\") 返回、点击弹窗关闭按钮，或改用直连快轨道工具），避免继续原地重复。"
                    }

                    executedLogs.add(
                        ToolExecutionLog(
                            toolName = toolName,
                            arguments = call.function.arguments,
                            result = resultText,
                            timestamp = System.currentTimeMillis(),
                            durationMs = toolDurationMs,
                            success = toolSucceeded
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
            _streamingText.value = ""
            _streamingReasoning.value = ""
            resolveConfirmation(ConfirmationDecision.DENY)
            floatingStopOverlay.hide()
        }
    }

    private fun scheduleAutoReflection(
        config: ApiConfig,
        executedLogs: List<ToolExecutionLog>,
        finalAnswer: String
    ) {
        val traceSummary = executedLogs.takeLast(8).joinToString("\n") { log ->
            "- ${log.toolName}(${log.arguments.take(60)}) -> ${log.result.lines().firstOrNull().orEmpty().take(90)}"
        }
        val prompt = """
            你是赛博搭子的自我复盘模块。请回顾以下刚刚执行的任务轨迹，判断是否存在值得长期沉淀的一条新经验（避坑规律、App操控技巧或用户偏好）。
            如果没有明显可复用的新经验，请严格只回复：NONE
            如果有值得复用的新经验，请严格按此单行格式回复（不要解释或加多余前后缀）：
            CATEGORY|简明可执行的单句经验（35字以内）
            其中 CATEGORY 只能是 ACTION_TIP、PITFALL、STYLE_PREF 之一。

            工具调用轨迹：
            $traceSummary

            最终回复摘要：${finalAnswer.take(160)}
        """.trimIndent()

        reflectionScope.launch {
            runCatching {
                val res = openAiClient.chatCompletion(
                    config = config,
                    messages = listOf(OpenAiMessageDto(role = "user", content = prompt)),
                    tools = null
                )
                val raw = res.getOrNull()?.content.orEmpty()
                parseReflectionLesson(raw)?.let { (category, lessonText) ->
                    evolutionRepository.addLesson(category, lessonText, source = "auto_reflect")
                    _latestEvolutionNotice.value = "自我复盘学到新经验：[${category.label}] $lessonText"
                }
            }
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

    private fun buildSystemPrompt(
        config: ApiConfig,
        isAutonomous: Boolean,
        latestUserQuery: String = "",
        isLiteMode: Boolean = false,
        hasGuiTools: Boolean = false
    ): String {
        val snap = deviceHelper.getSnapshot()
        memoryRepository.reconcileWithActiveRules(automationRepository.rules.value)
        val memoryContext = memoryRepository.buildTieredContextBlock(
            queryText = latestUserQuery,
            maxMemories = if (isLiteMode) 4 else 8
        )
        val playbookContext = evolutionRepository.buildRelevantPlaybookContext(
            queryText = latestUserQuery,
            maxItems = if (isLiteMode) 2 else 4
        )
        val activePlanContext = planRepository.buildActivePlanPromptBlock()
        val activeRulesContext = automationRepository.buildActiveRulesPromptBlock()
        val matchedSkills = skillRepository.matchRelevantSkills(latestUserQuery, limit = 2)
        val skillsSummary = if (isLiteMode) "" else skillRepository.buildSkillsSummary()
        val quietRange = QuietHoursGuard.formatQuietRange(config.quietStartHour, config.quietEndHour)
        val inQuietNow = QuietHoursGuard.isInQuietHours(startHour = config.quietStartHour, endHour = config.quietEndHour)
        val dateFormat = SimpleDateFormat("yyyy-MM-dd (EEE)", Locale.CHINA)
        val cal = Calendar.getInstance()
        val todayLabel = dateFormat.format(Date(cal.timeInMillis))
        cal.add(Calendar.DAY_OF_YEAR, 1)
        val tomorrowLabel = dateFormat.format(Date(cal.timeInMillis))
        cal.add(Calendar.DAY_OF_YEAR, 1)
        val dayAfterLabel = dateFormat.format(Date(cal.timeInMillis))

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
            if (isLiteMode) {
                appendLine("[省流模式] 直奔重点、精炼作答，避免重复罗列。")
            }
            appendLine()
            appendLine("【智能规划与执行准则】")
            if (isLiteMode) {
                appendLine("1. 遵守诚实原则与上方规则真相源；日历锚点: 今天=$todayLabel，明天=$tomorrowLabel，后天=$dayAfterLabel，相对日期先折算精确 YYYY-MM-DD HH:mm；强叫醒用 set_system_alarm，重要日程可调 add_calendar_event。")
                appendLine("2. 用户要办的事直接调用工具落地并给客观回执；EVENT 记忆带 expires_at/related_rule_id；高危操作交由确认卡片决定。")
                if (hasGuiTools) {
                    appendLine("3. 屏幕操控用 click_node(#id)/input_text/swipe_screen，每步会自动回传新屏幕，连续无变化立即换策略。")
                }
            } else {
                appendLine("1. 优先快轨道：能通过 run_skill / fetch_webpage / http_request / get_recent_notifications / get_device_status / check_automation_health / get_usage_stats 直接解决的，不要盲目切去点屏幕。")
                if (hasGuiTools) {
                    appendLine("2. 跨 App 操控闭环（Observe → Act → Verify）：")
                    appendLine("   - 启动应用调用 open_app（已内置 B站/微信/小红书/网易云/高德等常用别名）；若找不到先调 list_installed_apps 核对真实名称。")
                    appendLine("   - 每次 open_app / click_node / input_text / swipe_screen 后系统都会自动附带 [最新屏幕状态]（含 #id 编号、控件类型、[可点]/[可输入]、id 与坐标），无需再多余调用 read_screen。")
                    appendLine("   - 点击控件优先用 click_node(node_id)，比按文字更准确；输入搜索词优先用 input_text(text=..., node_id=..., submit=true) 一步输入并自动回车搜索。")
                    appendLine("   - 遇到开屏广告、更新提示或权限引导弹窗时，优先点击「跳过 / 关闭 / 暂不 / 取消」；若返回控件树为空且给出坐标回退指引，改用 tap_screen / swipe_screen 或调用 capture_screen_ocr 获取带坐标文字。")
                    appendLine("   - 如果连续 2 次提示界面无明显变化，换用其他 #id、swipe_screen 滑动或 tap_screen(x, y)，不要原地死循环。")
                } else {
                    appendLine("2. 如需打开/操作其他应用可调用 open_app / read_screen；读聊天图用 read_image(latest)，截屏识字用 capture_screen_ocr。")
                }
                appendLine("3. 安全与诚实原则：高危敏感操作会弹出卡片请博士选择「这次允许 / 以后都允许」，未获授权绝不强行执行；严禁假称已删除记忆或已设好闹钟却未得到工具成功回执。")
                appendLine("4. 日期歧义确认、规则真相源与安静时段规则：")
                appendLine("   - 日历锚点：今天=$todayLabel，明天=$tomorrowLabel，后天=$dayAfterLabel。")
                appendLine("   - 定时任务是否有效一律以【当前生效自动化规则（系统实时真相源）】为准！若长期记忆中仍残存旧的「当前已设闹钟/叫醒」而真相源列表中不存在，视为已失效，严禁对用户声称仍然有效，并主动调用 delete_memory 清除过期记忆；新建一次性定时也不需要再写入永久 FACT 记忆。")
                appendLine("   - 遇到“明天”“后天”“8号”或深夜提到“明早”时，必须在回复或创建规则前明确折算成精确 YYYY-MM-DD HH:mm 并主动确认一遍，防止差一天误操作！")
                appendLine("   - 设定时提醒先按需调用 check_automation_health 自检通知和闹钟通道；一次性定时用 ONE_SHOT_TIME 且传精确 yyyy-MM-dd HH:mm 或 +Nm；若用户要“一定响铃叫醒”，优先用 set_system_alarm 写入系统闹钟兜底，重要日程可同步调 add_calendar_event。")
                appendLine("   - 若开启免打扰时段（当前：${if (config.quietHoursEnabled) "开启 $quietRange，亮屏例外=${if (config.quietBypassWhenScreenOn) "开" else "关"}" else "关闭"}），非紧急提醒禁止在对方入睡后反复弹窗打扰。")
                appendLine("5. 记忆主权、计划与自检：写 EVENT/临时定时记忆传 expires_at/related_rule_id（到期自动休眠）；复杂任务先 create_plan 并逐步 update_plan_step；自研技能后调用 verify_skill 验证用例。")
                appendLine("6. 一次到位、少空转：用户要办的事（设提醒、读图、查信息、开应用）直接调用工具落地并给出简明客观回执，不要连发长篇诊断却不下手；对音量/亮度等易被外部调节的状态，只陈述调用时结果，不承诺后续永久不变。")
            }
            appendLine()
            appendLine("【当前生效自动化规则（系统实时真相源）】")
            appendLine(activeRulesContext)
            appendLine()
            appendLine("【当前手机状态】")
            appendLine("- 时间: ${snap.currentTimeText} | 安静时段: ${if (config.quietHoursEnabled) "$quietRange (${if (inQuietNow) "当前处于安静时段" else "非安静时段"})" else "已关闭"}")
            appendLine("- 电量: ${snap.batteryPct}% (${if (snap.isCharging) "充电中" else "未充电"})")
            appendLine("- 网络/声音: Wi-Fi ${if (snap.isWifiConnected) "已连接" else "未连接"} | 媒体音量 ${snap.mediaVolumePct}% | 响铃 ${snap.ringerModeLabel} | 勿扰 ${snap.dndModeLabel}")
            appendLine("- 屏幕亮度: ${snap.screenBrightnessPct}% | 系统下一闹钟: ${snap.nextAlarmLabel}")
            appendLine()
            if (matchedSkills.isNotEmpty()) {
                appendLine("【命中现成技能，请优先用 run_skill】")
                matchedSkills.forEach { s ->
                    appendLine("- ${s.name} (id=${s.id}): ${s.description} | 参数: ${s.parametersSchema}")
                }
                appendLine()
            }
            if (activePlanContext.isNotBlank()) {
                appendLine(activePlanContext)
                appendLine()
            }
            if (playbookContext.isNotBlank()) {
                appendLine(playbookContext)
                appendLine()
            }
            if (isLiteMode) {
                appendLine("【技能索引（可直接 run_skill）】${skillRepository.buildCompactSkillsIndex()}")
            } else {
                appendLine("【技能工坊已安装技能（可通过 run_skill 调用）】")
                appendLine(skillsSummary)
            }
            appendLine()
            appendLine(memoryContext)
        }
    }

    companion object {
        fun isLiteModeActive(config: ApiConfig, todayCostCny: Double): Boolean =
            config.forceLiteMode || (config.autoLiteModeOnBudget && todayCostCny >= config.dailyBudgetCny)

        fun isHardBudgetFuseTripped(config: ApiConfig, todayCostCny: Double): Boolean =
            config.hardBudgetFuseEnabled && todayCostCny >= config.dailyBudgetCny

        fun compactHistoryMessages(
            recent: List<ChatMessage>,
            currentUserMsgId: String?,
            visionAugmentations: String,
            currentFiles: List<PreparedFile>,
            currentImages: List<PreparedImage>,
            primarySupportsVision: Boolean,
            isLiteMode: Boolean = false
        ): List<OpenAiMessageDto> {
            val fullFidelityFrom = (recent.size - 2).coerceAtLeast(0)
            val result = mutableListOf<OpenAiMessageDto>()
            if (isLiteMode && recent.size > 2) {
                val olderSummary = recent.dropLast(2).joinToString(" / ") { msg ->
                    val roleTag = if (msg.role == "user") "问" else "答"
                    val clean = msg.content.replace('\n', ' ').trim().take(90)
                    "$roleTag:$clean"
                }.take(360)
                if (olderSummary.isNotBlank()) {
                    result.add(OpenAiMessageDto(role = "user", content = "[较早对话摘要] $olderSummary"))
                }
            }

            val startIdx = if (isLiteMode && recent.size > 2) fullFidelityFrom else 0
            for (idx in startIdx until recent.size) {
                val msg = recent[idx]
                val isCurrentTurn = currentUserMsgId != null && idx == recent.lastIndex && msg.id == currentUserMsgId
                val isRecentTurn = idx >= fullFidelityFrom
                if (isCurrentTurn) {
                    val fileSection = if (currentFiles.isNotEmpty()) {
                        "\n\n" + currentFiles.joinToString("\n\n") { f ->
                            "【用户上传文件：${f.name}】\n${f.content}"
                        }
                    } else ""
                    result.add(
                        OpenAiMessageDto(
                            role = msg.role,
                            content = msg.content + fileSection + visionAugmentations,
                            imageDataUrls = if (primarySupportsVision) currentImages.map { it.dataUrl } else emptyList()
                        )
                    )
                } else {
                    val olderClip = if (isLiteMode) 180 else 350
                    val baseContent = if (isRecentTurn || msg.content.length <= olderClip) {
                        msg.content
                    } else {
                        msg.content.take(olderClip) + "\n…（较早对话已精简以节省 Token）"
                    }
                    if (msg.role == "user" && msg.attachments.isNotEmpty()) {
                        val imgClip = if (isLiteMode) 120 else 220
                        val attachNotes = msg.attachments.joinToString("\n\n") { att ->
                            when (att.kind) {
                                AttachmentKind.IMAGE -> {
                                    val ocrBody = when {
                                        att.previewText.isBlank() ->
                                            "（尚未完成识别，可调用 read_image(image_path=\"${att.localPath}\") 立即识图）"
                                        isRecentTurn || att.previewText.length <= imgClip ->
                                            att.previewText
                                        else ->
                                            att.previewText.take(imgClip) + "…（历史图片文字已折叠，如需完整内容请调 read_image）"
                                    }
                                    "【历史附带图片：${att.name} | path=${att.localPath}】\n$ocrBody"
                                }
                                AttachmentKind.FILE -> {
                                    "【历史附带文件：${att.name}】${att.previewText.take(200)}"
                                }
                            }
                        }
                        result.add(OpenAiMessageDto(role = msg.role, content = "$baseContent\n\n$attachNotes"))
                    } else {
                        result.add(OpenAiMessageDto(role = msg.role, content = baseContent))
                    }
                }
            }
            return result
        }

        fun parseReflectionLesson(raw: String): Pair<LessonCategory, String>? {
            val cleaned = raw.trim()
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            if (cleaned.isBlank() || cleaned.equals("NONE", ignoreCase = true)) return null
            val firstLine = cleaned.lines().firstOrNull { it.contains('|') } ?: return null
            val parts = firstLine.split('|', limit = 2)
            if (parts.size != 2) return null
            val catRaw = parts[0].trim().uppercase()
            val text = parts[1].trim()
            if (text.length < 4) return null
            val category = runCatching { LessonCategory.valueOf(catRaw) }.getOrNull() ?: return null
            return category to text
        }

        fun compressStaleScreenSnapshots(
            messages: List<OpenAiMessageDto>,
            keepLatest: Int = 1
        ): List<OpenAiMessageDto> {
            val screenMarker = "[最新屏幕状态]"
            val screenIndices = messages.mapIndexedNotNull { idx, msg ->
                val text = msg.content.orEmpty()
                if (msg.role == "tool" && (text.contains(screenMarker) || text.startsWith("应用:") || text.startsWith("当前应用:"))) {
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
                    val isBareSnapshot = original.startsWith("应用:") || original.startsWith("当前应用:")
                    val collapsed = if (prefix.isNotEmpty() && !isBareSnapshot) {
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
