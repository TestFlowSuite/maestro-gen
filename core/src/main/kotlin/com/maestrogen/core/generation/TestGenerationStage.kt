package com.maestrogen.core.generation

import com.maestrogen.core.llm.LlmMessage
import com.maestrogen.core.llm.LlmRequest
import com.maestrogen.core.pipeline.GeneratedTest
import com.maestrogen.core.pipeline.PipelineContext
import com.maestrogen.core.pipeline.PipelineStage
import com.maestrogen.core.planning.TestPlanItem
import com.maestrogen.core.util.MaestroGenException
import com.maestrogen.core.util.TokenTracker
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.slf4j.LoggerFactory

class TestGenerationStage : PipelineStage {
    override val name = "Test Generation"
    private val logger = LoggerFactory.getLogger(TestGenerationStage::class.java)

    override suspend fun execute(context: PipelineContext) {
        val plan = context.testPlan
            ?: throw MaestroGenException.PipelineError(name, "No test plan available")

        if (plan.tests.isEmpty()) {
            logger.warn("Test plan is empty, skipping generation")
            return
        }

        logger.info("Generating ${plan.tests.size} test(s) with parallelism ${context.config.maxParallel}")

        val semaphore = Semaphore(context.config.maxParallel)

        val results = coroutineScope {
            plan.tests.mapIndexed { index, planItem ->
                async {
                    semaphore.withPermit {
                        try {
                            generateTest(context, planItem, index)
                        } catch (e: Exception) {
                            logger.error("Failed to generate test '${planItem.name}': ${e.message}")
                            context.addWarning("Failed to generate test '${planItem.name}': ${e.message}")
                            null
                        }
                    }
                }
            }.awaitAll()
        }

        context.generatedTests = results.filterNotNull().toMutableList()
        logger.info("Generated ${context.generatedTests.size}/${plan.tests.size} test(s) successfully")
    }

    private suspend fun generateTest(
        context: PipelineContext,
        planItem: TestPlanItem,
        index: Int
    ): GeneratedTest {
        logger.info("Generating test ${index + 1}: ${planItem.name}")

        val systemPrompt = buildSystemPrompt()
        val userPrompt = buildUserPrompt(context, planItem)

        val response = context.llmProvider.chat(
            LlmRequest(
                messages = listOf(
                    LlmMessage("system", systemPrompt),
                    LlmMessage("user", userPrompt)
                ),
                model = context.config.resolvedModel,
                maxTokens = 4096,
                temperature = 0.1
            )
        )

        context.tokenTracker.record(
            TokenTracker.Usage(
                inputTokens = response.inputTokens,
                outputTokens = response.outputTokens,
                provider = context.llmProvider.providerName,
                model = response.model
            )
        )

        val yamlContent = extractYaml(response.content)
        val fileName = "${planItem.name}.yaml"

        return GeneratedTest(
            name = planItem.name,
            fileName = fileName,
            content = yamlContent,
            planItemIndex = index
        )
    }

    private fun extractYaml(content: String): String {
        // Try to extract from ```yaml ... ``` blocks
        val codeBlockRegex = Regex("```(?:yaml|yml)?\\s*\\n?(.+?)\\n?```", RegexOption.DOT_MATCHES_ALL)
        val match = codeBlockRegex.find(content)
        if (match != null) return match.groupValues[1].trim()

        // If content starts with appId or -, assume it's raw YAML
        val trimmed = content.trim()
        if (trimmed.startsWith("appId:") || trimmed.startsWith("-")) return trimmed

        // Last resort: return as-is
        return trimmed
    }

    private fun buildSystemPrompt(): String = """
You are an expert at writing Maestro E2E test flows for Android apps.
You generate valid Maestro YAML test files.

## Valid Maestro Commands (use ONLY these):
- appId: "package.name" (required at top level)
- launchApp
- tapOn: (text, id, or point)
- assertVisible: (text or id)
- assertNotVisible: (text or id)
- inputText: "value"
- eraseText: (number of chars)
- swipe: (direction or start/end points)
- scroll
- scrollUntilVisible:
- back
- hideKeyboard
- waitForAnimationToEnd
- takeScreenshot: "name"
- openLink: "url"
- clearState
- clearKeychain
- runFlow: "path/to/flow.yaml"
- evalScript:
- assertTrue:
- setLocation:
- repeat:
- runFlow:
  when:
    visible: "element"

## YAML Structure:
```yaml
appId: com.example.app
---
- launchApp
- tapOn: "Button Text"
- assertVisible: "Expected Text"
```

## Rules:
1. Always start with appId and launchApp
2. Use text selectors when possible (what user sees)
3. Add waitForAnimationToEnd after navigation
4. Use id selectors as fallback (format: id: "view_id")
5. Keep tests focused on a single user flow
6. Return ONLY the YAML content, no explanation
""".trimIndent()

    private fun buildUserPrompt(context: PipelineContext, planItem: TestPlanItem): String {
        val meta = context.projectMetadata
        val sb = StringBuilder()

        sb.appendLine("## Test to Generate")
        sb.appendLine("Name: ${planItem.name}")
        sb.appendLine("Description: ${planItem.description}")
        sb.appendLine()

        sb.appendLine("## App Info")
        sb.appendLine("- appId: ${meta?.appId ?: "com.example.app"}")
        meta?.launcherActivity?.let { sb.appendLine("- Launcher Activity: $it") }
        sb.appendLine("- Uses Compose: ${meta?.usesCompose ?: false}")
        sb.appendLine()

        sb.appendLine("## Planned Steps")
        planItem.steps.forEachIndexed { i, step ->
            sb.appendLine("${i + 1}. ${step.action}: ${step.target ?: ""} ${step.value ?: ""} - ${step.description ?: ""}")
        }
        sb.appendLine()

        // Include relevant file diffs
        if (planItem.targetFiles.isNotEmpty()) {
            sb.appendLine("## Relevant Code Changes")
            for (targetPath in planItem.targetFiles) {
                val classified = context.classifiedFiles.find { it.diffFile.path == targetPath }
                if (classified != null) {
                    sb.appendLine("### $targetPath (${classified.category})")
                    val diffContent = classified.diffFile.hunks.joinToString("\n") { it.content }
                    sb.appendLine("```")
                    sb.appendLine(diffContent.take(2000))
                    sb.appendLine("```")
                }
            }
            sb.appendLine()
        }

        // Include style examples
        if (context.existingTestExamples.isNotEmpty()) {
            sb.appendLine("## Existing Test Style Examples (match this style)")
            context.existingTestExamples.forEachIndexed { i, example ->
                sb.appendLine("### Example ${i + 1}:")
                sb.appendLine("```yaml")
                sb.appendLine(example.take(1500))
                sb.appendLine("```")
            }
        }

        sb.appendLine()
        sb.appendLine("Generate the Maestro YAML test. Return ONLY the YAML, no other text.")

        return sb.toString()
    }
}
