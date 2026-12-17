package com.mentra.core.navigation

import com.mentra.core.Bridge

/**
 * Parses turn-by-turn notifications from Google Maps and Waze.
 *
 * The old parser assumed "Title: 8 min (2.4 km) / Text: Turn right onto X". Google Maps
 * actually puts the distance to the next maneuver in the title ("200 m"), the instruction in
 * the text and ETA/remaining distance in the sub-text, and both apps localise everything
 * (Hebrew UI). So this parser looks for each piece in any field instead of relying on layout:
 *   - distance: the first field that starts with a number + unit (m, km, mi, ft, מ', ק"מ)
 *   - instruction: the longest of title/text/big-text that is not only a distance
 *   - eta: the sub-text, or a field containing minutes/an arrival time
 * Keyword matching uses word boundaries (old: "exit" matched "exiting the parking lot").
 *
 * Phase 0 of the review asks to record real samples (docs/samples/) and refine this from them;
 * NavigationManager.recordSample() writes them when `nav_sample_log` is on.
 */
class NavigationParser {

    enum class Direction {
        LEFT, RIGHT, STRAIGHT, SLIGHT_LEFT, SLIGHT_RIGHT, SHARP_LEFT, SHARP_RIGHT,
        UTURN, ROUNDABOUT, MERGE, EXIT, ARRIVE, UNKNOWN
    }

    data class NavInstruction(
        val direction: Direction,
        val streetName: String,
        val distanceText: String,
        val etaText: String?,
        val totalDistanceText: String?,
        val rawText: String,
        /** Full instruction line as the navigation app wrote it (may be Hebrew). */
        val instructionText: String = rawText,
        /** Distance in meters when it could be parsed (for change detection). */
        val distanceMeters: Int? = null,
    )

    companion object {
        const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"
        const val GOOGLE_MAPS_GO_PACKAGE = "com.google.android.apps.mapslite"
        const val WAZE_PACKAGE = "com.waze"

        val NAV_PACKAGES = setOf(GOOGLE_MAPS_PACKAGE, GOOGLE_MAPS_GO_PACKAGE, WAZE_PACKAGE)

        @JvmStatic
        fun isNavigationApp(packageName: String): Boolean = packageName in NAV_PACKAGES

        // number + unit. Units: m, meter(s), km, mi, ft, yd, Hebrew מ'/מטר/מטרים/ק"מ/קמ/קילומטר
        private val DISTANCE = Regex(
            "(\\d+(?:[.,]\\d+)?)\\s*(km|mi|ft|yd|m|meters?|מטרים|מטר|מ['׳]|ק[\"״]מ|קמ|קילומטרים|קילומטר)(?![\\p{L}])",
            RegexOption.IGNORE_CASE
        )
        private val ONLY_DISTANCE = Regex("^\\s*(?:in\\s+|בעוד\\s+)?" + DISTANCE.pattern + "\\s*$", RegexOption.IGNORE_CASE)
        private val ETA_HINT = Regex("(\\d+\\s*(min|mins|minutes|hr|h|דק|דקות|שעה|שעות))|(\\d{1,2}:\\d{2})|ETA|הגעה", RegexOption.IGNORE_CASE)

        private fun word(w: String) = Regex("(?<![\\p{L}])" + Regex.escape(w) + "(?![\\p{L}])", RegexOption.IGNORE_CASE)

        /** Hebrew whole word, allowing one attached prefix letter (ו ה ל ב מ ש כ). */
        private fun hword(w: String) = Regex("(?<![\\p{L}])[ובהלמשכ]?" + w + "(?![\\p{L}])")

        // Order matters: more specific phrases first.
        private val DIRECTION_RULES: List<Pair<Direction, List<Regex>>> = listOf(
            Direction.UTURN to listOf(word("u-turn"), word("u turn"), word("make a u"), hword("פרסה")),
            Direction.ROUNDABOUT to listOf(word("roundabout"), word("traffic circle"), hword("כיכר"), Regex("מעגל התנועה")),
            Direction.ARRIVE to listOf(word("arrive"), word("arrived"), word("your destination"), word("destination"), hword("הגעת"), hword("ליעד"), hword("היעד")),
            Direction.SHARP_LEFT to listOf(word("sharp left"), Regex("חדה\\s+שמאלה"), Regex("שמאלה\\s+חדה")),
            Direction.SHARP_RIGHT to listOf(word("sharp right"), Regex("חדה\\s+ימינה"), Regex("ימינה\\s+חדה")),
            Direction.SLIGHT_LEFT to listOf(word("slight left"), word("bear left"), word("keep left"), Regex("קלות\\s+שמאלה"), Regex("שמור\\s+שמאל"), Regex("הישאר\\s+שמאל"), Regex("היצמד\\s+לשמאל")),
            Direction.SLIGHT_RIGHT to listOf(word("slight right"), word("bear right"), word("keep right"), Regex("קלות\\s+ימינה"), Regex("שמור\\s+ימין"), Regex("הישאר\\s+ימין"), Regex("היצמד\\s+לימין")),
            Direction.EXIT to listOf(word("take exit"), word("take the exit"), word("exit"), Regex("צא\\s"), hword("ביציאה"), hword("יציאה")),
            Direction.MERGE to listOf(word("merge"), hword("השתלב"), hword("התמזג")),
            Direction.LEFT to listOf(word("turn left"), word("left"), hword("שמאלה"), Regex("פנה\\s+שמאל"), Regex("פני\\s+שמאל")),
            Direction.RIGHT to listOf(word("turn right"), word("right"), hword("ימינה"), Regex("פנה\\s+ימין"), Regex("פני\\s+ימין")),
            Direction.STRAIGHT to listOf(word("continue"), word("head"), word("straight"), word("go straight"), hword("המשך"), hword("ישר"), Regex("סע\\s")),
        )

        private val STREET_PATTERNS = listOf(
            Regex("(?:onto|on|toward|towards|to)\\s+(.+)", RegexOption.IGNORE_CASE),
            Regex("(?:לרח['׳]|לרחוב|ברחוב|אל|לכיוון)\\s*(.+)"),
            Regex("[-–]\\s+(.+)"),
        )

        /** Distance in meters for "200 m", "1.2 km", "0.3 mi", "500 ft", "200 מ'", "1.2 ק"מ". */
        @JvmStatic
        fun toMeters(distanceText: String): Int? {
            val m = DISTANCE.find(distanceText) ?: return null
            val value = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
            val unit = m.groupValues[2].lowercase()
            val meters = when {
                unit == "km" || unit.startsWith("ק") -> value * 1000
                unit == "mi" -> value * 1609.34
                unit == "ft" -> value * 0.3048
                unit == "yd" -> value * 0.9144
                else -> value
            }
            return meters.toInt()
        }

        @JvmStatic
        fun extractDirection(text: String): Direction {
            for ((dir, patterns) in DIRECTION_RULES) {
                if (patterns.any { it.containsMatchIn(text) }) return dir
            }
            return Direction.UNKNOWN
        }
    }

