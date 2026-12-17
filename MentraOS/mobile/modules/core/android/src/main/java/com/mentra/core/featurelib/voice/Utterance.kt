package com.mentra.core.featurelib.voice

/**
 * A normalized utterance: lower case, no niqqud, punctuation turned into spaces
 * (decimal points between digits kept), split into tokens.
 */
class Utterance private constructor(val raw: String, val tokens: List<String>) {

    val text: String get() = tokens.joinToString(" ")
    val isHebrew: Boolean = raw.any { it in '\u05D0'..'\u05EA' }
    val language: String get() = if (isHebrew) "he" else "en"

    companion object {
        /** Hebrew one-letter prefixes that can stick to a word: and, the, to, in, that, from, like. */
        const val HEBREW_PREFIXES = "והלבשמכ"

        fun of(raw: String): Utterance = Utterance(raw, tokenize(normalize(raw)))

        fun normalize(s: String): String {
            val sb = StringBuilder(s.length)
            for ((i, c) in s.withIndex()) {
                when {
                    c in '\u0591'..'\u05C7' && c != '\u05BE' -> {} // niqqud and cantillation
                    c == '\u05BE' -> sb.append(' ')               // maqaf
                    c == '.' || c == ',' -> {
                        val prevDigit = i > 0 && s[i - 1].isDigit()
                        val nextDigit = i + 1 < s.length && s[i + 1].isDigit()
                        sb.append(if (c == '.' && prevDigit && nextDigit) '.' else ' ')
                    }
                    c == ':' -> {
                        val prevDigit = i > 0 && s[i - 1].isDigit()
                        val nextDigit = i + 1 < s.length && s[i + 1].isDigit()
                        sb.append(if (prevDigit && nextDigit) ':' else ' ')
                    }
                    c == '\'' || c == '\u2019' || c == '\u05F3' -> {
                        // keep apostrophes inside English words ("what's"); Hebrew geresh is dropped
                        val inWord = i > 0 && i + 1 < s.length && s[i - 1].isLetter() && s[i + 1].isLetter() &&
                            s[i - 1] !in '\u05D0'..'\u05EA'
                        if (inWord) sb.append('\'') else sb.append(' ')
                    }
                    c.isLetterOrDigit() -> sb.append(c.lowercaseChar())
                    else -> sb.append(' ')
                }
            }
            return sb.toString().trim().replace(Regex("\\s+"), " ")
        }

        private fun tokenize(s: String): List<String> = if (s.isEmpty()) emptyList() else s.split(' ')

        /**
         * True when [token] equals one of [words], possibly with up to two Hebrew prefix letters
         * (e.g. "לטיימר", "והטיימר"). English words must match exactly.
         */
        fun matchesWord(token: String, words: Collection<String>): Boolean = stripTo(token, words) != null

        /** Returns the word from [words] that [token] is (after stripping prefixes), or null. */
        fun stripTo(token: String, words: Collection<String>): String? {
            if (token in words) return token
            var t = token
            repeat(2) {
                if (t.length > 2 && t[0] in HEBREW_PREFIXES) {
                    t = t.substring(1)
                    if (t in words) return t
                }
            }
            return null
        }
    }

    fun indexOfWord(words: Collection<String>, from: Int = 0): Int {
        for (i in from until tokens.size) if (matchesWord(tokens[i], words)) return i
        return -1
    }

    fun containsWord(words: Collection<String>): Boolean = indexOfWord(words) >= 0

    /** True when the token sequence [phrase] (space separated, exact tokens) appears. */
    fun containsPhrase(phrase: String): Boolean = indexOfPhrase(phrase) >= 0

    fun indexOfPhrase(phrase: String): Int {
        val p = phrase.split(' ')
        outer@ for (i in 0..tokens.size - p.size) {
            for (j in p.indices) if (tokens[i + j] != p[j]) continue@outer
            return i
        }
        return -1
    }

    override fun toString() = text
}
