package com.maestrogen.core.classification

import com.maestrogen.core.pipeline.PipelineContext
import com.maestrogen.core.pipeline.PipelineStage
import com.maestrogen.core.util.FileHelpers
import org.slf4j.LoggerFactory
import java.nio.file.Path

class FileClassificationStage : PipelineStage {
    override val name = "File Classification"
    private val logger = LoggerFactory.getLogger(FileClassificationStage::class.java)

    override suspend fun execute(context: PipelineContext) {
        val repoRoot = context.gitOperations.getRepoRoot()

        val classified = context.diffFiles.map { diffFile ->
            // Try to read file content for better classification
            val content = try {
                context.gitOperations.getFileContent(context.config.headRef, diffFile.path)
            } catch (e: Exception) {
                null
            }

            FileClassifier.classify(diffFile, content)
        }

        // Sort by UI impact score descending
        context.classifiedFiles = classified.sortedByDescending { it.uiImpactScore }

        // Load existing Maestro tests for style matching
        val maestroTests = FileHelpers.findMaestroTests(repoRoot)
        context.existingTestExamples = maestroTests
            .take(3) // Use up to 3 examples
            .mapNotNull { path ->
                try {
                    path.toFile().readText()
                } catch (e: Exception) {
                    null
                }
            }

        logger.info("Classified ${classified.size} files:")
        classified.forEach { cf ->
            logger.info("  [${cf.category}] ${cf.diffFile.path} (UI impact: ${String.format("%.2f", cf.uiImpactScore)})")
        }

        if (context.existingTestExamples.isNotEmpty()) {
            logger.info("Found ${context.existingTestExamples.size} existing Maestro test(s) for style matching")
        }
    }
}
