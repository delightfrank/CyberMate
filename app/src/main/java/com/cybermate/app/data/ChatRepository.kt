package com.cybermate.app.data

import android.content.Context
import com.cybermate.app.model.AttachmentKind
import com.cybermate.app.model.ChatAttachment
import com.cybermate.app.model.ChatMessage
import com.cybermate.app.model.ChatSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class ChatRepository(
    private val sessionsFile: File,
    private val legacyChatFile: File? = null
) {
    constructor(context: Context) : this(
        sessionsFile = File(context.filesDir, "chat_sessions.json"),
        legacyChatFile = File(context.filesDir, "chat_history.json")
    )

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    private val initialSessions: List<ChatSession> = loadInitialSessions()
    private val initialActive: ChatSession = initialSessions.first()

    private val _sessions = MutableStateFlow(initialSessions)
    val sessions: StateFlow<List<ChatSession>> = _sessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow(initialActive.id)
    val activeSessionId: StateFlow<String> = _activeSessionId.asStateFlow()

    private val _messages = MutableStateFlow(initialActive.messages)
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private fun loadInitialSessions(): List<ChatSession> {
        if (sessionsFile.exists()) {
            val loaded = runCatching {
                json.decodeFromString<List<ChatSession>>(sessionsFile.readText())
            }.getOrDefault(emptyList())
            if (loaded.isNotEmpty()) {
                return loaded.sortedByDescending { it.updatedAt }.take(MAX_SESSIONS)
            }
        }

        val legacyMsgs = legacyChatFile?.takeIf { it.exists() }?.let { legacy ->
            runCatching {
                json.decodeFromString<List<ChatMessage>>(legacy.readText())
            }.getOrDefault(emptyList())
        } ?: emptyList()

        val seedSession = if (legacyMsgs.isNotEmpty()) {
            val firstUser = legacyMsgs.firstOrNull { it.role == "user" }?.content.orEmpty()
            ChatSession(
                id = "sess_${UUID.randomUUID().toString().take(8)}",
                title = makeSessionTitle(firstUser),
                messages = legacyMsgs.takeLast(MAX_MESSAGES_PER_SESSION),
                updatedAt = legacyMsgs.lastOrNull()?.timestamp ?: System.currentTimeMillis()
            )
        } else {
            createEmptySession()
        }

        val list = listOf(seedSession)
        persistSessionsToFile(list)
        return list
    }

    private fun persistSessionsToFile(list: List<ChatSession>) {
        runCatching {
            sessionsFile.parentFile?.mkdirs()
            sessionsFile.writeText(json.encodeToString(list.take(MAX_SESSIONS)))
        }
    }

    private fun commitState(list: List<ChatSession>, activeId: String) {
        val normalized = list.sortedByDescending { it.updatedAt }.take(MAX_SESSIONS)
        val active = normalized.firstOrNull { it.id == activeId } ?: normalized.first()
        _sessions.value = normalized
        _activeSessionId.value = active.id
        _messages.value = active.messages
        persistSessionsToFile(normalized)
    }

    @Synchronized
    fun newSession(): ChatSession {
        val current = _sessions.value
        val active = current.firstOrNull { it.id == _activeSessionId.value }
        if (active != null && active.messages.isEmpty()) {
            return active
        }
        val fresh = createEmptySession()
        val updated = listOf(fresh) + current
        commitState(updated, fresh.id)
        return fresh
    }

    @Synchronized
    fun selectSession(sessionId: String) {
        val target = _sessions.value.firstOrNull { it.id == sessionId } ?: return
        _activeSessionId.value = target.id
        _messages.value = target.messages
    }

    @Synchronized
    fun deleteSession(sessionId: String) {
        val remaining = _sessions.value.filterNot { it.id == sessionId }
        if (remaining.isEmpty()) {
            val fresh = createEmptySession()
            commitState(listOf(fresh), fresh.id)
            return
        }
        val nextActiveId = if (_activeSessionId.value == sessionId) {
            remaining.first().id
        } else {
            _activeSessionId.value
        }
        commitState(remaining, nextActiveId)
    }

    @Synchronized
    fun append(message: ChatMessage) {
        val currentList = _sessions.value.toMutableList()
        val activeId = _activeSessionId.value
        val idx = currentList.indexOfFirst { it.id == activeId }
        val target = if (idx >= 0) currentList[idx] else createEmptySession().also { currentList.add(0, it) }

        val updatedMsgs = (target.messages + message).takeLast(MAX_MESSAGES_PER_SESSION)
        val nextTitle = if (target.title == DEFAULT_TITLE && message.role == "user") {
            makeSessionTitle(message.content)
        } else {
            target.title
        }
        val updatedSession = target.copy(
            title = nextTitle,
            messages = updatedMsgs,
            updatedAt = message.timestamp
        )
        if (idx >= 0) currentList[idx] = updatedSession else currentList[0] = updatedSession
        commitState(currentList, updatedSession.id)
    }

    @Synchronized
    fun updateMessageAttachments(messageId: String, attachments: List<ChatAttachment>) {
        val currentList = _sessions.value.toMutableList()
        val activeId = _activeSessionId.value
        val sIdx = currentList.indexOfFirst { it.id == activeId }
        if (sIdx < 0) return
        val session = currentList[sIdx]
        val mIdx = session.messages.indexOfFirst { it.id == messageId }
        if (mIdx < 0) return
        val updatedMsgs = session.messages.toMutableList()
        updatedMsgs[mIdx] = updatedMsgs[mIdx].copy(attachments = attachments)
        currentList[sIdx] = session.copy(messages = updatedMsgs)
        commitState(currentList, session.id)
    }

    fun findRecentImageAttachments(limit: Int = 6): List<ChatAttachment> {
        return _messages.value
            .asReversed()
            .flatMap { it.attachments.asReversed() }
            .filter { it.kind == AttachmentKind.IMAGE && it.localPath.isNotBlank() }
            .take(limit.coerceIn(1, 20))
    }

    @Synchronized
    fun removeLastAssistantAndGetLastUserPrompt(): String? {
        val currentList = _sessions.value.toMutableList()
        val activeId = _activeSessionId.value
        val idx = currentList.indexOfFirst { it.id == activeId }
        if (idx < 0) return null
        val target = currentList[idx]
        val msgs = target.messages.toMutableList()
        while (msgs.isNotEmpty() && msgs.last().role == "assistant") {
            msgs.removeAt(msgs.lastIndex)
        }
        val lastUser = msgs.lastOrNull { it.role == "user" }?.content ?: return null
        currentList[idx] = target.copy(messages = msgs, updatedAt = System.currentTimeMillis())
        commitState(currentList, target.id)
        return lastUser
    }

    @Synchronized
    fun clear() {
        val active = _sessions.value.firstOrNull { it.id == _activeSessionId.value }
        if (active != null && active.messages.isNotEmpty()) {
            newSession()
        } else {
            val fresh = createEmptySession()
            commitState(listOf(fresh), fresh.id)
        }
    }

    @Synchronized
    fun clearAllSessions() {
        val fresh = createEmptySession()
        commitState(listOf(fresh), fresh.id)
        if (legacyChatFile?.exists() == true) {
            legacyChatFile.delete()
        }
    }

    companion object {
        private const val DEFAULT_TITLE = "新对话"
        private const val MAX_MESSAGES_PER_SESSION = 80
        private const val MAX_SESSIONS = 30

        private fun createEmptySession(): ChatSession = ChatSession(
            id = "sess_${UUID.randomUUID().toString().take(8)}",
            title = DEFAULT_TITLE,
            messages = emptyList(),
            updatedAt = System.currentTimeMillis()
        )

        private fun makeSessionTitle(raw: String): String {
            val clean = raw.replace('\n', ' ').trim()
            if (clean.isBlank()) return DEFAULT_TITLE
            return if (clean.length <= 18) clean else clean.take(18) + "…"
        }
    }
}
