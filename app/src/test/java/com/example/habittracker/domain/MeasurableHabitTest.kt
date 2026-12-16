package com.example.habittracker.domain

import com.example.habittracker.data.model.FrequencyType
import com.example.habittracker.data.model.Habit
import com.example.habittracker.data.model.HabitEntry
import com.example.habittracker.data.model.HabitType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class MeasurableHabitTest {

    private val today = LocalDate.of(2026, 12, 16)
    private val now = LocalDateTime.of(2026, 12, 16, 15, 0)

    private fun waterHabit() = Habit(
        id = 1,
        name = "Woda",
        type = HabitType.POSITIVE,
        frequencyType = FrequencyType.DAILY,
        color = 0,
        startDate = today.minusDays(4),
        goalValue = 2000,
        unit = "ml",
    )

    private fun coffeeHabit() = Habit(
        id = 2,
        name = "Kawa",
        type = HabitType.NEGATIVE,
        frequencyType = FrequencyType.DAILY,
        color = 0,
        startDate = today.minusDays(4),
        goalValue = 2,
        unit = "kaw",
    )

    private fun readingHabit() = Habit(
        id = 3,
        name = "Czytanie",
        type = HabitType.POSITIVE,
        frequencyType = FrequencyType.DAILY,
        color = 0,
        startDate = today.minusDays(2),
        goalValue = 30 * 60,
        unit = UNIT_MINUTES,
    )

    private fun gamingHabit() = Habit(
        id = 4,
        name = "Gry",
        type = HabitType.NEGATIVE,
        frequencyType = FrequencyType.DAILY,
        color = 0,
        startDate = today.minusDays(2),
        goalValue = 3600,
        unit = UNIT_HOURS,
    )

    @Test
    fun positiveQuantity_atLeastGoal() {
        val h = waterHabit()
        assertFalse(h.isMarked(0))
        assertFalse(h.isMarked(1999))
        assertTrue(h.isMarked(2000))
        assertTrue(h.isMarked(2500))
    }

    @Test
    fun negativeQuantity_atMostLimit() {
        val h = coffeeHabit()
        assertFalse(h.isMarked(0))
        assertFalse(h.isMarked(1))
        assertFalse(h.isMarked(2))
        assertTrue(h.isMarked(3))
    }

    @Test
    fun timeHabit_exactToTheSecond() {
        val pos = readingHabit()
        assertTrue(pos.isTimeBased)
        assertFalse(pos.isMarked(1799))
        assertTrue(pos.isMarked(1800))

        val neg = gamingHabit()
        assertTrue(neg.isTimeBased)
        assertFalse(neg.isMarked(3600))
        assertTrue(neg.isMarked(3601))
    }

    @Test
    fun formatting_secondsAndProgress() {
        assertEquals("00:00", formatSeconds(0))
        assertEquals("00:43", formatSeconds(43))
        assertEquals("14:32", formatSeconds(14 * 60 + 32))
        assertEquals("1:05:20", formatSeconds(3600 + 5 * 60 + 20))

        assertEquals("800 / 2000 ml", formatProgress(waterHabit(), 800))
        assertEquals("1 / maks. 2 kaw", formatProgress(coffeeHabit(), 1))
        assertEquals("14:32 / 30:00", formatProgress(readingHabit(), 14 * 60 + 32))
        assertEquals("25:10 / maks. 1:00:00", formatProgress(gamingHabit(), 25 * 60 + 10))
    }

    @Test
    fun compactAmounts() {
        assertEquals("800", formatCompactAmount(waterHabit(), 800))
        assertEquals("2k", formatCompactAmount(waterHabit(), 2000))
        assertEquals("1.5k", formatCompactAmount(waterHabit(), 1500))
        assertEquals("43s", formatCompactAmount(readingHabit(), 43))
        assertEquals("14m", formatCompactAmount(readingHabit(), 14 * 60 + 32))
        assertEquals("2h", formatCompactAmount(gamingHabit(), 7200))
    }

    @Test
    fun stopwatch_elapsedSeconds_acrossPauseAndResume() {
        val running = StopwatchState(startedAt = 10_000L, accumulatedMs = 0L)
        assertEquals(43, running.elapsedSeconds(53_900L))

        val paused = StopwatchState(startedAt = null, accumulatedMs = 43_900L)
        assertEquals(43, paused.elapsedSeconds(100_000L))

        val resumed = paused.copy(startedAt = 100_000L)
        assertEquals(60, resumed.elapsedSeconds(116_500L))

        val restored = StopwatchState.from(
            mapOf(
                StopwatchState.KEY_STARTED_AT to "100000",
                StopwatchState.KEY_ACCUMULATED_MS to "43900",
            )
        )
        assertEquals(resumed, restored)
    }

    @Test
    fun positiveMeasurable_statsOnlyCountDaysReachingGoal() {
        val h = waterHabit()
        val entries = listOf(
            HabitEntry(h.id, today.minusDays(4), 2000),
            HabitEntry(h.id, today.minusDays(3), 1500), // below goal -> miss
            HabitEntry(h.id, today.minusDays(2), 2300),
            HabitEntry(h.id, today.minusDays(1), 2000),
            HabitEntry(h.id, today, 900), // in progress today -> undecided
        )
        val progress = habitProgress(h, entries, emptyMap(), now)
        assertFalse(progress.isTodayDecided)
        assertEquals(setOf(today.minusDays(4), today.minusDays(2), today.minusDays(1)), progress.doneDates)

        val stats = calculateStats(h, progress.doneDates, StatsPeriod.MONTH, today, progress.isTodayDecided)
        assertEquals(2, stats.currentStreak)
        assertEquals(2, stats.longestStreak)
        assertEquals(0.75f, stats.successRate!!, 0.001f)
    }

    @Test
    fun negativeMeasurable_withinLimitDoesNotResetCleanStreak() {
        val h = coffeeHabit()
        val entries = listOf(
            HabitEntry(h.id, today.minusDays(4), 3), // slip
            HabitEntry(h.id, today.minusDays(3), 2), // within limit -> clean
            HabitEntry(h.id, today.minusDays(2), 1), // within limit -> clean
            HabitEntry(h.id, today.minusDays(1), 0), // clean
            HabitEntry(h.id, today, 2), // still within limit today -> undecided
        )
        val progress = habitProgress(h, entries, emptyMap(), now)
        assertFalse(progress.isTodayDecided)
        assertEquals(setOf(today.minusDays(4)), progress.doneDates)

        val stats = calculateStats(h, progress.doneDates, StatsPeriod.MONTH, today, progress.isTodayDecided)
        assertEquals(4, stats.daysSinceLastSlip)
        assertEquals(3, stats.currentStreak)
        assertEquals(0.75f, stats.successRate!!, 0.001f)
    }
}
