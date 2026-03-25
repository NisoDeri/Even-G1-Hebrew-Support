package com.mentra.core.features

import com.mentra.core.Bridge
import com.mentra.core.hebrew.HebrewDisplayPipeline
import com.mentra.core.hebrew.HebrewTextRenderer

/**
 * Bridges MentraOS translate feature to the Hebrew BMP pipeline.
 *
 * MentraOS has a translate feature but cannot display Hebrew results on the glasses
 * because the G1 firmware lacks Hebrew font support. This bridge intercepts translation
 * results and renders them as BMP via our Hebrew pipeline.
 *
 * Integration: Hook into the translate display path in CoreManager. When a translated
 * text result contains Hebrew, render via BMP instead of 0x4E text.
 *
 * For future ML Kit offline translation:
 * - Add implementation 'com.google.mlkit:translate:17.0.x' to build.gradle
 * - Download language models on-demand (Hebrew, English, etc.)
 * - Translate captured text and display result
 */
object TranslateHebrewBridge {

    private const val TAG = "TranslateBridge"

    /**
     * Display a translation result on the glasses, using BMP if it contains Hebrew.
     *
     * @param sourceText The original text
     * @param translatedText The translated result
     * @param sourceLang Source language code
     * @param targetLang Target language code
     */
    @JvmStatic
    fun displayTranslation(sourceText: String, translatedText: String, sourceLang: String, targetLang: String) {
        Bridge.log("$TAG: Displaying translation $sourceLang->$targetLang")

        val hasHebrew = HebrewTextRenderer.containsHebrew(translatedText)
            || HebrewTextRenderer.containsHebrew(sourceText)

        if (hasHebrew) {
            val displayText = "$sourceLang \u2192 $targetLang\n\n$translatedText"
            HebrewDisplayPipeline.displayText(displayText, 18f)
        } else {
            HebrewDisplayPipeline.displayText("$sourceLang \u2192 $targetLang\n\n$translatedText", 18f)
        }
    }

    /**
     * Intercept text display and check if it looks like a translation result.
     * Can be called from CoreManager.displayText() as an additional filter.
     */
    @JvmStatic
    fun interceptTranslationDisplay(text: String): Boolean {
        if (!HebrewTextRenderer.containsHebrew(text)) return false

        HebrewDisplayPipeline.displayText(text, 18f)
        return true
    }
}
