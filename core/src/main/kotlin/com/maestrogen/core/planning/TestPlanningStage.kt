package com.maestrogen.core.planning

import com.maestrogen.core.llm.LlmMessage
import com.maestrogen.core.llm.LlmRequest
import com.maestrogen.core.pipeline.PipelineContext
import com.maestrogen.core.pipeline.PipelineStage
import com.maestrogen.core.util.MaestroGenException
import com.maestrogen.core.util.TokenTracker
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

class TestPlanningStage : PipelineStage {
    override val name = "Test Planning"
    private val logger = LoggerFactory.getLogger(TestPlanningStage::class.java)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun execute(context: PipelineContext) {
        val systemPrompt = buildSystemPrompt()
        val userPrompt = buildUserPrompt(context)

        logger.info("Sending planning request to LLM (${context.config.resolvedModel})")

        val response = context.llmProvider.chat(
            LlmRequest(
                messages = listOf(
                    LlmMessage("system", systemPrompt),
                    LlmMessage("user", userPrompt)
                ),
                model = context.config.resolvedModel,
                maxTokens = 4096,
                temperature = 0.2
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

        // Parse the JSON response
        val testPlan = parseTestPlan(response.content)

        // Limit to maxTestsPerRun
        val limitedPlan = TestPlan(
            tests = testPlan.tests
                .sortedBy { it.priority }
                .take(context.config.maxTestsPerRun)
        )

        context.testPlan = limitedPlan

        logger.info("Test plan generated with ${limitedPlan.tests.size} test(s):")
        limitedPlan.tests.forEachIndexed { i, test ->
            logger.info("  ${i + 1}. [P${test.priority}] ${test.name}: ${test.description}")
        }
    }

    private fun parseTestPlan(content: String): TestPlan {
        // Extract JSON from potential markdown code blocks
        val jsonStr = extractJson(content)

        return try {
            json.decodeFromString<TestPlan>(jsonStr)
        } catch (e: Exception) {
            throw MaestroGenException.LlmResponseParseError(
                "Failed to parse test plan JSON: ${e.message}",
                content,
                e
            )
        }
    }

    private fun extractJson(content: String): String {
        // Try to extract from ```json ... ``` blocks
        val codeBlockRegex = Regex("```(?:json)?\\s*\\n?(.+?)\\n?```", RegexOption.DOT_MATCHES_ALL)
        val match = codeBlockRegex.find(content)
        if (match != null) return match.groupValues[1].trim()

        // Otherwise assume the whole content is JSON
        val trimmed = content.trim()
        if (trimmed.startsWith("{")) return trimmed

        throw MaestroGenException.LlmResponseParseError("No JSON found in LLM response", content)
    }

    private fun buildSystemPrompt(): String = """
You are an expert Android QA engineer specializing in E2E test planning.
Your job is to analyze code changes and produce a prioritized test plan.

You must respond with valid JSON matching this schema:
{
  "tests": [
    {
      "name": "test_name_in_snake_case",
      "description": "Brief description of what the test verifies",
      "priority": 1,
      "target_files": ["path/to/relevant/File.kt"],
      "steps": [
        {"action": "launch", "description": "Open the app"},
        {"action": "tap", "target": "Login button", "description": "Tap the login button"},
        {"action": "input", "target": "Email field", "value": "test@example.com"},
        {"action": "assert_visible", "target": "Welcome message"}
      ],
      "tags": ["login", "auth"]
    }
  ]
}

Guidelines:
- Focus on user-visible behavior changes
- Prioritize tests by UI impact (1 = highest priority)
- Each test should cover a single user flow
- Use descriptive step actions: launch, tap, input, scroll, swipe, assert_visible, assert_not_visible, wait, back, navigate
- Target elements by their user-visible text, content description, or test ID
- Keep tests focused and concise (5-15 steps typically)
- Do NOT test implementation details, only user-facing behavior
""".trimIndent()

    private fun buildUserPrompt(context: PipelineContext): String {
        val meta = context.projectMetadata
        val sb = StringBuilder()

        sb.appendLine("## Project Metadata")
        if (meta != null) {
            sb.appendLine("- App ID: ${meta.appId}")
            sb.appendLine("- Package: ${meta.packageName}")
            meta.launcherActivity?.let { sb.appendLine("- Launcher Activity: $it") }
            sb.appendLine("- Uses Compose: ${meta.usesCompose}")
            sb.appendLine("- Uses Navigation: ${meta.usesNavigation}")
        }

        sb.appendLine()
        sb.appendLine("## Changed Files (sorted by UI impact)")
        for (cf in context.classifiedFiles) {
            sb.appendLine()
            sb.appendLine("### ${cf.diffFile.path}")
            sb.appendLine("- Category: ${cf.category}")
            sb.appendLine("- UI Impact Score: ${String.format("%.2f", cf.uiImpactScore)}")
            sb.appendLine("- Status: ${cf.diffFile.status}")
            cf.componentName?.let { sb.appendLine("- Component: $it") }

            // Include diff content (truncated if too large)
            val diffContent = cf.diffFile.hunks.joinToString("\n") { it.content }
            if (diffContent.length > 3000) {
                sb.appendLine("- Diff (truncated):")
                sb.appendLine("```")
                sb.appendLine(diffContent.take(3000))
                sb.appendLine("... (truncated)")
                sb.appendLine("```")
            } else {
                sb.appendLine("- Diff:")
                sb.appendLine("```")
                sb.appendLine(diffContent)
                sb.appendLine("```")
            }
        }

        sb.appendLine()
        sb.appendLine("## Instructions")
        sb.appendLine("Generate a test plan with up to ${context.config.maxTestsPerRun} tests.")
        sb.appendLine("Focus on files with high UI impact scores.")
        sb.appendLine("Return ONLY valid JSON, no other text.")

        return sb.toString()
    }
}
