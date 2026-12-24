package com.example.ethfinance.presentation.bills

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ethfinance.core.util.MoneyFormatter
import com.example.ethfinance.data.local.db.entity.BillFrequency
import com.example.ethfinance.domain.bill.BillScheduleCalculator
import com.example.ethfinance.domain.repository.BillReminderRepository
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

data class BillEditorUiState(
    val billId: Long? = null,
    val nameInput: String = "",
    val amountInput: String = "",
    val frequency: BillFrequency = BillFrequency.MONTHLY,
    val dueDateMillis: Long = BillEditorViewModel.defaultDueDateMillis(),
    val remindDaysBefore: Int = 1,
    val isEnabled: Boolean = true,
    val noteInput: String = "",
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val validationError: String? = null,
    val isSaved: Boolean = false
) {
    val isEditing: Boolean get() = billId != null
}

@HiltViewModel
class BillEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val billReminderRepository: BillReminderRepository
) : ViewModel() {

    private val argBillId: Long = savedStateHandle.get<Long>("billId") ?: -1L
    private val editingId: Long? = argBillId.takeIf { it > 0L }

    private val _uiState = MutableStateFlow(
        BillEditorUiState(
            billId = editingId,
            isLoading = editingId != null
        )
    )
    val uiState: StateFlow<BillEditorUiState> = _uiState.asStateFlow()

    init {
        if (editingId != null) {
            loadBill(editingId)
        }
    }

    private fun loadBill(id: Long) {
        viewModelScope.launch {
            val bill = billReminderRepository.getBillById(id)
            if (bill == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        validationError = "Bill reminder not found."
                    )
                }
            } else {
                val amountText = bill.amountMinor?.let { minor ->
                    if (minor % 100L == 0L) (minor / 100L).toString()
                    else String.format(Locale.US, "%.2f", minor / 100.0)
                }.orEmpty()
                _uiState.update {
                    it.copy(
                        billId = bill.id,
                        nameInput = bill.name,
                        amountInput = amountText,
                        frequency = bill.frequency,
                        dueDateMillis = bill.nextDueDateMillis,
                        remindDaysBefore = bill.remindDaysBefore,
                        isEnabled = bill.isEnabled,
                        noteInput = bill.note.orEmpty(),
                        isLoading = false
                    )
                }
            }
        }
    }

    fun updateName(value: String) {
        _uiState.update { it.copy(nameInput = value, validationError = null) }
    }

    fun updateAmount(value: String) {
        _uiState.update { it.copy(amountInput = value, validationError = null) }
    }

    fun updateFrequency(frequency: BillFrequency) {
        _uiState.update { it.copy(frequency = frequency, validationError = null) }
    }

    fun updateDueDateFromPickerUtc(utcPickerMillis: Long) {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcPickerMillis
        }
        val localCal = Calendar.getInstance().apply {
            set(
                utcCal.get(Calendar.YEAR),
                utcCal.get(Calendar.MONTH),
                utcCal.get(Calendar.DAY_OF_MONTH),
                0, 0, 0
            )
            set(Calendar.MILLISECOND, 0)
        }
        _uiState.update { it.copy(dueDateMillis = localCal.timeInMillis, validationError = null) }
    }

    fun updateRemindDaysBefore(days: Int) {
        _uiState.update { it.copy(remindDaysBefore = days.coerceIn(0, 30), validationError = null) }
    }

    fun updateNote(value: String) {
        _uiState.update { it.copy(noteInput = value, validationError = null) }
    }

    fun saveBill() {
        val state = _uiState.value
        val cleanName = state.nameInput.trim()
        if (cleanName.isEmpty()) {
            _uiState.update { it.copy(validationError = "Please enter a bill name.") }
            return
        }

        val amountMinor: Long? = if (state.amountInput.isBlank()) {
            null
        } else {
            val parsed = MoneyFormatter.parseToSantim(state.amountInput)
            if (parsed == null || parsed <= 0L) {
                _uiState.update { it.copy(validationError = "Enter a valid amount greater than 0 ETB, or leave blank.") }
                return
            }
            parsed
        }

        _uiState.update { it.copy(isSaving = true, validationError = null) }
        viewModelScope.launch {
            runCatching {
                val id = state.billId
                if (id == null) {
                    billReminderRepository.createBill(
                        name = cleanName,
                        amountMinor = amountMinor,
                        categoryId = null,
                        frequency = state.frequency,
                        nextDueDateMillis = state.dueDateMillis,
                        remindDaysBefore = state.remindDaysBefore,
                        note = state.noteInput
                    )
                } else {
                    billReminderRepository.updateBill(
                        id = id,
                        name = cleanName,
                        amountMinor = amountMinor,
                        categoryId = null,
                        frequency = state.frequency,
                        nextDueDateMillis = state.dueDateMillis,
                        remindDaysBefore = state.remindDaysBefore,
                        isEnabled = state.isEnabled,
                        note = state.noteInput
                    )
                }
            }.onSuccess {
                _uiState.update { it.copy(isSaving = false, isSaved = true) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        validationError = err.message ?: "Failed to save bill reminder."
                    )
                }
            }
        }
    }

    companion object {
        fun defaultDueDateMillis(): Long {
            val cal = Calendar.getInstance().apply {
                timeInMillis = BillScheduleCalculator.startOfDayMillis(System.currentTimeMillis())
                add(Calendar.DAY_OF_YEAR, 7)
            }
            return cal.timeInMillis
        }
    }
}
