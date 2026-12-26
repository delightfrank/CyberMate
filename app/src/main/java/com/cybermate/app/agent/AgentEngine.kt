package com.cybermate.app.agent

import com.cybermate.app.data.ChatRepository
import com.cybermate.app.data.DeviceStatusHelper
import com.cybermate.app.data.MemoryRepository
import com.cybermate.app.data.PetRepository
import com.cybermate.app.data.SettingsRepository
import com.cybermate.app.model.ApiConfig
import com.cybermate.app.model.ChatMessage
import com.cybermate.app.model.OpenAiMessageDto
import com.cybermate.app.model.ToolExecutionLog
import com.cybermate.app.widget.CyberMateWidgetProvider
import android.content.Context
import java.util.UUID

class AgentEngine(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val memoryRepository: MemoryRepository,
    private val petRepository: PetRepository,
    private val chatRepository: ChatRepository,
    private val deviceHelper: DeviceStatusHelper,
    private val openAiClient: OpenAiClient,
    private val toolRegistry: ToolRegistry
) {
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
        CyberMateWidgetProvider.refreshAll(context)

        try {
            repeat(6) {
                val res = openAiClient.chatCompletion(config, workingMessages, tools)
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
                    petRepository.setWorking("正在执行: ${call.function.name}...")
                    val resultText = toolRegistry.execute(call.function.name, call.function.arguments)
                    executedLogs.add(
                        ToolExecutionLog(
                            toolName = call.function.name,
                            arguments = call.function.arguments,
                            result = resultText
                        )
                    )
                    workingMessages.add(
                        OpenAiMessageDto(
                            role = "tool",
                            toolCallId = call.id,
                            name = call.function.name,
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
                    content = "已完成多步工具调用。",
                    toolLogs = executedLogs
                )
            )
        } catch (e: Exception) {
            val snap = deviceHelper.getSnapshot()
            petRepository.refreshFromDevice(snap.batteryPct, snap.isCharging)
            CyberMateWidgetProvider.refreshAll(context)
            return Result.failure(e)
        }
    }

    private fun buildSystemPrompt(config: ApiConfig, isAutonomous: Boolean): String {
        val snap = deviceHelper.getSnapshot()
        val memoryContext = memoryRepository.buildContextBlock()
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
            appendLine("当发现用户新的长期偏好、作息、重要事实时，请主动调用 save_memory 或 update_user_profile 更新画像。")
            appendLine("当用户用自然语言要求“每天几点/每隔几小时/低电量/充电时做什么”，请调用 create_automation_rule 创建规则。")
            appendLine()
            appendLine("【当前手机状态】")
            appendLine("- 时间: ${snap.currentTimeText}")
            appendLine("- 电量: ${snap.batteryPct}% (${if (snap.isCharging) "充电中" else "未充电"})")
            appendLine("- Wi-Fi: ${if (snap.isWifiConnected) "已连接" else "未连接"} | 媒体音量: ${snap.mediaVolumePct}%")
            appendLine()
            appendLine(memoryContext)
        }
    }
}
