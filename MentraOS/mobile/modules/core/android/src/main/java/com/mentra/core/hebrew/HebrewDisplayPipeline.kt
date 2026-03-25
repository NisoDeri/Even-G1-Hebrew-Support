package com.mentra.core.hebrew

import com.mentra.core.Bridge
import com.mentra.core.CoreManager
import com.mentra.core.sgcs.G1

/**
 * Unified entry point for all Hebrew display operations on the G1 glasses.
 * All features that need to render Hebrew text as bitmaps should go through this pipeline.
 *
 * CURRENT (V1):
 *   - Notification mirroring via HebrewNotificationManager
 *   - Arbitrary text display via sendText()
 *
 * FUTURE HOOKS:
 *   - Navigation guidance (step-by-step Hebrew directions)
 *   - Live transcription display (Hebrew ASR results)
 *   - Even AI responses in Hebrew
 *   - Hebrew dashboard (time, calendar, now playing)
 *
 * Architecture:
 *   [Data Source] → HebrewDisplayPipeline → HebrewTextRenderer → BMP bytes → G1.displayBitmapImage()
 */
object HebrewDisplayPipeline {

    private val renderer = HebrewTextRenderer()

    /**
     * Display arbitrary text on the glasses. The simplest entry point.
     */
    fun displayText(text: String, fontSize: Float = 20f) {
        val bmpData = renderer.renderPlainText(text, fontSize) ?: return
        sendToG1(bmpData)
    }

    /**
     * Display a structured notification (with app name, title, body).
     */
    fun displayNotification(appName: String, title: String, body: String, page: Int = 0, totalPages: Int = 1) {
        val bmpData = renderer.renderNotification(appName, title, body, page, totalPages) ?: return
        sendToG1(bmpData)
    }

    // --- FUTURE: Navigation ---

    /**
     * STUB: Display a navigation instruction on the glasses.
     *
     * Future implementation will receive step-by-step directions from a
     * navigation source (Google Maps intent, Waze, etc.), format them with
     * an arrow icon and Hebrew street name, render via the BMP pipeline,
     * and push to the G1.
     *
     * Module location: com.mentra.core.hebrew.navigation.HebrewNavigationManager
     * Integration: Listen for navigation notifications or use a bound service
     *              to a nav app; parse instruction text; call displayText() or
     *              a custom renderer with direction icons.
     */
    fun displayNavigationStep(instruction: String, distanceMeters: Int, icon: String = "arrow_right") {
        val text = "$instruction\n${distanceMeters}מ'"
        displayText(text, 22f)
    }

    // --- FUTURE: Live Transcription ---

    /**
     * STUB: Display live transcription text on the glasses.
     *
     * Future implementation will receive partial/final transcription results
     * from the ASR pipeline (Sherpa-ONNX local or cloud ASR), render the
     * latest transcript as a BMP, and push to the G1.
     *
     * Module location: com.mentra.core.hebrew.transcription.HebrewTranscriptionDisplay
     * Integration: Hook into CoreManager.handlePcm() → transcriber → onPartialResult/onFinalResult
     *              → HebrewTranscriptionDisplay.update(text, isFinal)
     *              → HebrewDisplayPipeline.displayText(text)
     */
    fun displayTranscription(text: String, isFinal: Boolean) {
        val prefix = if (isFinal) "" else "... "
        displayText("$prefix$text", 18f)
    }

    // --- FUTURE: Even AI Chat ---

    /**
     * STUB: Display an AI response in Hebrew on the glasses.
     *
     * Future implementation will:
     * 1. Use Even AI protocol (0xF5 0x17 start, 0x0E mic enable, 0xF1 audio capture)
     * 2. Send audio to ASR (local or cloud)
     * 3. Send transcript to LLM
     * 4. Render LLM response in Hebrew via BMP pipeline
     *
     * Module location: com.mentra.core.hebrew.ai.HebrewAIChatManager
     * Integration: Intercept 0xF5 0x17 in G1.java → start mic recording →
     *              on 0xF5 0x18 stop → ASR → LLM → displayAIResponse(response)
     *              Use 0x4E for Latin responses or BMP for Hebrew.
     */
    fun displayAIResponse(response: String, pageIndex: Int = 0, totalPages: Int = 1) {
        displayNotification("AI", "Response", response, pageIndex, totalPages)
    }

    // --- FUTURE: Dashboard ---

    /**
     * STUB: Display a Hebrew dashboard with time, calendar, now playing, etc.
     *
     * Future implementation will periodically render a dashboard bitmap combining:
     * - Current time (Hebrew locale)
     * - Next calendar event (title in Hebrew)
     * - Now playing track info
     * - Weather, battery, etc.
     *
     * Module location: com.mentra.core.hebrew.dashboard.HebrewDashboardManager
     * Integration: Triggered on head-up gesture (0xF5 0x02) when dashboard mode is active.
     *              Uses a periodic timer to refresh the dashboard content.
     *              Renders via HebrewTextRenderer.renderPlainText() with a custom layout.
     */
    fun displayDashboard(time: String, calendarEvent: String?, nowPlaying: String?) {
        val lines = mutableListOf(time)
        calendarEvent?.let { lines.add(it) }
        nowPlaying?.let { lines.add("♪ $it") }
        displayText(lines.joinToString("\n"), 20f)
    }

    // --- Internal ---

    private fun sendToG1(bmpData: ByteArray) {
        val sgc = CoreManager.getInstance().sgc
        if (sgc is G1) {
            sgc.displayBitmapImage(bmpData)
        } else {
            Bridge.log("HebrewPipeline: SGC is not G1, cannot display")
        }
    }
}
