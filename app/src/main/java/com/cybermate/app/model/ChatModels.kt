package com.cybermate.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@Serializable
data class ChatMessage(
    val id: String,
    val role: String, // "user", "assistant", "tool"
    val content: String = "",
    val toolLogs: List<ToolExecutionLog> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class ToolExecutionLog(
    val toolName: String,
    val arguments: String,
    val result: String
)

@Serializable
data class OpenAiMessageDto(
    val role: String,
    val content: String? = null,
    @SerialName("tool_calls") val toolCalls: List<OpenAiToolCallDto>? = null,
    @SerialName("tool_call_id") val toolCallId: String? = null,
    val name: String? = null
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
    val temperature: Double = 0.7
)

@Serializable
data class OpenAiChatResponse(
    val id: String? = null,
    val choices: List<OpenAiChoiceDto> = emptyList(),
    val error: OpenAiErrorDto? = null
)

@Serializable
data class OpenAiChoiceDto(
    val index: Int = 0,
    val message: OpenAiMessageDto? = null,
    @SerialName("finish_reason") val finishReason: String? = null
)

@Serializable
data class OpenAiErrorDto(
    val message: String? = null,
    val type: String? = null,
    val code: JsonElement? = null
)
