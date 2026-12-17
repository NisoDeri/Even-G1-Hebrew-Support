package com.mentra.core.featurelib.timers

import com.mentra.core.featurelib.text.Clock
import com.mentra.core.featurelib.text.DisplaySpec
import com.mentra.core.featurelib.text.TextFit

/** One countdown. Time is kept as "remaining at [markMs]" so pause/resume is exact. */
class NamedTimer internal constructor(
    val id: Int,
    val name: String?,
    val durationMs: Long,
    internal var remainingAtMark: Long,
    internal var markMs: Long,
    running: Boolean,
) {
    var running: Boolean = running
        internal set
    var finished: Boolean = false
        internal set

    fun remainingMs(now: Long): Long =
        if (finished) 0 else if (running) (remainingAtMark - (now - markMs)).coerceAtLeast(0) else remainingAtMark

    fun endsAt(now: Long): Long? = if (running && !finished) now + remainingMs(now) else null

    val label: String get() = name ?: "טיימר"
}

enum class PomodoroPhase(val he: String, val en: String) {
    WORK("עבודה", "Work"), SHORT_BREAK("הפסקה", "Break"), LONG_BREAK("הפסקה ארוכה", "Long break"),
}

data class PomodoroConfig(
    val workMinutes: Double = 25.0,
    val shortBreakMinutes: Double = 5.0,
    val longBreakMinutes: Double = 15.0,
    /** Work sessions before a long break. */
    val cyclesBeforeLong: Int = 4,
) {
    fun lengthMs(p: PomodoroPhase): Long = (60_000 * when (p) {
        PomodoroPhase.WORK -> workMinutes
        PomodoroPhase.SHORT_BREAK -> shortBreakMinutes
        PomodoroPhase.LONG_BREAK -> longBreakMinutes
    }).toLong()
}

/** Pomodoro state. Phases follow each other automatically, timed from the previous phase end. */
class Pomodoro internal constructor(val config: PomodoroConfig, startMs: Long) {
    var phase = PomodoroPhase.WORK
        private set
    /** 1-based number of the current (or last) work session. */
    var workSession = 1
        private set
    private var phaseEndMs = startMs + config.lengthMs(PomodoroPhase.WORK)
    private var pausedRemaining: Long? = null

    val paused get() = pausedRemaining != null

    fun remainingMs(now: Long): Long = pausedRemaining ?: (phaseEndMs - now).coerceAtLeast(0)
    fun phaseEndMs(): Long? = if (paused) null else phaseEndMs

    internal fun pause(now: Long) { if (!paused) pausedRemaining = remainingMs(now) }
    internal fun resume(now: Long) { pausedRemaining?.let { phaseEndMs = now + it; pausedRemaining = null } }

    /** Moves through every phase that has ended by [now]; returns the phases entered. */
    internal fun advance(now: Long): List<Pair<PomodoroPhase, Int>> {
        if (paused) return emptyList()
        val entered = ArrayList<Pair<PomodoroPhase, Int>>()
        while (now >= phaseEndMs) {
            val start = phaseEndMs
            phase = when (phase) {
                PomodoroPhase.WORK -> if (workSession % config.cyclesBeforeLong == 0) PomodoroPhase.LONG_BREAK else PomodoroPhase.SHORT_BREAK
                PomodoroPhase.SHORT_BREAK, PomodoroPhase.LONG_BREAK -> { workSession++; PomodoroPhase.WORK }
            }
            phaseEndMs = start + config.lengthMs(phase)
            entered += phase to workSession
        }
        return entered
    }
}

sealed class TimerEvent {
    data class Finished(val timerId: Int, val label: String) : TimerEvent()
    data class PomodoroPhaseStarted(val phase: PomodoroPhase, val workSession: Int) : TimerEvent()
}

/**
 * Several named timers plus an optional Pomodoro, all on an injected [Clock].
 *
 * There is no ticking inside. The integration layer:
 *  - schedules one wake-up at [nextDeadlineMs] (AlarmManager/Handler) and calls [poll] then,
 *  - draws [lines] when something changed ([version] moved) or on head-up,
 *  - never redraws just because a second passed.
 */
