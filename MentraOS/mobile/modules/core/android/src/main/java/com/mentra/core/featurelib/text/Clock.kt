package com.mentra.core.featurelib.text

/** Injected time source so feature logic is deterministic in tests. */
fun interface Clock {
    fun nowMs(): Long

    companion object {
        val SYSTEM = Clock { System.currentTimeMillis() }
    }
}

/** A clock you move by hand (tests, previews). */
class ManualClock(var now: Long = 0L) : Clock {
    override fun nowMs() = now
    fun advance(ms: Long) { now += ms }
    fun advanceSeconds(s: Long) = advance(s * 1000)
    fun advanceMinutes(m: Long) = advance(m * 60_000)
}
