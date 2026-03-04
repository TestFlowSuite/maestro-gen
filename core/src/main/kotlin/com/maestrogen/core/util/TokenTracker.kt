package com.maestrogen.core.util

import org.slf4j.LoggerFactory

class TokenTracker {
    private val logger = LoggerFactory.getLogger(TokenTracker::class.java)

    data class Usage(
        val inputTokens: Int = 0,
        val outputTokens: Int = 0,
        val provider: String = "",
        val model: String = ""
    ) {
        val totalTokens: Int get() = inputTokens + outputTokens
    }

    private val usages = mutableListOf<Usage>()

    fun record(usage: Usage) {
        usages.add(usage)
    }

    val totalInputTokens: Int get() = usages.sumOf { it.inputTokens }
    val totalOutputTokens: Int get() = usages.sumOf { it.outputTokens }
    val totalTokens: Int get() = totalInputTokens + totalOutputTokens
    val callCount: Int get() = usages.size

    fun estimateCost(): Double {
        return usages.sumOf { usage ->
            val (inputRate, outputRate) = when {
                usage.model.contains("claude-3-5-sonnet") || usage.model.contains("claude-sonnet") ->
                    3.0 to 15.0
                usage.model.contains("claude-3-5-haiku") || usage.model.contains("claude-haiku") ->
                    0.25 to 1.25
                usage.model.contains("claude-3-opus") || usage.model.contains("claude-opus") ->
                    15.0 to 75.0
                usage.model.contains("gpt-4o-mini") ->
                    0.15 to 0.60
                usage.model.contains("gpt-4o") ->
                    2.50 to 10.0
                else -> 3.0 to 15.0 // default to sonnet-ish pricing
            }
            (usage.inputTokens / 1_000_000.0 * inputRate) +
                (usage.outputTokens / 1_000_000.0 * outputRate)
        }
    }

    fun printSummary() {
        logger.info("=== Token Usage Summary ===")
        logger.info("LLM calls: $callCount")
        logger.info("Input tokens: $totalInputTokens")
        logger.info("Output tokens: $totalOutputTokens")
        logger.info("Total tokens: $totalTokens")
        logger.info("Estimated cost: $${String.format("%.4f", estimateCost())}")
    }
}
