package com.maestrogen.core.llm

import com.maestrogen.core.util.MaestroGenException
import io.ktor.client.*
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

class AzureOpenAiProvider(
    private val apiKey: String,
    private val baseUrl: String,
    private val apiVersion: String = "2024-10-21"
) : LlmProvider {

    override val providerName = "azure"
    private val logger = LoggerFactory.getLogger(AzureOpenAiProvider::class.java)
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
        val messages = request.messages.map { msg ->
            AzureMessage(role = msg.role, content = msg.content)
        }

        val body = AzureRequest(
            messages = messages,
            maxTokens = request.maxTokens,
            temperature = request.temperature
        )

        // Azure endpoint: {base-url}/openai/deployments/{model}/chat/completions?api-version=...
        val endpoint = "${baseUrl.trimEnd('/')}/openai/deployments/${request.model}/chat/completions"

        return executeWithRetry(endpoint, body, maxRetries = 3)
    }

    private suspend fun executeWithRetry(endpoint: String, body: AzureRequest, maxRetries: Int): LlmResponse {
        var lastException: Throwable? = null

        for (attempt in 0..maxRetries) {
            if (attempt > 0) {
                val delayMs = minOf(1000L * (1 shl (attempt - 1)), 30_000L)
                logger.info("Retrying Azure OpenAI API call in ${delayMs}ms (attempt ${attempt + 1})")
                delay(delayMs)
            }

            try {
                val response: HttpResponse = client.post(endpoint) {
                    contentType(ContentType.Application.Json)
                    header("api-key", apiKey)
                    parameter("api-version", apiVersion)
                    setBody(body)
                }

                when (response.status.value) {
                    200 -> {
                        val azureResponse = json.decodeFromString<AzureResponse>(response.bodyAsText())
                        val choice = azureResponse.choices.firstOrNull()
                            ?: throw MaestroGenException.LlmError("No choices in Azure OpenAI response")

                        return LlmResponse(
                            content = choice.message.content ?: "",
                            inputTokens = azureResponse.usage?.promptTokens ?: 0,
                            outputTokens = azureResponse.usage?.completionTokens ?: 0,
                            model = azureResponse.model,
                            finishReason = choice.finishReason ?: ""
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
                            "Azure OpenAI server error ${response.status.value}: ${response.bodyAsText()}"
                        )
                        continue
                    }
                    else -> {
                        throw MaestroGenException.LlmError(
                            "Azure OpenAI API error ${response.status.value}: ${response.bodyAsText()}"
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
            ?: MaestroGenException.LlmError("Azure OpenAI API call failed after retries", lastException)
    }

    override fun close() {
        client.close()
    }
}

@Serializable
private data class AzureRequest(
    val messages: List<AzureMessage>,
    @SerialName("max_tokens") val maxTokens: Int,
    val temperature: Double
)

@Serializable
private data class AzureMessage(
    val role: String,
    val content: String
)

@Serializable
private data class AzureResponse(
    val id: String = "",
    val model: String = "",
    val choices: List<AzureChoice> = emptyList(),
    val usage: AzureUsage? = null
)

@Serializable
private data class AzureChoice(
    val message: AzureMessage = AzureMessage(role = "", content = ""),
    @SerialName("finish_reason") val finishReason: String? = null
)

@Serializable
private data class AzureUsage(
    @SerialName("prompt_tokens") val promptTokens: Int = 0,
    @SerialName("completion_tokens") val completionTokens: Int = 0
)
