package com.mentra.core.navigation

import com.mentra.core.Bridge
import java.util.regex.Pattern

/**
 * Parses navigation notifications from Google Maps and Waze into structured data.
 * Both apps post persistent notifications during active navigation with current
 * instruction text. This parser extracts direction, street name, distance, and ETA.
 */
class NavigationParser {

    enum class Direction {
        LEFT,
        RIGHT,
        STRAIGHT,
        SLIGHT_LEFT,
        SLIGHT_RIGHT,
        SHARP_LEFT,
        SHARP_RIGHT,
        UTURN,
        ROUNDABOUT,
        MERGE,
        EXIT,
        ARRIVE,
        UNKNOWN
    }

    data class NavInstruction(
        val direction: Direction,
        val streetName: String,
        val distanceText: String,
        val etaText: String?,
        val totalDistanceText: String?,
        val rawText: String
    )

    companion object {
        val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"
        val WAZE_PACKAGE = "com.waze"

        val NAV_PACKAGES = setOf(GOOGLE_MAPS_PACKAGE, WAZE_PACKAGE)

        fun isNavigationApp(packageName: String): Boolean {
            return packageName in NAV_PACKAGES
        }
    }

    fun parse(packageName: String, title: String, text: String): NavInstruction? {
        return try {
            when (packageName) {
                GOOGLE_MAPS_PACKAGE -> parseGoogleMaps(title, text)
                WAZE_PACKAGE -> parseWaze(title, text)
                else -> null
            }
        } catch (e: Exception) {
            Bridge.log("NavParser: Error parsing $packageName: ${e.message}")
            null
        }
    }

    /**
     * Google Maps notifications typically look like:
     * Title: "8 min (2.4 km)"
     * Text: "Turn right onto Rothschild Blvd" or "Head north on Dizengoff St"
     *
     * Hebrew: "פנה ימינה לרח' רוטשילד" etc.
     */
    private fun parseGoogleMaps(title: String, text: String): NavInstruction {
        val direction = extractDirection(text)
        val streetName = extractStreetName(text)
        val etaMatch = Pattern.compile("(\\d+)\\s*(min|דק)").matcher(title)
        val distMatch = Pattern.compile("\\((.*?)\\)").matcher(title)

        val eta = if (etaMatch.find()) etaMatch.group(0) else null
        val totalDist = if (distMatch.find()) distMatch.group(1) else null

        val distance = extractDistance(text)

        return NavInstruction(
            direction = direction,
            streetName = streetName,
            distanceText = distance,
            etaText = eta,
            totalDistanceText = totalDist,
            rawText = text
        )
    }

    /**
     * Waze notifications typically look like:
     * Title: "Navigation active"
     * Text: "Turn left in 200m - Street Name"
     */
    private fun parseWaze(title: String, text: String): NavInstruction {
        val direction = extractDirection(text)
        val streetName = extractStreetName(text)
        val distance = extractDistance(text)

        return NavInstruction(
            direction = direction,
            streetName = streetName,
            distanceText = distance,
            etaText = null,
            totalDistanceText = null,
            rawText = text
        )
    }

    private fun extractDirection(text: String): Direction {
        val lower = text.lowercase()
        return when {
            // English
            lower.contains("turn right") || lower.contains("right turn") -> Direction.RIGHT
            lower.contains("turn left") || lower.contains("left turn") -> Direction.LEFT
            lower.contains("slight right") || lower.contains("bear right") -> Direction.SLIGHT_RIGHT
            lower.contains("slight left") || lower.contains("bear left") -> Direction.SLIGHT_LEFT
            lower.contains("sharp right") -> Direction.SHARP_RIGHT
            lower.contains("sharp left") -> Direction.SHARP_LEFT
            lower.contains("u-turn") || lower.contains("u turn") -> Direction.UTURN
            lower.contains("roundabout") || lower.contains("circle") -> Direction.ROUNDABOUT
            lower.contains("merge") -> Direction.MERGE
            lower.contains("exit") -> Direction.EXIT
            lower.contains("head ") || lower.contains("continue") || lower.contains("straight") -> Direction.STRAIGHT
            lower.contains("arrive") || lower.contains("destination") -> Direction.ARRIVE
            // Hebrew
            lower.contains("ימינה") || lower.contains("פנה ימינה") -> Direction.RIGHT
            lower.contains("שמאלה") || lower.contains("פנה שמאלה") -> Direction.LEFT
            lower.contains("ישר") || lower.contains("המשך") -> Direction.STRAIGHT
            lower.contains("פנית פרסה") -> Direction.UTURN
            lower.contains("כיכר") -> Direction.ROUNDABOUT
            lower.contains("הגעת") || lower.contains("יעד") -> Direction.ARRIVE
            else -> Direction.UNKNOWN
        }
    }

    private fun extractStreetName(text: String): String {
        // Try to extract street name after common prepositions
        val patterns = listOf(
            Pattern.compile("(?:onto|on|to|toward)\\s+(.+)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(?:לרח'|לרחוב|ל-)\\s*(.+)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("-\\s+(.+)"),
        )
        for (p in patterns) {
            val m = p.matcher(text)
            if (m.find()) {
                val name = m.group(1)?.trim()
                if (name != null && name.isNotBlank()) {
                    return name.take(40)
                }
            }
        }
        return text.take(40)
    }

    private fun extractDistance(text: String): String {
        val patterns = listOf(
            Pattern.compile("(\\d+(?:\\.\\d+)?\\s*(?:km|mi|m|מ'|ק\"מ))"),
            Pattern.compile("in\\s+(\\d+(?:\\.\\d+)?\\s*(?:km|m|mi))"),
        )
        for (p in patterns) {
            val m = p.matcher(text)
            if (m.find()) return m.group(1) ?: ""
        }
        return ""
    }

    fun getDirectionArrow(direction: Direction): String {
        return when (direction) {
            Direction.LEFT -> "\u2190"
            Direction.RIGHT -> "\u2192"
            Direction.STRAIGHT -> "\u2191"
            Direction.SLIGHT_LEFT -> "\u2196"
            Direction.SLIGHT_RIGHT -> "\u2197"
            Direction.SHARP_LEFT -> "\u21B0"
            Direction.SHARP_RIGHT -> "\u21B1"
            Direction.UTURN -> "\u21B6"
            Direction.ROUNDABOUT -> "\u21BB"
            Direction.MERGE -> "\u2198"
            Direction.EXIT -> "\u21B3"
            Direction.ARRIVE -> "\u2691"
            Direction.UNKNOWN -> "\u2022"
        }
    }
}
