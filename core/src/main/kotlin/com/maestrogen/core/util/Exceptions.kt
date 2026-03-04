package com.maestrogen.core.util

sealed class MaestroGenException(
    message: String,
    cause: Throwable? = null
) : RuntimeException(message, cause) {

    // Configuration errors
    class ConfigurationError(message: String, cause: Throwable? = null) :
        MaestroGenException("Configuration error: $message", cause)

    // Git operation errors
    class GitError(message: String, cause: Throwable? = null) :
        MaestroGenException("Git error: $message", cause)

    // Diff parsing errors
    class DiffParseError(message: String, cause: Throwable? = null) :
        MaestroGenException("Diff parse error: $message", cause)

    // LLM communication errors
    class LlmError(message: String, cause: Throwable? = null) :
        MaestroGenException("LLM error: $message", cause)

    class LlmRateLimitError(val retryAfterSeconds: Int? = null, cause: Throwable? = null) :
        MaestroGenException("LLM rate limited${retryAfterSeconds?.let { ", retry after ${it}s" } ?: ""}", cause)

    class LlmResponseParseError(message: String, val rawResponse: String, cause: Throwable? = null) :
        MaestroGenException("Failed to parse LLM response: $message", cause)

    // Pipeline errors
    class PipelineError(val stageName: String, message: String, cause: Throwable? = null) :
        MaestroGenException("Pipeline stage '$stageName' failed: $message", cause)

    // YAML validation errors
    class YamlValidationError(message: String, val yamlContent: String? = null) :
        MaestroGenException("YAML validation error: $message")

    // Delivery errors
    class DeliveryError(message: String, cause: Throwable? = null) :
        MaestroGenException("Delivery error: $message", cause)

    // Project detection errors
    class ProjectDetectionError(message: String, cause: Throwable? = null) :
        MaestroGenException("Project detection error: $message", cause)

    // Token budget exceeded
    class TokenBudgetExceeded(val estimatedTokens: Int, val budget: Int) :
        MaestroGenException("Estimated token count ($estimatedTokens) exceeds budget ($budget)")
}
