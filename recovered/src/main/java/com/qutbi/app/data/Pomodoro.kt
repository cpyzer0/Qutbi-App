package com.qutbi.app.data

/** Pomodoro rules with no Android code: every time value is passed in, so they can be tested. */
enum class Phase { FOCUS, SHORT_BREAK, LONG_BREAK }

enum class Run { IDLE, RUNNING, PAUSED, FINISHED }

const val LONG_BREAK_EVERY = 4

data class FocusSettings(val focus: Int = 25, val short: Int = 5, val long: Int = 15, val sound: Boolean = true) {
    fun millis(phase: Phase): Long = 60_000L * when (phase) {
        Phase.FOCUS -> focus
        Phase.SHORT_BREAK -> short
        Phase.LONG_BREAK -> long
    }

    val valid: Boolean get() = focus in 1..120 && short in 1..30 && long in 1..60
}

/** wall is the calendar clock, elapsed the time since start-up, which the user cannot change. */
data class Clock(val wall: Long, val elapsed: Long, val boot: Int)

data class Session(
    val phase: Phase = Phase.FOCUS,
    val run: Run = Run.IDLE,
    val total: Long = 0,
    /** Time left while paused. */
    val left: Long = 0,
    val endElapsed: Long = 0,
    val endWall: Long = 0,
    val boot: Int = 0,
    /** Changes with every started phase. */
    val id: Long = 0,
    /** The study item being worked on, or 0 for general focus. */
    val taskId: Long = 0,
    /** Completed focus sessions on cycleDay. */
    val cycle: Int = 0,
    val cycleDay: Long = 0
) {
    val active: Boolean get() = run == Run.RUNNING || run == Run.PAUSED
}

/** A focus session that ended, completed or cut short. */
data class Outcome(val millis: Long, val completed: Boolean, val taskId: Long, val endWall: Long)

data class Step(val session: Session, val outcome: Outcome? = null)

object Pomodoro {
    fun remaining(s: Session, now: Clock): Long = when (s.run) {
        // After a restart the start-up clock began again, so the calendar clock is used.
        Run.RUNNING -> (if (s.boot == now.boot) s.endElapsed - now.elapsed else s.endWall - now.wall)
            .coerceIn(0L, s.total)
        Run.PAUSED -> s.left
        else -> 0L
    }

    /** What follows the current phase. */
    fun after(s: Session): Phase = when {
        s.phase != Phase.FOCUS -> Phase.FOCUS
        s.cycle > 0 && s.cycle % LONG_BREAK_EVERY == 0 -> Phase.LONG_BREAK
        else -> Phase.SHORT_BREAK
    }

    /** The phase that the start button would begin. */
    fun upcoming(s: Session): Phase = if (s.run == Run.FINISHED) after(s) else s.phase

    fun cycleOn(s: Session, today: Long): Int = if (s.cycleDay == today) s.cycle else 0

    fun start(s: Session, settings: FocusSettings, now: Clock, today: Long): Session {
        if (s.active) return s
        val phase = upcoming(s)
        val length = settings.millis(phase)
        return s.copy(
            phase = phase, run = Run.RUNNING, total = length, left = 0,
            endElapsed = now.elapsed + length, endWall = now.wall + length, boot = now.boot,
            id = maxOf(s.id + 1, now.wall), cycle = cycleOn(s, today), cycleDay = today
        )
    }

    fun pause(s: Session, now: Clock): Session =
        if (s.run != Run.RUNNING) s else s.copy(run = Run.PAUSED, left = remaining(s, now))

    fun resume(s: Session, now: Clock): Session =
        if (s.run != Run.PAUSED) s else s.copy(
            run = Run.RUNNING, left = 0,
            endElapsed = now.elapsed + s.left, endWall = now.wall + s.left, boot = now.boot
        )

    /** Ends a running phase whose time is over. Calling it again changes nothing. */
    fun finish(s: Session, now: Clock, today: Long): Step {
        if (s.run != Run.RUNNING || remaining(s, now) > 0L) return Step(s)
        if (s.phase != Phase.FOCUS) return Step(s.copy(run = Run.FINISHED))
        val endWall = if (s.boot == now.boot) now.wall - (now.elapsed - s.endElapsed) else s.endWall
        return Step(
            s.copy(run = Run.FINISHED, cycle = cycleOn(s, today) + 1, cycleDay = today),
            Outcome(s.total, true, s.taskId, endWall)
        )
    }

    private fun cut(s: Session, now: Clock): Outcome? {
        if (s.phase != Phase.FOCUS || !s.active) return null
        val spent = s.total - remaining(s, now)
        return if (spent < 1000L) null else Outcome(spent, false, s.taskId, now.wall)
    }

    private fun idle(s: Session, phase: Phase) =
        s.copy(phase = phase, run = Run.IDLE, total = 0, left = 0, endElapsed = 0, endWall = 0)

    /** Moves past the current phase, or past the offered break once a focus session is done. */
    fun skip(s: Session, now: Clock): Step = when {
        s.run == Run.FINISHED -> Step(idle(s, if (s.phase == Phase.FOCUS) Phase.FOCUS else Phase.SHORT_BREAK))
        s.phase == Phase.FOCUS -> Step(idle(s, Phase.SHORT_BREAK), cut(s, now))
        else -> Step(idle(s, Phase.FOCUS))
    }

    fun end(s: Session, now: Clock): Step = Step(idle(s, Phase.FOCUS), cut(s, now))
}
