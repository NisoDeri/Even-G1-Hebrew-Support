package com.mentra.core.ai

import com.mentra.core.Bridge
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Groq API client using OpenAI-compatible chat completions endpoint.
 * Free tier: 30 RPM, 1K RPD for Llama 3.3 70B.
 * API key from https://console.groq.com
 */
class GroqClient(private var apiKey: String = "") : LLMClient {

    override val providerName = "groq"

    private val model = "llama-3.3-70b-versatile"
    private val baseUrl = "https://api.groq.com/openai/v1/chat/completions"

    fun setApiKey(key: String) {
        apiKey = key
    }

    override fun isConfigured(): Boolean = apiKey.isNotBlank()

    override fun sendMessage(
        prompt: String,
        history: List<LLMClient.Message>,
        systemPrompt: String?
    ): String {
        if (apiKey.isBlank()) return "Groq API key not configured. Add it in AI settings."

        return try {
            val requestBody = buildRequestBody(prompt, history, systemPrompt)
            val url = URL(baseUrl)
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Authorization", "Bearer $apiKey")
            conn.connectTimeout = 30000
            conn.readTimeout = 30000
            conn.doOutput = true

            val writer = OutputStreamWriter(conn.outputStream)
            writer.write(requestBody.toString())
            writer.flush()
            writer.close()

            if (conn.responseCode != 200) {
                val errorStream = conn.errorStream ?: conn.inputStream
                val errorBody = BufferedReader(InputStreamReader(errorStream)).readText()
                Bridge.log("GroqClient: HTTP ${conn.responseCode}: $errorBody")
                conn.disconnect()
                return "Error: Groq API returned ${conn.responseCode}"
            }

            val reader = BufferedReader(InputStreamReader(conn.inputStream))
            val response = reader.readText()
            reader.close()
            conn.disconnect()

            parseResponse(response)
        } catch (e: Exception) {
            Bridge.log("GroqClient: Error: ${e.message}")
            "Error communicating with Groq: ${e.message}"
        }
    }

    private fun buildRequestBody(
        prompt: String,
        history: List<LLMClient.Message>,
        systemPrompt: String?
    ): JSONObject {
        val body = JSONObject()
        body.put("model", model)
        body.put("max_tokens", 500)
        body.put("temperature", 0.7)

        val messages = JSONArray()

        if (!systemPrompt.isNullOrBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        }

        for (msg in history) {
            messages.put(JSONObject().put("role", msg.role).put("content", msg.content))
        }

        messages.put(JSONObject().put("role", "user").put("content", prompt))

        body.put("messages", messages)
        return body
    }

    private fun parseResponse(response: String): String {
        val json = JSONObject(response)
        val choices = json.optJSONArray("choices") ?: return "No response from Groq"
        if (choices.length() == 0) return "Empty response from Groq"

        val message = choices.getJSONObject(0).optJSONObject("message")
            ?: return "No message in response"
        return message.optString("content", "No content in response")
    }
}
