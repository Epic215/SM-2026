package com.example.habittracker.domain.builtin

import com.example.habittracker.data.model.Habit
import com.example.habittracker.data.model.HabitKind
import com.example.habittracker.domain.isActiveOn
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

data class FocusSettings(
    /** Planned block start, minutes since midnight. */
    val startMinutes: Int,
    val sessions: Int,
    val sessionMinutes: Int,
    val breakMinutes: Int,
    /** How long after [startMinutes] the block can still be started. */
    val toleranceMinutes: Int,
) {
    /** Sessions and breaks between them (no break after the last session). */
    val blockMinutes: Int get() = sessions * sessionMinutes + (sessions - 1).coerceAtLeast(0) * breakMinutes

    fun toMap(): Map<String, String> = mapOf(
        KEY_START to startMinutes.toString(),
        KEY_SESSIONS to sessions.toString(),
        KEY_SESSION_MINUTES to sessionMinutes.toString(),
        KEY_BREAK_MINUTES to breakMinutes.toString(),
        KEY_TOLERANCE to toleranceMinutes.toString(),
    )

    companion object {
        private const val KEY_START = "focus.start_minutes"
        private const val KEY_SESSIONS = "focus.sessions"
        private const val KEY_SESSION_MINUTES = "focus.session_minutes"
        private const val KEY_BREAK_MINUTES = "focus.break_minutes"
        private const val KEY_TOLERANCE = "focus.tolerance_minutes"

        val DEFAULT = FocusSettings(
            startMinutes = 16 * 60,
            sessions = 4,
            sessionMinutes = 20,
            breakMinutes = 5,
            toleranceMinutes = 15,
        )

        fun from(map: Map<String, String>): FocusSettings = FocusSettings(
            startMinutes = map[KEY_START]?.toIntOrNull() ?: DEFAULT.startMinutes,
            sessions = map[KEY_SESSIONS]?.toIntOrNull()?.coerceAtLeast(1) ?: DEFAULT.sessions,
            sessionMinutes = map[KEY_SESSION_MINUTES]?.toIntOrNull()?.coerceAtLeast(1) ?: DEFAULT.sessionMinutes,
            breakMinutes = map[KEY_BREAK_MINUTES]?.toIntOrNull()?.coerceAtLeast(0) ?: DEFAULT.breakMinutes,
            toleranceMinutes = map[KEY_TOLERANCE]?.toIntOrNull()?.coerceAtLeast(0) ?: DEFAULT.toleranceMinutes,
        )
    }
}

/** Where a running block is at a given moment. Session/break numbers are 1-based. */
sealed interface FocusPhase {
    data class Session(val number: Int, val remainingMillis: Long, val totalMillis: Long) : FocusPhase
    data class Break(val afterSession: Int, val remainingMillis: Long, val totalMillis: Long) : FocusPhase
    data object Done : FocusPhase
}

/** Focus block state for today, used by the list row. */
enum class FocusDayState {
    /** Not a scheduled day. */
    OFF_DAY,
    /** Before the planned start. */
    UPCOMING,
    /** Within the start window. */
    READY,
    RUNNING,
    /** Block ended (fully or interrupted); result is in the day's entry. */
    FINISHED,
    /** Start window passed without starting. */
    MISSED,
}

/**
 * Pomodoro-like block at a fixed time: N sessions with breaks, started within a tolerance window.
 * Leaving the app during a session ends the whole block. The day's entry holds the number of
 * completed sessions and is written when the block ends.
 */
object FocusHabit : BuiltInHabit {

    /** Setting holding the running block's start (epoch millis); empty when none is running. */
    const val KEY_ACTIVE_BLOCK_START = "focus.active_block_start"

    override val kind = HabitKind.FOCUS
    override val name = "Blok skupienia"
    override val description =
        "Codziennie o stałej porze seria sesji z przerwami (jak Pomodoro). " +
            "Wyjście z aplikacji w trakcie sesji kończy cały blok."
    override val defaultColor = 0xFF8E7CFF.toInt()

