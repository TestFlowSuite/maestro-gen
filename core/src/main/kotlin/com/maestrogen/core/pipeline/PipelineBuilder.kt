package com.maestrogen.core.pipeline

import com.maestrogen.core.classification.FileClassificationStage
import com.maestrogen.core.config.MaestroGenConfig
import com.maestrogen.core.delivery.DeliveryStage
import com.maestrogen.core.diff.DiffAnalysisStage
import com.maestrogen.core.fixtures.FixtureExtractionStage
import com.maestrogen.core.generation.TestGenerationStage
import com.maestrogen.core.git.GitOperations
import com.maestrogen.core.llm.LlmProvider
import com.maestrogen.core.planning.TestPlanningStage
import com.maestrogen.core.postprocess.PostProcessingStage
import com.maestrogen.core.project.ProjectDetectionStage

object PipelineBuilder {

    fun buildFullPipeline(): Pipeline {
        return Pipeline(
            listOf(
                DiffAnalysisStage(),          // Stage 1
                FileClassificationStage(),     // Stage 2
                ProjectDetectionStage(),       // Stage 3
                TestPlanningStage(),           // Stage 4
                TestGenerationStage(),         // Stage 5
                PostProcessingStage(),         // Stage 6
                FixtureExtractionStage(),      // Stage 7
                DeliveryStage()                // Stage 8
            )
        )
    }

    fun buildPlanOnlyPipeline(): Pipeline {
        return Pipeline(
            listOf(
                DiffAnalysisStage(),
                FileClassificationStage(),
                ProjectDetectionStage(),
                TestPlanningStage()
            )
        )
    }

    fun createContext(
        config: MaestroGenConfig,
        llmProvider: LlmProvider,
        gitOperations: GitOperations
    ): PipelineContext {
        return PipelineContext(
            config = config,
            llmProvider = llmProvider,
            gitOperations = gitOperations
        )
    }
}
