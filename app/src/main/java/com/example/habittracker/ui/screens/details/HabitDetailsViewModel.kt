package com.example.habittracker.ui.screens.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.habittracker.data.HabitRepository
import com.example.habittracker.data.model.FocusSession
import com.example.habittracker.data.model.Habit
import com.example.habittracker.data.model.HabitKind
import com.example.habittracker.data.reminder.ReminderScheduler
import com.example.habittracker.data.usage.UsageStatsReader
import com.example.habittracker.domain.DedicatedStats
import com.example.habittracker.domain.HabitStats
import com.example.habittracker.domain.StatsPeriod
import com.example.habittracker.domain.builtin.BuiltInHabits
import com.example.habittracker.domain.builtin.ScreenTimeSettings
import com.example.habittracker.domain.calculateDedicatedStats
import com.example.habittracker.domain.calculateStats
import com.example.habittracker.domain.habitProgress
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

data class HabitDetailsUiState(
    val habit: Habit? = null,
    val settings: Map<String, String> = emptyMap(),
    val entriesByDate: Map<LocalDate, Int> = emptyMap(),
    /** Successful days for the calendar (for regular habits: every entry). */
    val doneDates: Set<LocalDate> = emptySet(),
    val period: StatsPeriod = StatsPeriod.WEEK,
    val stats: HabitStats? = null,
    val dedicatedStats: DedicatedStats? = null,
    val isBuiltIn: Boolean = false,
    val todayMinimumMinutes: Int? = null,
    /** packageName → launcher label; screen-time only. */
    val packageLabels: Map<String, String> = emptyMap(),
    val isLoading: Boolean = true,
)

class HabitDetailsViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: HabitRepository,
    private val usageStatsReader: UsageStatsReader,
    private val reminderScheduler: ReminderScheduler,
) : ViewModel() {

    private val habitId: Long = checkNotNull(savedStateHandle[HABIT_ID_ARG])
    private val period = MutableStateFlow(StatsPeriod.WEEK)

    val today: LocalDate = LocalDate.now()

    private val now = flow {
        while (true) {
            emit(LocalDateTime.now())
            delay(60_000)
        }
    }

    init {
        viewModelScope.launch {
            combine(
                repository.observeHabit(habitId),
                repository.observeSettings(habitId),
                repository.observeEntriesForHabit(habitId),
                now,
            ) { habit, settings, entries, _ ->
                Triple(habit, settings, entries)
            }.collect { (habit, settings, entries) ->
                if (habit?.kind != HabitKind.SCREEN_TIME || habit.archived || !usageStatsReader.hasUsageAccess()) return@collect
                val screenSettings = ScreenTimeSettings.from(settings)
                if (screenSettings.packages.isEmpty()) return@collect
                val datesWithEntry = entries.mapTo(mutableSetOf()) { it.date }
                val weekAgo = today.minusDays(SCREEN_TIME_BACKFILL_DAYS)
                var date = if (habit.startDate.isAfter(weekAgo)) habit.startDate else weekAgo
                while (date.isBefore(today)) {
                    if (date !in datesWithEntry) {
                        val pastMinutes = usageStatsReader.foregroundMinutesOn(screenSettings.packages, date)
                        repository.saveEntry(habitId, date, pastMinutes)
                    }
                    date = date.plusDays(1)
                }
                val minutes = usageStatsReader.foregroundMinutesToday(screenSettings.packages)
                val current = entries.firstOrNull { it.date == today }?.value
                if (current != minutes) repository.saveEntry(habitId, today, minutes)
            }
        }
    }

    private data class HabitData(
        val habit: Habit?,
        val entries: List<com.example.habittracker.data.model.HabitEntry>,
        val settings: Map<String, String>,
        val focusSessions: List<FocusSession>,
    )

    private val habitData = combine(
        repository.observeHabit(habitId),
        repository.observeEntriesForHabit(habitId),
        repository.observeSettings(habitId),
        repository.observeFocusSessions(habitId),
        ::HabitData,
    )

    val uiState: StateFlow<HabitDetailsUiState> = combine(
        habitData,
        period,
        now,
    ) { data, period, now ->
        val habit = data.habit
        val entries = data.entries
        val settings = data.settings
        val entriesByDate = entries.associate { it.date to it.value }
        val progress = habit?.let { habitProgress(it, entries, settings, now) }
        val packageLabels = if (habit?.kind == HabitKind.SCREEN_TIME) {
            usageStatsReader.labelsFor(ScreenTimeSettings.from(settings).packages)
        } else {
            emptyMap()
        }
        HabitDetailsUiState(
            habit = habit,
            settings = settings,
            entriesByDate = entriesByDate,
            doneDates = progress?.doneDates.orEmpty(),
            period = period,
            stats = habit?.let {
                calculateStats(
                    it,
                    progress?.doneDates.orEmpty(),
                    period,
                    today,
                    progress?.isTodayDecided ?: false,
                )
            },
            dedicatedStats = habit?.let {
                calculateDedicatedStats(it, entriesByDate, settings, data.focusSessions, period, now)
            },
            isBuiltIn = habit != null && BuiltInHabits.find(habit.kind) != null,
            todayMinimumMinutes = progress?.todayMinimumMinutes,
            packageLabels = packageLabels,
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitDetailsUiState())

    fun selectPeriod(newPeriod: StatsPeriod) {
        period.value = newPeriod
    }

    fun toggleDay(date: LocalDate) {
        if (date.isAfter(today)) return
        viewModelScope.launch { repository.toggleEntry(habitId, date) }
    }

    fun setDayValue(date: LocalDate, value: Int?) {
        if (date.isAfter(today)) return
        viewModelScope.launch {
            if (value == null) repository.removeEntry(habitId, date)
            else repository.saveEntry(habitId, date, value)
        }
    }

    fun setMeasurableValue(date: LocalDate, value: Int) {
        if (date.isAfter(today)) return
        viewModelScope.launch { repository.setEntryValue(habitId, date, value) }
    }

    fun startStopwatch() {
        viewModelScope.launch { repository.startStopwatch(habitId) }
    }

    fun pauseStopwatch() {
        viewModelScope.launch { repository.pauseStopwatch(habitId) }
    }

    fun resetStopwatch() {
        viewModelScope.launch { repository.resetStopwatch(habitId) }
    }

    fun commitStopwatch() {
        viewModelScope.launch { repository.commitStopwatch(habitId, today) }
    }

    fun setArchived(archived: Boolean) {
        val current = uiState.value.habit ?: return
        viewModelScope.launch {
            repository.setArchived(current, archived)
            if (archived) {
                reminderScheduler.cancel(current.id)
            } else {
                reminderScheduler.schedule(current.copy(archived = false, archivedOn = null))
            }
        }
    }

    companion object {
        const val HABIT_ID_ARG = "habitId"
        private const val SCREEN_TIME_BACKFILL_DAYS = 7L
    }
}
