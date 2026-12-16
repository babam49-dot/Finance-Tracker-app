package com.example.ethfinance.presentation.goals

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ethfinance.core.util.DateUtils
import com.example.ethfinance.core.util.MoneyFormatter
import com.example.ethfinance.domain.repository.GoalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject

data class GoalEditorUiState(
    val goalId: Long? = null,
    val nameInput: String = "",
    val targetInput: String = "",
    val deadlineMillis: Long = GoalEditorViewModel.defaultDeadlineMillis(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val validationError: String? = null,
    val isSaved: Boolean = false
) {
    val isEditing: Boolean get() = goalId != null
}

data class ValidatedGoalInput(
    val name: String,
    val targetMinor: Long,
    val deadlineMillis: Long
)

sealed class GoalValidationResult {
    data class Valid(val value: ValidatedGoalInput) : GoalValidationResult()
    data class Invalid(val message: String) : GoalValidationResult()
}

@HiltViewModel
class GoalEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val goalRepository: GoalRepository
) : ViewModel() {

    private val argGoalId: Long = savedStateHandle.get<Long>("goalId") ?: -1L
    private val editingId: Long? = argGoalId.takeIf { it > 0L }

    private val _uiState = MutableStateFlow(
        GoalEditorUiState(
            goalId = editingId,
            isLoading = editingId != null
        )
    )
    val uiState: StateFlow<GoalEditorUiState> = _uiState.asStateFlow()

    init {
        if (editingId != null) {
            loadGoal(editingId)
        }
    }

    private fun loadGoal(id: Long) {
        viewModelScope.launch {
            val goal = goalRepository.getGoalById(id)
            if (goal == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        validationError = "Savings goal not found."
                    )
                }
            } else {
                val targetText = if (goal.targetAmountMinor % 100L == 0L) {
                    (goal.targetAmountMinor / 100L).toString()
                } else {
                    String.format(Locale.US, "%.2f", goal.targetAmountMinor / 100.0)
                }
                _uiState.update {
                    it.copy(
                        goalId = goal.id,
                        nameInput = goal.name,
                        targetInput = targetText,
                        deadlineMillis = goal.deadlineMillis,
                        isLoading = false
                    )
                }
            }
        }
    }

    fun updateName(name: String) {
        _uiState.update { it.copy(nameInput = name, validationError = null) }
    }

    fun updateTarget(target: String) {
        _uiState.update { it.copy(targetInput = target, validationError = null) }
    }

    fun updateDeadlineFromPickerUtc(utcPickerMillis: Long) {
        val addisEndOfDay = utcPickerMillisToAddisEndOfDay(utcPickerMillis)
        _uiState.update { it.copy(deadlineMillis = addisEndOfDay, validationError = null) }
    }

    fun saveGoal() {
        val state = _uiState.value
        val result = validateGoalInput(
            name = state.nameInput,
            targetInput = state.targetInput,
            deadlineMillis = state.deadlineMillis,
            requireFutureOrToday = !state.isEditing
        )

        when (result) {
            is GoalValidationResult.Invalid -> {
                _uiState.update { it.copy(validationError = result.message) }
            }
            is GoalValidationResult.Valid -> {
                val valid = result.value
                _uiState.update { it.copy(isSaving = true, validationError = null) }
                viewModelScope.launch {
                    try {
                        if (state.goalId == null) {
                            goalRepository.createGoal(
                                name = valid.name,
                                targetAmountMinor = valid.targetMinor,
                                deadlineMillis = valid.deadlineMillis
                            )
                        } else {
                            goalRepository.updateGoal(
                                id = state.goalId,
                                name = valid.name,
                                targetAmountMinor = valid.targetMinor,
                                deadlineMillis = valid.deadlineMillis
                            )
                        }
                        _uiState.update { it.copy(isSaving = false, isSaved = true) }
                    } catch (e: Exception) {
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                validationError = e.message ?: "Failed to save goal."
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun defaultDeadlineMillis(nowMillis: Long = System.currentTimeMillis()): Long {
            val cal = Calendar.getInstance(DateUtils.ADDIS_TIME_ZONE).apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, 30)
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            return cal.timeInMillis
        }

        fun utcPickerMillisToAddisEndOfDay(utcMillis: Long): Long {
            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = utcMillis
            }
            val addisCal = Calendar.getInstance(DateUtils.ADDIS_TIME_ZONE).apply {
                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            return addisCal.timeInMillis
        }

        fun addisMillisToUtcPickerMillis(addisMillis: Long): Long {
            val addisCal = Calendar.getInstance(DateUtils.ADDIS_TIME_ZONE).apply {
                timeInMillis = addisMillis
            }
            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(Calendar.YEAR, addisCal.get(Calendar.YEAR))
                set(Calendar.MONTH, addisCal.get(Calendar.MONTH))
                set(Calendar.DAY_OF_MONTH, addisCal.get(Calendar.DAY_OF_MONTH))
            }
            return utcCal.timeInMillis
        }

        fun validateGoalInput(
            name: String,
            targetInput: String,
            deadlineMillis: Long,
            requireFutureOrToday: Boolean = true,
            nowMillis: Long = System.currentTimeMillis()
        ): GoalValidationResult {
            val cleanName = name.trim()
            if (cleanName.isEmpty()) {
                return GoalValidationResult.Invalid("Enter a name for your savings goal.")
            }

            val targetMinor = MoneyFormatter.parseToSantim(targetInput)
            if (targetMinor == null || targetMinor <= 0L) {
                return GoalValidationResult.Invalid("Enter a valid target amount greater than 0 ETB.")
            }

            if (deadlineMillis <= 0L) {
                return GoalValidationResult.Invalid("Choose a deadline date.")
            }

            if (requireFutureOrToday) {
                val startOfToday = Calendar.getInstance(DateUtils.ADDIS_TIME_ZONE).apply {
                    timeInMillis = nowMillis
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                if (deadlineMillis < startOfToday) {
                    return GoalValidationResult.Invalid("Deadline cannot be in the past.")
                }
            }

            return GoalValidationResult.Valid(
                ValidatedGoalInput(
                    name = cleanName,
                    targetMinor = targetMinor,
                    deadlineMillis = deadlineMillis
                )
            )
        }
    }
}
