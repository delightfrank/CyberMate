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

    @Synchronized
    fun restoreLessons(list: List<EvolutionLesson>) {
        saveList(list.take(40))
    }

    fun buildPlaybookContext(maxItems: Int = 12): String =
        formatPlaybookBlock(_lessons.value, maxItems)

    fun buildRelevantPlaybookContext(queryText: String, maxItems: Int = 4): String {
        val selected = selectRelevantLessons(_lessons.value, queryText, maxItems)
        if (selected.isEmpty()) return ""
        return buildString {
            append("## 相关进化经验（按问题筛选，省 Token 优先遵守）\n")
            selected.forEach { lesson ->
                val hitTag = if (lesson.hitCount > 1) "（${lesson.hitCount}次）" else ""
                append("- [${lesson.category.label}]${hitTag} ${lesson.content}\n")
            }
        }.trimEnd()
    }

    companion object {
        fun selectRelevantLessons(
            lessons: List<EvolutionLesson>,
            queryText: String,
            maxItems: Int = 4
        ): List<EvolutionLesson> {
            if (lessons.isEmpty() || maxItems <= 0) return emptyList()
            val cleanQuery = queryText.trim().lowercase()
            if (cleanQuery.isEmpty() || lessons.size <= maxItems) {
                return lessons
                    .sortedWith(compareByDescending<EvolutionLesson> { it.hitCount }.thenByDescending { it.createdAt })
                    .take(maxItems)
            }

            val queryTokens = extractSearchTokens(cleanQuery)
            val topStylePref = lessons
                .filter { it.category == LessonCategory.STYLE_PREF }
                .maxWithOrNull(compareBy<EvolutionLesson> { scoreLesson(it, queryTokens) }.thenBy { it.hitCount }.thenBy { it.createdAt })

            val rankedAll = lessons
                .sortedWith(
                    compareByDescending<EvolutionLesson> { scoreLesson(it, queryTokens) }
                        .thenByDescending { it.hitCount }
                        .thenByDescending { it.createdAt }
                )

            val result = mutableListOf<EvolutionLesson>()
            if (topStylePref != null) {
                result.add(topStylePref)
            }
            for (item in rankedAll) {
                if (result.size >= maxItems) break
                if (result.none { it.id == item.id }) {
                    result.add(item)
                }
            }
            return result
        }

        private fun extractSearchTokens(text: String): Set<String> {
            val tokens = HashSet<String>()
            Regex("[a-z0-9_\\-]{2,}").findAll(text).forEach { tokens.add(it.value) }
            val cjkRuns = Regex("[\\u4e00-\\u9fa5]+").findAll(text)
            cjkRuns.forEach { m ->
                val seg = m.value
                for (i in 0 until seg.length - 1) {
                    tokens.add(seg.substring(i, i + 2))
                }
            }
            return tokens
        }

        private fun scoreLesson(lesson: EvolutionLesson, queryTokens: Set<String>): Int {
            if (queryTokens.isEmpty()) return 0
            val lower = lesson.content.lowercase()
            var hits = 0
            queryTokens.forEach { tok ->
                if (lower.contains(tok)) hits += 3
            }
            return hits
        }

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
