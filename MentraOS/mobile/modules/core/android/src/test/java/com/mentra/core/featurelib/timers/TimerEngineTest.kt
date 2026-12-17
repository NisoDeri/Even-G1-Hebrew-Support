package com.mentra.core.featurelib.timers

import com.mentra.core.featurelib.text.DisplaySpec
import com.mentra.core.featurelib.text.ManualClock
import com.mentra.core.featurelib.voice.ActionRegistry
import com.mentra.core.featurelib.voice.IntentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerEngineTest {

    private val clock = ManualClock(1_000_000)
    private val engine = TimerEngine(clock, DisplaySpec(22, 3))

    @Test fun namedTimerCountsDownAndShowsMmSs() {
        engine.start(8 * 60_000L, "פסטה")
        clock.advance(4 * 60_000L + 48_000)
        assertEquals(listOf("טיימר פסטה 03:12"), engine.lines())
    }

    @Test fun finishesAtDeadline() {
        engine.start(60_000, "ביצים")
        assertEquals(clock.now + 60_000, engine.nextDeadlineMs())
        clock.advance(59_999)
        assertTrue(engine.poll().isEmpty())
        clock.advance(1)
        assertEquals(listOf(TimerEvent.Finished(1, "ביצים")), engine.poll())
        assertTrue(engine.poll().isEmpty()) // only once
        assertEquals(listOf("ביצים: נגמר!"), engine.lines())
        assertNull(engine.nextDeadlineMs())
        engine.clearFinished()
        assertTrue(engine.lines().isEmpty())
    }

    @Test fun pauseAndResumeAreExact() {
        engine.start(10 * 60_000L, "תה")
        clock.advanceMinutes(3)
        engine.pause()
        clock.advanceMinutes(30)
        assertEquals(7 * 60_000L, engine.find("תה")!!.remainingMs(clock.now))
        assertNull(engine.nextDeadlineMs())
        assertEquals(listOf("טיימר תה 07:00 ||"), engine.lines())
        engine.resume()
        clock.advanceMinutes(7)
        assertEquals(1, engine.poll().size)
    }

    @Test fun multipleTimersSortedSoonestFirst() {
        engine.start(10 * 60_000L, "עוף")
        engine.start(2 * 60_000L, "ביצים")
        engine.start(5 * 60_000L)
        assertEquals(listOf("טיימר ביצים 02:00", "טיימר 05:00", "טיימר עוף 10:00"), engine.lines())
        assertEquals("ביצים", engine.stop()!!.name) // no name -> soonest
        assertEquals("עוף", engine.stop("העוף")!!.name) // Hebrew prefix tolerated
    }

    @Test fun sameNameReplaces() {
        engine.start(60_000, "pasta")
        engine.start(120_000, "pasta")
        assertEquals(1, engine.active().size)
    }

    @Test fun longNamesAreShortenedButTimeKept() {
        engine.start(65 * 60_000L, "רוטב עגבניות של סבתא רבתא")
        val l = engine.lines().single()
        assertTrue(l.length <= 22)
        assertTrue(l, l.endsWith("1:05:00"))
    }

    @Test fun versionMovesOnlyOnStateChange() {
        val v0 = engine.version
        engine.start(60_000, "x")
        val v1 = engine.version
        assertTrue(v1 > v0)
        clock.advance(10_000); engine.poll()
        assertEquals(v1, engine.version) // time passing is not a change
    }

    @Test fun pomodoroCycles() {
        engine.startPomodoro(PomodoroConfig(25.0, 5.0, 15.0, 4))
        assertEquals(listOf("פומודורו 1 עבודה 25:00"), engine.lines())
        val seen = ArrayList<TimerEvent>()
        // 4 work sessions + 3 short breaks + long break = 4*25 + 3*5 + 15 = 130 min
        repeat(130) { clock.advanceMinutes(1); seen += engine.poll() }
        val phases = seen.filterIsInstance<TimerEvent.PomodoroPhaseStarted>().map { it.phase to it.workSession }
        assertEquals(
            listOf(
                PomodoroPhase.SHORT_BREAK to 1, PomodoroPhase.WORK to 2, PomodoroPhase.SHORT_BREAK to 2,
                PomodoroPhase.WORK to 3, PomodoroPhase.SHORT_BREAK to 3, PomodoroPhase.WORK to 4,
                PomodoroPhase.LONG_BREAK to 4, PomodoroPhase.WORK to 5,
            ),
            phases,
        )
    }

    @Test fun pomodoroCatchesUpAfterLatePoll() {
        engine.startPomodoro()
        clock.advanceMinutes(32) // work 25 + break 5 passed, 2 min into work #2
        val ev = engine.poll()
        assertEquals(2, ev.size)
        assertEquals(listOf("פומודורו 2 עבודה 23:00"), engine.lines())
    }

    @Test fun pomodoroPause() {
        engine.startPomodoro()
        clock.advanceMinutes(5); engine.pausePomodoro()
        clock.advanceMinutes(60)
        assertTrue(engine.poll().isEmpty())
        engine.resumePomodoro()
        assertEquals(clock.now + 20 * 60_000L, engine.nextDeadlineMs())
    }

    @Test fun voiceEndToEnd() {
        val reg = ActionRegistry().registerAll(*TimerActions.all(engine).toTypedArray())
        val p = IntentParser()
        assertEquals(listOf("טיימר פסטה 10:00"), reg.execute(p.parse("טיימר 10 דקות לפסטה")!!).lines)
        reg.execute(p.parse("set a timer for 3 minutes for eggs")!!)
        reg.execute(p.parse("תשהה את הטיימר")!!) // soonest = eggs
        assertTrue(engine.find("eggs")!!.running.not())
        reg.execute(p.parse("resume the timer")!!)
        assertTrue(engine.find("eggs")!!.running)
        assertTrue(reg.execute(p.parse("cancel the eggs timer")!!).ok)
        assertTrue(reg.execute(p.parse("תתחיל פומודורו")!!).ok)
        assertTrue(reg.execute(p.parse("תעצור פומודורו")!!).ok)
        assertNull(engine.pomodoro)
        assertTrue(reg.execute(p.parse("תבטל את כל הטיימרים")!!).ok)
        assertTrue(engine.active().isEmpty())
    }

    @Test fun maxLinesRespected() {
        repeat(5) { engine.start((it + 1) * 60_000L, "t$it") }
        assertEquals(3, engine.lines().size)
    }
}
