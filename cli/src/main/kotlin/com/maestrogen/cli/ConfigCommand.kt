package com.maestrogen.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.maestrogen.core.config.ConfigLoader
import java.nio.file.Path

class ConfigCommand : CliktCommand(name = "config") {
    override fun help(context: Context) = "Show resolved configuration"

    private val repoPath by option("--repo").default(".")

    override fun run() {
        val config = ConfigLoader.load(repoPath = Path.of(repoPath))

        echo("=== Resolved Configuration ===")
        echo("Provider:        ${config.provider}")
        echo("Model:           ${config.resolvedModel}")
        echo("API Key:         ${if (config.apiKey.isNullOrBlank()) "(not set)" else "****${config.apiKey!!.takeLast(4)}"}")
        echo("Base URL:        ${config.baseUrl ?: "(default)"}")
        echo()
        echo("Base Ref:        ${config.baseRef}")
        echo("Head Ref:        ${config.headRef}")
        echo("Repo Path:       ${config.repoPath}")
        echo()
        echo("Output Dir:      ${config.outputDir}")
        echo("Delivery:        ${config.delivery}")
        echo("Max Tests:       ${config.maxTestsPerRun}")
        echo("Max Parallel:    ${config.maxParallel}")
        echo("Token Budget:    ${config.tokenBudget}")
        echo()
        echo("App ID:          ${config.appId ?: "(auto-detect)"}")
        echo("Launcher:        ${config.launcherActivity ?: "(auto-detect)"}")
        echo()
        echo("Accessibility:   ${config.accessibilityChecks}")
        echo("Screenshots:     ${config.screenshots}")
        echo("API Mocks:       ${config.apiMocks}")
        echo("Fixture Thresh:  ${config.fixtureThreshold}")
        echo()
        echo("Verbose:         ${config.verbose}")
        echo("Dry Run:         ${config.dryRun}")

        val errors = config.validate()
        if (errors.isNotEmpty()) {
            echo()
            echo("Validation errors:")
            errors.forEach { echo("  - $it") }
        }
    }
}
