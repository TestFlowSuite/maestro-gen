package com.maestrogen.core.config

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MaestroGenConfig(
    val provider: LlmProviderType = LlmProviderType.ANTHROPIC,
    val model: String? = null,
    @SerialName("api_key") val apiKey: String? = null,
    @SerialName("base_url") val baseUrl: String? = null,
    @SerialName("api_version") val apiVersion: String? = null,

    @SerialName("base_ref") val baseRef: String = "HEAD~1",
    @SerialName("head_ref") val headRef: String = "HEAD",
    @SerialName("repo_path") val repoPath: String = ".",

    @SerialName("output_dir") val outputDir: String = ".maestro/tests/generated",
    val delivery: DeliveryMode = DeliveryMode.LOCAL,
    @SerialName("branch_name") val branchName: String? = null,
    @SerialName("pr_title") val prTitle: String? = null,

    @SerialName("max_tests_per_run") val maxTestsPerRun: Int = 10,
    @SerialName("max_parallel") val maxParallel: Int = 3,
    @SerialName("token_budget") val tokenBudget: Int = 100_000,

    @SerialName("accessibility_checks") val accessibilityChecks: Boolean = true,
    val screenshots: Boolean = true,
    @SerialName("api_mocks") val apiMocks: Boolean = false,
    @SerialName("fixture_threshold") val fixtureThreshold: Int = 2,

    @SerialName("app_id") val appId: String? = null,
    @SerialName("launcher_activity") val launcherActivity: String? = null,

    val verbose: Boolean = false,
    @SerialName("dry_run") val dryRun: Boolean = false
) {
    val resolvedModel: String
        get() = model ?: when (provider) {
            LlmProviderType.ANTHROPIC -> "claude-sonnet-4-20250514"
            LlmProviderType.OPENAI -> "gpt-4o"
            LlmProviderType.AZURE -> "gpt-4o"
            LlmProviderType.CUSTOM -> "gpt-4o"
        }

    fun validate(): List<String> {
        val errors = mutableListOf<String>()
        if (apiKey.isNullOrBlank()) {
            errors.add("API key is required (set via --api-key, MAESTRO_GEN_API_KEY, or config file)")
        }
        if (provider == LlmProviderType.AZURE && baseUrl.isNullOrBlank()) {
            errors.add("Base URL is required for Azure provider (your Azure OpenAI endpoint)")
        }
        if (provider == LlmProviderType.CUSTOM && baseUrl.isNullOrBlank()) {
            errors.add("Base URL is required for custom LLM provider")
        }
        if (maxTestsPerRun < 1) {
            errors.add("max_tests_per_run must be at least 1")
        }
        if (maxParallel < 1) {
            errors.add("max_parallel must be at least 1")
        }
        return errors
    }
}

@Serializable
enum class LlmProviderType {
    @SerialName("anthropic") ANTHROPIC,
    @SerialName("openai") OPENAI,
    @SerialName("azure") AZURE,
    @SerialName("custom") CUSTOM
}

@Serializable
enum class DeliveryMode {
    @SerialName("local") LOCAL,
    @SerialName("commit") COMMIT,
    @SerialName("pr") PR
}
