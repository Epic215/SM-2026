package com.example.habittracker.data.reminder

import com.example.habittracker.data.model.FrequencyType
import com.example.habittracker.data.model.Habit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class ReminderSchedulerTest {

    private val zone = ZoneOffset.UTC

    private fun millis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(zone).toEpochMilli()

    @Test
    fun disabledOrArchived_returnsNull() {
        val noReminder = Habit(id = 1, name = "A", color = 0, reminderMinutes = null)
        val archived = Habit(
            id = 2,
            name = "B",
            color = 0,
            reminderMinutes = 9 * 60,
            archived = true,
            archivedOn = LocalDate.of(2026, 12, 16),
        )
        val now = millis(2026, 12, 16, 8, 0)
        assertNull(ReminderScheduler.nextTriggerMillis(noReminder, now, zone))
        assertNull(ReminderScheduler.nextTriggerMillis(archived, now, zone))
    }

    @Test
    fun laterToday_schedulesSameDay() {
        val habit = Habit(
            id = 1,
            name = "Woda",
            color = 0,
            startDate = LocalDate.of(2026, 12, 1),
            reminderMinutes = 18 * 60 + 30,
        )
        val now = millis(2026, 12, 16, 12, 0)
        assertEquals(
            millis(2026, 12, 16, 18, 30),
            ReminderScheduler.nextTriggerMillis(habit, now, zone),
        )
    }

    @Test
    fun timeAlreadyPassed_schedulesNextDay() {
        val habit = Habit(
            id = 1,
            name = "Woda",
            color = 0,
            startDate = LocalDate.of(2026, 12, 1),
            reminderMinutes = 9 * 60,
        )
        val now = millis(2026, 12, 16, 9, 0)
        assertEquals(
            millis(2026, 12, 17, 9, 0),
            ReminderScheduler.nextTriggerMillis(habit, now, zone),
        )
    }

    @Test
    fun specificDays_skipsInactiveDays() {
        // 2026-12-18 is Friday; next Monday is 2026-12-21.
        val habit = Habit(
            id = 1,
            name = "Skupienie",
            color = 0,
            frequencyType = FrequencyType.SPECIFIC_DAYS,
            daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
            startDate = LocalDate.of(2026, 12, 1),
            reminderMinutes = 16 * 60,
        )
        val fridayEvening = millis(2026, 12, 18, 17, 0)
        assertEquals(
            millis(2026, 12, 21, 16, 0),
            ReminderScheduler.nextTriggerMillis(habit, fridayEvening, zone),
        )
    }
}
