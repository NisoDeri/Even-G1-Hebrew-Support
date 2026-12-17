package com.mentra.core.features

import com.mentra.core.Bridge
import com.mentra.core.display.DisplayArbiter.Owner
import com.mentra.core.hebrew.HebrewDisplayPipeline
import com.mentra.core.hebrew.HebrewTextRenderer

/**
 * Shows translation results on the glasses through the Hebrew BMP pipeline (the G1 firmware
 * font has no Hebrew glyphs). Owner TRANSLATE is throttled by the arbiter and the screen is
 * released 15 s after the last result.
 */
object TranslateHebrewBridge {

    private const val TAG = "TranslateBridge"
    private const val SHOW_MS = 15_000L

    @JvmStatic
    fun displayTranslation(sourceText: String, translatedText: String, sourceLang: String, targetLang: String) {
        Bridge.log("$TAG: Displaying translation $sourceLang->$targetLang")
        val text = "${sourceLang.uppercase()} → ${targetLang.uppercase()}\n$translatedText"
        HebrewDisplayPipeline.showTransient(Owner.TRANSLATE, text, 20f, SHOW_MS)
    }

    @JvmStatic
    fun interceptTranslationDisplay(text: String): Boolean {
        if (!HebrewTextRenderer.containsHebrew(text)) return false
        HebrewDisplayPipeline.showTransient(Owner.TRANSLATE, text, 20f, SHOW_MS)
        return true
    }
}
