package com.mentra.core.ai

import com.mentra.core.Bridge
import com.mentra.core.CoreManager
import com.mentra.core.GlassesStore
import com.mentra.core.hebrew.HebrewDisplayPipeline
import com.mentra.core.hebrew.HebrewTextRenderer
import com.mentra.core.sgcs.G1
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Manages the AI assistant pipeline:
 *   G1 mic (LC3 audio via 0xF1) -> ASR (Android SpeechRecognizer) -> LLM -> display on glasses
 *
 * Handles the Even AI protocol:
 *   0xF5 0x17 = start recording (long press left TouchBar)
 *   0xF5 0x18 = stop recording (release)
 *   0x0E 0x01 = enable G1 microphone
 *   0xF1      = audio data packets from G1 mic
 *
 * Responses are rendered as Hebrew-capable BMP via HebrewDisplayPipeline.
 */
class AIChatManager private constructor() {

    companion object {
        private const val TAG = "AIChatMgr"
        private const val MAX_HISTORY = 20

        @Volatile
        private var instance: AIChatManager? = null

        @JvmStatic
        fun getInstance(): AIChatManager {
            return instance ?: synchronized(this) {
                instance ?: AIChatManager().also { instance = it }
            }
        }
    }

    private val geminiClient = GeminiClient()
    private val groqClient = GroqClient()
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val renderer = HebrewTextRenderer()
    private val conversationHistory = CopyOnWriteArrayList<LLMClient.Message>()

    private var isActive = false
    private var isRecording = false
    private var audioBuffer = mutableListOf<ByteArray>()

    // Paged response state
    private var currentResponsePages: List<ByteArray> = emptyList()
    private var currentResponsePage = 0

    val isFeatureActive: Boolean get() = isActive

    fun activate() {
        isActive = true
        refreshApiKeys()
        Bridge.log("$TAG: AI assistant activated")
    }

    fun deactivate() {
        isActive = false
        isRecording = false
        audioBuffer.clear()
        Bridge.log("$TAG: AI assistant deactivated")
    }

    fun refreshApiKeys() {
        val provider = getProvider()
        val apiKey = getApiKey()
        when (provider) {
            "gemini" -> geminiClient.setApiKey(apiKey)
            "groq" -> groqClient.setApiKey(apiKey)
        }
    }

    // --- Even AI Protocol Handlers ---

    fun onAIStartRecording() {
        if (!isActive) return
        isRecording = true
        audioBuffer.clear()
        Bridge.log("$TAG: AI recording started (0xF5 0x17)")

        // Show "Listening..." on glasses
        executor.execute {
            HebrewDisplayPipeline.displayText("Listening...", 24f)
        }

        // Send mic enable command to G1
        val sgc = CoreManager.getInstance().sgc
        if (sgc is G1) {
            sgc.sendRawCommand(byteArrayOf(0x0E, 0x01))
            Bridge.log("$TAG: Sent 0x0E 0x01 to enable G1 mic")
        }
    }

    fun onAIStopRecording() {
        if (!isActive || !isRecording) return
        isRecording = false
        Bridge.log("$TAG: AI recording stopped (0xF5 0x18)")

        // Process audio -> ASR -> LLM -> display
        executor.execute {
            processAudioAndRespond()
        }
    }

    fun onAudioPacket(data: ByteArray) {
        if (!isRecording) return
        audioBuffer.add(data.copyOf())
    }

    // --- Text Query (from phone UI) ---

    fun sendTextQuery(text: String) {
        if (!isActive) return
        executor.execute {
            queryLLMAndDisplay(text)
        }
    }

    // --- Response Paging ---

    fun onNextPage() {
        if (currentResponsePages.isEmpty()) return
        if (currentResponsePage < currentResponsePages.size - 1) {
            currentResponsePage++
            sendBmpToGlasses(currentResponsePages[currentResponsePage])
        }
    }

    fun onPreviousPage() {
        if (currentResponsePages.isEmpty()) return
        if (currentResponsePage > 0) {
            currentResponsePage--
            sendBmpToGlasses(currentResponsePages[currentResponsePage])
        }
    }

    // --- Core Pipeline ---

    private fun processAudioAndRespond() {
        HebrewDisplayPipeline.displayText("Processing...", 20f)

        // For now, use Android's SpeechRecognizer would require main thread.
        // Placeholder: the audio capture infra is ready; ASR integration depends on
        // whether LC3 decoding is available. For phone-based testing, use sendTextQuery().
        val transcript = "[Voice input requires LC3 decoder -- use text input for now]"

        Bridge.log("$TAG: ASR transcript: $transcript")
        queryLLMAndDisplay(transcript)
    }

    private fun queryLLMAndDisplay(query: String) {
        HebrewDisplayPipeline.displayText("Thinking...", 20f)

        conversationHistory.add(LLMClient.Message("user", query))

        val client = getActiveClient()
        if (!client.isConfigured()) {
            HebrewDisplayPipeline.displayText("API key not set.\nGo to AI Settings on phone.", 18f)
            return
        }

        val systemPrompt = getSystemPrompt()
        val response = client.sendMessage(query, conversationHistory.toList(), systemPrompt)

        conversationHistory.add(LLMClient.Message("assistant", response))

        // Trim history
        while (conversationHistory.size > MAX_HISTORY) {
            conversationHistory.removeAt(0)
        }

        // Render response pages
        val pageCount = renderer.calculatePageCount("AI", response)
        val pages = mutableListOf<ByteArray>()
        for (i in 0 until pageCount) {
            val bmp = renderer.renderNotification("AI", getActiveClient().providerName.uppercase(), response, i, pageCount)
            if (bmp != null) pages.add(bmp)
        }

        currentResponsePages = pages
        currentResponsePage = 0

        if (pages.isNotEmpty()) {
            sendBmpToGlasses(pages[0])
        }

        Bridge.log("$TAG: AI response displayed ($pageCount pages)")
    }

    // --- Helpers ---

    private fun getActiveClient(): LLMClient {
        return when (getProvider()) {
            "groq" -> groqClient
            else -> geminiClient
        }
    }

    private fun getProvider(): String {
        return (GlassesStore.get("core", "ai_provider") as? String) ?: "gemini"
    }

    private fun getApiKey(): String {
        return (GlassesStore.get("core", "ai_api_key") as? String) ?: ""
    }

    private fun getSystemPrompt(): String {
        return (GlassesStore.get("core", "ai_system_prompt") as? String)
            ?: "You are a helpful assistant displayed on smart glasses. Keep responses concise (2-3 sentences max). The user may write in Hebrew or English."
    }

    private fun sendBmpToGlasses(bmpData: ByteArray) {
        val sgc = CoreManager.getInstance().sgc
        if (sgc is G1) {
            sgc.displayBitmapImage(bmpData)
        }
    }

    fun clearHistory() {
        conversationHistory.clear()
        currentResponsePages = emptyList()
        currentResponsePage = 0
    }

    fun getConversationSnapshot(): List<Map<String, String>> {
        return conversationHistory.map { mapOf("role" to it.role, "content" to it.content) }
    }
}
