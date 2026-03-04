package com.maestrogen.core.pipeline

import com.maestrogen.core.classification.ClassifiedFile
import com.maestrogen.core.config.MaestroGenConfig
import com.maestrogen.core.diff.DiffFile
import com.maestrogen.core.git.GitOperations
import com.maestrogen.core.llm.LlmProvider
import com.maestrogen.core.planning.TestPlan
import com.maestrogen.core.project.ProjectMetadata
import com.maestrogen.core.util.TokenTracker

data class GeneratedTest(
    val name: String,
    val fileName: String,
    val content: String,
    val planItemIndex: Int
)

data class DeliveryResult(
    val filesWritten: List<String> = emptyList(),
    val commitSha: String? = null,
    val prUrl: String? = null,
    val branchName: String? = null
)

class PipelineContext(
    val config: MaestroGenConfig,
    val llmProvider: LlmProvider,
    val gitOperations: GitOperations,
    val tokenTracker: TokenTracker = TokenTracker()
) {
    // Stage 1 output
    var diffFiles: List<DiffFile> = emptyList()
    var rawDiff: String = ""

    // Stage 2 output
    var classifiedFiles: List<ClassifiedFile> = emptyList()

    // Stage 3 output
    var projectMetadata: ProjectMetadata? = null

    // Stage 4 output
    var testPlan: TestPlan? = null

    // Stage 5 output
    var generatedTests: MutableList<GeneratedTest> = mutableListOf()

    // Stage 6 output (post-processed tests replace generatedTests)

    // Stage 7 output
    var sharedFixtures: MutableMap<String, String> = mutableMapOf()

    // Stage 8 output
    var deliveryResult: DeliveryResult? = null

    // Existing test examples for style matching
    var existingTestExamples: List<String> = emptyList()

    // Warnings accumulated during pipeline
    val warnings: MutableList<String> = mutableListOf()

    fun addWarning(message: String) {
        warnings.add(message)
    }
}
