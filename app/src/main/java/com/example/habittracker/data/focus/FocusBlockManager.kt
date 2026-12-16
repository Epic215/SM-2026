package com.example.habittracker.data.focus

import com.example.habittracker.data.HabitRepository
import com.example.habittracker.data.model.FocusSession
import com.example.habittracker.domain.builtin.FocusDayState
import com.example.habittracker.domain.builtin.FocusHabit
import com.example.habittracker.domain.builtin.FocusPhase
import com.example.habittracker.domain.builtin.FocusSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Runs focus blocks. The block timeline is computed from its start time, so sessions are written
 * to the database lazily in [sync]: a session row appears when it starts and is completed when its
 * time is up. When the block ends (all done or interrupted) the day's entry gets the number of
 * completed sessions and the running-block setting is cleared.
 */
class FocusBlockManager(
    private val repository: HabitRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val processStart = clock()
    /** Set when the user leaves the app with the screen on during a break. */
    private var leftAppAt: Long? = null

    /** Returns false when the block cannot be started now. */
    suspend fun startBlock(habitId: Long): Boolean = mutex.withLock {
        val habit = repository.getHabit(habitId) ?: return@withLock false
        val settings = repository.getSettings(habitId)
        val now = clock()
        val todayValue = repository.getEntryValue(habitId, FocusHabit.dateOf(now))
        if (FocusHabit.todayState(habit, settings, todayValue, LocalDateTime.now()) != FocusDayState.READY) {
            return@withLock false
        }
        repository.saveSetting(habitId, FocusHabit.KEY_ACTIVE_BLOCK_START, now.toString())
        syncLocked(habitId, now)
        true
    }

    /** Brings session rows up to date and ends the block when its time is over. */
    suspend fun sync(habitId: Long) = mutex.withLock { syncLocked(habitId, clock()) }

    /** User pressed "end block". */
    suspend fun stopBlock(habitId: Long) = mutex.withLock {
        val now = clock()
        syncLocked(habitId, now)
        interruptLocked(habitId, now)
    }

    /** App went to background with the screen on: a running session ends the block. */
    fun onAppLeft() {
        scope.launch {
            mutex.withLock {
                val now = clock()
                var keptAny = false
                for (habitId in activeHabitIds()) {
                    syncLocked(habitId, now)
                    val settings = repository.getSettings(habitId)
                    val start = FocusHabit.activeBlockStart(settings) ?: continue
                    if (FocusHabit.phaseAt(FocusSettings.from(settings), start, now) is FocusPhase.Session) {
                        interruptLocked(habitId, now)
                    } else {
                        keptAny = true
                    }
                }
                leftAppAt = if (keptAny) now else null
            }
        }
    }

    fun onAppResumed() {
        scope.launch {
            mutex.withLock {
                val now = clock()
                val awaySince = leftAppAt
                leftAppAt = null
                for (habitId in activeHabitIds()) {
                    val settings = repository.getSettings(habitId)
                    val start = FocusHabit.activeBlockStart(settings) ?: continue
                    if (start < processStart) {
                        interruptLocked(habitId, now)
                        continue
                    }
                    val focus = FocusSettings.from(settings)
                    // Staying outside the app past the end of a break counts as leaving a session.
                    val missedNumber = awaySince?.let { away ->
                        (1..focus.sessions).firstOrNull { n ->
                            FocusHabit.sessionStart(focus, start, n) <= now &&
                                FocusHabit.sessionEnd(focus, start, n) > away
                        }
                    }
                    if (missedNumber != null) {
                        val date = FocusHabit.dateOf(start)
                        if (repository.getFocusSessions(habitId, date).none { it.sessionIndex == missedNumber }) {
                            val sStart = FocusHabit.sessionStart(focus, start, missedNumber)
                            val id = repository.startFocusSession(habitId, date, missedNumber, sStart)
                            val row = FocusSession(
                                id = id,
                                habitId = habitId,
                                date = date,
                                sessionIndex = missedNumber,
                                startedAt = sStart,
                            )
                            val endedAt = minOf(now, FocusHabit.sessionEnd(focus, start, missedNumber))
                            repository.finishFocusSession(row, endedAt, completed = false)
                        }
                        interruptLocked(habitId, now)
                    } else {
                        syncLocked(habitId, now)
                    }
                }
            }
        }
    }

    suspend fun syncAll() = mutex.withLock {
        val now = clock()
        activeHabitIds().forEach { syncLocked(it, now) }
    }

    /**
     * Blocks started before this process was created were cut off by the system killing the app:
     * they count as interrupted, without crediting sessions that ended while the app was dead.
     */
    fun recoverAfterRestart() {
        scope.launch {
            mutex.withLock {
                val now = clock()
                for (habitId in activeHabitIds()) {
                    val start = FocusHabit.activeBlockStart(repository.getSettings(habitId)) ?: continue
                    if (start < processStart) interruptLocked(habitId, now)
                }
            }
        }
    }

    private suspend fun activeHabitIds(): List<Long> =
        repository.getAllSettings()
            .filterValues { FocusHabit.activeBlockStart(it) != null }
            .keys.toList()

    private suspend fun syncLocked(habitId: Long, now: Long) {
        val settings = repository.getSettings(habitId)
        val start = FocusHabit.activeBlockStart(settings) ?: return
        if (start < processStart) {
            interruptLocked(habitId, now)
            return
        }
        val focus = FocusSettings.from(settings)
        val date = FocusHabit.dateOf(start)
        val rows = repository.getFocusSessions(habitId, date).associateBy { it.sessionIndex }

        for (number in 1..focus.sessions) {
            val sessionStart = FocusHabit.sessionStart(focus, start, number)
            if (sessionStart > now) break
            val sessionEnd = FocusHabit.sessionEnd(focus, start, number)
            var row = rows[number]
            if (row == null) {
                val id = repository.startFocusSession(habitId, date, number, sessionStart)
                row = FocusSession(id = id, habitId = habitId, date = date, sessionIndex = number, startedAt = sessionStart)
            }
            if (sessionEnd <= now && row.endedAt == null) {
                repository.finishFocusSession(row, sessionEnd, completed = true)
            }
        }

        if (now >= FocusHabit.blockEnd(focus, start)) endBlock(habitId, date)
    }

    private suspend fun interruptLocked(habitId: Long, now: Long) {
        val settings = repository.getSettings(habitId)
        val start = FocusHabit.activeBlockStart(settings) ?: return
        val date = FocusHabit.dateOf(start)
        repository.getFocusSessions(habitId, date)
            .filter { it.endedAt == null }
            .forEach { repository.finishFocusSession(it, now, completed = false) }
        endBlock(habitId, date)
    }

    private suspend fun endBlock(habitId: Long, date: LocalDate) {
        val completed = repository.getFocusSessions(habitId, date).count { it.completed }
        repository.saveEntry(habitId, date, completed)
        repository.saveSetting(habitId, FocusHabit.KEY_ACTIVE_BLOCK_START, "")
    }
}
