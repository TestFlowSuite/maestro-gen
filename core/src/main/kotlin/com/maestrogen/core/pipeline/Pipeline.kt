package com.maestrogen.core.pipeline

import com.maestrogen.core.util.MaestroGenException
import org.slf4j.LoggerFactory

class Pipeline(private val stages: List<PipelineStage>) {

    private val logger = LoggerFactory.getLogger(Pipeline::class.java)

    suspend fun execute(context: PipelineContext) {
        logger.info("Starting pipeline with ${stages.size} stages")

        for ((index, stage) in stages.withIndex()) {
            val stageNum = index + 1
            logger.info("=== Stage $stageNum/${stages.size}: ${stage.name} ===")

            try {
                stage.execute(context)
                logger.info("Stage $stageNum (${stage.name}) completed successfully")
            } catch (e: Exception) {
                if (stage.isMandatory) {
                    logger.error("Mandatory stage '${stage.name}' failed: ${e.message}")
                    throw MaestroGenException.PipelineError(stage.name, e.message ?: "Unknown error", e)
                } else {
                    logger.warn("Optional stage '${stage.name}' failed: ${e.message}")
                    context.addWarning("Stage '${stage.name}' failed: ${e.message}")
                }
            }
        }

        logger.info("Pipeline completed successfully")
        context.tokenTracker.printSummary()

        if (context.warnings.isNotEmpty()) {
            logger.warn("Pipeline completed with ${context.warnings.size} warning(s):")
            context.warnings.forEach { logger.warn("  - $it") }
        }
    }
}
