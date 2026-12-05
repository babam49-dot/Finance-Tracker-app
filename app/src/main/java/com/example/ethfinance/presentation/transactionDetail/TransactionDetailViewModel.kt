package com.example.ethfinance.presentation.transactionDetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ethfinance.data.local.db.dao.CategoryDao
import com.example.ethfinance.data.local.db.entity.CategoryEntity
import com.example.ethfinance.data.local.db.entity.TransactionType
import com.example.ethfinance.domain.categorize.Categorizer
import com.example.ethfinance.domain.model.Transaction
import com.example.ethfinance.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TransactionDetailUiState(
    val transaction: Transaction? = null,
    val categories: List<CategoryEntity> = emptyList(),
    val selectedCategoryId: Long? = null,
    val noteText: String = "",
    val isExcluded: Boolean = false,
    val rememberRule: Boolean = false,
    val isSaved: Boolean = false
)

@HiltViewModel
class TransactionDetailViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val categoryDao: CategoryDao,
    private val categorizer: Categorizer,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val transactionId: Long = checkNotNull(savedStateHandle["transactionId"])

    private val _uiState = MutableStateFlow(TransactionDetailUiState())
    val uiState: StateFlow<TransactionDetailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            categoryDao.getAllCategoriesFlow().collect { cats ->
                _uiState.update { it.copy(categories = cats) }
            }
        }
        viewModelScope.launch {
            val tx = transactionRepository.getTransactionById(transactionId)
            _uiState.update {
                it.copy(
                    transaction = tx,
                    selectedCategoryId = tx?.categoryId,
                    noteText = tx?.note ?: "",
                    isExcluded = tx?.isExcludedFromReports ?: false
                )
            }
        }
    }

    fun selectCategory(categoryId: Long?) {
        _uiState.update { it.copy(selectedCategoryId = categoryId) }
    }

    fun updateNote(note: String) {
        _uiState.update { it.copy(noteText = note) }
    }

    fun toggleRememberRule(remember: Boolean) {
        _uiState.update { it.copy(rememberRule = remember) }
    }

    fun toggleExcludeFromReports() {
        val current = _uiState.value
        val newExcluded = !current.isExcluded
        _uiState.update { it.copy(isExcluded = newExcluded) }
        viewModelScope.launch {
            transactionRepository.updateTransactionDetails(
                transactionId = transactionId,
                categoryId = current.selectedCategoryId,
                note = current.noteText,
                isExcludedFromReports = newExcluded,
                createRule = false
            )
            val refreshed = transactionRepository.getTransactionById(transactionId)
            _uiState.update { it.copy(transaction = refreshed) }
        }
    }

    fun saveDetails() {
        val current = _uiState.value
        val tx = current.transaction ?: return
        viewModelScope.launch {
            // If user typed a comment/note and hasn't picked a category, auto-detect from comment
            val resolvedCategoryId = if (current.selectedCategoryId == null && current.noteText.isNotBlank()) {
                categorizer.categorize(
                    counterparty = tx.counterpartyName,
                    smsBody = tx.note ?: "",
                    amountMinor = tx.amountMinor,
                    note = current.noteText,
                    transactionType = tx.type
                ).categoryId
            } else {
                current.selectedCategoryId
            }

            transactionRepository.updateTransactionDetails(
                transactionId = transactionId,
                categoryId = resolvedCategoryId,
                note = current.noteText,
                isExcludedFromReports = current.isExcluded,
                createRule = current.rememberRule
            )
            _uiState.update { it.copy(isSaved = true) }
        }
    }
}
