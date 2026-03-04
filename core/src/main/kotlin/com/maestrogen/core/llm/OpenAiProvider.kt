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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.slf4j.LoggerFactory

class OpenAiProvider(
    private val apiKey: String,
    private val baseUrl: String = "https://api.openai.com"
) : LlmProvider {

    override val providerName = "openai"
    private val logger = LoggerFactory.getLogger(OpenAiProvider::class.java)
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
            OpenAiMessage(role = msg.role, content = msg.content)
        }

        val body = OpenAiRequest(
            model = request.model,
            messages = messages,
            maxTokens = request.maxTokens,
            temperature = request.temperature,
            responseFormat = if (request.jsonMode) {
                json.parseToJsonElement("""{"type":"json_object"}""").jsonObject
            } else null
        )

        return executeWithRetry(body, maxRetries = 3)
    }

    private suspend fun executeWithRetry(body: OpenAiRequest, maxRetries: Int): LlmResponse {
        var lastException: Throwable? = null

        for (attempt in 0..maxRetries) {
            if (attempt > 0) {
                val delayMs = minOf(1000L * (1 shl (attempt - 1)), 30_000L)
                logger.info("Retrying OpenAI API call in ${delayMs}ms (attempt ${attempt + 1})")
                delay(delayMs)
            }

            try {
                val response: HttpResponse = client.post("$baseUrl/v1/chat/completions") {
                    contentType(ContentType.Application.Json)
                    header("Authorization", "Bearer $apiKey")
                    setBody(body)
                }

                when (response.status.value) {
                    200 -> {
                        val openAiResponse = json.decodeFromString<OpenAiResponse>(response.bodyAsText())
                        val choice = openAiResponse.choices.firstOrNull()
                            ?: throw MaestroGenException.LlmError("No choices in OpenAI response")

                        return LlmResponse(
                            content = choice.message.content ?: "",
                            inputTokens = openAiResponse.usage?.promptTokens ?: 0,
                            outputTokens = openAiResponse.usage?.completionTokens ?: 0,
                            model = openAiResponse.model,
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
                            "OpenAI server error ${response.status.value}: ${response.bodyAsText()}"
                        )
                        continue
                    }
                    else -> {
                        throw MaestroGenException.LlmError(
                            "OpenAI API error ${response.status.value}: ${response.bodyAsText()}"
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
            ?: MaestroGenException.LlmError("OpenAI API call failed after retries", lastException)
    }

    override fun close() {
        client.close()
    }
}

@Serializable
private data class OpenAiRequest(
    val model: String,
    val messages: List<OpenAiMessage>,
    @SerialName("max_tokens") val maxTokens: Int,
    val temperature: Double,
    @SerialName("response_format") val responseFormat: JsonObject? = null
)

@Serializable
private data class OpenAiMessage(
    val role: String,
    val content: String
)

@Serializable
private data class OpenAiResponse(
    val id: String = "",
    val model: String = "",
    val choices: List<OpenAiChoice> = emptyList(),
    val usage: OpenAiUsage? = null
)

@Serializable
private data class OpenAiChoice(
    val message: OpenAiMessage = OpenAiMessage(role = "", content = ""),
    @SerialName("finish_reason") val finishReason: String? = null
)

@Serializable
private data class OpenAiUsage(
    @SerialName("prompt_tokens") val promptTokens: Int = 0,
    @SerialName("completion_tokens") val completionTokens: Int = 0
)
