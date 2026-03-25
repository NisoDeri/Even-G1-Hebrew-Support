package com.mentra.core.ai

/**
 * Abstract interface for LLM API providers.
 * Implementations: GeminiClient, GroqClient.
 * Additional providers (Perplexity, OpenAI) can be added later.
 */
interface LLMClient {
    val providerName: String

    data class Message(val role: String, val content: String)

    /**
     * Send a message to the LLM and return the response text.
     * @param prompt The user's query
     * @param history Previous conversation messages for multi-turn
     * @param systemPrompt Optional system-level instruction
     */
    fun sendMessage(
        prompt: String,
        history: List<Message> = emptyList(),
        systemPrompt: String? = null
    ): String

    fun isConfigured(): Boolean
}