    /** Back-compat entry point. */
    fun parse(packageName: String, title: String, text: String): NavInstruction? =
        parseFields(packageName, title, text, null, null)

    fun parseFields(packageName: String, title: String?, text: String?, subText: String?, bigText: String?): NavInstruction? {
        return try {
            val fields = listOfNotNull(title, text, bigText).map { it.trim() }.filter { it.isNotEmpty() }
            if (fields.isEmpty()) return null

            val distanceField = fields.firstOrNull { DISTANCE.containsMatchIn(it) && it.length <= 24 }
                ?: fields.firstOrNull { DISTANCE.containsMatchIn(it) }
            val distanceText = distanceField?.let { DISTANCE.find(it)?.value } ?: ""

            val instruction = fields
                .filter { !ONLY_DISTANCE.matches(it) }
                .maxByOrNull { it.length }
                ?: fields.first()

            val eta = subText?.trim()?.takeIf { it.isNotEmpty() }
                ?: fields.firstOrNull { it != instruction && it != distanceField && ETA_HINT.containsMatchIn(it) }

            // Prefer the instruction's direction, else any other field's (Waze: "Turn left" /
            // "in 300 m - Allenby").
            val direction = (listOf(instruction) + fields.filter { it != instruction })
                .map { extractDirection(it) }
                .firstOrNull { it != Direction.UNKNOWN } ?: Direction.UNKNOWN

            NavInstruction(
                direction = direction,
                streetName = extractStreetName(instruction),
                distanceText = distanceText,
                etaText = eta,
                totalDistanceText = null,
                rawText = fields.joinToString(" | "),
                instructionText = instruction,
                distanceMeters = toMeters(distanceText),
            )
        } catch (e: Exception) {
            Bridge.log("NavParser: Error parsing $packageName: ${e.message}")
            null
        }
    }

    private fun extractStreetName(text: String): String {
        for (p in STREET_PATTERNS) {
            val name = p.find(text)?.groupValues?.getOrNull(1)?.trim()
            if (!name.isNullOrBlank()) return name.take(48)
        }
        return text.take(48)
    }

    fun getDirectionArrow(direction: Direction): String {
        return when (direction) {
            Direction.LEFT -> "←"
            Direction.RIGHT -> "→"
            Direction.STRAIGHT -> "↑"
            Direction.SLIGHT_LEFT -> "↖"
            Direction.SLIGHT_RIGHT -> "↗"
            Direction.SHARP_LEFT -> "↰"
            Direction.SHARP_RIGHT -> "↱"
            Direction.UTURN -> "↶"
            Direction.ROUNDABOUT -> "↻"
            Direction.MERGE -> "↘"
            Direction.EXIT -> "↳"
            Direction.ARRIVE -> "⚑"
            Direction.UNKNOWN -> "•"
        }
    }
}
