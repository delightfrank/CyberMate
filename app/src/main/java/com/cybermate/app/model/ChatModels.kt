package com.cybermate.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@Serializable
enum class AttachmentKind(val label: String) {
    IMAGE("图片"),
    FILE("文件")
}

@Serializable
data class ChatAttachment(
    val kind: AttachmentKind,
    val name: String,
    val previewText: String = "",
    val localPath: String = ""
)

@Serializable
data class ChatMessage(
    val id: String,
    val role: String, // "user", "assistant", "tool"
    val content: String = "",
    val reasoning: String? = null,
    val attachments: List<ChatAttachment> = emptyList(),
    val toolLogs: List<ToolExecutionLog> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class ChatSession(
    val id: String,
    val title: String = "新对话",
    val messages: List<ChatMessage> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class ToolExecutionLog(
    val toolName: String,
    val arguments: String,
    val result: String,
    val timestamp: Long = System.currentTimeMillis(),
    val durationMs: Long = 0L,
    val success: Boolean = true
)

@Serializable
data class OpenAiUsageDto(
    @SerialName("prompt_tokens") val promptTokens: Int = 0,
    @SerialName("completion_tokens") val completionTokens: Int = 0,
    @SerialName("total_tokens") val totalTokens: Int = 0
)

@Serializable
data class OpenAiMessageDto(
    val role: String,
    val content: String? = null,
    @SerialName("reasoning_content") val reasoningContent: String? = null,
    @SerialName("tool_calls") val toolCalls: List<OpenAiToolCallDto>? = null,
    @SerialName("tool_call_id") val toolCallId: String? = null,
    val name: String? = null,
    @Transient val imageDataUrls: List<String> = emptyList(),
    @Transient val usage: OpenAiUsageDto? = null
)

@Serializable
data class OpenAiToolCallDto(
    val id: String,
    val type: String = "function",
    val function: OpenAiFunctionCallDto
)

@Serializable
data class OpenAiFunctionCallDto(
    val name: String,
    val arguments: String
)

@Serializable
data class OpenAiToolDefDto(
    val type: String = "function",
    val function: OpenAiFunctionDefDto
)

@Serializable
data class OpenAiFunctionDefDto(
    val name: String,
    val description: String,
    val parameters: JsonObject
)

@Serializable
data class OpenAiChatRequest(
    val model: String,
    val messages: List<OpenAiMessageDto>,
    val tools: List<OpenAiToolDefDto>? = null,
    val temperature: Double = 0.7,
    val stream: Boolean = false,
    @SerialName("max_tokens") val maxTokens: Int? = null
)

@Serializable
data class OpenAiChatResponse(
    val id: String? = null,
    val choices: List<OpenAiChoiceDto> = emptyList(),
    val usage: OpenAiUsageDto? = null,
    val error: OpenAiErrorDto? = null
)

@Serializable
data class OpenAiChoiceDto(
    val index: Int = 0,
    val message: OpenAiMessageDto? = null,
    @SerialName("finish_reason") val finishReason: String? = null
)

@Serializable
data class OpenAiStreamChunkDto(
    val choices: List<OpenAiStreamChoiceDto> = emptyList(),
    val usage: OpenAiUsageDto? = null,
    val error: OpenAiErrorDto? = null
)

@Serializable
data class OpenAiStreamChoiceDto(
    val index: Int = 0,
    val delta: OpenAiDeltaDto? = null,
    @SerialName("finish_reason") val finishReason: String? = null
)

@Serializable
data class OpenAiDeltaDto(
    val role: String? = null,
    val content: String? = null,
    @SerialName("reasoning_content") val reasoningContent: String? = null,
    @SerialName("tool_calls") val toolCalls: List<OpenAiToolCallDeltaDto>? = null
)

@Serializable
data class OpenAiToolCallDeltaDto(
    val index: Int = 0,
    val id: String? = null,
    val type: String? = null,
    val function: OpenAiFunctionDeltaDto? = null
)

@Serializable
data class OpenAiFunctionDeltaDto(
    val name: String? = null,
    val arguments: String? = null
)

@Serializable
data class OpenAiErrorDto(
    val message: String? = null,
    val type: String? = null,
    val code: JsonElement? = null
)