class TimerEngine(
    private val clock: Clock = Clock.SYSTEM,
    private val spec: DisplaySpec = DisplaySpec.DEFAULT,
) {
    private val timers = LinkedHashMap<Int, NamedTimer>()
    private var nextId = 1
    var pomodoro: Pomodoro? = null
        private set

    /** Bumped on every state change (not on the passing of time). */
    var version = 0L
        private set

    private fun changed() { version++ }

    @Synchronized
    fun start(durationMs: Long, name: String? = null): NamedTimer {
        require(durationMs > 0) { "duration must be positive" }
        val clean = name?.trim()?.takeIf { it.isNotEmpty() }
        // Same name again replaces the old timer ("טיימר פסטה 8 דקות" twice).
        if (clean != null) timers.values.filter { it.name == clean }.forEach { timers.remove(it.id) }
        val t = NamedTimer(nextId++, clean, durationMs, durationMs, clock.nowMs(), running = true)
        timers[t.id] = t
        changed()
        return t
    }

    @Synchronized
    fun active(): List<NamedTimer> = timers.values.filter { !it.finished }

    @Synchronized
    fun all(): List<NamedTimer> = timers.values.toList()

    /**
     * Finds the timer a spoken name refers to. Null name: the only timer, else the one ending soonest.
     * Hebrew prefix letters ("הפסטה") are tolerated.
     */
    @Synchronized
    fun find(name: String?): NamedTimer? {
        val list = active()
        if (name.isNullOrBlank()) return list.minByOrNull { it.remainingMs(clock.nowMs()) }
        val q = name.trim().lowercase()
        val forms = listOfNotNull(q, if (q.length > 2 && q[0] in "הלבו") q.substring(1) else null)
        list.firstOrNull { t -> t.name?.lowercase() in forms }?.let { return it }
        return list.firstOrNull { t -> val n = t.name?.lowercase() ?: return@firstOrNull false; forms.any { n.contains(it) || it.contains(n) } }
    }

    @Synchronized
    fun stop(name: String? = null): NamedTimer? {
        val t = find(name) ?: return null
        timers.remove(t.id); changed(); return t
    }

    @Synchronized
    fun stopAll(): Int {
        val n = timers.size + (if (pomodoro != null) 1 else 0)
        timers.clear(); pomodoro = null
        if (n > 0) changed()
        return n
    }

    @Synchronized
    fun pause(name: String? = null): NamedTimer? {
        val t = find(name)?.takeIf { it.running } ?: return null
        val now = clock.nowMs()
        t.remainingAtMark = t.remainingMs(now); t.markMs = now; t.running = false
        changed(); return t
    }

    @Synchronized
    fun resume(name: String? = null): NamedTimer? {
        val t = (if (name == null) active().firstOrNull { !it.running } else find(name))?.takeIf { !it.running } ?: return null
        t.markMs = clock.nowMs(); t.running = true
        changed(); return t
    }

    @Synchronized
    fun startPomodoro(config: PomodoroConfig = PomodoroConfig()): Pomodoro {
        val p = Pomodoro(config, clock.nowMs())
        pomodoro = p; changed(); return p
    }

    @Synchronized fun stopPomodoro(): Boolean = (pomodoro != null).also { if (it) { pomodoro = null; changed() } }
    @Synchronized fun pausePomodoro() { pomodoro?.let { it.pause(clock.nowMs()); changed() } }
    @Synchronized fun resumePomodoro() { pomodoro?.let { it.resume(clock.nowMs()); changed() } }

    /** Marks finished timers and advances the Pomodoro. Call at [nextDeadlineMs] (late is fine). */
    @Synchronized
    fun poll(): List<TimerEvent> {
        val now = clock.nowMs()
        val events = ArrayList<TimerEvent>()
        for (t in timers.values) {
            if (!t.finished && t.running && t.remainingMs(now) == 0L) {
                t.finished = true; t.running = false
                events += TimerEvent.Finished(t.id, t.label)
            }
        }
        pomodoro?.advance(now)?.forEach { (ph, n) -> events += TimerEvent.PomodoroPhaseStarted(ph, n) }
        if (events.isNotEmpty()) changed()
        return events
    }

    /** Remove finished timers once their "done" message was shown. */
    @Synchronized
    fun clearFinished() { if (timers.values.removeIf { it.finished }) changed() }

    /** Earliest moment something changes on its own (a timer ends or a Pomodoro phase ends). */
    @Synchronized
    fun nextDeadlineMs(): Long? {
        val now = clock.nowMs()
        return (active().mapNotNull { it.endsAt(now) } + listOfNotNull(pomodoro?.phaseEndMs())).minOrNull()
    }

    /**
     * What matters at head-up: finished timers first, then the Pomodoro, then running timers by time left.
     * e.g. "טיימר פסטה 03:12", "פומודורו 2 עבודה 12:04", "ביצים: נגמר!".
     */
    @Synchronized
    fun lines(): List<String> {
        val now = clock.nowMs()
        val w = spec.maxCharsPerLine
        val out = ArrayList<String>()
        timers.values.filter { it.finished }.forEach { out += TextFit.truncate("${it.label}: נגמר!", w) }
        pomodoro?.let { p ->
            val time = TextFit.clock((p.remainingMs(now) + 999) / 1000)
            val head = if (p.phase == PomodoroPhase.WORK) "פומודורו ${p.workSession} ${p.phase.he}" else p.phase.he
            out += fit(head, time + if (p.paused) " ||" else "", w)
        }
        active().sortedBy { it.remainingMs(now) }.forEach { t ->
            val time = TextFit.clock((t.remainingMs(now) + 999) / 1000) + if (!t.running) " ||" else ""
            val head = if (t.name == null) "טיימר" else "טיימר ${t.name}"
            out += fit(head, time, w)
        }
        return out.take(spec.maxLines)
    }

    /** "head time" with head shortened so the time always fits. */
    private fun fit(head: String, time: String, w: Int): String {
        val room = w - time.length - 1
        return if (room <= 0) time.take(w) else "${TextFit.truncate(head, room)} $time"
    }
}
