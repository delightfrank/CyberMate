package com.cybermate.app.model

import kotlinx.serialization.Serializable

@Serializable
enum class PetMood(val label: String, val emoji: String) {
    HAPPY("元气满满", "✨"),
    WORKING("执行任务中", "⚡"),
    SLEEPY("犯困提醒", "🌙"),
    HUNGRY("能量告急", "🔋"),
    EXCITED("充能加速", "⚡"),
    IDLE("待机巡逻", "🛰️")
}

@Serializable
data class PetState(
    val name: String = "阿米娅·赛博搭子",
    val level: Int = 1,
    val exp: Int = 0,
    val mood: PetMood = PetMood.HAPPY,
    val statusBubble: String = "随时待命，今天想让我帮你处理什么？",
    val presetStyle: PersonaPreset = PersonaPreset.TACTICAL_BUNNY,
    val customAvatarUri: String? = null,
    val tasksCompleted: Int = 0,
    val lastActiveAt: Long = System.currentTimeMillis()
) {
    val expForNextLevel: Int
        get() = level * 100
}
