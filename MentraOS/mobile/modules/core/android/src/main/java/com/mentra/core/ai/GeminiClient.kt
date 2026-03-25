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
 * Google Gemini API client using the generateContent REST endpoint.
 * Free tier: 10 RPM for Gemini 2.5 Flash, ~1000 RPD.
 * API key from https://ai.google.dev
 */
class GeminiClient(private var apiKey: String = "") : LLMClient {

    override val providerName = "gemini"

    private val model = "gemini-2.5-flash-preview-05-20"
    private val baseUrl = "https://generativelanguage.googleapis.com/v1beta/models"

    fun setApiKey(key: String) {
        apiKey = key
    }

    override fun isConfigured(): Boolean = apiKey.isNotBlank()

    override fun sendMessage(
        prompt: String,
        history: List<LLMClient.Message>,
        systemPrompt: String?
    ): String {
        if (apiKey.isBlank()) return "Gemini API key not configured. Add it in AI settings."

        return try {
            val requestBody = buildRequestBody(prompt, history, systemPrompt)
            val url = URL("$baseUrl/$model:generateContent?key=$apiKey")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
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
                Bridge.log("GeminiClient: HTTP ${conn.responseCode}: $errorBody")
                conn.disconnect()
                return "Error: Gemini API returned ${conn.responseCode}"
            }

            val reader = BufferedReader(InputStreamReader(conn.inputStream))
            val response = reader.readText()
            reader.close()
            conn.disconnect()

            parseResponse(response)
        } catch (e: Exception) {
            Bridge.log("GeminiClient: Error: ${e.message}")
            "Error communicating with Gemini: ${e.message}"
        }
    }

    private fun buildRequestBody(
        prompt: String,
        history: List<LLMClient.Message>,
        systemPrompt: String?
    ): JSONObject {
        val body = JSONObject()

        // System instruction
        if (!systemPrompt.isNullOrBlank()) {
            val systemObj = JSONObject()
            val parts = JSONArray().put(JSONObject().put("text", systemPrompt))
            systemObj.put("parts", parts)
            body.put("system_instruction", systemObj)
        }

        // Contents: history + current prompt
        val contents = JSONArray()
        for (msg in history) {
            val role = if (msg.role == "assistant") "model" else "user"
            val content = JSONObject()
            content.put("role", role)
            content.put("parts", JSONArray().put(JSONObject().put("text", msg.content)))
            contents.put(content)
        }

        val userContent = JSONObject()
        userContent.put("role", "user")
        userContent.put("parts", JSONArray().put(JSONObject().put("text", prompt)))
        contents.put(userContent)

        body.put("contents", contents)

        // Generation config
        val config = JSONObject()
        config.put("maxOutputTokens", 500)
        config.put("temperature", 0.7)
        body.put("generationConfig", config)

        return body
    }

    private fun parseResponse(response: String): String {
        val json = JSONObject(response)
        val candidates = json.optJSONArray("candidates") ?: return "No response from Gemini"
        if (candidates.length() == 0) return "Empty response from Gemini"

        val content = candidates.getJSONObject(0).optJSONObject("content")
            ?: return "No content in response"
        val parts = content.optJSONArray("parts") ?: return "No parts in response"
        if (parts.length() == 0) return "Empty parts in response"

        return parts.getJSONObject(0).optString("text", "No text in response")
    }
}
