package com.cybermate.app.data

import android.content.Context
import com.cybermate.app.model.AgentPlan
import com.cybermate.app.model.PlanStep
import com.cybermate.app.model.PlanStepStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class PlanRepository(private val file: File) {
    constructor(context: Context) : this(File(context.filesDir, "agent_plans.json"))

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val _plans = MutableStateFlow(loadInitial())
    val plans: StateFlow<List<AgentPlan>> = _plans.asStateFlow()

    private fun loadInitial(): List<AgentPlan> {
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<AgentPlan>>(file.readText())
        }.getOrDefault(emptyList())
    }

    private fun persistToFile(list: List<AgentPlan>) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(list.take(20)))
        }
    }

    @Synchronized
    private fun saveList(list: List<AgentPlan>) {
        val capped = list.take(20)
        _plans.value = capped
        persistToFile(capped)
    }

    @Synchronized
    fun createPlan(goal: String, stepTitles: List<String>): AgentPlan {
        val now = System.currentTimeMillis()
        val steps = stepTitles
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapIndexed { idx, title ->
                PlanStep(
                    index = idx + 1,
                    title = title,
                    status = if (idx == 0) PlanStepStatus.IN_PROGRESS else PlanStepStatus.PENDING,
                    updatedAt = now
                )
            }
        val plan = AgentPlan(
            id = "plan_${UUID.randomUUID().toString().take(8)}",
            goal = goal.trim(),
            steps = steps,
            status = if (steps.isEmpty()) "COMPLETED" else "ACTIVE",
            createdAt = now,
            updatedAt = now
        )
        saveList(listOf(plan) + _plans.value)
        return plan
    }

    @Synchronized
    fun updateStep(
        planId: String?,
        stepIndex: Int,
        status: PlanStepStatus,
        evidence: String = ""
    ): AgentPlan? {
        val current = _plans.value.toMutableList()
        val idx = if (!planId.isNullOrBlank()) {
            current.indexOfFirst { it.id.equals(planId.trim(), ignoreCase = true) }
        } else {
            current.indexOfFirst { it.status == "ACTIVE" }
        }
        if (idx < 0) return null

        val target = current[idx]
        val now = System.currentTimeMillis()
        val updatedSteps = target.steps.map { step ->
            if (step.index == stepIndex) {
                step.copy(
                    status = status,
                    evidence = evidence.trim().ifBlank { step.evidence },
                    updatedAt = now
                )
            } else {
                step
            }
        }
        val allFinished = updatedSteps.isNotEmpty() && updatedSteps.all {
            it.status == PlanStepStatus.DONE || it.status == PlanStepStatus.SKIPPED
        }
        val updatedPlan = target.copy(
            steps = updatedSteps,
            status = if (allFinished) "COMPLETED" else "ACTIVE",
            updatedAt = now
        )
        current[idx] = updatedPlan
        saveList(current)
        return updatedPlan
    }

    @Synchronized
    fun setPlanStatus(planId: String, newStatus: String): AgentPlan? {
        val current = _plans.value.toMutableList()
        val idx = current.indexOfFirst { it.id == planId }
        if (idx < 0) return null
        val updated = current[idx].copy(
            status = newStatus.uppercase(),
            updatedAt = System.currentTimeMillis()
        )
        current[idx] = updated
        saveList(current)
        return updated
    }

    @Synchronized
    fun deletePlan(id: String): Boolean {
        val current = _plans.value
        val updated = current.filterNot { it.id == id }
        if (updated.size == current.size) return false
        saveList(updated)
        return true
    }

    @Synchronized
    fun clearAll() {
        _plans.value = emptyList()
        if (file.exists()) file.delete()
    }

    @Synchronized
    fun restorePlans(list: List<AgentPlan>) {
        saveList(list)
    }

    fun buildActivePlanPromptBlock(): String = formatActivePlanBlock(_plans.value)

    fun formatPlansSummary(): String {
        val list = _plans.value
        if (list.isEmpty()) return "当前没有任何持久化任务计划。"
        return buildString {
            list.take(10).forEach { plan ->
                val doneCount = plan.steps.count { it.status == PlanStepStatus.DONE }
                appendLine("- [${plan.status}] ${plan.goal} (id=${plan.id}, $doneCount/${plan.steps.size})")
                plan.steps.forEach { s ->
                    val ev = if (s.evidence.isNotBlank()) " | 证据: ${s.evidence}" else ""
                    appendLine("  ${s.index}. [${s.status.label}] ${s.title}$ev")
                }
            }
        }.trim()
    }

    companion object {
        fun formatActivePlanBlock(plans: List<AgentPlan>): String {
            val active = plans.firstOrNull { it.status == "ACTIVE" } ?: return ""
            return buildString {
                appendLine("【当前未完成任务计划 (支持断点续做)】")
                appendLine("目标：${active.goal} (plan_id=${active.id})")
                active.steps.forEach { step ->
                    val ev = if (step.evidence.isNotBlank()) " | 回执: ${step.evidence}" else ""
                    appendLine("${step.index}. [${step.status.label}] ${step.title}$ev")
                }
            }.trimEnd()
        }
    }
}
