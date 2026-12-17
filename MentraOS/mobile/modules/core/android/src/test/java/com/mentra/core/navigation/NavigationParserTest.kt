package com.mentra.core.navigation

import com.mentra.core.navigation.NavigationParser.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class NavigationParserTest {

    private val parser = NavigationParser()
    private val maps = NavigationParser.GOOGLE_MAPS_PACKAGE

    @Test
    fun googleMapsEnglishLayout() {
        val i = parser.parseFields(maps, "200 m", "Turn right onto Herzl St", "12 min · 3.4 km · 10:42 ETA", null)!!
        assertEquals(Direction.RIGHT, i.direction)
        assertEquals("200 m", i.distanceText)
        assertEquals(200, i.distanceMeters)
        assertEquals("Turn right onto Herzl St", i.instructionText)
        assertEquals("Herzl St", i.streetName)
        assertEquals("12 min · 3.4 km · 10:42 ETA", i.etaText)
    }

    @Test
    fun googleMapsHebrewLayout() {
        val i = parser.parseFields(maps, "200 מ'", "פנה ימינה אל הרצל", "12 דק' · 3.4 ק\"מ", null)!!
        assertEquals(Direction.RIGHT, i.direction)
        assertEquals(200, i.distanceMeters)
        assertEquals("פנה ימינה אל הרצל", i.instructionText)
    }

    @Test
    fun hebrewWordBoundaries() {
        // "ישראל" contains "ישר" (straight) but is a street name
        assertEquals(Direction.LEFT, NavigationParser.extractDirection("פנה שמאלה לרחוב ישראלי"))
        assertEquals(Direction.STRAIGHT, NavigationParser.extractDirection("המשך ישר ברחוב ישראל"))
        assertEquals(Direction.RIGHT, NavigationParser.extractDirection("ופנה ימינה"))
        assertEquals(Direction.ROUNDABOUT, NavigationParser.extractDirection("בכיכר צא ביציאה השנייה"))
    }

    @Test
    fun englishWordBoundaries() {
        // "exit" must not match "exiting"
        assertEquals(Direction.LEFT, NavigationParser.extractDirection("Turn left when exiting the parking lot"))
        assertEquals(Direction.ROUNDABOUT, NavigationParser.extractDirection("At the roundabout, take the 2nd exit"))
        assertEquals(Direction.SLIGHT_RIGHT, NavigationParser.extractDirection("Keep right at the fork"))
        assertEquals(Direction.ARRIVE, NavigationParser.extractDirection("Your destination is on the right"))
        assertEquals(Direction.UTURN, NavigationParser.extractDirection("Make a U-turn"))
        assertEquals(Direction.STRAIGHT, NavigationParser.extractDirection("Head north on Dizengoff St"))
        assertEquals(Direction.UNKNOWN, NavigationParser.extractDirection("Rerouting"))
    }

    @Test
    fun distanceUnits() {
        assertEquals(1200, NavigationParser.toMeters("1.2 km"))
        assertEquals(1200, NavigationParser.toMeters("1,2 km"))
        assertEquals(482, NavigationParser.toMeters("0.3 mi"))
        assertEquals(152, NavigationParser.toMeters("500 ft"))
        assertEquals(1500, NavigationParser.toMeters("1.5 ק\"מ"))
        assertEquals(80, NavigationParser.toMeters("80 מטר"))
        assertEquals(null, NavigationParser.toMeters("Head north"))
    }

    @Test
    fun instructionInTitleWithDistanceInText() {
        // Waze style: instruction first, distance in the text
        val i = parser.parseFields(NavigationParser.WAZE_PACKAGE, "Turn left", "in 300 m - Allenby", null, null)!!
        assertEquals(Direction.LEFT, i.direction)
        assertEquals(300, i.distanceMeters)
    }

    @Test
    fun emptyFieldsReturnNull() {
        assertEquals(null, parser.parseFields(maps, "", "  ", null, null))
        assertNotNull(parser.parseFields(maps, "Head north", "", null, null))
    }

    @Test
    fun distanceBuckets() {
        assertEquals("?", NavigationManager.distanceBucket(null))
        assertEquals("now", NavigationManager.distanceBucket(30))
        assertEquals(NavigationManager.distanceBucket(260), NavigationManager.distanceBucket(290))
        assertEquals("200", NavigationManager.distanceBucket(220))
        assertEquals("300", NavigationManager.distanceBucket(350))
        assertEquals("1500", NavigationManager.distanceBucket(1700))
        assertEquals("3km", NavigationManager.distanceBucket(3400))
    }
}
