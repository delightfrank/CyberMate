package com.cybermate.app.data

import android.content.Context
import com.cybermate.app.model.ChatMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class ChatRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false; encodeDefaults = true }
    private val chatFile: File get() = File(context.filesDir, "chat_history.json")

    private val _messages = MutableStateFlow(loadMessages())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private fun loadMessages(): List<ChatMessage> {
        if (!chatFile.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<ChatMessage>>(chatFile.readText()) }.getOrDefault(emptyList())
    }

    private fun persist(list: List<ChatMessage>) {
        runCatching { chatFile.writeText(json.encodeToString(list.takeLast(80))) }
    }

    fun append(message: ChatMessage) {
        val updated = _messages.value + message
        _messages.value = updated
        persist(updated)
    }

    fun clear() {
        _messages.value = emptyList()
        if (chatFile.exists()) chatFile.delete()
    }
}
