package com.maestrogen.core.llm

import com.maestrogen.core.config.LlmProviderType
import com.maestrogen.core.config.MaestroGenConfig
import com.maestrogen.core.util.MaestroGenException

object LlmProviderFactory {

    fun create(config: MaestroGenConfig): LlmProvider {
        val apiKey = config.apiKey
            ?: throw MaestroGenException.ConfigurationError("API key is required")

        return when (config.provider) {
            LlmProviderType.ANTHROPIC -> AnthropicProvider(apiKey)
            LlmProviderType.OPENAI -> OpenAiProvider(apiKey)
            LlmProviderType.AZURE -> AzureOpenAiProvider(
                apiKey = apiKey,
                baseUrl = config.baseUrl
                    ?: throw MaestroGenException.ConfigurationError("Base URL is required for Azure provider"),
                apiVersion = config.apiVersion ?: "2024-10-21"
            )
            LlmProviderType.CUSTOM -> OpenAiProvider(
                apiKey = apiKey,
                baseUrl = config.baseUrl
                    ?: throw MaestroGenException.ConfigurationError("Base URL is required for custom provider")
            )
        }
    }
}
