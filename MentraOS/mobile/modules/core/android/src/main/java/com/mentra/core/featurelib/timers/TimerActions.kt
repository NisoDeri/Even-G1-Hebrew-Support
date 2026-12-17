package com.mentra.core.featurelib.timers

import com.mentra.core.featurelib.text.TextFit
import com.mentra.core.featurelib.voice.Action
import com.mentra.core.featurelib.voice.ActionIds
import com.mentra.core.featurelib.voice.ActionParams
import com.mentra.core.featurelib.voice.ActionResult
import com.mentra.core.featurelib.voice.ParamSpec
import com.mentra.core.featurelib.voice.ParamType
import com.mentra.core.featurelib.voice.SimpleAction

/** Voice actions for [TimerEngine]. */
object TimerActions {

    private val NAME = ParamSpec("name", ParamType.STRING, "Timer name", "שם הטיימר", required = false)
    private val ALL = ParamSpec("all", ParamType.BOOLEAN, "Apply to all timers", "לכל הטיימרים", required = false)

    private fun isPomodoro(name: String?) = name != null && name.lowercase() in setOf("pomodoro", "פומודורו")

    fun all(engine: TimerEngine, defaultPomodoro: PomodoroConfig = PomodoroConfig()): List<Action> = listOf(
        SimpleAction(
            ActionIds.START_TIMER, "Start a countdown timer", "הפעלת טיימר",
            listOf(ParamSpec("minutes", ParamType.NUMBER, "Length in minutes", "אורך בדקות"), NAME),
        ) { p -> start(engine, p) },

        SimpleAction(ActionIds.STOP_TIMER, "Stop a timer (or the pomodoro)", "עצירת טיימר", listOf(NAME, ALL)) { p ->
            val name = p.stringOrNull("name")
            when {
                p.boolOrNull("all") == true -> ActionResult.ok("${engine.stopAll()} טיימרים בוטלו")
                isPomodoro(name) -> if (engine.stopPomodoro()) ActionResult.ok("פומודורו נעצר") else ActionResult.fail("אין פומודורו")
                else -> engine.stop(name)?.let { ActionResult.ok("${it.label} בוטל") }
                    ?: if (name == null && engine.stopPomodoro()) ActionResult.ok("פומודורו נעצר") else ActionResult.fail("אין טיימר")
            }
        },

        SimpleAction(ActionIds.PAUSE_TIMER, "Pause a timer", "השהיית טיימר", listOf(NAME, ALL)) { p ->
            val name = p.stringOrNull("name")
            if (isPomodoro(name) || (name == null && engine.active().isEmpty() && engine.pomodoro != null)) {
                engine.pausePomodoro(); ActionResult.ok(engine.lines())
            } else engine.pause(name)?.let { ActionResult.ok(engine.lines()) } ?: ActionResult.fail("אין טיימר פעיל")
        },

        SimpleAction(ActionIds.RESUME_TIMER, "Resume a paused timer", "המשך טיימר", listOf(NAME, ALL)) { p ->
            val name = p.stringOrNull("name")
            if (isPomodoro(name) || (name == null && engine.pomodoro?.paused == true)) {
                engine.resumePomodoro(); ActionResult.ok(engine.lines())
            } else engine.resume(name)?.let { ActionResult.ok(engine.lines()) } ?: ActionResult.fail("אין טיימר מושהה")
        },

        SimpleAction(
            ActionIds.START_POMODORO, "Start pomodoro cycles", "התחלת פומודורו",
            listOf(ParamSpec("work_minutes", ParamType.NUMBER, "Work length in minutes", "אורך עבודה בדקות", required = false)),
        ) { p ->
            val work = p.numberOrNull("work_minutes")
            engine.startPomodoro(if (work != null && work > 0) defaultPomodoro.copy(workMinutes = work) else defaultPomodoro)
            ActionResult.ok(engine.lines())
        },
    )

    private fun start(engine: TimerEngine, p: ActionParams): ActionResult {
        val minutes = p.number("minutes")
        if (minutes <= 0 || minutes > 24 * 60) return ActionResult.fail("משך לא תקין")
        engine.start((minutes * 60_000).toLong(), p.stringOrNull("name"))
        return ActionResult.ok(engine.lines())
    }

    /** Spoken confirmation for a finished event, already cut to the line width. */
    fun finishedLine(e: TimerEvent, maxChars: Int): String = TextFit.truncate(
        when (e) {
            is TimerEvent.Finished -> "${e.label}: נגמר!"
            is TimerEvent.PomodoroPhaseStarted -> if (e.phase == PomodoroPhase.WORK) "חזרה לעבודה (${e.workSession})" else "${e.phase.he}!"
        },
        maxChars,
    )
}
