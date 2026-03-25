package com.mentra.core.features

import com.mentra.core.Bridge
import com.mentra.core.CoreManager
import com.mentra.core.GlassesStore
import com.mentra.core.hebrew.HebrewDisplayPipeline
import com.mentra.core.hebrew.HebrewTextRenderer
import com.mentra.core.sgcs.G1

/**
 * Bridges MentraOS live captions to the Hebrew BMP pipeline.
 *
 * MentraOS captions already recognize Hebrew on the phone (via SherpaOnnx or cloud ASR).
 * The problem is that the default text display path uses 0x4E text commands which don't
 * support Hebrew glyphs on the G1 firmware.
 *
 * This bridge intercepts caption text when it contains Hebrew characters and re-renders
 * it as a 1-bit BMP using our HebrewTextRenderer, then sends the BMP instead of text.
 *
 * Integration: Call CaptionsHebrewBridge.interceptDisplayText() from CoreManager.displayText()
 * before calling sgc.sendTextWall(). If it returns true, the text was rendered as BMP and
 * the caller should skip the normal text path.
 */
object CaptionsHebrewBridge {

    private const val TAG = "CaptionsBridge"

    /**
     * Attempt to render text as Hebrew BMP if it contains Hebrew characters.
     * @return true if the text was handled (rendered as BMP), false to fall through to normal path
     */
    @JvmStatic
    fun interceptDisplayText(text: String): Boolean {
        if (!isEnabled()) return false
        if (!HebrewTextRenderer.containsHebrew(text)) return false

        // Render as BMP and send to G1
        Bridge.log("$TAG: Intercepting Hebrew text for BMP render: ${text.take(50)}...")
        HebrewDisplayPipeline.displayTranscription(text, isFinal = true)
        return true
    }

    /**
     * Render live (partial) transcription text.
     * Called frequently as ASR produces partial results.
     */
    @JvmStatic
    fun displayLiveCaption(text: String, isFinal: Boolean) {
        if (!isEnabled()) return
        if (!HebrewTextRenderer.containsHebrew(text) && !forceAllCaptions()) return

        HebrewDisplayPipeline.displayTranscription(text, isFinal)
    }

    private fun isEnabled(): Boolean {
        return GlassesStore.get("core", "hebrew_captions_enabled") as? Boolean ?: true
    }

    private fun forceAllCaptions(): Boolean {
        return GlassesStore.get("core", "hebrew_image_for_latin") as? Boolean ?: false
    }
}
