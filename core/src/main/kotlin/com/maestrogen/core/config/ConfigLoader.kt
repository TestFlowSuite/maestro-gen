package com.maestrogen.core.config

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.maestrogen.core.util.MaestroGenException
import org.slf4j.LoggerFactory
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText

object ConfigLoader {
    private val logger = LoggerFactory.getLogger(ConfigLoader::class.java)
    private val yaml = Yaml(configuration = YamlConfiguration(strictMode = false))

    private val CONFIG_FILE_NAMES = listOf(".maestro-gen.yml", ".maestro-gen.yaml")

    fun load(
        cliOverrides: Map<String, String> = emptyMap(),
        repoPath: Path = Path.of(".")
    ): MaestroGenConfig {
        val fileConfig = loadFromFile(repoPath)
        val envConfig = loadFromEnv()
        return merge(fileConfig, envConfig, cliOverrides)
    }

    private fun loadFromFile(repoPath: Path): MaestroGenConfig? {
        for (name in CONFIG_FILE_NAMES) {
            val configPath = repoPath.resolve(name)
            if (configPath.exists()) {
                logger.debug("Loading config from {}", configPath)
                return try {
                    yaml.decodeFromString(MaestroGenConfig.serializer(), configPath.readText())
                } catch (e: Exception) {
                    throw MaestroGenException.ConfigurationError(
                        "Failed to parse config file $configPath: ${e.message}", e
                    )
                }
            }
        }
        logger.debug("No config file found in {}", repoPath)
        return null
    }

    private fun loadFromEnv(): Map<String, String> {
        val envMap = mutableMapOf<String, String>()
        val mappings = mapOf(
            "MAESTRO_GEN_PROVIDER" to "provider",
            "MAESTRO_GEN_MODEL" to "model",
            "MAESTRO_GEN_API_KEY" to "api_key",
            "MAESTRO_GEN_BASE_URL" to "base_url",
            "MAESTRO_GEN_API_VERSION" to "api_version",
            "MAESTRO_GEN_BASE_REF" to "base_ref",
            "MAESTRO_GEN_HEAD_REF" to "head_ref",
            "MAESTRO_GEN_OUTPUT_DIR" to "output_dir",
            "MAESTRO_GEN_DELIVERY" to "delivery",
            "MAESTRO_GEN_MAX_TESTS" to "max_tests_per_run",
            "MAESTRO_GEN_TOKEN_BUDGET" to "token_budget",
            "MAESTRO_GEN_APP_ID" to "app_id",
            "MAESTRO_GEN_LAUNCHER_ACTIVITY" to "launcher_activity",
            // GitHub Action INPUT_ prefix
            "INPUT_PROVIDER" to "provider",
            "INPUT_MODEL" to "model",
            "INPUT_API_KEY" to "api_key",
            "INPUT_BASE_URL" to "base_url",
            "INPUT_API_VERSION" to "api_version",
            "INPUT_BASE_REF" to "base_ref",
            "INPUT_HEAD_REF" to "head_ref",
            "INPUT_OUTPUT_DIR" to "output_dir",
            "INPUT_DELIVERY" to "delivery",
            "INPUT_MAX_TESTS" to "max_tests_per_run",
            "INPUT_APP_ID" to "app_id"
        )
        for ((envKey, configKey) in mappings) {
            System.getenv(envKey)?.takeIf { it.isNotBlank() }?.let {
                envMap[configKey] = it
            }
        }
        return envMap
    }

    private fun merge(
        fileConfig: MaestroGenConfig?,
        envVars: Map<String, String>,
        cliOverrides: Map<String, String>
    ): MaestroGenConfig {
        val base = fileConfig ?: MaestroGenConfig()
        // env overrides file, CLI overrides env
        val merged = envVars + cliOverrides

        return base.copy(
            provider = merged["provider"]?.let { parseProvider(it) } ?: base.provider,
            model = merged["model"] ?: base.model,
            apiKey = merged["api_key"] ?: base.apiKey,
            baseUrl = merged["base_url"] ?: base.baseUrl,
            apiVersion = merged["api_version"] ?: base.apiVersion,
            baseRef = merged["base_ref"] ?: base.baseRef,
            headRef = merged["head_ref"] ?: base.headRef,
            repoPath = merged["repo_path"] ?: base.repoPath,
            outputDir = merged["output_dir"] ?: base.outputDir,
            delivery = merged["delivery"]?.let { parseDelivery(it) } ?: base.delivery,
            branchName = merged["branch_name"] ?: base.branchName,
            prTitle = merged["pr_title"] ?: base.prTitle,
            maxTestsPerRun = merged["max_tests_per_run"]?.toIntOrNull() ?: base.maxTestsPerRun,
            maxParallel = merged["max_parallel"]?.toIntOrNull() ?: base.maxParallel,
            tokenBudget = merged["token_budget"]?.toIntOrNull() ?: base.tokenBudget,
            accessibilityChecks = merged["accessibility_checks"]?.toBooleanStrictOrNull() ?: base.accessibilityChecks,
            screenshots = merged["screenshots"]?.toBooleanStrictOrNull() ?: base.screenshots,
            apiMocks = merged["api_mocks"]?.toBooleanStrictOrNull() ?: base.apiMocks,
            fixtureThreshold = merged["fixture_threshold"]?.toIntOrNull() ?: base.fixtureThreshold,
            appId = merged["app_id"] ?: base.appId,
            launcherActivity = merged["launcher_activity"] ?: base.launcherActivity,
            verbose = merged["verbose"]?.toBooleanStrictOrNull() ?: base.verbose,
            dryRun = merged["dry_run"]?.toBooleanStrictOrNull() ?: base.dryRun
        )
    }

    private fun parseProvider(value: String): LlmProviderType = when (value.lowercase()) {
        "anthropic" -> LlmProviderType.ANTHROPIC
        "openai" -> LlmProviderType.OPENAI
        "azure" -> LlmProviderType.AZURE
        "custom" -> LlmProviderType.CUSTOM
        else -> throw MaestroGenException.ConfigurationError("Unknown provider: $value")
    }

    private fun parseDelivery(value: String): DeliveryMode = when (value.lowercase()) {
        "local" -> DeliveryMode.LOCAL
        "commit" -> DeliveryMode.COMMIT
        "pr" -> DeliveryMode.PR
        else -> throw MaestroGenException.ConfigurationError("Unknown delivery mode: $value")
    }
}
