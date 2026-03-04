package com.maestrogen.core.pipeline

interface PipelineStage {
    val name: String
    val isMandatory: Boolean get() = true
    suspend fun execute(context: PipelineContext)
}
