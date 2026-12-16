package com.example.habittracker.ui.screens.edit

import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.habittracker.data.HabitRepository
import com.example.habittracker.data.model.FrequencyType
import com.example.habittracker.data.model.Habit
import com.example.habittracker.data.model.HabitType
import com.example.habittracker.data.reminder.ReminderScheduler
import com.example.habittracker.domain.UNIT_HOURS
import com.example.habittracker.domain.UNIT_MINUTES
import com.example.habittracker.domain.isTimeBased
import com.example.habittracker.ui.components.HabitColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek

enum class MeasureMode { YES_NO, QUANTITY, TIME }

data class HabitEditUiState(
    val isEditing: Boolean = false,
    val type: HabitType = HabitType.POSITIVE,
    val measureMode: MeasureMode = MeasureMode.YES_NO,
    val goalText: String = "",
    val unit: String = "",
    val timeUnit: String = UNIT_MINUTES,
    val name: String = "",
    val description: String = "",
    val color: Int = HabitColors.first().toArgb(),
    val frequencyType: FrequencyType = FrequencyType.DAILY,
    val target: Int = 3,
    val daysOfWeek: Set<DayOfWeek> = emptySet(),
    val reminderMinutes: Int? = null,
    val isSaving: Boolean = false,
) {
    val parsedGoal: Int? get() = goalText.toIntOrNull()
    val maxGoal: Int
        get() = when (measureMode) {
            MeasureMode.YES_NO -> 1
            MeasureMode.QUANTITY -> 1_000_000
            MeasureMode.TIME -> if (timeUnit == UNIT_HOURS) 24 else 1440
        }
    val isGoalValid: Boolean
        get() = measureMode == MeasureMode.YES_NO || (parsedGoal != null && parsedGoal in 1..maxGoal)

    val canSave: Boolean
        get() = !isSaving && name.isNotBlank() && isGoalValid &&
            (type == HabitType.NEGATIVE || frequencyType != FrequencyType.SPECIFIC_DAYS || daysOfWeek.isNotEmpty())
}

class HabitEditViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: HabitRepository,
    private val reminderScheduler: ReminderScheduler,
) : ViewModel() {

    private val habitId: Long? = savedStateHandle.get<Long>(HABIT_ID_ARG)?.takeIf { it > 0 }
    private var original: Habit? = null

    private val _uiState = MutableStateFlow(
        HabitEditUiState(
            isEditing = habitId != null,
            frequencyType = if (savedStateHandle.get<Boolean>(SPORADIC_ARG) == true) {
                FrequencyType.NONE
            } else {
                FrequencyType.DAILY
            },
        )
    )
    val uiState: StateFlow<HabitEditUiState> = _uiState.asStateFlow()

    init {
        if (habitId != null) {
            viewModelScope.launch {
                val habit = repository.observeHabit(habitId).first() ?: return@launch
                original = habit
                val mode = when {
                    habit.goalValue == null -> MeasureMode.YES_NO
                    habit.isTimeBased -> MeasureMode.TIME
                    else -> MeasureMode.QUANTITY
                }
                val loadedTimeUnit = if (habit.isTimeBased && habit.unit == UNIT_HOURS && habit.goalValue!! % 3600 == 0) {
                    UNIT_HOURS
                } else {
                    UNIT_MINUTES
                }
                val loadedGoalText = when (mode) {
                    MeasureMode.YES_NO -> ""
                    MeasureMode.QUANTITY -> habit.goalValue.toString()
                    MeasureMode.TIME -> {
                        val divisor = if (loadedTimeUnit == UNIT_HOURS) 3600 else 60
                        (habit.goalValue!! / divisor).coerceAtLeast(1).toString()
                    }
                }
                _uiState.update {
                    it.copy(
                        type = habit.type,
                        measureMode = mode,
                        goalText = loadedGoalText,
                        unit = if (mode == MeasureMode.QUANTITY) habit.unit else "",
                        timeUnit = loadedTimeUnit,
                        name = habit.name,
                        description = habit.description,
                        color = habit.color,
                        frequencyType = habit.frequencyType,
                        target = if (habit.frequencyType == FrequencyType.TIMES_PER_WEEK) habit.target else it.target,
                        daysOfWeek = habit.daysOfWeek,
                        reminderMinutes = habit.reminderMinutes,
                    )
                }
            }
        }
    }

    fun onTypeChange(type: HabitType) = _uiState.update { it.copy(type = type) }

    fun onMeasureModeChange(mode: MeasureMode) = _uiState.update { state ->
        if (state.measureMode == mode) state
        else state.copy(
            measureMode = mode,
            goalText = when (mode) {
                MeasureMode.YES_NO -> ""
                MeasureMode.QUANTITY -> if (state.measureMode == MeasureMode.TIME) "" else state.goalText
                MeasureMode.TIME -> "30"
            },
            timeUnit = UNIT_MINUTES,
        )
    }

    fun onGoalTextChange(text: String) {
        if (text.length <= 7 && text.all(Char::isDigit)) {
            _uiState.update { it.copy(goalText = text) }
        }
    }

    fun onUnitChange(unit: String) {
        if (unit.length <= 20) _uiState.update { it.copy(unit = unit) }
    }

    fun onTimeUnitChange(unit: String) = _uiState.update { state ->
        val goal = state.goalText.toIntOrNull()
        val adjusted = if (unit == UNIT_HOURS && (goal == null || goal > 24)) "1" else state.goalText
        state.copy(timeUnit = unit, goalText = adjusted)
    }

    fun onNameChange(name: String) = _uiState.update { it.copy(name = name) }

    fun onDescriptionChange(description: String) = _uiState.update { it.copy(description = description) }

    fun onColorChange(color: Int) = _uiState.update { it.copy(color = color) }

    fun onFrequencyChange(type: FrequencyType) = _uiState.update { it.copy(frequencyType = type) }

    fun onTargetChange(target: Int) =
        _uiState.update { it.copy(target = target.coerceIn(MIN_TARGET, MAX_TARGET)) }

    fun onDayToggle(day: DayOfWeek) = _uiState.update {
        it.copy(daysOfWeek = if (day in it.daysOfWeek) it.daysOfWeek - day else it.daysOfWeek + day)
    }

    fun onReminderChange(minutes: Int?) = _uiState.update { it.copy(reminderMinutes = minutes) }

    fun save(onSaved: () -> Unit) {
        val state = _uiState.value
        if (!state.canSave) return
        _uiState.update { it.copy(isSaving = true) }

        val frequency = if (state.type == HabitType.NEGATIVE) FrequencyType.DAILY else state.frequencyType
        val target = if (frequency == FrequencyType.TIMES_PER_WEEK) state.target else 1
        val days = if (frequency == FrequencyType.SPECIFIC_DAYS) state.daysOfWeek else emptySet()
        val goalValue: Int? = when (state.measureMode) {
            MeasureMode.YES_NO -> null
            MeasureMode.QUANTITY -> state.parsedGoal
            MeasureMode.TIME -> state.parsedGoal?.let { it * if (state.timeUnit == UNIT_HOURS) 3600 else 60 }
        }
        val unit: String = when (state.measureMode) {
            MeasureMode.YES_NO -> ""
            MeasureMode.QUANTITY -> state.unit.trim()
            MeasureMode.TIME -> state.timeUnit
        }

        viewModelScope.launch {
            val current = original
            val savedHabit = if (current == null) {
                val habit = Habit(
                    type = state.type,
                    name = state.name.trim(),
                    description = state.description.trim(),
                    frequencyType = frequency,
                    target = target,
                    daysOfWeek = days,
                    color = state.color,
                    goalValue = goalValue,
                    unit = unit,
                    reminderMinutes = state.reminderMinutes,
                )
                val id = repository.addHabit(habit)
                habit.copy(id = id)
            } else {
                val updated = current.copy(
                    name = state.name.trim(),
                    description = state.description.trim(),
                    frequencyType = frequency,
                    target = target,
                    daysOfWeek = days,
                    color = state.color,
                    goalValue = goalValue,
                    unit = unit,
                    reminderMinutes = state.reminderMinutes,
                )
                repository.updateHabit(updated)
                updated
            }
            reminderScheduler.schedule(savedHabit)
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
        const val SPORADIC_ARG = "sporadic"
        const val MIN_TARGET = 1
        const val MAX_TARGET = 6
    }
}
