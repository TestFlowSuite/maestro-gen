package com.maestrogen.core.delivery

import com.maestrogen.core.pipeline.DeliveryResult
import com.maestrogen.core.pipeline.PipelineContext

interface DeliveryStrategy {
    suspend fun deliver(context: PipelineContext): DeliveryResult
}
