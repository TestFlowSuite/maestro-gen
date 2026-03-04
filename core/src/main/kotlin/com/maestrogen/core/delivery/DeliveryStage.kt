package com.maestrogen.core.delivery

import com.maestrogen.core.config.DeliveryMode
import com.maestrogen.core.pipeline.PipelineContext
import com.maestrogen.core.pipeline.PipelineStage
import org.slf4j.LoggerFactory

class DeliveryStage : PipelineStage {
    override val name = "Delivery"
    private val logger = LoggerFactory.getLogger(DeliveryStage::class.java)

    override suspend fun execute(context: PipelineContext) {
        if (context.generatedTests.isEmpty()) {
            logger.warn("No tests to deliver")
            return
        }

        val strategy: DeliveryStrategy = when (context.config.delivery) {
            DeliveryMode.LOCAL -> LocalDeliveryStrategy()
            DeliveryMode.COMMIT -> CommitDeliveryStrategy()
            DeliveryMode.PR -> PrDeliveryStrategy()
        }

        logger.info("Delivering ${context.generatedTests.size} test(s) via ${context.config.delivery}")
        context.deliveryResult = strategy.deliver(context)

        val result = context.deliveryResult!!
        logger.info("Delivery complete: ${result.filesWritten.size} file(s) written")
        result.prUrl?.let { logger.info("PR created: $it") }
    }
}
