package com.cybermate.app.data

import android.content.Context
import com.cybermate.app.model.CapturedNotification
import com.cybermate.app.model.NotificationTag
import com.cybermate.app.notification.NotificationClassifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class NotificationRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false; encodeDefaults = true }
    private val file: File get() = File(context.filesDir, "notifications.json")

    private val _notifications = MutableStateFlow(load())
    val notifications: StateFlow<List<CapturedNotification>> = _notifications.asStateFlow()

    private fun load(): List<CapturedNotification> {
        if (!file.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<CapturedNotification>>(file.readText()) }
            .getOrDefault(emptyList())
    }

    private fun persist(list: List<CapturedNotification>) {
        runCatching { file.writeText(json.encodeToString(list)) }
    }

    fun record(
        packageName: String,
        appLabel: String,
        title: String,
        text: String
    ): CapturedNotification? {
        val cleanTitle = title.trim()
        val cleanText = text.trim()
        if (cleanTitle.isEmpty() && cleanText.isEmpty()) return null

        val latest = _notifications.value.firstOrNull()
        if (latest != null &&
            latest.packageName == packageName &&
            latest.title == cleanTitle &&
            latest.text == cleanText &&
            (System.currentTimeMillis() - latest.timestamp) < 5000L
        ) {
            return null
        }

        val (tag, extracted) = NotificationClassifier.classify(cleanTitle, cleanText)
        val item = CapturedNotification(
            id = UUID.randomUUID().toString(),
            packageName = packageName,
            appLabel = appLabel.ifBlank { packageName },
            title = cleanTitle,
            text = cleanText,
            tag = tag,
            extractedCode = extracted
        )
        val updated = (listOf(item) + _notifications.value).take(60)
        _notifications.value = updated
        persist(updated)
        return item
    }

    fun query(limit: Int = 15, keyword: String = ""): List<CapturedNotification> {
        val q = keyword.trim()
        val filtered = if (q.isEmpty()) {
            _notifications.value
        } else {
            _notifications.value.filter {
                it.appLabel.contains(q, ignoreCase = true) ||
                    it.title.contains(q, ignoreCase = true) ||
                    it.text.contains(q, ignoreCase = true) ||
                    it.tag.label.contains(q, ignoreCase = true)
            }
        }
        return filtered.take(limit.coerceIn(1, 50))
    }

    fun recentPickupCodes(hours: Int = 48, nowMillis: Long = System.currentTimeMillis()): List<CapturedNotification> =
        filterRecentPickupCodes(_notifications.value, hours, nowMillis)

    fun clear() {
        _notifications.value = emptyList()
        if (file.exists()) file.delete()
    }

    companion object {
        fun filterRecentPickupCodes(
            list: List<CapturedNotification>,
            hours: Int = 48,
            nowMillis: Long = System.currentTimeMillis()
        ): List<CapturedNotification> {
            val cutoff = nowMillis - hours.coerceIn(1, 168) * 3_600_000L
            return list.filter { it.tag == NotificationTag.PICKUP_CODE && it.timestamp >= cutoff }
        }
    }
}
