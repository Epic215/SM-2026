package com.example.habittracker.ui.screens.builtin.focus

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.habittracker.data.HabitRepository
import com.example.habittracker.data.focus.FocusBlockManager
import com.example.habittracker.data.model.Habit
import com.example.habittracker.domain.builtin.FocusDayState
import com.example.habittracker.domain.builtin.FocusHabit
import com.example.habittracker.domain.builtin.FocusPhase
import com.example.habittracker.domain.builtin.FocusSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

data class FocusSessionUiState(
    val habit: Habit? = null,
    val settings: FocusSettings = FocusSettings.DEFAULT,
    val dayState: FocusDayState? = null,
    /** Non-null while the block is running. */
    val phase: FocusPhase? = null,
    /** Completed sessions once the block has ended. */
    val completed: Int? = null,
    val isLoading: Boolean = true,
)

class FocusSessionViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: HabitRepository,
    private val manager: FocusBlockManager,
) : ViewModel() {

    private val habitId: Long = checkNotNull(savedStateHandle[HABIT_ID_ARG])
    private val autoStart: Boolean = savedStateHandle[AUTO_START_ARG] ?: false
    private val today = LocalDate.now()

    private val ticker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000)
        }
    }

    init {
        viewModelScope.launch {
            if (autoStart) manager.startBlock(habitId) else manager.sync(habitId)
        }
    }

    private var lastPhaseKey: String? = null

    val uiState: StateFlow<FocusSessionUiState> = combine(
        repository.observeHabit(habitId),
        repository.observeSettings(habitId),
        repository.observeEntries(today, today),
        ticker,
    ) { habit, settings, entries, now ->
        val focus = FocusSettings.from(settings)
        val todayValue = entries.firstOrNull { it.habitId == habitId }?.value
        val start = FocusHabit.activeBlockStart(settings)
        val phase = start?.let { FocusHabit.phaseAt(focus, it, now) }
        syncOnPhaseChange(phase)
        FocusSessionUiState(
            habit = habit,
            settings = focus,
            dayState = habit?.let { FocusHabit.todayState(it, settings, todayValue, LocalDateTime.now()) },
            phase = phase,
            completed = if (start == null) todayValue else null,
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FocusSessionUiState())

    fun startBlock() {
        viewModelScope.launch { manager.startBlock(habitId) }
    }

    fun stopBlock() {
        viewModelScope.launch { manager.stopBlock(habitId) }
    }

    /** Session rows are written when a session starts or ends, so sync only on transitions. */
    private fun syncOnPhaseChange(phase: FocusPhase?) {
        val key = phase?.key()
        if (key != null && key != lastPhaseKey) {
            lastPhaseKey = key
            viewModelScope.launch { manager.sync(habitId) }
        }
    }

    companion object {
        const val HABIT_ID_ARG = "habitId"
        const val AUTO_START_ARG = "autoStart"
    }
}

/** Identifies a phase regardless of the remaining time. */
fun FocusPhase.key(): String = when (this) {
    is FocusPhase.Session -> "S$number"
    is FocusPhase.Break -> "B$afterSession"
    FocusPhase.Done -> "D"
}
