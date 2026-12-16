package com.example.habittracker

import android.app.Application
import com.example.habittracker.data.HabitRepository
import com.example.habittracker.data.focus.FocusBlockManager
import com.example.habittracker.data.local.AppDatabase
import com.example.habittracker.data.reminder.ReminderScheduler
import com.example.habittracker.data.usage.UsageStatsReader

class HabitTrackerApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val repository: HabitRepository by lazy { HabitRepository(database.habitDao()) }
    val usageStatsReader: UsageStatsReader by lazy { UsageStatsReader(this) }
    val focusBlockManager: FocusBlockManager by lazy { FocusBlockManager(repository) }
    val reminderScheduler: ReminderScheduler by lazy { ReminderScheduler(this) }

    override fun onCreate() {
        super.onCreate()
        reminderScheduler.ensureChannel()
        focusBlockManager.recoverAfterRestart()
    }
}
