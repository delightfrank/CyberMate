package com.cybermate.app.model

import kotlinx.serialization.Serializable

@Serializable
enum class PlanStepStatus(val label: String) {
    PENDING("待执行"),
    IN_PROGRESS("进行中"),
    DONE("已完成"),
    FAILED("失败"),
    SKIPPED("已跳过")
}

@Serializable
data class PlanStep(
    val index: Int,
    val title: String,
    val status: PlanStepStatus = PlanStepStatus.PENDING,
    val evidence: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class AgentPlan(
    val id: String,
    val goal: String,
    val steps: List<PlanStep>,
    val status: String = "ACTIVE", // ACTIVE, COMPLETED
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