    override fun defaultSettings(): Map<String, String> = FocusSettings.DEFAULT.toMap()

    fun activeBlockStart(settings: Map<String, String>): Long? =
        settings[KEY_ACTIVE_BLOCK_START]?.toLongOrNull()

    fun dateOf(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()

    /** Start of session [number] (1-based). */
    fun sessionStart(settings: FocusSettings, blockStart: Long, number: Int): Long =
        blockStart + (number - 1) * (settings.sessionMinutes + settings.breakMinutes) * MINUTE

    fun sessionEnd(settings: FocusSettings, blockStart: Long, number: Int): Long =
        sessionStart(settings, blockStart, number) + settings.sessionMinutes * MINUTE

    fun blockEnd(settings: FocusSettings, blockStart: Long): Long = blockStart + settings.blockMinutes * MINUTE

    fun phaseAt(settings: FocusSettings, blockStart: Long, now: Long): FocusPhase {
        val elapsed = (now - blockStart).coerceAtLeast(0)
        val sessionMillis = settings.sessionMinutes * MINUTE
        val cycle = (settings.sessionMinutes + settings.breakMinutes) * MINUTE
        val index = (elapsed / cycle).toInt()
        if (index >= settings.sessions) return FocusPhase.Done
        val within = elapsed % cycle
        return when {
            within < sessionMillis -> FocusPhase.Session(index + 1, sessionMillis - within, sessionMillis)
            index == settings.sessions - 1 -> FocusPhase.Done
            else -> FocusPhase.Break(index + 1, cycle - within, cycle - sessionMillis)
        }
    }

    fun isInStartWindow(settings: FocusSettings, now: LocalDateTime): Boolean {
        val minutes = now.hour * 60 + now.minute
        return minutes >= settings.startMinutes && minutes <= settings.startMinutes + settings.toleranceMinutes
    }

    /** [todayValue] is today's entry (completed sessions), null when the block has not ended. */
    fun todayState(
        habit: Habit,
        settings: Map<String, String>,
        todayValue: Int?,
        now: LocalDateTime,
    ): FocusDayState {
        val focus = FocusSettings.from(settings)
        val today = now.toLocalDate()
        val active = activeBlockStart(settings)
        val minutes = now.hour * 60 + now.minute
        return when {
            active != null && dateOf(active) == today -> FocusDayState.RUNNING
            todayValue != null -> FocusDayState.FINISHED
            !habit.isActiveOn(today) -> FocusDayState.OFF_DAY
            minutes < focus.startMinutes -> FocusDayState.UPCOMING
            minutes <= focus.startMinutes + focus.toleranceMinutes -> FocusDayState.READY
            else -> FocusDayState.MISSED
        }
    }

    fun outcome(
        habit: Habit,
        settings: FocusSettings,
        activeBlockStart: Long?,
        date: LocalDate,
        completedSessions: Int?,
        now: LocalDateTime,
    ): DayOutcome {
        if (completedSessions != null) {
            return when {
                completedSessions >= settings.sessions -> DayOutcome.SUCCESS
                completedSessions > 0 -> DayOutcome.NEUTRAL
                else -> DayOutcome.FAILURE
            }
        }
        if (activeBlockStart != null && dateOf(activeBlockStart) == date) return DayOutcome.PENDING
        if (!habit.isActiveOn(date)) return DayOutcome.PENDING
        val today = now.toLocalDate()
        return when {
            date.isBefore(today) -> DayOutcome.FAILURE
            date.isAfter(today) -> DayOutcome.PENDING
            now.hour * 60 + now.minute > settings.startMinutes + settings.toleranceMinutes -> DayOutcome.FAILURE
            else -> DayOutcome.PENDING
        }
    }

    override fun outcome(
        habit: Habit,
        settings: Map<String, String>,
        date: LocalDate,
        value: Int?,
        now: LocalDateTime,
    ): DayOutcome = outcome(habit, FocusSettings.from(settings), activeBlockStart(settings), date, value, now)

    private const val MINUTE = 60_000L
}
