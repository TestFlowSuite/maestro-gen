package com.maestrogen.core.planning

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TestPlan(
    val tests: List<TestPlanItem>
)

@Serializable
data class TestPlanItem(
    val name: String,
    val description: String,
    val priority: Int = 1, // 1 = highest
    @SerialName("target_files") val targetFiles: List<String> = emptyList(),
    val steps: List<TestStep> = emptyList(),
    val tags: List<String> = emptyList()
)

@Serializable
data class TestStep(
    val action: String,
    val target: String? = null,
    val value: String? = null,
    val description: String? = null
)
