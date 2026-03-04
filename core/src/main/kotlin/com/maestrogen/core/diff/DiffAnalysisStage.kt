package com.maestrogen.core.diff

import com.maestrogen.core.pipeline.PipelineContext
import com.maestrogen.core.pipeline.PipelineStage
import com.maestrogen.core.util.FileHelpers
import com.maestrogen.core.util.MaestroGenException
import org.slf4j.LoggerFactory

class DiffAnalysisStage : PipelineStage {
    override val name = "Diff Analysis"
    private val logger = LoggerFactory.getLogger(DiffAnalysisStage::class.java)

    override suspend fun execute(context: PipelineContext) {
        logger.info("Getting diff between ${context.config.baseRef} and ${context.config.headRef}")

        val rawDiff = context.gitOperations.getDiff(context.config.baseRef, context.config.headRef)
        if (rawDiff.isBlank()) {
            throw MaestroGenException.DiffParseError("No diff found between ${context.config.baseRef} and ${context.config.headRef}")
        }

        context.rawDiff = rawDiff
        val allFiles = DiffParser.parse(rawDiff)

        // Filter out build artifacts, lockfiles, images, etc.
        val filteredFiles = allFiles.filter { file ->
            val excluded = FileHelpers.shouldExcludeFile(file.path)
            if (excluded) {
                logger.debug("Excluding file: ${file.path}")
            }
            !excluded
        }

        // Also filter out non-source files that aren't relevant
        val relevantFiles = filteredFiles.filter { file ->
            val ext = file.extension
            ext in RELEVANT_EXTENSIONS || file.path.contains("AndroidManifest") || file.path.contains("build.gradle")
        }

        if (relevantFiles.isEmpty()) {
            throw MaestroGenException.DiffParseError("No relevant source files found in diff")
        }

        context.diffFiles = relevantFiles

        logger.info("Found ${allFiles.size} changed files, ${relevantFiles.size} relevant after filtering")
        relevantFiles.forEach { file ->
            logger.debug("  ${file.status}: ${file.path} (+${file.addedLines}/-${file.removedLines})")
        }
    }

    companion object {
        val RELEVANT_EXTENSIONS = setOf(
            "kt", "java", "xml", "kts",
            "json", "properties", "cfg", "conf"
        )
    }
}
