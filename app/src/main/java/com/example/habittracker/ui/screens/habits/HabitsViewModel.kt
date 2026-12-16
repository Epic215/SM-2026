package com.example.habittracker.ui.screens.habits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.habittracker.data.HabitRepository
import com.example.habittracker.data.focus.FocusBlockManager
import com.example.habittracker.data.model.FrequencyType
import com.example.habittracker.data.model.Habit
import com.example.habittracker.data.model.HabitKind
import com.example.habittracker.data.usage.UsageStatsReader
import com.example.habittracker.domain.StopwatchState
import com.example.habittracker.domain.builtin.BuiltInHabits
import com.example.habittracker.domain.builtin.DayOutcome
import com.example.habittracker.domain.builtin.FocusHabit
import com.example.habittracker.domain.builtin.FocusSettings
import com.example.habittracker.domain.builtin.ScreenTimeSettings
import com.example.habittracker.domain.habitProgress
import com.example.habittracker.domain.isActiveOn
import com.example.habittracker.domain.isDueOn
import com.example.habittracker.domain.isMarked
import com.example.habittracker.domain.isNegative
import com.example.habittracker.domain.isTimeBased
import com.example.habittracker.domain.startOfWeek
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

data class DayCell(
    val date: LocalDate,
    val done: Boolean,
    val scheduled: Boolean,
    val value: Int = 0,
)

data class HabitRowState(
    val habit: Habit,
    val days: List<DayCell>,
    val todayValue: Int,
    val doneThisWeek: Int,
    val isDueToday: Boolean,
    /** NEGATIVE habits only. */
    val daysSinceLastSlip: Int? = null,
    /** Time-based measurable habits only. */
    val stopwatch: StopwatchState = StopwatchState.IDLE,
) {
    val isDoneToday: Boolean get() = habit.isMarked(todayValue)
}

data class BuiltInRowState(
    val habit: Habit,
    val settings: Map<String, String>,
    val todayValue: Int?,
    val outcome: DayOutcome,
    val minimumMinutes: Int?,
    /** packageName → launcher label; used by screen-time row. */
    val packageLabels: Map<String, String> = emptyMap(),
)

data class HabitsUiState(
    val days: List<LocalDate> = emptyList(),
    val scheduled: List<HabitRowState> = emptyList(),
    val builtIn: List<BuiltInRowState> = emptyList(),
    val sporadic: List<HabitRowState> = emptyList(),
    val avoid: List<HabitRowState> = emptyList(),
    val archived: List<Habit> = emptyList(),
    val doneToday: Int = 0,
    val dueToday: Int = 0,
    val slipsToday: Int = 0,
    val hasUsageAccess: Boolean = false,
    val isLoading: Boolean = true,
) {
    val isEmpty: Boolean
        get() = scheduled.isEmpty() && builtIn.isEmpty() && sporadic.isEmpty() && avoid.isEmpty() && archived.isEmpty()
}

