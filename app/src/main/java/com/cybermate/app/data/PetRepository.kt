package com.cybermate.app.data

import android.content.Context
import com.cybermate.app.model.PersonaPreset
import com.cybermate.app.model.PetMood
import com.cybermate.app.model.PetState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar

class PetRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    private val petFile: File get() = File(context.filesDir, "pet_state.json")

    private val _petState = MutableStateFlow(loadPetState())
    val petState: StateFlow<PetState> = _petState.asStateFlow()

    private fun loadPetState(): PetState {
        if (!petFile.exists()) return PetState()
        return runCatching {
            json.decodeFromString<PetState>(petFile.readText())
        }.getOrDefault(PetState())
    }

    private fun persist(state: PetState) {
        runCatching { petFile.writeText(json.encodeToString(state)) }
    }

    fun refreshFromDevice(batteryPct: Int, isCharging: Boolean, hourOfDay: Int? = null) {
        val hour = hourOfDay ?: Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val (mood, bubble) = computeMoodAndBubble(batteryPct, isCharging, hour)
        val updated = _petState.value.copy(
            mood = mood,
            statusBubble = bubble,
            lastActiveAt = System.currentTimeMillis()
        )
        _petState.value = updated
        persist(updated)
    }

    fun setWorking(taskHint: String = "正在调用工具执行任务...") {
        val updated = _petState.value.copy(
            mood = PetMood.WORKING,
            statusBubble = taskHint,
            lastActiveAt = System.currentTimeMillis()
        )
        _petState.value = updated
        persist(updated)
    }

    fun addExp(amount: Int, completedTask: Boolean = false) {
        var current = _petState.value
        var newExp = current.exp + amount
        var newLevel = current.level
        while (newExp >= newLevel * 100) {
            newExp -= newLevel * 100
            newLevel += 1
        }
        val tasks = if (completedTask) current.tasksCompleted + 1 else current.tasksCompleted
        current = current.copy(
            level = newLevel,
            exp = newExp,
            tasksCompleted = tasks,
            lastActiveAt = System.currentTimeMillis()
        )
        _petState.value = current
        persist(current)
    }

    fun updateAppearance(name: String, preset: PersonaPreset) {
        val updated = _petState.value.copy(name = name, presetStyle = preset)
        _petState.value = updated
        persist(updated)
    }

    fun setCustomAvatarUri(uri: String?) {
        val updated = _petState.value.copy(customAvatarUri = uri)
        _petState.value = updated
        persist(updated)
    }

    companion object {
        fun computeMoodAndBubble(batteryPct: Int, isCharging: Boolean, hourOfDay: Int): Pair<PetMood, String> {
            return when {
                isCharging -> PetMood.EXCITED to "正在高速充能中，能量恢复 ${batteryPct}%！"
                batteryPct in 0..20 -> PetMood.HUNGRY to "电量只剩 ${batteryPct}% 了，我有点饿，记得插上电源~"
                hourOfDay >= 23 || hourOfDay < 5 -> PetMood.SLEEPY to "已经深夜了，早点休息吧，剩下的自动化交给我守夜。"
                hourOfDay in 6..9 -> PetMood.HAPPY to "早安！今天也要元气满满地开始吗？"
                else -> PetMood.IDLE to "系统运行平稳，随时可以帮博士查资料或执行任务。"
            }
        }
    }
}
