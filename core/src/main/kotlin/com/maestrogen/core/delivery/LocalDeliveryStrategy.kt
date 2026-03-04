package com.maestrogen.core.delivery

import com.maestrogen.core.pipeline.DeliveryResult
import com.maestrogen.core.pipeline.PipelineContext
import com.maestrogen.core.util.FileHelpers
import org.slf4j.LoggerFactory
import java.nio.file.Path

class LocalDeliveryStrategy : DeliveryStrategy {
    private val logger = LoggerFactory.getLogger(LocalDeliveryStrategy::class.java)

    override suspend fun deliver(context: PipelineContext): DeliveryResult {
        val repoRoot = context.gitOperations.getRepoRoot()
        val outputDir = repoRoot.resolve(context.config.outputDir)
        val writtenFiles = mutableListOf<String>()

        // Write generated tests
        for (test in context.generatedTests) {
            val filePath = outputDir.resolve(test.fileName)
            FileHelpers.writeFile(filePath, test.content)
            writtenFiles.add(filePath.toString())
            logger.info("Wrote test: $filePath")
        }

        // Write shared fixtures
        for ((fileName, content) in context.sharedFixtures) {
            val filePath = outputDir.resolve(fileName)
            FileHelpers.writeFile(filePath, content)
            writtenFiles.add(filePath.toString())
            logger.info("Wrote fixture: $filePath")
        }

        logger.info("Delivered ${writtenFiles.size} file(s) to ${outputDir}")
        return DeliveryResult(filesWritten = writtenFiles)
    }
}
