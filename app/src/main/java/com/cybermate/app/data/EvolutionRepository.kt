package com.cybermate.app.data

import android.content.Context
import com.cybermate.app.model.EvolutionLesson
import com.cybermate.app.model.LessonCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class EvolutionRepository(private val file: File) {
    constructor(context: Context) : this(File(context.filesDir, "playbook.json"))

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val _lessons = MutableStateFlow<List<EvolutionLesson>>(loadInitial())
    val lessons: StateFlow<List<EvolutionLesson>> = _lessons.asStateFlow()

    private fun loadInitial(): List<EvolutionLesson> {
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<EvolutionLesson>>(file.readText())
        }.getOrElse { emptyList() }
    }

    private fun persistToFile(list: List<EvolutionLesson>) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(list))
        }
    }

    @Synchronized
    private fun saveList(list: List<EvolutionLesson>) {
        _lessons.value = list
        persistToFile(list)
    }

    @Synchronized
    fun addLesson(
        category: LessonCategory,
        content: String,
        source: String = "agent"
    ): EvolutionLesson {
        val clean = content.trim()
        val current = _lessons.value.toMutableList()
        val existingIdx = current.indexOfFirst {
            it.category == category && it.content.equals(clean, ignoreCase = true)
        }
        val saved = if (existingIdx >= 0) {
            val prev = current[existingIdx]
            prev.copy(
                hitCount = prev.hitCount + 1,
                source = source,
                createdAt = System.currentTimeMillis()
            ).also { current[existingIdx] = it }
        } else {
            EvolutionLesson(
                id = "les_${UUID.randomUUID().toString().take(8)}",
                category = category,
                content = clean,
                source = source,
                hitCount = 1,
                createdAt = System.currentTimeMillis()
            ).also { current.add(0, it) }
        }
        val capped = current
            .sortedWith(compareByDescending<EvolutionLesson> { it.hitCount }.thenByDescending { it.createdAt })
            .take(40)
        saveList(capped)
        return saved
    }

    @Synchronized
    fun deleteLesson(id: String): Boolean {
        val current = _lessons.value
        val updated = current.filterNot { it.id == id }
        if (updated.size == current.size) return false
        saveList(updated)
        return true
    }

    @Synchronized
    fun clearAll() {
        saveList(emptyList())
    }

    fun buildPlaybookContext(maxItems: Int = 12): String =
        formatPlaybookBlock(_lessons.value, maxItems)

    companion object {
        fun formatPlaybookBlock(lessons: List<EvolutionLesson>, maxItems: Int = 12): String {
            if (lessons.isEmpty()) return ""
            val selected = lessons
                .sortedWith(compareByDescending<EvolutionLesson> { it.hitCount }.thenByDescending { it.createdAt })
                .take(maxItems)
            return buildString {
                append("## 自我进化经验库（优先遵守）\n")
                selected.forEach { lesson ->
                    val hitTag = if (lesson.hitCount > 1) "（已验证${lesson.hitCount}次）" else ""
                    append("- [${lesson.category.label}]${hitTag} ${lesson.content}\n")
                }
            }.trimEnd()
        }
    }
}
