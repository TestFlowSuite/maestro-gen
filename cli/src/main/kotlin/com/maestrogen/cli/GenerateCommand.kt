package com.maestrogen.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.maestrogen.core.config.ConfigLoader
import com.maestrogen.core.git.CliGitOperations
import com.maestrogen.core.git.JGitOperations
import com.maestrogen.core.llm.LlmProviderFactory
import com.maestrogen.core.pipeline.PipelineBuilder
import com.maestrogen.core.util.MaestroGenException
import kotlinx.coroutines.runBlocking
import java.nio.file.Path

class GenerateCommand : CliktCommand(name = "generate") {
    override fun help(context: Context) = "Generate Maestro E2E tests from git diff"

    private val provider by option("--provider")
    private val model by option("--model")
    private val apiKey by option("--api-key", envvar = "MAESTRO_GEN_API_KEY")
    private val baseUrl by option("--base-url")
    private val apiVersion by option("--api-version")
    private val baseRef by option("--base").default("HEAD~1")
    private val headRef by option("--head").default("HEAD")
    private val repoPath by option("--repo").default(".")
    private val outputDir by option("--output", "-o")
    private val delivery by option("--delivery")
    private val maxTests by option("--max-tests")
    private val appId by option("--app-id")
    private val launcherActivity by option("--launcher")
    private val verbose by option("--verbose", "-v").flag()
    private val dryRun by option("--dry-run").flag()
    private val useCli by option("--use-cli-git").flag()

    override fun run() = runBlocking {
        try {
            val cliOverrides = buildMap {
                provider?.let { put("provider", it) }
                model?.let { put("model", it) }
                apiKey?.let { put("api_key", it) }
                baseUrl?.let { put("base_url", it) }
                apiVersion?.let { put("api_version", it) }
                put("base_ref", baseRef)
                put("head_ref", headRef)
                put("repo_path", repoPath)
                outputDir?.let { put("output_dir", it) }
                delivery?.let { put("delivery", it) }
                maxTests?.let { put("max_tests_per_run", it) }
                appId?.let { put("app_id", it) }
                launcherActivity?.let { put("launcher_activity", it) }
                if (verbose) put("verbose", "true")
                if (dryRun) put("dry_run", "true")
            }

            val config = ConfigLoader.load(cliOverrides, Path.of(repoPath))
            val errors = config.validate()
            if (errors.isNotEmpty()) {
                echo("Configuration errors:", err = true)
                errors.forEach { echo("  - $it", err = true) }
                return@runBlocking
            }

            val gitOps = if (useCli) CliGitOperations(Path.of(repoPath)) else JGitOperations(Path.of(repoPath))
            val llmProvider = LlmProviderFactory.create(config)

            try {
                val pipeline = PipelineBuilder.buildFullPipeline()
                val context = PipelineBuilder.createContext(config, llmProvider, gitOps)

                pipeline.execute(context)

                echo()
                echo("=== Generation Complete ===")
                echo("Tests generated: ${context.generatedTests.size}")
                context.deliveryResult?.let { result ->
                    echo("Files written: ${result.filesWritten.size}")
                    result.prUrl?.let { echo("PR: $it") }
                }
                echo("Token usage: ${context.tokenTracker.totalTokens}")
                echo("Estimated cost: $${String.format("%.4f", context.tokenTracker.estimateCost())}")

                if (context.warnings.isNotEmpty()) {
                    echo()
                    echo("Warnings:")
                    context.warnings.forEach { echo("  - $it") }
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
