package com.example.ethfinance.presentation.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ethfinance.data.local.db.dao.CategoryDao
import com.example.ethfinance.data.local.db.entity.CategoryEntity
import com.example.ethfinance.domain.model.Transaction
import com.example.ethfinance.domain.repository.SettingsRepository
import com.example.ethfinance.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReviewUiState(
    val selectedTab: Int = 0, // 0 = Suggestions, 1 = Needs Category
    val suggestions: List<Transaction> = emptyList(),
    val needsCategory: List<Transaction> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val pickingForTransaction: Transaction? = null,
    val saveRuleForPicker: Boolean = true,
    val feedbackMessage: String? = null,
    val areAmountsHidden: Boolean = false,
    val isSampleMode: Boolean = true
)

sealed interface ReviewUiEvent {
    data class SelectTab(val index: Int) : ReviewUiEvent
    data class OpenCategoryPicker(val transaction: Transaction) : ReviewUiEvent
    data object DismissCategoryPicker : ReviewUiEvent
    data class ToggleSaveRule(val saveRule: Boolean) : ReviewUiEvent
    data class AssignCategory(val transactionId: Long, val categoryId: Long, val saveRule: Boolean) : ReviewUiEvent
    data class ApproveSuggestion(val transactionId: Long) : ReviewUiEvent
    data class IgnoreTransaction(val transactionId: Long) : ReviewUiEvent
    data object ApproveAllHighConfidence : ReviewUiEvent
    data object ClearFeedback : ReviewUiEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val settingsRepository: SettingsRepository,
    private val categoryDao: CategoryDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()
    private var hasUserSelectedTab = false

    init {
        viewModelScope.launch {
            categoryDao.getAllCategoriesFlow().collect { cats ->
                _uiState.update { it.copy(categories = cats) }
            }
        }
        viewModelScope.launch {
            combine(
                settingsRepository.modeFlow,
                settingsRepository.hideAmountsFlow
            ) { mode, hideAmounts ->
                Pair(mode == "DEMO", hideAmounts)
            }.flatMapLatest { (isSample, hideAmounts) ->
                transactionRepository.getReviewTransactions(isSample).combine(
                    MutableStateFlow(Pair(isSample, hideAmounts))
                ) { reviewList, meta ->
                    Triple(reviewList, meta.first, meta.second)
                }
            }.collect { (reviewList, isSample, hideAmounts) ->
                val suggestions = reviewList.filter { it.categoryId != null }
                val needs = reviewList.filter { it.categoryId == null }

                _uiState.update { current ->
                    val autoTab = if (!hasUserSelectedTab) {
                        if (suggestions.isEmpty() && needs.isNotEmpty()) 1 else 0
                    } else {
                        current.selectedTab
                    }
                    current.copy(
                        selectedTab = autoTab,
                        suggestions = suggestions,
                        needsCategory = needs,
                        areAmountsHidden = hideAmounts,
                        isSampleMode = isSample
                    )
                }
            }
        }
    }

    fun onEvent(event: ReviewUiEvent) {
        when (event) {
            is ReviewUiEvent.SelectTab -> {
                hasUserSelectedTab = true
                _uiState.update { it.copy(selectedTab = event.index) }
            }
            is ReviewUiEvent.OpenCategoryPicker -> {
                _uiState.update {
                    it.copy(
                        pickingForTransaction = event.transaction,
                        saveRuleForPicker = true
                    )
                }
            }
            is ReviewUiEvent.DismissCategoryPicker -> {
                _uiState.update { it.copy(pickingForTransaction = null) }
            }
            is ReviewUiEvent.ToggleSaveRule -> {
                _uiState.update { it.copy(saveRuleForPicker = event.saveRule) }
            }
            is ReviewUiEvent.AssignCategory -> {
                viewModelScope.launch {
                    val tx = _uiState.value.pickingForTransaction
                        ?: (_uiState.value.suggestions + _uiState.value.needsCategory).find { it.id == event.transactionId }
                    val categoryName = _uiState.value.categories.find { it.id == event.categoryId }?.nameResKey ?: "Category"
                    val extraApplied = transactionRepository.updateCategory(
                        transactionId = event.transactionId,
                        categoryId = event.categoryId,
                        createRule = event.saveRule
                    )
                    val merchantLabel = tx?.counterpartyName?.takeIf { it.isNotBlank() } ?: tx?.note?.takeIf { it.isNotBlank() }
                    val msg = when {
                        event.saveRule && merchantLabel != null && extraApplied > 0 ->
                            "Learned rule: $merchantLabel → $categoryName (+$extraApplied updated)"
                        event.saveRule && merchantLabel != null ->
                            "Learned rule: $merchantLabel → $categoryName"
                        else ->
                            "Assigned to $categoryName"
                    }
                    _uiState.update {
                        it.copy(
                            pickingForTransaction = null,
                            feedbackMessage = msg
                        )
                    }
                }
            }
            is ReviewUiEvent.ApproveSuggestion -> {
                viewModelScope.launch {
                    val tx = _uiState.value.suggestions.find { it.id == event.transactionId } ?: return@launch
                    tx.categoryId?.let { catId ->
                        val extraApplied = transactionRepository.updateCategory(
                            transactionId = tx.id,
                            categoryId = catId,
                            createRule = true
                        )
                        if (extraApplied > 0) {
                            _uiState.update { it.copy(feedbackMessage = "Rule learned (+$extraApplied matching updated)") }
                        }
                    }
                }
            }
            is ReviewUiEvent.IgnoreTransaction -> {
                viewModelScope.launch {
                    val tx = (_uiState.value.suggestions + _uiState.value.needsCategory).find { it.id == event.transactionId } ?: return@launch
                    transactionRepository.updateCategory(
                        transactionId = tx.id,
                        categoryId = 22L, // Uncategorized
                        createRule = false
                    )
                }
            }
            is ReviewUiEvent.ApproveAllHighConfidence -> {
                viewModelScope.launch {
                    val highConfidence = _uiState.value.suggestions.filter { it.confidence >= 0.60f }
                    for (tx in highConfidence) {
                        tx.categoryId?.let { catId ->
                            transactionRepository.updateCategory(
                                transactionId = tx.id,
                                categoryId = catId,
                                createRule = true
                            )
                        }
                    }
                }
            }
            is ReviewUiEvent.ClearFeedback -> {
                _uiState.update { it.copy(feedbackMessage = null) }
            }
        }
    }
}
