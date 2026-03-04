package com.maestrogen.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.maestrogen.core.config.ConfigLoader
import com.maestrogen.core.git.JGitOperations
import com.maestrogen.core.llm.LlmProviderFactory
import com.maestrogen.core.pipeline.PipelineBuilder
import com.maestrogen.core.util.MaestroGenException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.file.Path

class PlanCommand : CliktCommand(name = "plan") {
    override fun help(context: Context) = "Generate a test plan without creating tests"

    private val provider by option("--provider")
    private val model by option("--model")
    private val apiKey by option("--api-key", envvar = "MAESTRO_GEN_API_KEY")
    private val baseRef by option("--base").default("HEAD~1")
    private val headRef by option("--head").default("HEAD")
    private val repoPath by option("--repo").default(".")
    private val verbose by option("--verbose", "-v").flag()

    private val prettyJson = Json { prettyPrint = true }

    override fun run() = runBlocking {
        try {
            val cliOverrides = buildMap {
                provider?.let { put("provider", it) }
                model?.let { put("model", it) }
                apiKey?.let { put("api_key", it) }
                put("base_ref", baseRef)
                put("head_ref", headRef)
                put("repo_path", repoPath)
                if (verbose) put("verbose", "true")
            }

            val config = ConfigLoader.load(cliOverrides, Path.of(repoPath))
            val errors = config.validate()
            if (errors.isNotEmpty()) {
                errors.forEach { echo("Error: $it", err = true) }
                return@runBlocking
            }

            val gitOps = JGitOperations(Path.of(repoPath))
            val llmProvider = LlmProviderFactory.create(config)

            try {
                val pipeline = PipelineBuilder.buildPlanOnlyPipeline()
                val context = PipelineBuilder.createContext(config, llmProvider, gitOps)

                pipeline.execute(context)

                context.testPlan?.let { plan ->
                    echo(prettyJson.encodeToString(plan))
                }
            } finally {
                llmProvider.close()
                gitOps.close()
            }
        } catch (e: MaestroGenException) {
            echo("Error: ${e.message}", err = true)
        }
    }
}