class HabitsViewModel(
    private val repository: HabitRepository,
    private val usageStatsReader: UsageStatsReader,
    private val focusBlockManager: FocusBlockManager,
) : ViewModel() {

    private val today = LocalDate.now()
    private val days = (VISIBLE_DAYS - 1 downTo 0).map { today.minusDays(it.toLong()) }
    private val weekStart = today.startOfWeek()
    private val from = if (weekStart.isBefore(days.first())) weekStart else days.first()

    /** Re-evaluates time-based outcomes while the screen is open. */
    private val now = flow {
        while (true) {
            emit(LocalDateTime.now())
            delay(60_000)
        }
    }

    init {
        viewModelScope.launch {
            combine(
                repository.observeActiveHabits(),
                repository.observeAllSettings(),
                repository.observeAllEntries(),
                now,
            ) { habits, settings, entries, _ ->
                Triple(habits, settings, entries)
            }.collect { (habits, settings, entries) ->
                syncScreenTime(habits, settings, entries)
            }
        }
        viewModelScope.launch {
            repository.observeAllSettings().collectLatest { allSettings ->
                val active = allSettings.filterValues { FocusHabit.activeBlockStart(it) != null }
                if (active.isEmpty()) return@collectLatest
                focusBlockManager.syncAll()
                val nextEnd = active.values.minOfOrNull { map ->
                    val start = FocusHabit.activeBlockStart(map) ?: return@minOfOrNull Long.MAX_VALUE
                    FocusHabit.blockEnd(FocusSettings.from(map), start)
                } ?: return@collectLatest
                val remaining = nextEnd - System.currentTimeMillis()
                if (remaining > 0) {
                    delay(remaining + 200)
                    focusBlockManager.syncAll()
                }
            }
        }
    }

    val uiState: StateFlow<HabitsUiState> = combine(
        repository.observeActiveHabits(),
        repository.observeArchivedHabits(),
        repository.observeAllEntries(),
        repository.observeAllSettings(),
        now,
    ) { habits, archivedHabits, allEntries, settings, now ->
        val weekEntries = allEntries.filter { !it.date.isBefore(from) && !it.date.isAfter(today) }
        val weekValuesByHabit = weekEntries
            .groupBy { it.habitId }
            .mapValues { (_, list) -> list.associate { it.date to it.value } }
        val valueToday = allEntries.filter { it.date == today }.associate { it.habitId to it.value }
        val entriesByHabit = allEntries.groupBy { it.habitId }

        val builtInRows = habits.mapNotNull { habit ->
            if (BuiltInHabits.find(habit.kind) == null) return@mapNotNull null
            val habitSettings = settings[habit.id].orEmpty()
            val progress = habitProgress(habit, entriesByHabit[habit.id].orEmpty(), habitSettings, now)
            val packageLabels = if (habit.kind == HabitKind.SCREEN_TIME) {
                usageStatsReader.labelsFor(ScreenTimeSettings.from(habitSettings).packages)
            } else {
                emptyMap()
            }
            BuiltInRowState(
                habit = habit,
                settings = habitSettings,
                todayValue = valueToday[habit.id],
                outcome = progress.todayOutcome ?: DayOutcome.PENDING,
                minimumMinutes = progress.todayMinimumMinutes,
                packageLabels = packageLabels,

            )
        }
        val builtInIds = builtInRows.mapTo(mutableSetOf()) { it.habit.id }

        val rows = habits.filter { it.id !in builtInIds }.map { habit ->
            val valuesByDate = weekValuesByHabit[habit.id].orEmpty()
            val doneDates = valuesByDate.filterValues { habit.isMarked(it) }.keys
            HabitRowState(
                habit = habit,
                days = days.map { DayCell(it, it in doneDates, habit.isActiveOn(it), valuesByDate[it] ?: 0) },
                todayValue = valueToday[habit.id] ?: 0,
                doneThisWeek = doneDates.count { it.startOfWeek() == weekStart },
                isDueToday = !habit.isNegative && habit.isDueOn(today, doneDates),
                daysSinceLastSlip = if (habit.isNegative) {
                    val lastSlip = entriesByHabit[habit.id].orEmpty()
                        .filter { habit.isMarked(it.value) }
                        .maxOfOrNull { it.date }
                    ChronoUnit.DAYS.between(lastSlip ?: habit.startDate, today).toInt()
                } else {
                    null
                },
                stopwatch = if (habit.isTimeBased) {
                    StopwatchState.from(settings[habit.id].orEmpty())
                } else {
                    StopwatchState.IDLE
                },
            )
        }
        val (avoid, positive) = rows.partition { it.habit.isNegative }
        val (sporadic, scheduled) = positive.partition { it.habit.frequencyType == FrequencyType.NONE }
        val due = scheduled.filter { it.isDueToday }
        val dueBuiltIn = builtInRows.filter { it.habit.isActiveOn(today) }

        HabitsUiState(
            days = days,
            scheduled = scheduled,
            builtIn = builtInRows,
            sporadic = sporadic,
            avoid = avoid,
            archived = archivedHabits,
            doneToday = due.count { it.isDoneToday } + dueBuiltIn.count { it.outcome == DayOutcome.SUCCESS },
            dueToday = due.size + dueBuiltIn.size,
            slipsToday = avoid.count { it.isDoneToday },
            hasUsageAccess = usageStatsReader.hasUsageAccess(),
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitsUiState())

    fun toggle(habitId: Long, date: LocalDate) {
        viewModelScope.launch { repository.toggleEntry(habitId, date) }
    }

    fun setMeasurableValue(habitId: Long, date: LocalDate, value: Int) {
        viewModelScope.launch { repository.setEntryValue(habitId, date, value) }
    }

    fun startStopwatch(habitId: Long) {
        viewModelScope.launch { repository.startStopwatch(habitId) }
    }

    fun pauseStopwatch(habitId: Long) {
        viewModelScope.launch { repository.pauseStopwatch(habitId) }
    }

    fun resetStopwatch(habitId: Long) {
        viewModelScope.launch { repository.resetStopwatch(habitId) }
    }

    fun commitStopwatch(habitId: Long) {
        viewModelScope.launch { repository.commitStopwatch(habitId, today) }
    }

    fun setBuiltInValue(habitId: Long, value: Int?) {
        viewModelScope.launch {
            if (value == null) repository.removeEntry(habitId, today) else repository.saveEntry(habitId, today, value)
        }
    }

    fun openUsageAccessSettings() = usageStatsReader.openUsageAccessSettings()

    private suspend fun syncScreenTime(
        habits: List<Habit>,
        settings: Map<Long, Map<String, String>>,
        entries: List<com.example.habittracker.data.model.HabitEntry>,
    ) {
        if (!usageStatsReader.hasUsageAccess()) return
        val entriesByHabit = entries.groupBy { it.habitId }
        val valueToday = entries.filter { it.date == today }.associate { it.habitId to it.value }
        val weekAgo = today.minusDays(SCREEN_TIME_BACKFILL_DAYS)
        for (habit in habits) {
            if (habit.kind != HabitKind.SCREEN_TIME) continue
            val screenSettings = ScreenTimeSettings.from(settings[habit.id].orEmpty())
            if (screenSettings.packages.isEmpty()) continue
            val existingDates = entriesByHabit[habit.id].orEmpty().mapTo(mutableSetOf()) { it.date }
            var date = if (habit.startDate.isAfter(weekAgo)) habit.startDate else weekAgo
            while (date.isBefore(today)) {
                if (date !in existingDates) {
                    val pastMinutes = usageStatsReader.foregroundMinutesOn(screenSettings.packages, date)
                    repository.saveEntry(habit.id, date, pastMinutes)
                }
                date = date.plusDays(1)
            }
            val minutes = usageStatsReader.foregroundMinutesToday(screenSettings.packages)
            if (valueToday[habit.id] != minutes) {
                repository.saveEntry(habit.id, today, minutes)
            }
        }
    }

    companion object {
        const val VISIBLE_DAYS = 5
        private const val SCREEN_TIME_BACKFILL_DAYS = 7L
    }
}
