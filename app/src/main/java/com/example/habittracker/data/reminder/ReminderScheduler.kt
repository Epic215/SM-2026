package com.example.habittracker.data.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.habittracker.data.HabitRepository
import com.example.habittracker.data.model.FrequencyType
import com.example.habittracker.data.model.Habit
import com.example.habittracker.domain.isActiveOn
import java.time.Instant
import java.time.ZoneId

/** Schedules daily habit reminder alarms via [AlarmManager] and manages the notification channel. */
class ReminderScheduler(private val context: Context) {

    fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Przypomnienia o nawykach",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Codzienne przypomnienia o wykonaniu zaplanowanych nawyków"
        }
        manager.createNotificationChannel(channel)
    }

    /** Schedules the next alarm for [habit], or cancels any existing alarm if disabled/archived. */
    fun schedule(habit: Habit, afterMillis: Long = System.currentTimeMillis()) {
        if (habit.id <= 0L) return
        val triggerAt = nextTriggerMillis(habit, afterMillis)
        if (triggerAt == null) {
            cancel(habit.id)
            return
        }
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildPendingIntent(habit.id, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            ?: return
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
    }

    fun cancel(habitId: Long) {
        if (habitId <= 0L) return
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val existing = buildPendingIntent(habitId, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            ?: return
        alarmManager.cancel(existing)
        existing.cancel()
    }

    suspend fun rescheduleAll(repository: HabitRepository) {
        ensureChannel()
        repository.getActiveHabits().forEach { habit ->
            if (habit.reminderMinutes != null) schedule(habit)
        }
    }

    private fun buildPendingIntent(habitId: Long, flags: Int): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java).putExtra(EXTRA_HABIT_ID, habitId)
        return PendingIntent.getBroadcast(context, habitId.toInt(), intent, flags)
    }

    companion object {
        const val CHANNEL_ID = "habit_reminders"
        const val EXTRA_HABIT_ID = "habit_id"

        /** Pure helper returning epoch millis of the next scheduled reminder, or null when inactive. */
        fun nextTriggerMillis(
            habit: Habit,
            afterMillis: Long,
            zone: ZoneId = ZoneId.systemDefault(),
        ): Long? {
            val minutes = habit.reminderMinutes ?: return null
            if (habit.archived) return null

            val base = Instant.ofEpochMilli(afterMillis).atZone(zone)
            var candidate = base
                .withHour((minutes / 60).coerceIn(0, 23))
                .withMinute((minutes % 60).coerceIn(0, 59))
                .withSecond(0)
                .withNano(0)
            if (!candidate.isAfter(base)) candidate = candidate.plusDays(1)

            repeat(8) {
                val date = candidate.toLocalDate()
                if (habit.frequencyType == FrequencyType.NONE || habit.isActiveOn(date)) {
                    return candidate.toInstant().toEpochMilli()
                }
                candidate = candidate.plusDays(1)
            }
            return null
        }
    }
}
