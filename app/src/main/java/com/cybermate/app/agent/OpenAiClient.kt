package com.cybermate.app.agent

import com.cybermate.app.model.ApiConfig
import com.cybermate.app.model.OpenAiChatRequest
import com.cybermate.app.model.OpenAiChatResponse
import com.cybermate.app.model.OpenAiFunctionCallDto
import com.cybermate.app.model.OpenAiMessageDto
import com.cybermate.app.model.OpenAiStreamChunkDto
import com.cybermate.app.model.OpenAiToolCallDto
import com.cybermate.app.model.OpenAiToolDefDto
import com.cybermate.app.model.OpenAiUsageDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class OpenAiClient {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun chatCompletion(
        config: ApiConfig,
        messages: List<OpenAiMessageDto>,
        tools: List<OpenAiToolDefDto>? = null,
        maxTokens: Int? = null
    ): Result<OpenAiMessageDto> = withContext(Dispatchers.IO) {
        validateConfig(config)?.let { return@withContext Result.failure(IllegalStateException(it)) }

        val request = buildRequest(config, messages, tools, stream = false, maxTokens = maxTokens)
        executeWithRetry {
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throwTransientOrTerminal(response.code, raw)
                }
                val parsed = json.decodeFromString<OpenAiChatResponse>(raw)
                val msg = parsed.choices.firstOrNull()?.message
                    ?: throw IllegalStateException("API 返回空结果: ${raw.take(200)}")
                msg.copy(usage = parsed.usage)
            }
        }
    }

    suspend fun chatCompletionStream(
        config: ApiConfig,
        messages: List<OpenAiMessageDto>,
        tools: List<OpenAiToolDefDto>? = null,
        maxTokens: Int? = null,
        onContentDelta: (String) -> Unit = {},
        onReasoningDelta: (String) -> Unit = {}
    ): Result<OpenAiMessageDto> = withContext(Dispatchers.IO) {
        validateConfig(config)?.let { return@withContext Result.failure(IllegalStateException(it)) }

        val request = buildRequest(config, messages, tools, stream = true, maxTokens = maxTokens)
        executeWithRetry {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errRaw = response.body?.string().orEmpty()
                    throwTransientOrTerminal(response.code, errRaw)
                }
                val body = response.body ?: throw IllegalStateException("API 返回空响应体")
                val contentType = response.header("Content-Type").orEmpty()

                if (!contentType.contains("text/event-stream", ignoreCase = true)) {
                    val raw = body.string()
                    val parsed = json.decodeFromString<OpenAiChatResponse>(raw)
                    val msg = parsed.choices.firstOrNull()?.message
                        ?: throw IllegalStateException("API 返回空结果: ${raw.take(200)}")
                    msg.reasoningContent?.takeIf { it.isNotEmpty() }?.let(onReasoningDelta)
                    msg.content?.takeIf { it.isNotEmpty() }?.let(onContentDelta)
                    return@use msg.copy(usage = parsed.usage)
                }

                val accumulator = SseStreamAccumulator()
                body.charStream().buffered().use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        val trimmed = line.trim()
                        if (trimmed.isEmpty() || !trimmed.startsWith("data:")) continue
                        val payload = trimmed.removePrefix("data:").trim()
                        if (payload == "[DONE]") break

                        val chunk = runCatching {
                            json.decodeFromString<OpenAiStreamChunkDto>(payload)
                        }.getOrNull() ?: continue

                        chunk.error?.message?.let { errMsg ->
                            throw IllegalStateException("API 流式返回错误: $errMsg")
                        }
                        val (contentPart, reasoningPart) = accumulator.ingest(chunk)
                        if (reasoningPart.isNotEmpty()) onReasoningDelta(reasoningPart)
                        if (contentPart.isNotEmpty()) onContentDelta(contentPart)
                    }
                }
                accumulator.buildMessage()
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

    suspend fun transcribeAudio(config: ApiConfig, audioFile: File): Result<String> = withContext(Dispatchers.IO) {
        validateConfig(config)?.let { return@withContext Result.failure(IllegalStateException(it)) }
        if (!audioFile.exists() || audioFile.length() <= 0L) {
            return@withContext Result.failure(IllegalStateException("录音文件为空"))
        }
        val endpoint = config.baseUrl.trimEnd('/') + "/audio/transcriptions"
        val model = resolveSttModelName(config)
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model", model)
            .addFormDataPart("file", audioFile.name, audioFile.asRequestBody("audio/mp4".toMediaType()))
            .build()
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            .post(body)
            .build()
        runCatching {
            client.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("语音转文字失败 (${resp.code}): ${raw.take(180)}")
                }
                parseTranscriptionResponse(raw)
            }
        }
    }

    private fun validateConfig(config: ApiConfig): String? {
        if (config.apiKey.isBlank()) return "请先在「设置」中填写 API Key"
        if (config.baseUrl.isBlank()) return "请先在「设置」中填写 Base URL"
        return null
    }

    private fun buildRequest(
        config: ApiConfig,
        messages: List<OpenAiMessageDto>,
        tools: List<OpenAiToolDefDto>?,
        stream: Boolean,
        maxTokens: Int? = null
    ): Request {
        val endpoint = config.baseUrl.trimEnd('/') + "/chat/completions"
        val payload = OpenAiChatRequest(
            model = config.modelName.ifBlank { "deepseek-chat" },
            messages = messages,
            tools = tools?.takeIf { it.isNotEmpty() },
            temperature = 0.25,
            stream = stream,
            maxTokens = maxTokens
        )
        val bodyStr = serializeRequestJson(payload, json)
        return Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .post(bodyStr.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
    }

    private fun throwTransientOrTerminal(code: Int, raw: String): Nothing {
        val parsedErr = runCatching {
            json.decodeFromString<OpenAiChatResponse>(raw).error?.message
        }.getOrNull()
        val msg = "API 请求失败 ($code): ${parsedErr ?: raw.take(200)}"
        if (code == 429 || code in 502..504) {
            throw TransientHttpException(code, msg)
        }
        throw IllegalStateException(msg)
    }

    private suspend fun <T> executeWithRetry(block: () -> T): Result<T> {
        val delaysMs = longArrayOf(700L, 1500L)
        var lastError: Throwable? = null
        for (attempt in 0..delaysMs.size) {
            try {
                return Result.success(block())
            } catch (e: IOException) {
                lastError = e
                if (attempt < delaysMs.size) delay(delaysMs[attempt])
            } catch (e: TransientHttpException) {
                lastError = e
                if (attempt < delaysMs.size) delay(delaysMs[attempt])
            } catch (e: Throwable) {
                return Result.failure(e)
            }
        }
        return Result.failure(lastError ?: IllegalStateException("请求重试失败"))
    }

    private class TransientHttpException(val code: Int, message: String) : RuntimeException(message)

    class SseStreamAccumulator {
        private var role: String = "assistant"
        private val contentBuf = StringBuilder()
        private val reasoningBuf = StringBuilder()
        private val toolBuilders = linkedMapOf<Int, ToolCallBuilder>()
        private var usageDto: OpenAiUsageDto? = null

        private class ToolCallBuilder(
            var id: String = "",
            var type: String = "function",
            val name: StringBuilder = StringBuilder(),
            val args: StringBuilder = StringBuilder()
        )

        fun ingest(chunk: OpenAiStreamChunkDto): Pair<String, String> {
            chunk.usage?.let { usageDto = it }
            val delta = chunk.choices.firstOrNull()?.delta ?: return "" to ""
            delta.role?.takeIf { it.isNotBlank() }?.let { role = it }

            val contentPart = delta.content.orEmpty()
            if (contentPart.isNotEmpty()) contentBuf.append(contentPart)

            val reasoningPart = delta.reasoningContent.orEmpty()
            if (reasoningPart.isNotEmpty()) reasoningBuf.append(reasoningPart)

            delta.toolCalls.orEmpty().forEach { tc ->
                val builder = toolBuilders.getOrPut(tc.index) { ToolCallBuilder() }
                tc.id?.takeIf { it.isNotEmpty() }?.let { builder.id = it }
                tc.type?.takeIf { it.isNotEmpty() }?.let { builder.type = it }
                tc.function?.name?.let { builder.name.append(it) }
                tc.function?.arguments?.let { builder.args.append(it) }
            }
            return contentPart to reasoningPart
        }

        fun buildMessage(): OpenAiMessageDto {
            val mergedTools = if (toolBuilders.isEmpty()) {
                null
            } else {
                toolBuilders.entries
                    .sortedBy { it.key }
                    .map { (idx, b) ->
                        OpenAiToolCallDto(
                            id = b.id.ifBlank { "call_$idx" },
                            type = b.type.ifBlank { "function" },
                            function = OpenAiFunctionCallDto(
                                name = b.name.toString(),
                                arguments = b.args.toString()
                            )
                        )
                    }
            }
            return OpenAiMessageDto(
                role = role,
                content = contentBuf.toString().ifEmpty { null },
                reasoningContent = reasoningBuf.toString().ifEmpty { null },
                toolCalls = mergedTools,
                usage = usageDto
            )
        }
    }

    companion object {
        private val defaultJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            explicitNulls = false
        }

        fun resolveSttModelName(config: ApiConfig): String {
            val custom = config.sttModelName.trim()
            if (custom.isNotEmpty()) return custom
            return if (config.baseUrl.contains("siliconflow", ignoreCase = true)) {
                "FunAudioLLM/SenseVoiceSmall"
            } else {
                "whisper-1"
            }
        }

        fun parseTranscriptionResponse(rawJson: String): String {
            val obj = runCatching {
                defaultJson.decodeFromString<JsonObject>(rawJson)
            }.getOrNull() ?: return rawJson.trim()
            return obj["text"]?.jsonPrimitive?.content?.trim().orEmpty()
        }

        fun serializeRequestJson(payload: OpenAiChatRequest, json: Json = defaultJson): String {
            val hasImages = payload.messages.any { it.imageDataUrls.isNotEmpty() }
            if (!hasImages) return json.encodeToString(payload)

            val root = buildJsonObject {
                put("model", payload.model)
                put("temperature", payload.temperature)
                put("stream", payload.stream)
                payload.maxTokens?.let { put("max_tokens", it) }
                payload.tools?.takeIf { it.isNotEmpty() }?.let { tools ->
                    put("tools", json.encodeToJsonElement(tools))
                }
                put("messages", buildJsonArray {
                    payload.messages.forEach { msg ->
                        if (msg.imageDataUrls.isEmpty()) {
                            add(json.encodeToJsonElement(msg))
                        } else {
                            add(buildJsonObject {
                                put("role", msg.role)
                                put("content", buildJsonArray {
                                    add(buildJsonObject {
                                        put("type", "text")
                                        put("text", msg.content.orEmpty().ifBlank { "请分析我发送的图片内容。" })
                                    })
                                    msg.imageDataUrls.forEach { url ->
                                        add(buildJsonObject {
                                            put("type", "image_url")
                                            putJsonObject("image_url") {
                                                put("url", url)
                                            }
                                        })
                                    }
                                })
                            })
                        }
                    }
                })
            }
            return json.encodeToString(JsonObject.serializer(), root)
        }
    }
}
