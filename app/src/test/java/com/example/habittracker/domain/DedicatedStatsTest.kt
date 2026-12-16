package com.example.habittracker.domain

import com.example.habittracker.data.model.FocusSession
import com.example.habittracker.data.model.FrequencyType
import com.example.habittracker.data.model.Habit
import com.example.habittracker.data.model.HabitKind
import com.example.habittracker.data.model.HabitType
import com.example.habittracker.domain.builtin.FocusSettings
import com.example.habittracker.domain.builtin.ScreenTimeSettings
import com.example.habittracker.domain.builtin.WakeUpSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class DedicatedStatsTest {

    /** Wednesday, Dec 16, 2026 (week starts Mon Dec 14). */
    private val today = LocalDate.of(2026, 12, 16)
    private val now = LocalDateTime.of(2026, 12, 16, 12, 0)

    @Test
    fun regularYesNoHabit_returnsNull() {
        val habit = Habit(name = "Bieganie", color = 0, startDate = today.minusDays(5))
        assertNull(calculateDedicatedStats(habit, emptyMap(), emptyMap(), emptyList(), StatsPeriod.WEEK, now))
    }

    @Test
    fun wakeUpStats_averageEarliestLateAndProgress() {
        val settings = WakeUpSettings(
            startMinutes = 8 * 60, // 8:00
            targetMinutes = 6 * 60, // 6:00
            stepMinutes = 15,
            stepEveryDays = 2,
            toleranceMinutes = 10,
            deadlineMinutes = 30,
        )
        val habit = Habit(name = "Wstawanie", kind = HabitKind.WAKE_UP, color = 0, startDate = today.minusDays(2))
        val entries = mapOf(
            today.minusDays(2) to 7 * 60 + 40, // 7:40 <= 7:45+10 -> SUCCESS (1)
            today.minusDays(1) to 7 * 60 + 45, // 7:45 <= 7:45+10 -> SUCCESS (2 -> min moves to 7:30)
            today to 7 * 60 + 50, // 7:50 > 7:30+10 -> NEUTRAL (spóźnienie)
        )
        val stats = calculateDedicatedStats(
            habit,
            entries,
            settings.toMap(),
            emptyList(),
            StatsPeriod.WEEK,
            now,
        ) as DedicatedStats.WakeUp

        assertEquals(7 * 60 + 45, stats.averageMinutes)
        assertEquals(7 * 60 + 40, stats.earliestMinutes)
        assertEquals(1, stats.lateDays)
        assertEquals(7 * 60 + 30, stats.currentMinimumMinutes)
        // 8:00 -> 7:30 out of 8:00 -> 6:00 = 30/120 = 0.25
        assertEquals(0.25f, stats.progressToGoal, 0.001f)
        assertEquals(7, stats.days.size)
        assertEquals(BarTone.SUCCESS, stats.days[0].tone)
        assertEquals(BarTone.SUCCESS, stats.days[1].tone)
        assertEquals(BarTone.NEUTRAL, stats.days[2].tone)
        assertEquals(BarTone.EMPTY, stats.days[3].tone)
    }

    @Test
    fun screenTimeStats_averageBestAndLimitDelta() {
        val settings = ScreenTimeSettings(limitMinutes = 60, packages = setOf("com.app"))
        val habit = Habit(name = "Limit", kind = HabitKind.SCREEN_TIME, color = 0, startDate = today.minusDays(2))
        val entries = mapOf(
            today.minusDays(2) to 30,
            today.minusDays(1) to 90,
            today to 45,
        )
        val stats = calculateDedicatedStats(
            habit,
            entries,
            settings.toMap(),
            emptyList(),
            StatsPeriod.WEEK,
            now,
        ) as DedicatedStats.ScreenTime

        assertEquals(55, stats.averageMinutes)
        assertEquals(165, stats.totalMinutes)
        assertEquals(30, stats.bestDayMinutes)
        assertEquals(5, stats.averageDeltaFromLimit) // 60 - 55 = +5 min spare
        assertEquals(1, stats.daysOverLimit)
        assertEquals(BarTone.SUCCESS, stats.days[0].tone)
        assertEquals(BarTone.FAILURE, stats.days[1].tone)
    }

    @Test
    fun focusStats_countsSessionsPersistenceAndMinutes() {
        val settings = FocusSettings(
            startMinutes = 16 * 60,
            sessions = 2,
            sessionMinutes = 20,
            breakMinutes = 5,
            toleranceMinutes = 15,
        )
        val habit = Habit(name = "Skupienie", kind = HabitKind.FOCUS, color = 0, startDate = today.minusDays(2))
        val min = 60_000L
        val sessions = listOf(
            FocusSession(1, 0, today.minusDays(2), 1, 0, 20 * min, completed = true),
            FocusSession(2, 0, today.minusDays(2), 2, 25 * min, 45 * min, completed = true),
            FocusSession(3, 0, today.minusDays(1), 1, 0, 20 * min, completed = true),
            FocusSession(4, 0, today.minusDays(1), 2, 25 * min, 35 * min, completed = false),
        )
        val entries = mapOf(
            today.minusDays(2) to 2, // full block
            today.minusDays(1) to 1, // partial block
        )
        val stats = calculateDedicatedStats(
            habit,
            entries,
            settings.toMap(),
            sessions,
            StatsPeriod.WEEK,
            now,
        ) as DedicatedStats.Focus

        assertEquals(3, stats.completedSessions)
        assertEquals(1, stats.interruptedSessions)
        assertEquals(70, stats.focusedMinutes) // 20 + 20 + 20 + 10
        assertEquals(0.75f, stats.persistenceRate!!, 0.001f)
        assertEquals(1, stats.fullBlocks)
        assertEquals(1, stats.partialBlocks)
        assertEquals(BarTone.SUCCESS, stats.days[0].tone)
        assertEquals(BarTone.NEUTRAL, stats.days[1].tone)
    }

    @Test
    fun measurableStats_positiveQuantityAndNegativeLimit() {
        val water = Habit(
            name = "Woda",
            type = HabitType.POSITIVE,
            frequencyType = FrequencyType.DAILY,
            color = 0,
            startDate = today.minusDays(2),
            goalValue = 2000,
            unit = "ml",
        )
        val waterEntries = mapOf(
            today.minusDays(2) to 2000,
            today.minusDays(1) to 1000,
            today to 2400,
        )
        val waterStats = calculateDedicatedStats(
            water,
            waterEntries,
            emptyMap(),
            emptyList(),
            StatsPeriod.WEEK,
            now,
        ) as DedicatedStats.Measurable

        assertEquals(5400, waterStats.total)
        assertEquals(1800, waterStats.averagePerDay)
        assertEquals(2400, waterStats.peakValue)
        assertEquals(2, waterStats.qualifyingDays)
        assertEquals(3, waterStats.activeDaysInPeriod)
        assertEquals(BarTone.SUCCESS, waterStats.days[0].tone)
        assertEquals(BarTone.NEUTRAL, waterStats.days[1].tone)
        assertEquals(BarTone.SUCCESS, waterStats.days[2].tone)

        val coffee = Habit(
            name = "Kawa",
            type = HabitType.NEGATIVE,
            frequencyType = FrequencyType.DAILY,
            color = 0,
            startDate = today.minusDays(2),
            goalValue = 2,
            unit = "kaw",
        )
        val coffeeEntries = mapOf(
            today.minusDays(2) to 3, // over limit
            today.minusDays(1) to 1, // within limit
            // today: 0 (no entry -> within limit)
        )
        val coffeeStats = calculateDedicatedStats(
            coffee,
            coffeeEntries,
            emptyMap(),
            emptyList(),
            StatsPeriod.WEEK,
            now,
        ) as DedicatedStats.Measurable

        assertEquals(4, coffeeStats.total)
        assertEquals(1, coffeeStats.averagePerDay) // 4 / 3 rounded = 1
        assertEquals(3, coffeeStats.peakValue)
        assertEquals(2, coffeeStats.qualifyingDays) // yesterday + today within limit
        assertEquals(BarTone.FAILURE, coffeeStats.days[0].tone)
        assertEquals(BarTone.SUCCESS, coffeeStats.days[1].tone)
        assertEquals(BarTone.EMPTY, coffeeStats.days[2].tone)
    }
}
