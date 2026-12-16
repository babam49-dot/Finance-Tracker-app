package com.example.ethfinance.presentation.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ethfinance.core.util.DateUtils
import com.example.ethfinance.core.util.MoneyFormatter
import com.example.ethfinance.domain.goal.GoalAlertChecker
import com.example.ethfinance.domain.goal.GoalAlertEvaluator
import com.example.ethfinance.domain.goal.GoalProgressMetrics
import com.example.ethfinance.domain.model.Goal
import com.example.ethfinance.domain.repository.GoalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GoalItemUiModel(
    val goal: Goal,
    val metrics: GoalProgressMetrics,
    val deadlineLabel: String
)

data class GoalAmountDialogState(
    val goal: Goal,
    val isWithdraw: Boolean,
    val amountInput: String = "",
    val validationError: String? = null,
    val isSaving: Boolean = false
)

data class ManageGoalsUiState(
    val goals: List<GoalItemUiModel> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val celebrationMessage: String? = null,
    val amountDialog: GoalAmountDialogState? = null,
    val deleteConfirmGoal: Goal? = null
)

sealed interface ManageGoalsUiEvent {
    data class OpenAddMoney(val goal: Goal) : ManageGoalsUiEvent
    data class OpenWithdraw(val goal: Goal) : ManageGoalsUiEvent
    data class UpdateAmountInput(val value: String) : ManageGoalsUiEvent
    data object SubmitAmountChange : ManageGoalsUiEvent
    data object DismissAmountDialog : ManageGoalsUiEvent
    data class RequestDeleteGoal(val goal: Goal) : ManageGoalsUiEvent
    data object ConfirmDeleteGoal : ManageGoalsUiEvent
    data object DismissDeleteGoal : ManageGoalsUiEvent
    data object DismissCelebration : ManageGoalsUiEvent
    data object ClearError : ManageGoalsUiEvent
}

@HiltViewModel
class ManageGoalsViewModel @Inject constructor(
    private val goalRepository: GoalRepository,
    private val goalAlertChecker: GoalAlertChecker
) : ViewModel() {

    private val _uiState = MutableStateFlow(ManageGoalsUiState())
    val uiState: StateFlow<ManageGoalsUiState> = _uiState.asStateFlow()

    init {
        observeGoals()
        viewModelScope.launch {
            goalAlertChecker.checkAllGoals()
        }
    }

    private fun observeGoals() {
        viewModelScope.launch {
            goalRepository.getGoalsFlow()
                .catch { throwable ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = throwable.message ?: "Failed to load savings goals."
                        )
                    }
                }
                .collect { goals ->
                    val now = System.currentTimeMillis()
                    val uiItems = goals.map { goal ->
                        GoalItemUiModel(
                            goal = goal,
                            metrics = GoalAlertEvaluator.calculateProgress(goal, now),
                            deadlineLabel = DateUtils.formatDateShort(goal.deadlineMillis)
                        )
                    }
                    _uiState.update {
                        it.copy(
                            goals = uiItems,
                            isLoading = false
                        )
                    }
                }
        }
    }

    fun onEvent(event: ManageGoalsUiEvent) {
        when (event) {
            is ManageGoalsUiEvent.OpenAddMoney -> {
                _uiState.update {
                    it.copy(
                        errorMessage = null,
                        amountDialog = GoalAmountDialogState(goal = event.goal, isWithdraw = false)
                    )
                }
            }
            is ManageGoalsUiEvent.OpenWithdraw -> {
                _uiState.update {
                    it.copy(
                        errorMessage = null,
                        amountDialog = GoalAmountDialogState(goal = event.goal, isWithdraw = true)
                    )
                }
            }
            is ManageGoalsUiEvent.UpdateAmountInput -> {
                _uiState.update { state ->
                    state.copy(
                        amountDialog = state.amountDialog?.copy(
                            amountInput = event.value,
                            validationError = null
                        )
                    )
                }
            }
            ManageGoalsUiEvent.SubmitAmountChange -> submitAmountChange()
            ManageGoalsUiEvent.DismissAmountDialog -> _uiState.update { it.copy(amountDialog = null) }
            is ManageGoalsUiEvent.RequestDeleteGoal -> _uiState.update { it.copy(deleteConfirmGoal = event.goal) }
            ManageGoalsUiEvent.ConfirmDeleteGoal -> confirmDeleteGoal()
            ManageGoalsUiEvent.DismissDeleteGoal -> _uiState.update { it.copy(deleteConfirmGoal = null) }
            ManageGoalsUiEvent.DismissCelebration -> _uiState.update { it.copy(celebrationMessage = null) }
            ManageGoalsUiEvent.ClearError -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun submitAmountChange() {
        val dialog = _uiState.value.amountDialog ?: return
        val amountMinor = MoneyFormatter.parseToSantim(dialog.amountInput)
        if (amountMinor == null || amountMinor <= 0L) {
            _uiState.update {
                it.copy(amountDialog = dialog.copy(validationError = "Enter an amount greater than 0 ETB."))
            }
            return
        }

        if (dialog.isWithdraw && amountMinor > dialog.goal.savedAmountMinor) {
            _uiState.update {
                it.copy(
                    amountDialog = dialog.copy(
                        validationError = "Cannot withdraw more than current savings (${MoneyFormatter.formatSantim(dialog.goal.savedAmountMinor)})."
                    )
                )
            }
            return
        }

        _uiState.update { it.copy(amountDialog = dialog.copy(isSaving = true, validationError = null)) }
        viewModelScope.launch {
            try {
                if (dialog.isWithdraw) {
                    goalRepository.withdrawFromGoal(dialog.goal.id, amountMinor)
                    _uiState.update { it.copy(amountDialog = null) }
                } else {
                    val result = goalRepository.depositToGoal(dialog.goal.id, amountMinor)
                    val celebration = if (result.justCompleted) {
                        "Congratulations! You reached your \"${result.updatedGoal.name}\" goal of ${MoneyFormatter.formatSantim(result.updatedGoal.targetAmountMinor)}!"
                    } else null
                    _uiState.update {
                        it.copy(
                            amountDialog = null,
                            celebrationMessage = celebration ?: it.celebrationMessage
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        amountDialog = dialog.copy(
                            isSaving = false,
                            validationError = e.message ?: "Failed to update goal."
                        )
                    )
                }
            }
        }
    }

    private fun confirmDeleteGoal() {
        val target = _uiState.value.deleteConfirmGoal ?: return
        _uiState.update { it.copy(deleteConfirmGoal = null) }
        viewModelScope.launch {
            try {
                goalRepository.deleteGoal(target.id)
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Could not delete goal.") }
            }
        }
    }
}
