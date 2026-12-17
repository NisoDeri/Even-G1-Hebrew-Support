package com.mentra.core.featurelib.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NumberWordsTest {

    private fun n(s: String) = NumberWords.parsePhrase(s)

    @Test fun hebrewUnitsAndTeens() {
        assertEquals(1.0, n("אחת"))
        assertEquals(2.0, n("שתיים"))
        assertEquals(5.0, n("חמש"))
        assertEquals(10.0, n("עשר"))
        assertEquals(10.0, n("עשרה"))
        assertEquals(11.0, n("אחת עשרה"))
        assertEquals(12.0, n("שתים עשרה"))
        assertEquals(15.0, n("חמש עשרה"))
        assertEquals(15.0, n("חמישה עשר"))
        assertEquals(19.0, n("תשע עשרה"))
    }

    @Test fun hebrewTensAndCompounds() {
        assertEquals(20.0, n("עשרים"))
        assertEquals(25.0, n("עשרים וחמש"))
        assertEquals(45.0, n("ארבעים וחמש"))
        assertEquals(90.0, n("תשעים"))
        assertEquals(100.0, n("מאה"))
        assertEquals(120.0, n("מאה ועשרים"))
    }

    @Test fun hebrewPrefixes() {
        assertEquals(10.0, n("לעשר"))
        assertEquals(5.0, n("וחמש"))
    }

    @Test fun english() {
        assertEquals(10.0, n("ten"))
        assertEquals(15.0, n("fifteen"))
        assertEquals(25.0, n("twenty five"))
        assertEquals(25.0, n("twenty-five"))
        assertEquals(150.0, n("one hundred fifty"))
    }

    @Test fun digits() {
        assertEquals(10.0, n("10"))
        assertEquals(2.5, n("2.5"))
        assertNull(n("טיימר"))
        assertNull(n("ten minutes"))
    }

    @Test fun durations() {
        fun d(s: String) = DurationParser.find(Utterance.of(s))?.seconds
        assertEquals(600L, d("עשר דקות"))
        assertEquals(1800L, d("חצי שעה"))
        assertEquals(900L, d("רבע שעה"))
        assertEquals(4500L, d("שעה ורבע"))
        assertEquals(7200L, d("שעתיים"))
        assertEquals(4200L, d("שעה ועשר דקות"))
        assertEquals(60L, d("a minute"))
        assertEquals(1800L, d("half an hour"))
        assertEquals(900L, d("a quarter of an hour"))
        assertEquals(90L, d("90 seconds"))
        assertNull(d("timer pasta"))
    }
}
