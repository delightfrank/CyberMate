package com.cybermate.app.data

import com.cybermate.app.model.AgentPlan
import com.cybermate.app.model.AutomationRule
import com.cybermate.app.model.CustomSkill
import com.cybermate.app.model.EvolutionLesson
import com.cybermate.app.model.MemoryItem
import com.cybermate.app.model.UserProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class CyberMateBackupBundle(
    val schemaVersion: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val appVersion: String = "",
    val profile: UserProfile = UserProfile(),
    val memories: List<MemoryItem> = emptyList(),
    val rules: List<AutomationRule> = emptyList(),
    val skills: List<CustomSkill> = emptyList(),
    val lessons: List<EvolutionLesson> = emptyList(),
    val plans: List<AgentPlan> = emptyList()
)

data class BackupRestoreSummary(
    val memoryCount: Int,
    val ruleCount: Int,
    val skillCount: Int,
    val lessonCount: Int,
    val planCount: Int
)

object BackupManager {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun exportJson(
        appVersion: String,
        memoryRepo: MemoryRepository,
        autoRepo: AutomationRepository,
        skillRepo: SkillRepository,
        evoRepo: EvolutionRepository,
        planRepo: PlanRepository
    ): String {
        val bundle = CyberMateBackupBundle(
            schemaVersion = 1,
            exportedAt = System.currentTimeMillis(),
            appVersion = appVersion,
            profile = memoryRepo.profile.value,
            memories = memoryRepo.memories.value,
            rules = autoRepo.rules.value,
            skills = skillRepo.skills.value,
            lessons = evoRepo.lessons.value,
            plans = planRepo.plans.value
        )
        return json.encodeToString(bundle)
    }

    fun importJson(
        rawJson: String,
        memoryRepo: MemoryRepository,
        autoRepo: AutomationRepository,
        skillRepo: SkillRepository,
        evoRepo: EvolutionRepository,
        planRepo: PlanRepository
    ): Result<BackupRestoreSummary> = runCatching {
        val clean = rawJson.trim()
        if (clean.isEmpty() || !clean.startsWith("{")) {
            throw IllegalArgumentException("备份文件格式无效：不是合法的 JSON")
        }
        val bundle = json.decodeFromString<CyberMateBackupBundle>(clean)
        if (bundle.schemaVersion !in 1..2) {
            throw IllegalArgumentException("不支持的备份版本：${bundle.schemaVersion}")
        }
        memoryRepo.restoreFromBackup(bundle.profile, bundle.memories)
        skillRepo.restoreSkills(bundle.skills)
        evoRepo.restoreLessons(bundle.lessons)
        planRepo.restorePlans(bundle.plans)
        autoRepo.restoreRules(bundle.rules)
        BackupRestoreSummary(
            memoryCount = bundle.memories.size,
            ruleCount = bundle.rules.size,
            skillCount = bundle.skills.size,
            lessonCount = bundle.lessons.size,
            planCount = bundle.plans.size
        )
    }
}
