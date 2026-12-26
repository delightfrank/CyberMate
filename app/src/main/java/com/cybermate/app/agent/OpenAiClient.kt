package com.cybermate.app.agent

import com.cybermate.app.model.ApiConfig
import com.cybermate.app.model.OpenAiChatRequest
import com.cybermate.app.model.OpenAiChatResponse
import com.cybermate.app.model.OpenAiMessageDto
import com.cybermate.app.model.OpenAiToolDefDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class OpenAiClient {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun chatCompletion(
        config: ApiConfig,
        messages: List<OpenAiMessageDto>,
        tools: List<OpenAiToolDefDto>? = null
    ): Result<OpenAiMessageDto> = withContext(Dispatchers.IO) {
        if (config.apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("请先在「设置」中填写 API Key"))
        }
        if (config.baseUrl.isBlank()) {
            return@withContext Result.failure(IllegalStateException("请先在「设置」中填写 Base URL"))
        }

        val endpoint = config.baseUrl.trimEnd('/') + "/chat/completions"
        val payload = OpenAiChatRequest(
            model = config.modelName.ifBlank { "deepseek-chat" },
            messages = messages,
            tools = tools?.takeIf { it.isNotEmpty() },
            temperature = 0.25
        )
        val bodyStr = json.encodeToString(payload)
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .post(bodyStr.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val parsedErr = runCatching {
                        json.decodeFromString<OpenAiChatResponse>(raw).error?.message
                    }.getOrNull()
                    throw IllegalStateException(
                        "API 请求失败 (${response.code}): ${parsedErr ?: raw.take(200)}"
                    )
                }
                val parsed = json.decodeFromString<OpenAiChatResponse>(raw)
                parsed.choices.firstOrNull()?.message
                    ?: throw IllegalStateException("API 返回空结果: ${raw.take(200)}")
            }
        }
    }

    suspend fun testConnection(config: ApiConfig): Result<String> {
        val result = chatCompletion(
            config = config,
            messages = listOf(OpenAiMessageDto(role = "user", content = "请回复：连接成功")),
            tools = null
        )
        return result.map { it.content ?: "连接成功" }
    }
}
