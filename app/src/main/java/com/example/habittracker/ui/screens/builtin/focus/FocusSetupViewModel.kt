package com.example.habittracker.ui.screens.builtin.focus

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.habittracker.data.HabitRepository
import com.example.habittracker.data.model.FrequencyType
import com.example.habittracker.data.model.Habit
import com.example.habittracker.data.model.HabitKind
import com.example.habittracker.data.reminder.ReminderScheduler
import com.example.habittracker.domain.builtin.FocusHabit
import com.example.habittracker.domain.builtin.FocusSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek

data class FocusSetupUiState(
    val isEditing: Boolean = false,
    val name: String = FocusHabit.name,
    val settings: FocusSettings = FocusSettings.DEFAULT,
    val days: Set<DayOfWeek> = DEFAULT_DAYS,
    val reminderMinutes: Int? = null,
    val isSaving: Boolean = false,
) {
    val canSave: Boolean get() = !isSaving && name.isNotBlank() && days.isNotEmpty()

    companion object {
        val DEFAULT_DAYS = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
        )
    }
}

class FocusSetupViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: HabitRepository,
    private val reminderScheduler: ReminderScheduler,
) : ViewModel() {

    private val habitId: Long? = savedStateHandle.get<Long>(HABIT_ID_ARG)?.takeIf { it > 0 }
    private var original: Habit? = null

    private val _uiState = MutableStateFlow(FocusSetupUiState(isEditing = habitId != null))
    val uiState: StateFlow<FocusSetupUiState> = _uiState.asStateFlow()

    init {
        if (habitId != null) {
            viewModelScope.launch {
                val habit = repository.observeHabit(habitId).first() ?: return@launch
                val settings = repository.observeSettings(habitId).first()
                original = habit
                _uiState.update {
                    it.copy(
                        name = habit.name,
                        settings = FocusSettings.from(settings),
                        days = if (habit.frequencyType == FrequencyType.SPECIFIC_DAYS) {
                            habit.daysOfWeek
                        } else {
                            DayOfWeek.entries.toSet()
                        },
                        reminderMinutes = habit.reminderMinutes,
                    )
                }
            }
        }
    }

    fun onNameChange(name: String) = _uiState.update { it.copy(name = name) }

    fun updateSettings(transform: (FocusSettings) -> FocusSettings) =
        _uiState.update { it.copy(settings = transform(it.settings)) }

    fun toggleDay(day: DayOfWeek) = _uiState.update {
        it.copy(days = if (day in it.days) it.days - day else it.days + day)
    }

    fun onReminderChange(minutes: Int?) = _uiState.update { it.copy(reminderMinutes = minutes) }

    fun save(onSaved: () -> Unit) {
        val state = _uiState.value
        if (!state.canSave) return
        _uiState.update { it.copy(isSaving = true) }

        viewModelScope.launch {
            val habit = (original ?: Habit(name = "", kind = HabitKind.FOCUS, color = FocusHabit.defaultColor)).copy(
                name = state.name.trim(),
                frequencyType = FrequencyType.SPECIFIC_DAYS,
                daysOfWeek = state.days,
                reminderMinutes = state.reminderMinutes,
            )
            val id = repository.saveBuiltInHabit(habit, state.settings.toMap())
            reminderScheduler.schedule(habit.copy(id = id))
            onSaved()
        }
    }

    fun delete(onDeleted: () -> Unit) {
        val current = original ?: return
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            reminderScheduler.cancel(current.id)
            repository.deleteHabit(current)
            onDeleted()
        }
    }

    companion object {
        const val HABIT_ID_ARG = "habitId"
    }
}
