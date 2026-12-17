package com.mentra.core.featurelib.voice

/**
 * Reads numbers written as digits or as Hebrew/English words from a token list.
 * Covers what people say to a timer: 0–999, "עשרים וחמש", "חמש עשרה", "twenty five", "2.5".
 */
object NumberWords {

    data class NumberMatch(val value: Double, val consumed: Int)

    private val HE_UNITS = mapOf(
        "אפס" to 0, "אחת" to 1, "אחד" to 1,
        "שתיים" to 2, "שתים" to 2, "שניים" to 2, "שנים" to 2, "שתי" to 2, "שני" to 2,
        "שלוש" to 3, "שלושה" to 3, "שלש" to 3, "שלשה" to 3,
        "ארבע" to 4, "ארבעה" to 4,
        "חמש" to 5, "חמישה" to 5, "חמשה" to 5,
        "שש" to 6, "שישה" to 6, "ששה" to 6,
        "שבע" to 7, "שבעה" to 7,
        "שמונה" to 8,
        "תשע" to 9, "תשעה" to 9,
    )
    private val HE_TEN = setOf("עשר", "עשרה")
    private val HE_TENS = mapOf(
        "עשרים" to 20, "שלושים" to 30, "שלשים" to 30, "ארבעים" to 40, "חמישים" to 50,
        "שישים" to 60, "ששים" to 60, "שבעים" to 70, "שמונים" to 80, "תשעים" to 90,
    )
    private val HE_HUNDREDS = mapOf("מאה" to 100, "מאתיים" to 200)

    private val EN_SMALL = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6,
        "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12,
        "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16, "seventeen" to 17,
        "eighteen" to 18, "nineteen" to 19,
    )
    private val EN_TENS = mapOf(
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50,
        "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90,
    )

    /** Hebrew prefixes allowed on the first number word: and, to, in, the ("ועשר", "לחמש", "בעשר"). */
    private const val FIRST_PREFIXES = "ולבה"

    private fun heLookup(token: String, allowPrefix: Boolean, table: Map<String, Int>): Int? {
        table[token]?.let { return it }
        if (allowPrefix && token.length > 2 && token[0] in FIRST_PREFIXES) table[token.substring(1)]?.let { return it }
        return null
    }

    private fun isHeTen(token: String, allowPrefix: Boolean): Boolean =
        token in HE_TEN || (allowPrefix && token.length > 2 && token[0] in FIRST_PREFIXES && token.substring(1) in HE_TEN)

    /** Parses a number starting at [i]. Returns null when tokens[i] does not start a number. */
    fun parseAt(tokens: List<String>, i: Int): NumberMatch? {
        if (i !in tokens.indices) return null
        val t = tokens[i]
        t.toDoubleOrNull()?.let { return NumberMatch(it, 1) }
        // "ל10" / "ב10" (hyphen already split) or "10ד" are not handled; digits after a Hebrew prefix:
        if (t.length > 1 && t[0] in FIRST_PREFIXES && t.substring(1).toDoubleOrNull() != null) {
            return NumberMatch(t.substring(1).toDouble(), 1)
        }
        return parseHebrew(tokens, i) ?: parseEnglish(tokens, i)
    }

    private fun parseHebrew(tokens: List<String>, i: Int): NumberMatch? {
        var pos = i
        var total = 0
        var first = true

        heLookup(tokens[pos], first, HE_HUNDREDS)?.let { h ->
            total += h; pos++; first = false
            // "מאה ו..." continues with tens/units carrying the ו prefix
        }
        if (pos < tokens.size) {
            val tens = heLookup(tokens[pos], true, HE_TENS)
            if (tens != null && (first || tokens[pos].startsWith("ו"))) {
                total += tens; pos++; first = false
                if (pos < tokens.size && tokens[pos].startsWith("ו")) {
                    val u = HE_UNITS[tokens[pos].substring(1)]
                    if (u != null && u > 0) { total += u; pos++ }
                }
                return NumberMatch(total.toDouble(), pos - i)
            }
        }
        if (pos < tokens.size) {
            val allowPrefix = first || tokens[pos].startsWith("ו")
            val unit = heLookup(tokens[pos], allowPrefix, HE_UNITS)
            if (unit != null) {
                pos++
                if (pos < tokens.size && tokens[pos] in HE_TEN && unit in 1..9) {
                    pos++
                    return NumberMatch((total + 10 + unit).toDouble(), pos - i)
                }
                return NumberMatch((total + unit).toDouble(), pos - i)
            }
            if (isHeTen(tokens[pos], allowPrefix)) {
                pos++
                return NumberMatch((total + 10).toDouble(), pos - i)
            }
        }
        return if (total > 0) NumberMatch(total.toDouble(), pos - i) else null
    }

    private fun parseEnglish(tokens: List<String>, i: Int): NumberMatch? {
        var pos = i
        var total: Int? = null
        EN_SMALL[tokens[pos]]?.let { total = it; pos++ }
        if (total == null) {
            EN_TENS[tokens[pos]]?.let { tens ->
                total = tens; pos++
                if (pos < tokens.size) EN_SMALL[tokens[pos]]?.takeIf { it in 1..9 }?.let { total = tens + it; pos++ }
            }
        }
        val t = total ?: return null
        if (pos < tokens.size && tokens[pos] == "hundred") {
            var v = t * 100; pos++
            if (pos < tokens.size && tokens[pos] == "and") {
                parseEnglish(tokens, pos + 1)?.let { v += it.value.toInt(); pos += 1 + it.consumed }
            } else if (pos < tokens.size) {
                parseEnglish(tokens, pos)?.let { v += it.value.toInt(); pos += it.consumed }
            }
            return NumberMatch(v.toDouble(), pos - i)
        }
        return NumberMatch(t.toDouble(), pos - i)
    }

    /** Parses a whole phrase as a number ("חמש עשרה" -> 15), or null if anything is left over. */
    fun parsePhrase(text: String): Double? {
        val u = Utterance.of(text)
        val m = parseAt(u.tokens, 0) ?: return null
        return if (m.consumed == u.tokens.size) m.value else null
    }
}
