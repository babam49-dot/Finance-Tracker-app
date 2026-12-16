package com.example.ethfinance.presentation.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ethfinance.core.util.MoneyFormatter
import com.example.ethfinance.data.local.db.entity.CategoryEntity
import com.example.ethfinance.domain.model.Budget
import com.example.ethfinance.domain.repository.BudgetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BudgetEditorState(
    val editingBudgetId: Long? = null,
    val selectedCategoryId: Long? = null,
    val limitInput: String = "",
    val alertThresholdInput: String = "80",
    val validationError: String? = null,
    val isSaving: Boolean = false
) {
    val isEditing: Boolean get() = editingBudgetId != null
}

data class ManageBudgetsUiState(
    val budgets: List<Budget> = emptyList(),
    val expenseCategories: List<CategoryEntity> = emptyList(),
    val usedCategoryIds: Set<Long?> = emptySet(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val editorState: BudgetEditorState? = null,
    val deleteConfirmBudget: Budget? = null
)

sealed class ManageBudgetsUiEvent {
    data object OpenAddBudget : ManageBudgetsUiEvent()
    data class OpenEditBudget(val budget: Budget) : ManageBudgetsUiEvent()
    data object DismissEditor : ManageBudgetsUiEvent()
    data class SelectCategory(val categoryId: Long?) : ManageBudgetsUiEvent()
    data class UpdateLimitInput(val value: String) : ManageBudgetsUiEvent()
    data class UpdateThresholdInput(val value: String) : ManageBudgetsUiEvent()
    data object SaveBudget : ManageBudgetsUiEvent()
    data class RequestDeleteBudget(val budget: Budget) : ManageBudgetsUiEvent()
    data object DismissDeleteConfirm : ManageBudgetsUiEvent()
    data object ConfirmDeleteBudget : ManageBudgetsUiEvent()
    data object ClearError : ManageBudgetsUiEvent()
}

data class ValidatedBudgetInput(
    val categoryId: Long?,
    val limitMinor: Long,
    val alertThresholdPercent: Int
)

sealed class BudgetValidationResult {
    data class Valid(val value: ValidatedBudgetInput) : BudgetValidationResult()
    data class Invalid(val message: String) : BudgetValidationResult()
}

@HiltViewModel
class ManageBudgetsViewModel @Inject constructor(
    private val budgetRepository: BudgetRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ManageBudgetsUiState())
    val uiState: StateFlow<ManageBudgetsUiState> = _uiState.asStateFlow()

    init {
        observeBudgetsAndCategories()
    }

    private fun observeBudgetsAndCategories() {
        viewModelScope.launch {
            combine(
                budgetRepository.getBudgetsFlow(),
                budgetRepository.getExpenseCategoriesFlow()
            ) { budgets, categories ->
                budgets to categories
            }
                .catch { throwable ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = throwable.message ?: "Failed to load budgets."
                        )
                    }
                }
                .collect { (budgets, categories) ->
                    _uiState.update {
                        it.copy(
                            budgets = budgets,
                            expenseCategories = categories,
                            usedCategoryIds = budgets.map { budget -> budget.categoryId }.toSet(),
                            isLoading = false
                        )
                    }
                }
        }
    }

    fun onEvent(event: ManageBudgetsUiEvent) {
        when (event) {
            ManageBudgetsUiEvent.OpenAddBudget -> openAddBudget()
            is ManageBudgetsUiEvent.OpenEditBudget -> openEditBudget(event.budget)
            ManageBudgetsUiEvent.DismissEditor -> _uiState.update { it.copy(editorState = null) }
            is ManageBudgetsUiEvent.SelectCategory -> {
                _uiState.update { state ->
                    state.copy(
                        editorState = state.editorState?.copy(
                            selectedCategoryId = event.categoryId,
                            validationError = null
                        )
                    )
                }
            }
            is ManageBudgetsUiEvent.UpdateLimitInput -> {
                _uiState.update { state ->
                    state.copy(
                        editorState = state.editorState?.copy(
                            limitInput = event.value,
                            validationError = null
                        )
                    )
                }
            }
            is ManageBudgetsUiEvent.UpdateThresholdInput -> {
                val filtered = event.value.filter { it.isDigit() }.take(3)
                _uiState.update { state ->
                    state.copy(
                        editorState = state.editorState?.copy(
                            alertThresholdInput = filtered,
                            validationError = null
                        )
                    )
                }
            }
            ManageBudgetsUiEvent.SaveBudget -> saveBudget()
            is ManageBudgetsUiEvent.RequestDeleteBudget -> {
                _uiState.update { it.copy(deleteConfirmBudget = event.budget) }
            }
            ManageBudgetsUiEvent.DismissDeleteConfirm -> {
                _uiState.update { it.copy(deleteConfirmBudget = null) }
            }
            ManageBudgetsUiEvent.ConfirmDeleteBudget -> confirmDelete()
            ManageBudgetsUiEvent.ClearError -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun openAddBudget() {
        val current = _uiState.value
        val used = current.usedCategoryIds
        val defaultCategoryId: Long? = when {
            !used.contains(null) -> null
            else -> current.expenseCategories.firstOrNull { !used.contains(it.id) }?.id
        }
        val allTaken = used.contains(null) && current.expenseCategories.all { used.contains(it.id) }
        if (allTaken) {
            _uiState.update {
                it.copy(errorMessage = "All categories already have a monthly budget. Edit or remove an existing one.")
            }
            return
        }

        _uiState.update {
            it.copy(
                errorMessage = null,
                editorState = BudgetEditorState(
                    editingBudgetId = null,
                    selectedCategoryId = defaultCategoryId,
                    limitInput = "",
                    alertThresholdInput = "80"
                )
            )
        }
    }

    private fun openEditBudget(budget: Budget) {
        val majorText = if (budget.limitAmountMinor % 100L == 0L) {
            (budget.limitAmountMinor / 100L).toString()
        } else {
            String.format(java.util.Locale.US, "%.2f", budget.limitAmountMinor / 100.0)
        }
        _uiState.update {
            it.copy(
                errorMessage = null,
                editorState = BudgetEditorState(
                    editingBudgetId = budget.id,
                    selectedCategoryId = budget.categoryId,
                    limitInput = majorText,
                    alertThresholdInput = budget.alertThresholdPercent.toString()
                )
            )
        }
    }

    private fun saveBudget() {
        val state = _uiState.value
        val editor = state.editorState ?: return
        val validation = validateBudgetInput(
            selectedCategoryId = editor.selectedCategoryId,
            limitInput = editor.limitInput,
            alertThresholdInput = editor.alertThresholdInput,
            existingBudgets = state.budgets,
            editingBudgetId = editor.editingBudgetId
        )

        when (validation) {
            is BudgetValidationResult.Invalid -> {
                _uiState.update {
                    it.copy(editorState = editor.copy(validationError = validation.message))
                }
            }
            is BudgetValidationResult.Valid -> {
                val input = validation.value
                _uiState.update {
                    it.copy(editorState = editor.copy(isSaving = true, validationError = null))
                }
                viewModelScope.launch {
                    try {
                        if (editor.editingBudgetId == null) {
                            budgetRepository.createBudget(
                                categoryId = input.categoryId,
                                limitAmountMinor = input.limitMinor,
                                alertThresholdPercent = input.alertThresholdPercent
                            )
                        } else {
                            budgetRepository.updateBudget(
                                id = editor.editingBudgetId,
                                categoryId = input.categoryId,
                                limitAmountMinor = input.limitMinor,
                                alertThresholdPercent = input.alertThresholdPercent
                            )
                        }
                        _uiState.update { it.copy(editorState = null) }
                    } catch (e: Exception) {
                        _uiState.update {
                            it.copy(
                                editorState = editor.copy(
                                    isSaving = false,
                                    validationError = e.message ?: "Could not save budget."
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private fun confirmDelete() {
        val target = _uiState.value.deleteConfirmBudget ?: return
        _uiState.update { it.copy(deleteConfirmBudget = null) }
        viewModelScope.launch {
            try {
                budgetRepository.deleteBudget(target.id)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorMessage = e.message ?: "Failed to delete budget.")
                }
            }
        }
    }

    companion object {
        fun validateBudgetInput(
            selectedCategoryId: Long?,
            limitInput: String,
            alertThresholdInput: String,
            existingBudgets: List<Budget>,
            editingBudgetId: Long?
        ): BudgetValidationResult {
            val limitMinor = MoneyFormatter.parseToSantim(limitInput)
            if (limitMinor == null || limitMinor <= 0L) {
                return BudgetValidationResult.Invalid(
                    "Enter a valid monthly limit greater than 0 ETB."
                )
            }

            val thresholdText = alertThresholdInput.trim()
            val threshold = if (thresholdText.isEmpty()) 80 else thresholdText.toIntOrNull()
            if (threshold == null || threshold !in 1..100) {
                return BudgetValidationResult.Invalid(
                    "Alert threshold must be a whole number from 1% to 100%."
                )
            }

            val hasDuplicate = existingBudgets.any {
                it.categoryId == selectedCategoryId && it.id != editingBudgetId
            }
            if (hasDuplicate) {
                val targetName = if (selectedCategoryId == null) "Overall" else "that category"
                return BudgetValidationResult.Invalid(
                    "A monthly budget for $targetName already exists."
                )
            }

            return BudgetValidationResult.Valid(
                ValidatedBudgetInput(
                    categoryId = selectedCategoryId,
                    limitMinor = limitMinor,
                    alertThresholdPercent = threshold
                )
            )
        }
    }
}
