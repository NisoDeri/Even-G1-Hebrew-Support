package com.mentra.core.featurelib.voice

/**
 * Finds a spoken duration in an utterance: "10 דקות", "רבע שעה", "שעה וחצי", "שעתיים",
 * "an hour and a half", "90 seconds", "1 hour 10 minutes". Components are summed.
 */
object DurationParser {

    data class DurationMatch(val seconds: Long, val tokenIndices: Set<Int>) {
        val minutes: Double get() = seconds / 60.0
    }

    private enum class Unit(val seconds: Long) { SECOND(1), MINUTE(60), HOUR(3600) }

    private val UNITS: Map<String, Pair<Unit, Double?>> = mapOf(
        // Hebrew; second value = built-in count (null = needs/accepts a number, defaults to 1)
        "שניה" to (Unit.SECOND to null), "שנייה" to (Unit.SECOND to null), "שניות" to (Unit.SECOND to null),
        "דקה" to (Unit.MINUTE to null), "דקות" to (Unit.MINUTE to null), "דק" to (Unit.MINUTE to null),
        "דקותיים" to (Unit.MINUTE to 2.0),
        "שעה" to (Unit.HOUR to null), "שעות" to (Unit.HOUR to null), "שעתיים" to (Unit.HOUR to 2.0),
        // English
        "second" to (Unit.SECOND to null), "seconds" to (Unit.SECOND to null), "sec" to (Unit.SECOND to null),
        "secs" to (Unit.SECOND to null),
        "minute" to (Unit.MINUTE to null), "minutes" to (Unit.MINUTE to null), "min" to (Unit.MINUTE to null),
        "mins" to (Unit.MINUTE to null),
        "hour" to (Unit.HOUR to null), "hours" to (Unit.HOUR to null), "hr" to (Unit.HOUR to null),
        "hrs" to (Unit.HOUR to null),
    )

    private val FRACTIONS = mapOf("חצי" to 0.5, "רבע" to 0.25, "half" to 0.5, "quarter" to 0.25)
    private val HALF_SUFFIX = setOf("וחצי")
    private val QUARTER_SUFFIX = setOf("ורבע")

    private fun unitAt(tokens: List<String>, i: Int): Pair<Unit, Double?>? {
        if (i !in tokens.indices) return null
        UNITS[tokens[i]]?.let { return it }
        // "לשעה", "בעוד שעה" -> allow one Hebrew prefix on the unit word
        val t = tokens[i]
        if (t.length > 2 && t[0] in "לבו") UNITS[t.substring(1)]?.let { return it }
        return null
    }

    fun find(u: Utterance): DurationMatch? = find(u.tokens)

    fun find(tokens: List<String>): DurationMatch? {
        var total = 0.0
        val used = HashSet<Int>()
        var i = 0
        var found = false
        while (i < tokens.size) {
            val start = i
            var count: Double? = null
            var pos = i

            // fraction words: "חצי שעה", "half an hour", "a quarter of an hour"
            var fraction: Double? = null
            run {
                var p = pos
                if (p < tokens.size && tokens[p] == "a") p++
                val t = tokens.getOrNull(p) ?: return@run
                val f = FRACTIONS[t] ?: FRACTIONS[t.removePrefix("ו").removePrefix("ל").removePrefix("ב")]
                if (f != null) {
                    var q = p + 1
                    if (tokens.getOrNull(q) == "of") q++
                    if (tokens.getOrNull(q) == "an" || tokens.getOrNull(q) == "a") q++
                    if (unitAt(tokens, q) != null) { fraction = f; pos = q }
                }
            }

            if (fraction == null) {
                val n = NumberWords.parseAt(tokens, pos)
                if (n != null) { count = n.value; pos += n.consumed }
                else if (tokens[pos] == "a" || tokens[pos] == "an") { count = 1.0; pos++ }
            }

            val unit = unitAt(tokens, pos)
            if (unit == null) { i = start + 1; continue }
            val (u, builtIn) = unit
            val amount = fraction ?: builtIn ?: count ?: 1.0
            var value = amount
            var end = pos + 1
            // "שעה וחצי", "an hour and a half", "שעה ורבע"
            when {
                tokens.getOrNull(end) in HALF_SUFFIX -> { value += 0.5; end++ }
                tokens.getOrNull(end) in QUARTER_SUFFIX -> { value += 0.25; end++ }
                tokens.getOrNull(end) == "and" && tokens.getOrNull(end + 1) == "a" && tokens.getOrNull(end + 2) == "half" -> {
                    value += 0.5; end += 3
                }
            }
            total += value * u.seconds
            for (k in start until end) used += k
            found = true
            i = end
        }
        if (!found) return null
        return DurationMatch(Math.round(total), used)
    }
}
