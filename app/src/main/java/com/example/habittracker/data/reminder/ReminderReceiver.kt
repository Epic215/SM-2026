package com.example.habittracker.data.reminder

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.habittracker.HabitTrackerApp
import com.example.habittracker.MainActivity
import com.example.habittracker.R
import com.example.habittracker.data.model.FrequencyType
import com.example.habittracker.data.model.Habit
import com.example.habittracker.data.model.HabitKind
import com.example.habittracker.domain.isActiveOn
import com.example.habittracker.domain.isMarked
import com.example.habittracker.domain.isNegative
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val habitId = intent.getLongExtra(ReminderScheduler.EXTRA_HABIT_ID, -1L)
        if (habitId <= 0L) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? HabitTrackerApp ?: return@launch
                val habit = app.repository.getHabit(habitId) ?: return@launch
                if (habit.archived || habit.reminderMinutes == null) {
                    app.reminderScheduler.cancel(habitId)
                    return@launch
                }

                val today = LocalDate.now()
                val activeToday = habit.frequencyType == FrequencyType.NONE || habit.isActiveOn(today)
                if (activeToday && !isAlreadyDoneToday(app, habit, today)) {
                    postNotification(context, app, habit)
                }

                // Advance past the current minute so an early wake-up never fires twice the same day.
                app.reminderScheduler.schedule(habit, afterMillis = System.currentTimeMillis() + 65_000L)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun isAlreadyDoneToday(
        app: HabitTrackerApp,
        habit: Habit,
        today: LocalDate,
    ): Boolean {
        val todayValue = app.repository.getEntryValue(habit.id, today) ?: return false
        return when (habit.kind) {
            HabitKind.WAKE_UP, HabitKind.FOCUS -> true
            HabitKind.SCREEN_TIME -> false
            HabitKind.REGULAR -> !habit.isNegative && habit.isMarked(todayValue)
        }
    }

    private fun postNotification(context: Context, app: HabitTrackerApp, habit: Habit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        app.reminderScheduler.ensureChannel()

        val openApp = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            habit.id.toInt(),
            openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val body = when {
            habit.kind == HabitKind.WAKE_UP -> "Pamiętaj zaznaczyć godzinę wstawania."
            habit.kind == HabitKind.SCREEN_TIME -> "Sprawdź dzisiejszy czas w wybranych aplikacjach."
            habit.kind == HabitKind.FOCUS -> "Pora na dzisiejszy blok skupienia!"
            habit.isNegative -> "Pamiętaj o swoim limicie na dziś."
            else -> "Czas na dzisiejszy nawyk!"
        }

        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(habit.name)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(habit.id.toInt(), notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently; safe to ignore.
        }
    }
}
