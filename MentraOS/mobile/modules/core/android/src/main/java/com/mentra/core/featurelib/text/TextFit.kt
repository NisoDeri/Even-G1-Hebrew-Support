package com.mentra.core.featurelib.text

/**
 * How much text one glasses frame holds, in characters. The shared Hebrew renderer decides the real
 * pixel layout later; feature modules only need a character budget so their lines stay short.
 *
 * The default (22 characters, 3 lines) matches the planned font size on the 576x136 display.
 */
data class DisplaySpec(
    val maxCharsPerLine: Int = 22,
    val maxLines: Int = 3,
) {
    init {
        require(maxCharsPerLine >= 4) { "maxCharsPerLine too small: $maxCharsPerLine" }
        require(maxLines >= 1) { "maxLines must be >= 1" }
    }

    companion object {
        val DEFAULT = DisplaySpec()
    }
}

/** Plain-text helpers shared by all feature modules. Pure Kotlin, no Android. */
object TextFit {

    const val ELLIPSIS = "…"

    /** Cuts [text] to at most [max] characters, ending with an ellipsis when cut. */
    fun truncate(text: String, max: Int): String {
        val t = text.trim()
        if (t.length <= max) return t
        if (max <= 1) return t.take(max)
        return t.take(max - 1).trimEnd() + ELLIPSIS
    }

    /**
     * Greedy word wrap by character count. Words longer than [max] are split hard.
     * Logical order is kept; bidi reordering is the renderer's job.
     */
    fun wrap(text: String, max: Int): List<String> {
        require(max >= 1)
        val out = ArrayList<String>()
        val line = StringBuilder()
        for (rawWord in text.trim().split(Regex("\\s+"))) {
            if (rawWord.isEmpty()) continue
            var word = rawWord
            while (word.length > max) {
                if (line.isNotEmpty()) { out += line.toString(); line.clear() }
                out += word.take(max)
                word = word.drop(max)
            }
            if (word.isEmpty()) continue
            if (line.isEmpty()) line.append(word)
            else if (line.length + 1 + word.length <= max) line.append(' ').append(word)
            else { out += line.toString(); line.clear(); line.append(word) }
        }
        if (line.isNotEmpty()) out += line.toString()
        return out
    }

    /** Wraps and keeps at most [maxLines] lines; the last kept line gets an ellipsis if text was dropped. */
    fun wrapClamped(text: String, max: Int, maxLines: Int): List<String> {
        val all = wrap(text, max)
        if (all.size <= maxLines) return all
        val kept = all.take(maxLines).toMutableList()
        val last = kept.last()
        kept[kept.size - 1] = if (last.length < max) last + ELLIPSIS else last.dropLast(1) + ELLIPSIS
        return kept
    }

    /** Splits a list of lines into pages of [linesPerPage]. Always returns at least one (maybe empty) page. */
    fun paginate(lines: List<String>, linesPerPage: Int): List<List<String>> {
        require(linesPerPage >= 1)
        if (lines.isEmpty()) return listOf(emptyList())
        return lines.chunked(linesPerPage)
    }

    /** Zero-padded mm:ss, or h:mm:ss when an hour or more. Negative values clamp to zero. */
    fun clock(totalSeconds: Long): String {
        val s = totalSeconds.coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
    }

    /** True when the string contains at least one Hebrew letter. */
    fun hasHebrew(s: String): Boolean = s.any { it in '\u05D0'..'\u05EA' }
}
