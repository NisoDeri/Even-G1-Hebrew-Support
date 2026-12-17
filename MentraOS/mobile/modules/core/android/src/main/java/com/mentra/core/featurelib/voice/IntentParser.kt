package com.mentra.core.featurelib.voice

/** The result of parsing an utterance: which action to run and with what parameters. */
data class ParsedIntent(
    val actionId: String,
    val params: Map<String, Any?> = emptyMap(),
    /** 0..1; rules give 0.9 for a keyword + all params, less when guessing. */
    val confidence: Double = 0.9,
    val language: String = "en",
)

/** One rule-based matcher. Rules are tried in order; the highest confidence wins. */
fun interface IntentRule {
    fun match(u: Utterance): ParsedIntent?
}

/**
 * Rule-based Hebrew/English intent parser. It is the offline fast path; when no rule matches,
 * the caller can hand the utterance and [ActionRegistry.toJsonSchema] to the local LLM.
 */
class IntentParser(private val rules: List<IntentRule> = DefaultIntentRules.all) {

    fun parse(text: String): ParsedIntent? {
        val u = Utterance.of(text)
        if (u.tokens.isEmpty()) return null
        var best: ParsedIntent? = null
        for (r in rules) {
            val m = r.match(u) ?: continue
            if (best == null || m.confidence > best.confidence) best = m
        }
        return best?.copy(language = u.language)
    }

    fun withRules(extra: List<IntentRule>) = IntentParser(rules + extra)
}
