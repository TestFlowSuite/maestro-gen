package com.maestrogen.core.postprocess

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.maestrogen.core.pipeline.GeneratedTest
import com.maestrogen.core.pipeline.PipelineContext
import com.maestrogen.core.pipeline.PipelineStage
import org.slf4j.LoggerFactory

class PostProcessingStage : PipelineStage {
    override val name = "Post-Processing"
    override val isMandatory = false
    private val logger = LoggerFactory.getLogger(PostProcessingStage::class.java)

    override suspend fun execute(context: PipelineContext) {
        if (context.generatedTests.isEmpty()) {
            logger.warn("No generated tests to post-process")
            return
        }

        val processed = context.generatedTests.map { test ->
            var content = test.content

            // 1. Validate YAML syntax
            if (!isValidYaml(content)) {
                logger.warn("Test '${test.name}' has invalid YAML syntax, attempting fixes")
                content = attemptYamlFixes(content)
            }

            // 2. Normalize appId
            content = normalizeAppId(content, context.projectMetadata?.appId)

            // 3. Inject accessibility checks if enabled
            if (context.config.accessibilityChecks) {
                content = injectAccessibilityChecks(content)
            }

            // 4. Inject screenshots if enabled
            if (context.config.screenshots) {
                content = injectScreenshots(content, test.name)
            }

            test.copy(content = content)
        }

        context.generatedTests = processed.toMutableList()
        logger.info("Post-processed ${processed.size} test(s)")
    }

    private fun isValidYaml(content: String): Boolean {
        return try {
            val yaml = Yaml(configuration = YamlConfiguration(strictMode = false))
            // Parse each document (split by ---)
            val docs = content.split(Regex("^---$", RegexOption.MULTILINE))
            docs.forEach { doc ->
                if (doc.isNotBlank()) {
                    yaml.parseToYamlNode(doc.trim())
                }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun attemptYamlFixes(content: String): String {
        var fixed = content

        // Fix common issues
        // 1. Remove trailing whitespace
        fixed = fixed.lines().joinToString("\n") { it.trimEnd() }

        // 2. Ensure proper document separator
        if (!fixed.contains("---")) {
            val firstDash = fixed.indexOf("\n-")
            if (firstDash > 0) {
                fixed = fixed.substring(0, firstDash) + "\n---" + fixed.substring(firstDash)
            }
        }

        // 3. Fix inconsistent indentation (tabs to spaces)
        fixed = fixed.replace("\t", "  ")

        return fixed
    }

    private fun normalizeAppId(content: String, appId: String?): String {
        if (appId == null) return content
        // Replace placeholder or wrong appId
        return content.replace(
            Regex("""appId:\s*["']?[\w.]+["']?"""),
            "appId: $appId"
        )
    }

    private fun injectAccessibilityChecks(content: String): String {
        val lines = content.lines().toMutableList()
        val insertions = mutableListOf<Pair<Int, String>>()

        for ((index, line) in lines.withIndex()) {
            val trimmed = line.trim()
            // After navigation actions, add accessibility assertion
            if (trimmed.startsWith("- tapOn:") || trimmed.startsWith("- openLink:")) {
                // Check if next line is already an assertion or wait
                val nextLine = lines.getOrNull(index + 1)?.trim() ?: ""
                if (!nextLine.startsWith("- assert") && !nextLine.startsWith("- waitFor")) {
                    val indent = line.length - line.trimStart().length
                    insertions.add(index + 1 to "${" ".repeat(indent)}- waitForAnimationToEnd")
                }
            }
        }

        // Insert in reverse order to preserve indices
        for ((insertIndex, insertLine) in insertions.reversed()) {
            lines.add(insertIndex, insertLine)
        }

        return lines.joinToString("\n")
    }

    private fun injectScreenshots(content: String, testName: String): String {
        val lines = content.lines().toMutableList()
        val insertions = mutableListOf<Pair<Int, String>>()
        var screenshotCounter = 1

        for ((index, line) in lines.withIndex()) {
            val trimmed = line.trim()
            // Add screenshot after assertVisible (key visual states)
            if (trimmed.startsWith("- assertVisible:")) {
                val indent = line.length - line.trimStart().length
                insertions.add(
                    index + 1 to "${" ".repeat(indent)}- takeScreenshot: ${testName}_state_${screenshotCounter++}"
                )
            }
        }

        for ((insertIndex, insertLine) in insertions.reversed()) {
            lines.add(insertIndex, insertLine)
        }

        return lines.joinToString("\n")
    }
}
