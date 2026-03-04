package com.maestrogen.core.fixtures

import com.maestrogen.core.pipeline.PipelineContext
import com.maestrogen.core.pipeline.PipelineStage
import org.slf4j.LoggerFactory

class FixtureExtractionStage : PipelineStage {
    override val name = "Fixture Extraction"
    override val isMandatory = false
    private val logger = LoggerFactory.getLogger(FixtureExtractionStage::class.java)

    override suspend fun execute(context: PipelineContext) {
        if (context.generatedTests.size < 2) {
            logger.info("Not enough tests for fixture extraction (need at least 2)")
            return
        }

        val threshold = context.config.fixtureThreshold

        // Parse each test into command sequences
        val testCommands = context.generatedTests.map { test ->
            test.name to parseCommands(test.content)
        }

        // Find repeated sequences (of 2+ commands)
        val sequences = findRepeatedSequences(testCommands.map { it.second }, minLength = 2, minOccurrences = threshold)

        if (sequences.isEmpty()) {
            logger.info("No repeated command sequences found (threshold: $threshold)")
            return
        }

        logger.info("Found ${sequences.size} shared flow(s) to extract")

        // Create shared flow files
        sequences.forEachIndexed { index, (commands, occurrences) ->
            val flowName = inferFlowName(commands) ?: "shared_flow_${index + 1}"
            val flowFileName = "shared/$flowName.yaml"
            val flowContent = buildSharedFlow(commands, context.projectMetadata?.appId)

            context.sharedFixtures[flowFileName] = flowContent
            logger.info("  Extracted '$flowName' (used in $occurrences test(s))")
        }

        // Replace repeated sequences with runFlow references
        val updatedTests = context.generatedTests.map { test ->
            var content = test.content
            for ((flowFileName, flowContent) in context.sharedFixtures) {
                content = replaceSequenceWithRunFlow(content, flowContent, flowFileName)
            }
            test.copy(content = content)
        }

        context.generatedTests = updatedTests.toMutableList()
    }

    private fun parseCommands(yamlContent: String): List<String> {
        // Split by --- to get commands section
        val parts = yamlContent.split(Regex("^---$", RegexOption.MULTILINE))
        val commandsPart = if (parts.size > 1) parts[1] else parts[0]

        return commandsPart.lines()
            .map { it.trim() }
            .filter { it.startsWith("- ") }
    }

    data class RepeatedSequence(
        val commands: List<String>,
        val occurrences: Int
    )

    private fun findRepeatedSequences(
        allCommands: List<List<String>>,
        minLength: Int,
        minOccurrences: Int
    ): List<RepeatedSequence> {
        val sequenceCounts = mutableMapOf<List<String>, Int>()

        for (commands in allCommands) {
            for (windowSize in minLength..minOf(commands.size, 6)) {
                for (start in 0..commands.size - windowSize) {
                    val seq = commands.subList(start, start + windowSize)
                    // Skip sequences that start with appId or launchApp (too generic)
                    if (seq[0].contains("appId:") || seq[0].contains("launchApp")) continue
                    sequenceCounts[seq] = (sequenceCounts[seq] ?: 0) + 1
                }
            }
        }

        // Filter by minimum occurrences and remove subsequences
        val candidates = sequenceCounts
            .filter { it.value >= minOccurrences }
            .entries
            .sortedByDescending { it.key.size }

        val results = mutableListOf<RepeatedSequence>()
        val usedCommands = mutableSetOf<List<String>>()

        for ((seq, count) in candidates) {
            // Skip if this is a subsequence of an already-selected sequence
            val isSubsequence = results.any { existing ->
                existing.commands.windowed(seq.size).any { window -> window == seq }
            }
            if (!isSubsequence) {
                results.add(RepeatedSequence(seq, count))
            }
        }

        return results.take(5) // Limit to 5 shared flows
    }

    private fun inferFlowName(commands: List<String>): String? {
        // Try to name based on first meaningful action
        val firstAction = commands.firstOrNull() ?: return null
        return when {
            firstAction.contains("tapOn:") -> {
                val target = firstAction.substringAfter("tapOn:").trim().trim('"', '\'')
                "tap_${target.lowercase().replace(Regex("[^a-z0-9]+"), "_").take(30)}"
            }
            firstAction.contains("inputText:") -> "input_flow"
            firstAction.contains("scroll") -> "scroll_flow"
            else -> null
        }
    }

    private fun buildSharedFlow(commands: List<String>, appId: String?): String {
        val sb = StringBuilder()
        if (appId != null) {
            sb.appendLine("appId: $appId")
            sb.appendLine("---")
        }
        commands.forEach { sb.appendLine(it) }
        return sb.toString()
    }

    private fun replaceSequenceWithRunFlow(
        testContent: String,
        flowContent: String,
        flowFileName: String
    ): String {
        // Extract just the commands from the flow
        val flowCommands = flowContent.lines()
            .map { it.trim() }
            .filter { it.startsWith("- ") }

        val testLines = testContent.lines().toMutableList()
        val flowCommandStr = flowCommands.joinToString("\n")

        // Find the sequence in the test
        for (startIdx in testLines.indices) {
            if (startIdx + flowCommands.size > testLines.size) break

            val window = testLines.subList(startIdx, startIdx + flowCommands.size)
                .map { it.trim() }

            if (window == flowCommands) {
                // Replace with runFlow
                val indent = testLines[startIdx].length - testLines[startIdx].trimStart().length
                val runFlowLine = "${" ".repeat(indent)}- runFlow: $flowFileName"

                // Remove original commands and insert runFlow
                repeat(flowCommands.size) { testLines.removeAt(startIdx) }
                testLines.add(startIdx, runFlowLine)
                break
            }
        }

        return testLines.joinToString("\n")
    }
}
