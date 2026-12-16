package com.example.habittracker.data

import com.example.habittracker.data.local.HabitDao
import com.example.habittracker.data.model.FocusSession
import com.example.habittracker.data.model.Habit
import com.example.habittracker.data.model.HabitEntry
import com.example.habittracker.data.model.HabitSetting
import com.example.habittracker.domain.StopwatchState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class HabitRepository(private val dao: HabitDao) {

    fun observeActiveHabits(): Flow<List<Habit>> = dao.observeActiveHabits()

    suspend fun getActiveHabits(): List<Habit> = dao.observeActiveHabits().first()

    fun observeArchivedHabits(): Flow<List<Habit>> = dao.observeArchivedHabits()

    fun observeAllHabits(): Flow<List<Habit>> = dao.observeAllHabits()

    fun observeHabit(id: Long): Flow<Habit?> = dao.observeHabit(id)

    suspend fun getHabit(id: Long): Habit? = dao.observeHabit(id).first()

    suspend fun getEntryValue(habitId: Long, date: LocalDate): Int? = dao.getEntry(habitId, date)?.value

    suspend fun addHabit(habit: Habit): Long = dao.insertHabit(habit)

    suspend fun updateHabit(habit: Habit) = dao.updateHabit(habit)

    suspend fun deleteHabit(habit: Habit) = dao.deleteHabit(habit)

    suspend fun setArchived(habit: Habit, archived: Boolean) =
        dao.updateHabit(
            habit.copy(archived = archived, archivedOn = if (archived) LocalDate.now() else null)
        )

    fun observeEntries(from: LocalDate, to: LocalDate): Flow<List<HabitEntry>> =
        dao.observeEntries(from, to)

    fun observeEntriesForHabit(habitId: Long): Flow<List<HabitEntry>> =
        dao.observeEntriesForHabit(habitId)

    fun observeAllEntries(): Flow<List<HabitEntry>> = dao.observeAllEntries()

    fun observeLastEntryDates(): Flow<Map<Long, LocalDate>> =
        dao.observeLastEntryDates().map { list -> list.associate { it.habitId to it.date } }

    fun observeSettings(habitId: Long): Flow<Map<String, String>> =
        dao.observeSettings(habitId).map { list -> list.associate { it.key to it.value } }

    fun observeAllSettings(): Flow<Map<Long, Map<String, String>>> =
        dao.observeAllSettings().map { list ->
            list.groupBy { it.habitId }.mapValues { (_, settings) -> settings.associate { it.key to it.value } }
        }

    suspend fun saveBuiltInHabit(habit: Habit, settings: Map<String, String>): Long {
        val id = if (habit.id == 0L) {
            dao.insertHabit(habit)
        } else {
            dao.updateHabit(habit)
            habit.id
        }
        dao.upsertSettings(settings.map { (key, value) -> HabitSetting(id, key, value) })
        return id
    }

    suspend fun getSettings(habitId: Long): Map<String, String> = observeSettings(habitId).first()

    suspend fun getAllSettings(): Map<Long, Map<String, String>> = observeAllSettings().first()

    suspend fun saveSetting(habitId: Long, key: String, value: String) =
        dao.upsertSettings(listOf(HabitSetting(habitId, key, value)))

    suspend fun saveEntry(habitId: Long, date: LocalDate, value: Int) =
        dao.upsertEntry(HabitEntry(habitId, date, value))

    suspend fun removeEntry(habitId: Long, date: LocalDate) = dao.deleteEntry(habitId, date)

    suspend fun toggleEntry(habitId: Long, date: LocalDate) {
        if (dao.getEntry(habitId, date) != null) {
            dao.deleteEntry(habitId, date)
        } else {
            dao.upsertEntry(HabitEntry(habitId, date))
        }
    }

    suspend fun setEntryValue(habitId: Long, date: LocalDate, value: Int) {
        if (value <= 0) {
            dao.deleteEntry(habitId, date)
        } else {
            dao.upsertEntry(HabitEntry(habitId, date, value))
        }
    }

    fun observeFocusSessions(habitId: Long): Flow<List<FocusSession>> =
        dao.observeFocusSessions(habitId)

    fun observeFocusSessionsBetween(from: LocalDate, to: LocalDate): Flow<List<FocusSession>> =
        dao.observeFocusSessionsBetween(from, to)

    suspend fun getRunningFocusSession(habitId: Long): FocusSession? = dao.getRunningFocusSession(habitId)

    suspend fun getFocusSessions(habitId: Long, date: LocalDate): List<FocusSession> =
        dao.getFocusSessions(habitId, date)

    /** Returns the id of the new, running session. */
    suspend fun startFocusSession(habitId: Long, date: LocalDate, sessionIndex: Int, startedAt: Long): Long =
        dao.insertFocusSession(
            FocusSession(habitId = habitId, date = date, sessionIndex = sessionIndex, startedAt = startedAt)
        )

    suspend fun finishFocusSession(session: FocusSession, endedAt: Long, completed: Boolean) =
        dao.updateFocusSession(session.copy(endedAt = endedAt, completed = completed))

    suspend fun saveStopwatch(habitId: Long, state: StopwatchState) {
        dao.upsertSettings(
            listOf(
                HabitSetting(habitId, StopwatchState.KEY_STARTED_AT, state.startedAt?.toString().orEmpty()),
                HabitSetting(
                    habitId,
                    StopwatchState.KEY_ACCUMULATED_MS,
                    state.accumulatedMs.takeIf { it > 0L }?.toString().orEmpty(),
                ),
            )
        )
    }

    suspend fun startStopwatch(habitId: Long, now: Long = System.currentTimeMillis()) {
        val current = StopwatchState.from(getSettings(habitId))
        if (current.isRunning) return
        saveStopwatch(habitId, current.copy(startedAt = now))
    }

    suspend fun pauseStopwatch(habitId: Long, now: Long = System.currentTimeMillis()) {
        val current = StopwatchState.from(getSettings(habitId))
        if (!current.isRunning) return
        saveStopwatch(habitId, StopwatchState(startedAt = null, accumulatedMs = current.elapsedMillis(now)))
    }

    suspend fun resetStopwatch(habitId: Long) = saveStopwatch(habitId, StopwatchState.IDLE)

    /** Adds the measured seconds (exact to the second) to [date]'s entry and resets the stopwatch. */
    suspend fun commitStopwatch(
        habitId: Long,
        date: LocalDate,
        now: Long = System.currentTimeMillis(),
    ) {
        val current = StopwatchState.from(getSettings(habitId))
        val addedSeconds = current.elapsedSeconds(now)
        if (addedSeconds > 0) {
            val existing = dao.getEntry(habitId, date)?.value ?: 0
            setEntryValue(habitId, date, existing + addedSeconds)
        }
        saveStopwatch(habitId, StopwatchState.IDLE)
    }
}
