package com.example.ethfinance.presentation.bills

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ethfinance.core.util.DateUtils
import com.example.ethfinance.data.local.db.entity.BillFrequency
import com.example.ethfinance.domain.bill.BillScheduleCalculator
import com.example.ethfinance.domain.model.BillReminder
import com.example.ethfinance.domain.model.BillStatus
import com.example.ethfinance.domain.repository.BillReminderRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BillItemUiModel(
    val bill: BillReminder,
    val status: BillStatus,
    val daysUntilDue: Int,
    val dueDateLabel: String,
    val frequencyLabel: String
)

data class ManageBillsUiState(
    val bills: List<BillItemUiModel> = emptyList(),
    val upcomingTotalMinor: Long = 0L,
    val dueSoonCount: Int = 0,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val feedbackMessage: String? = null,
    val deleteConfirmBill: BillReminder? = null
)

sealed interface ManageBillsUiEvent {
    data class MarkPaid(val bill: BillReminder) : ManageBillsUiEvent
    data class ToggleEnabled(val bill: BillReminder, val enabled: Boolean) : ManageBillsUiEvent
    data class RequestDelete(val bill: BillReminder) : ManageBillsUiEvent
    data object ConfirmDelete : ManageBillsUiEvent
    data object DismissDelete : ManageBillsUiEvent
    data object ClearFeedback : ManageBillsUiEvent
    data object ClearError : ManageBillsUiEvent
}

@HiltViewModel
class ManageBillsViewModel @Inject constructor(
    private val billReminderRepository: BillReminderRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ManageBillsUiState())
    val uiState: StateFlow<ManageBillsUiState> = _uiState.asStateFlow()

    init {
        observeBills()
    }

    private fun observeBills() {
        viewModelScope.launch {
            billReminderRepository.getBillsFlow()
                .catch { throwable ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = throwable.message ?: "Failed to load bill reminders."
                        )
                    }
                }
                .collect { bills ->
                    val now = System.currentTimeMillis()
                    val uiItems = bills.map { bill ->
                        val status = BillScheduleCalculator.computeStatus(
                            dueDateMillis = bill.nextDueDateMillis,
                            isPaidOneTime = bill.isPaidOneTime,
                            nowMillis = now
                        )
                        val days = BillScheduleCalculator.daysUntilDue(
                            dueDateMillis = bill.nextDueDateMillis,
                            nowMillis = now
                        )
                        BillItemUiModel(
                            bill = bill,
                            status = status,
                            daysUntilDue = days,
                            dueDateLabel = DateUtils.formatDateShort(bill.nextDueDateMillis),
                            frequencyLabel = formatFrequencyLabel(bill.frequency)
                        )
                    }

                    val dueSoonItems = uiItems.filter {
                        it.bill.isEnabled && !it.bill.isPaidOneTime && it.daysUntilDue <= 7
                    }
                    val upcomingTotal = dueSoonItems.sumOf { it.bill.amountMinor ?: 0L }

                    _uiState.update {
                        it.copy(
                            bills = uiItems,
                            upcomingTotalMinor = upcomingTotal,
                            dueSoonCount = dueSoonItems.size,
                            isLoading = false
                        )
                    }
                }
        }
    }

    fun onEvent(event: ManageBillsUiEvent) {
        when (event) {
            is ManageBillsUiEvent.MarkPaid -> {
                viewModelScope.launch {
                    runCatching {
                        billReminderRepository.markBillPaid(event.bill.id)
                    }.onSuccess { updated ->
                        val msg = if (updated.frequency == BillFrequency.ONE_TIME) {
                            "Marked \"${updated.name}\" as paid."
                        } else {
                            "\"${updated.name}\" paid — next due ${DateUtils.formatDateShort(updated.nextDueDateMillis)}."
                        }
                        _uiState.update { it.copy(feedbackMessage = msg, errorMessage = null) }
                    }.onFailure { err ->
                        _uiState.update { it.copy(errorMessage = err.message ?: "Could not mark bill as paid.") }
                    }
                }
            }
            is ManageBillsUiEvent.ToggleEnabled -> {
                viewModelScope.launch {
                    runCatching {
                        billReminderRepository.setBillEnabled(event.bill.id, event.enabled)
                    }.onFailure { err ->
                        _uiState.update { it.copy(errorMessage = err.message ?: "Could not update reminder.") }
                    }
                }
            }
            is ManageBillsUiEvent.RequestDelete -> {
                _uiState.update { it.copy(deleteConfirmBill = event.bill) }
            }
            ManageBillsUiEvent.ConfirmDelete -> {
                val target = _uiState.value.deleteConfirmBill ?: return
                _uiState.update { it.copy(deleteConfirmBill = null) }
                viewModelScope.launch {
                    runCatching {
                        billReminderRepository.deleteBill(target.id)
                    }.onSuccess {
                        _uiState.update { it.copy(feedbackMessage = "Deleted \"${target.name}\".") }
                    }.onFailure { err ->
                        _uiState.update { it.copy(errorMessage = err.message ?: "Could not delete bill reminder.") }
                    }
                }
            }
            ManageBillsUiEvent.DismissDelete -> {
                _uiState.update { it.copy(deleteConfirmBill = null) }
            }
            ManageBillsUiEvent.ClearFeedback -> {
                _uiState.update { it.copy(feedbackMessage = null) }
            }
            ManageBillsUiEvent.ClearError -> {
                _uiState.update { it.copy(errorMessage = null) }
            }
        }
    }

    private fun formatFrequencyLabel(frequency: BillFrequency): String = when (frequency) {
        BillFrequency.ONE_TIME -> "One-time"
        BillFrequency.WEEKLY -> "Weekly"
        BillFrequency.MONTHLY -> "Monthly"
        BillFrequency.QUARTERLY -> "Every 3 months"
        BillFrequency.YEARLY -> "Yearly"
    }
}
