package com.example.ethfinance.presentation.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ethfinance.core.util.NotificationHelper
import com.example.ethfinance.data.sms.SmsInboxReader
import com.example.ethfinance.data.sms.TelebirrReceiptSyncScheduler
import com.example.ethfinance.domain.budget.BudgetAlertChecker
import com.example.ethfinance.domain.model.LearnedRule
import com.example.ethfinance.domain.repository.SettingsRepository
import com.example.ethfinance.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val mode: String = "DEMO",
    val theme: String = "SYSTEM",
    val fontScale: Float = 1.0f,
    val boldNumbers: Boolean = false,
    val language: String = "en",
    val useEthiopianCalendar: Boolean = false,
    val currencyDisplay: String = "ETB",
    val keepOriginalSms: Boolean = false,
    val telebirrOnlineCommentsEnabled: Boolean = true,
    val budgetAlertsEnabled: Boolean = true,
    val learnedRules: List<LearnedRule> = emptyList(),
    val showModeDialog: Boolean = false
)

sealed interface SettingsUiEvent {
    data class SetTheme(val theme: String) : SettingsUiEvent
    data class SetFontScale(val scale: Float) : SettingsUiEvent
    data class SetBoldNumbers(val bold: Boolean) : SettingsUiEvent
    data class SetLanguage(val languageCode: String) : SettingsUiEvent
    data class SetEthiopianCalendar(val enabled: Boolean) : SettingsUiEvent
    data class SetCurrencyDisplay(val currency: String) : SettingsUiEvent
    data class SetTelebirrOnlineComments(val enabled: Boolean) : SettingsUiEvent
    data class SetBudgetAlertsEnabled(val enabled: Boolean) : SettingsUiEvent
    data class DeleteLearnedRule(val ruleId: Long) : SettingsUiEvent
    data object RequestToggleMode : SettingsUiEvent
    data object ConfirmSwitchMode : SettingsUiEvent
    data object DismissModeDialog : SettingsUiEvent
    data object DeleteAllData : SettingsUiEvent
    data object SendTestNotification : SettingsUiEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val transactionRepository: TransactionRepository,
    private val smsInboxReader: SmsInboxReader,
    private val telebirrReceiptSyncScheduler: TelebirrReceiptSyncScheduler,
    private val notificationHelper: NotificationHelper,
    private val budgetAlertChecker: BudgetAlertChecker
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val baseFlow = combine(
                settingsRepository.modeFlow,
                settingsRepository.themeFlow,
                settingsRepository.fontScaleFlow,
                settingsRepository.boldNumbersFlow,
                settingsRepository.languageFlow
            ) { mode, theme, fontScale, bold, lang ->
                listOf(mode, theme, fontScale, bold, lang)
            }

            val extraFlow = combine(
                settingsRepository.useEthiopianCalendarFlow,
                settingsRepository.currencyDisplayFlow,
                settingsRepository.telebirrOnlineCommentsFlow,
                settingsRepository.budgetAlertsEnabledFlow
            ) { ethCal, curr, telebirrOnline, budgetAlerts ->
                listOf(ethCal, curr, telebirrOnline, budgetAlerts)
            }

            combine(baseFlow, extraFlow, transactionRepository.getLearnedRules()) { base, extra, rules ->
                SettingsUiState(
                    mode = base[0] as String,
                    theme = base[1] as String,
                    fontScale = base[2] as Float,
                    boldNumbers = base[3] as Boolean,
                    language = base[4] as String,
                    useEthiopianCalendar = extra[0] as Boolean,
                    currencyDisplay = extra[1] as String,
                    telebirrOnlineCommentsEnabled = extra[2] as Boolean,
                    budgetAlertsEnabled = extra[3] as Boolean,
                    learnedRules = rules
                )
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    fun onEvent(event: SettingsUiEvent) {
        when (event) {
            is SettingsUiEvent.SetTheme -> {
                viewModelScope.launch { settingsRepository.setTheme(event.theme) }
            }
            is SettingsUiEvent.SetFontScale -> {
                viewModelScope.launch { settingsRepository.setFontScale(event.scale) }
            }
            is SettingsUiEvent.SetBoldNumbers -> {
                viewModelScope.launch { settingsRepository.setBoldNumbers(event.bold) }
            }
            is SettingsUiEvent.SetLanguage -> {
                viewModelScope.launch {
                    settingsRepository.setLanguage(event.languageCode)
                }
            }
            is SettingsUiEvent.SetEthiopianCalendar -> {
                viewModelScope.launch { settingsRepository.setEthiopianCalendar(event.enabled) }
            }
            is SettingsUiEvent.SetCurrencyDisplay -> {
                viewModelScope.launch { settingsRepository.setCurrencyDisplay(event.currency) }
            }
            is SettingsUiEvent.SetTelebirrOnlineComments -> {
                viewModelScope.launch {
                    settingsRepository.setTelebirrOnlineComments(event.enabled)
                    if (event.enabled) {
                        telebirrReceiptSyncScheduler.enqueue()
                    }
                }
            }
            is SettingsUiEvent.SetBudgetAlertsEnabled -> {
                viewModelScope.launch {
                    settingsRepository.setBudgetAlertsEnabled(event.enabled)
                    if (event.enabled) {
                        budgetAlertChecker.recheckAllCurrentMonthBudgets()
                    }
                }
            }
            is SettingsUiEvent.DeleteLearnedRule -> {
                viewModelScope.launch {
                    transactionRepository.deleteLearnedRule(event.ruleId)
                }
            }
            is SettingsUiEvent.RequestToggleMode -> {
                _uiState.update { it.copy(showModeDialog = true) }
            }
            is SettingsUiEvent.ConfirmSwitchMode -> {
                viewModelScope.launch {
                    if (_uiState.value.mode == "DEMO") {
                        settingsRepository.switchToLiveMode()
                        smsInboxReader.importInbox()
                    } else {
                        settingsRepository.switchToDemoMode()
                    }
                    _uiState.update { it.copy(showModeDialog = false) }
                }
            }
            is SettingsUiEvent.DismissModeDialog -> {
                _uiState.update { it.copy(showModeDialog = false) }
            }
            is SettingsUiEvent.DeleteAllData -> {
                viewModelScope.launch {
                    settingsRepository.deleteAllUserData()
                }
            }
            is SettingsUiEvent.SendTestNotification -> {
                notificationHelper.sendTestNotification()
            }
        }
    }
}
