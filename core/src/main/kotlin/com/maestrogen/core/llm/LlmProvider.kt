package com.maestrogen.core.llm

import kotlinx.serialization.Serializable

interface LlmProvider {
    val providerName: String
    suspend fun chat(request: LlmRequest): LlmResponse
    fun close()
}

@Serializable
data class LlmMessage(
    val role: String,
    val content: String
)

data class LlmRequest(
    val messages: List<LlmMessage>,
    val model: String,
    val maxTokens: Int = 4096,
    val temperature: Double = 0.2,
    val jsonMode: Boolean = false
)

data class LlmResponse(
    val content: String,
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val model: String = "",
    val finishReason: String = ""
)
