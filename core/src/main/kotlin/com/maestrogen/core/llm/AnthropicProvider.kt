package com.maestrogen.core.llm

import com.maestrogen.core.util.MaestroGenException
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.engine.cio.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

class AnthropicProvider(
    private val apiKey: String,
    private val baseUrl: String = "https://api.anthropic.com"
) : LlmProvider {

    override val providerName = "anthropic"
    private val logger = LoggerFactory.getLogger(AnthropicProvider::class.java)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client = HttpClient(CIO) {
        install(ContentNegotiation) {
            json(json)
        }
        engine {
            requestTimeout = 120_000
        }
    }

    override suspend fun chat(request: LlmRequest): LlmResponse {
        val systemMessage = request.messages.firstOrNull { it.role == "system" }?.content
        val userMessages = request.messages.filter { it.role != "system" }.map { msg ->
            AnthropicMessage(role = msg.role, content = msg.content)
        }

        val body = AnthropicRequest(
            model = request.model,
            maxTokens = request.maxTokens,
            system = systemMessage,
            messages = userMessages
        )

        return executeWithRetry(body, maxRetries = 3)
    }

    private suspend fun executeWithRetry(body: AnthropicRequest, maxRetries: Int): LlmResponse {
        var lastException: Throwable? = null

        for (attempt in 0..maxRetries) {
            if (attempt > 0) {
                val delayMs = minOf(1000L * (1 shl (attempt - 1)), 30_000L)
                logger.info("Retrying Anthropic API call in ${delayMs}ms (attempt ${attempt + 1})")
                delay(delayMs)
            }

            try {
                val response: HttpResponse = client.post("$baseUrl/v1/messages") {
                    contentType(ContentType.Application.Json)
                    header("x-api-key", apiKey)
                    header("anthropic-version", "2023-06-01")
                    setBody(body)
                }

                when (response.status.value) {
                    200 -> {
                        val anthropicResponse = json.decodeFromString<AnthropicResponse>(response.bodyAsText())
                        val text = anthropicResponse.content
                            .filter { it.type == "text" }
                            .joinToString("") { it.text ?: "" }

                        return LlmResponse(
                            content = text,
                            inputTokens = anthropicResponse.usage.inputTokens,
                            outputTokens = anthropicResponse.usage.outputTokens,
                            model = anthropicResponse.model,
                            finishReason = anthropicResponse.stopReason ?: ""
                        )
                    }
                    429 -> {
                        val retryAfter = response.headers["retry-after"]?.toIntOrNull()
                        lastException = MaestroGenException.LlmRateLimitError(retryAfter)
                        if (retryAfter != null && attempt < maxRetries) {
                            delay(retryAfter * 1000L)
                        }
                        continue
                    }
                    in 500..599 -> {
                        lastException = MaestroGenException.LlmError(
                            "Anthropic server error ${response.status.value}: ${response.bodyAsText()}"
                        )
                        continue
                    }
                    else -> {
                        throw MaestroGenException.LlmError(
                            "Anthropic API error ${response.status.value}: ${response.bodyAsText()}"
                        )
                    }
                }
            } catch (e: MaestroGenException) {
                throw e
            } catch (e: Exception) {
                lastException = e
                if (attempt == maxRetries) break
            }
        }

        throw lastException as? MaestroGenException
            ?: MaestroGenException.LlmError("Anthropic API call failed after retries", lastException)
    }

    override fun close() {
        client.close()
    }
}

@Serializable
private data class AnthropicRequest(
    val model: String,
    @SerialName("max_tokens") val maxTokens: Int,
    val system: String? = null,
    val messages: List<AnthropicMessage>
)

@Serializable
private data class AnthropicMessage(
    val role: String,
    val content: String
)

@Serializable
private data class AnthropicResponse(
    val id: String = "",
    val model: String = "",
    val content: List<AnthropicContentBlock> = emptyList(),
    val usage: AnthropicUsage = AnthropicUsage(),
    @SerialName("stop_reason") val stopReason: String? = null
)

@Serializable
private data class AnthropicContentBlock(
    val type: String = "text",
    val text: String? = null
)

@Serializable
private data class AnthropicUsage(
    @SerialName("input_tokens") val inputTokens: Int = 0,
    @SerialName("output_tokens") val outputTokens: Int = 0
)
