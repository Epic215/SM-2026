package com.example.habittracker.domain.builtin

import com.example.habittracker.data.model.FrequencyType
import com.example.habittracker.data.model.Habit
import com.example.habittracker.data.model.HabitKind
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class FocusHabitTest {

    private val settings = FocusSettings(
        startMinutes = 16 * 60,
        sessions = 4,
        sessionMinutes = 20,
        breakMinutes = 5,
        toleranceMinutes = 15,
    )

    /** Tuesday. */
    private val today = LocalDate.of(2026, 12, 15)

    private val habit = Habit(
        name = "Blok skupienia",
        kind = HabitKind.FOCUS,
        frequencyType = FrequencyType.SPECIFIC_DAYS,
        daysOfWeek = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
        ),
        color = 0,
        startDate = today.minusDays(30),
    )

    private val minute = 60_000L

    private fun at(hour: Int, minute: Int, date: LocalDate = today) = LocalDateTime.of(date, LocalTime.of(hour, minute))

    private fun outcome(value: Int?, now: LocalDateTime, date: LocalDate = today, active: Long? = null) =
        FocusHabit.outcome(habit, settings, active, date, value, now)

    @Test
    fun blockMinutes_includesBreaksOnlyBetweenSessions() {
        assertEquals(4 * 20 + 3 * 5, settings.blockMinutes)
    }

    @Test
    fun phase_firstSession() {
        val phase = FocusHabit.phaseAt(settings, 0, 5 * minute)
        assertEquals(FocusPhase.Session(1, 15 * minute, 20 * minute), phase)
    }

    @Test
    fun phase_breakAfterFirstSession() {
        val phase = FocusHabit.phaseAt(settings, 0, 22 * minute)
        assertEquals(FocusPhase.Break(1, 3 * minute, 5 * minute), phase)
    }

    @Test
    fun phase_secondSession() {
        val phase = FocusHabit.phaseAt(settings, 0, 25 * minute)
        assertEquals(FocusPhase.Session(2, 20 * minute, 20 * minute), phase)
    }

    @Test
    fun phase_doneAfterLastSession_withoutTrailingBreak() {
        assertEquals(FocusPhase.Done, FocusHabit.phaseAt(settings, 0, 95 * minute))
        assertEquals(FocusPhase.Done, FocusHabit.phaseAt(settings, 0, 200 * minute))
    }

    @Test
    fun sessionTimes() {
        assertEquals(75 * minute, FocusHabit.sessionStart(settings, 0, 4))
        assertEquals(95 * minute, FocusHabit.sessionEnd(settings, 0, 4))
        assertEquals(95 * minute, FocusHabit.blockEnd(settings, 0))
    }

    @Test
    fun allSessions_isSuccess() {
        assertEquals(DayOutcome.SUCCESS, outcome(4, at(18, 0)))
    }

    @Test
    fun someSessions_isNeutral() {
        assertEquals(DayOutcome.NEUTRAL, outcome(2, at(18, 0)))
    }

    @Test
    fun zeroSessions_isFailure() {
        assertEquals(DayOutcome.FAILURE, outcome(0, at(18, 0)))
    }

    @Test
    fun beforeWindowEnd_withoutEntry_isPending() {
        assertEquals(DayOutcome.PENDING, outcome(null, at(16, 15)))
    }

    @Test
    fun afterWindow_withoutEntry_isFailure() {
        assertEquals(DayOutcome.FAILURE, outcome(null, at(16, 16)))
    }

    @Test
    fun runningBlock_isPending() {
        val start = ZonedDateTime.of(at(16, 5), ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(DayOutcome.PENDING, outcome(null, at(17, 0), active = start))
    }

    @Test
    fun missedPastDay_isFailure() {
        assertEquals(DayOutcome.FAILURE, outcome(null, at(10, 0), date = today.minusDays(1)))
    }

    @Test
    fun offDay_withoutEntry_isNotFailure() {
        val saturday = LocalDate.of(2026, 12, 12)
        assertEquals(DayOutcome.PENDING, outcome(null, at(10, 0), date = saturday))
    }

    @Test
    fun todayState_followsTheDay() {
        val map = settings.toMap()
        assertEquals(FocusDayState.UPCOMING, FocusHabit.todayState(habit, map, null, at(15, 59)))
        assertEquals(FocusDayState.READY, FocusHabit.todayState(habit, map, null, at(16, 0)))
        assertEquals(FocusDayState.READY, FocusHabit.todayState(habit, map, null, at(16, 15)))
        assertEquals(FocusDayState.MISSED, FocusHabit.todayState(habit, map, null, at(16, 16)))
        assertEquals(FocusDayState.FINISHED, FocusHabit.todayState(habit, map, 3, at(17, 0)))
    }

    @Test
    fun todayState_offDay() {
        val saturday = LocalDate.of(2026, 12, 12)
        assertEquals(
            FocusDayState.OFF_DAY,
            FocusHabit.todayState(habit, settings.toMap(), null, at(16, 0, saturday)),
        )
    }

    @Test
    fun settingsRoundTrip() {
        val original = FocusSettings(
            startMinutes = 9 * 60 + 30,
            sessions = 6,
            sessionMinutes = 25,
            breakMinutes = 10,
            toleranceMinutes = 5,
        )
        assertEquals(original, FocusSettings.from(original.toMap()))
    }
}
