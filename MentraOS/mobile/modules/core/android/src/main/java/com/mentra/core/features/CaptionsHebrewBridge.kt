package com.mentra.core.features

import com.mentra.core.Bridge
import com.mentra.core.GlassesStore
import com.mentra.core.hebrew.HebrewDisplayPipeline
import com.mentra.core.hebrew.HebrewTextRenderer

/**
 * Bridges live captions to the Hebrew BMP pipeline (the firmware's 0x4E text has no Hebrew).
 *
 * Review bug 9: every ASR partial used to become a full BMP transfer (~0.5 s and one flash
 * write each), so a backlog built up. Now identical text is skipped here and the arbiter
 * sends at most one CAPTIONS frame per 2 s, always the latest.
 */
object CaptionsHebrewBridge {

    private const val TAG = "CaptionsBridge"

    @Volatile private var lastText = ""

    /**
     * Render text as a Hebrew BMP if it contains Hebrew.
     * @return true if handled (caller skips the native 0x4E text path)
     */
    @JvmStatic
    fun interceptDisplayText(text: String): Boolean {
        if (!isEnabled()) return false
        if (!HebrewTextRenderer.containsHebrew(text)) return false
        show(text, isFinal = true)
        return true
    }

    /** Live (partial) transcription text, called as often as the ASR produces results. */
    @JvmStatic
    fun displayLiveCaption(text: String, isFinal: Boolean) {
        if (!isEnabled()) return
        if (!HebrewTextRenderer.containsHebrew(text) && !forceAllCaptions()) return
        show(text, isFinal)
    }

    private fun show(text: String, isFinal: Boolean) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed == lastText) return
        lastText = trimmed
        Bridge.log("$TAG: caption (${if (isFinal) "final" else "partial"}): ${trimmed.take(40)}")
        HebrewDisplayPipeline.displayTranscription(trimmed, isFinal)
    }

    private fun isEnabled(): Boolean {
        return GlassesStore.get("core", "hebrew_captions_enabled") as? Boolean ?: true
    }

    private fun forceAllCaptions(): Boolean {
        return GlassesStore.get("core", "hebrew_image_for_latin") as? Boolean ?: false
    }
}
