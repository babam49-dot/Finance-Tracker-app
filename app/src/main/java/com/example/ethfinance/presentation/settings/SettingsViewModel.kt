package com.example.ethfinance.presentation.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ethfinance.core.util.NotificationHelper
import com.example.ethfinance.data.sms.SmsInboxReader
import com.example.ethfinance.data.sms.TelebirrReceiptSyncScheduler
import com.example.ethfinance.domain.alerts.ExtraAlertChecker
import com.example.ethfinance.domain.alerts.WeeklySummaryScheduler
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
    val appLockEnabled: Boolean = false,
    val hasAppPin: Boolean = false,
    val appLockBiometricEnabled: Boolean = true,
    val appLockHideRecents: Boolean = false,
    val telebirrOnlineCommentsEnabled: Boolean = true,
    val budgetAlertsEnabled: Boolean = true,
    val largeTxAlertEnabled: Boolean = false,
    val largeTxThresholdMinor: Long = 200_000L,
    val weeklySummaryEnabled: Boolean = false,
    val unusualSpendingEnabled: Boolean = false,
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
    data class SetAppLockEnabled(val enabled: Boolean) : SettingsUiEvent
    data class SetAppLockBiometricEnabled(val enabled: Boolean) : SettingsUiEvent
    data class SetAppLockHideRecents(val enabled: Boolean) : SettingsUiEvent
    data class SetAppPin(val pin: String, val enableAppLock: Boolean = false) : SettingsUiEvent
    data object ClearAppPin : SettingsUiEvent
    data class SetTelebirrOnlineComments(val enabled: Boolean) : SettingsUiEvent
    data class SetBudgetAlertsEnabled(val enabled: Boolean) : SettingsUiEvent
    data class SetLargeTxAlertEnabled(val enabled: Boolean) : SettingsUiEvent
    data class SetLargeTxThresholdMinor(val thresholdMinor: Long) : SettingsUiEvent
    data class SetWeeklySummaryEnabled(val enabled: Boolean) : SettingsUiEvent
    data class SetUnusualSpendingEnabled(val enabled: Boolean) : SettingsUiEvent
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
    private val budgetAlertChecker: BudgetAlertChecker,
    private val extraAlertChecker: ExtraAlertChecker,
    private val weeklySummaryScheduler: WeeklySummaryScheduler
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private data class AppLockFlags(
        val appLockEnabled: Boolean,
        val hasAppPin: Boolean,
        val biometricEnabled: Boolean,
        val hideRecents: Boolean
    )

    private data class ExtraFlags(
        val ethCal: Boolean,
        val curr: String,
        val appLock: AppLockFlags,
        val telebirrOnline: Boolean,
        val budgetAlerts: Boolean,
        val largeTxEnabled: Boolean,
        val largeTxThresholdMinor: Long,
        val weeklySummaryEnabled: Boolean,
        val unusualSpendingEnabled: Boolean
    )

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

            val appLockFlow = combine(
                settingsRepository.appLockEnabledFlow,
                settingsRepository.hasAppPinFlow,
                settingsRepository.appLockBiometricEnabledFlow,
                settingsRepository.appLockHideRecentsFlow
            ) { enabled, hasPin, bio, hideRecents ->
                AppLockFlags(
                    appLockEnabled = enabled,
                    hasAppPin = hasPin,
                    biometricEnabled = bio,
                    hideRecents = hideRecents
                )
            }

            val notifPart1 = combine(
                settingsRepository.useEthiopianCalendarFlow,
                settingsRepository.currencyDisplayFlow,
                appLockFlow,
                settingsRepository.telebirrOnlineCommentsFlow,
                settingsRepository.budgetAlertsEnabledFlow
            ) { ethCal, curr, appLock, telebirrOnline, budgetAlerts ->
                listOf(ethCal, curr, appLock, telebirrOnline, budgetAlerts)
            }

            val notifPart2 = combine(
                settingsRepository.largeTxAlertEnabledFlow,
                settingsRepository.largeTxThresholdMinorFlow,
                settingsRepository.weeklySummaryEnabledFlow,
                settingsRepository.unusualSpendingEnabledFlow
            ) { largeTx, threshold, weekly, unusual ->
                listOf(largeTx, threshold, weekly, unusual)
            }

            val extraFlow = combine(notifPart1, notifPart2) { p1, p2 ->
                ExtraFlags(
                    ethCal = p1[0] as Boolean,
                    curr = p1[1] as String,
                    appLock = p1[2] as AppLockFlags,
                    telebirrOnline = p1[3] as Boolean,
                    budgetAlerts = p1[4] as Boolean,
                    largeTxEnabled = p2[0] as Boolean,
                    largeTxThresholdMinor = p2[1] as Long,
                    weeklySummaryEnabled = p2[2] as Boolean,
                    unusualSpendingEnabled = p2[3] as Boolean
                )
            }

            combine(baseFlow, extraFlow, transactionRepository.getLearnedRules()) { base, extra, rules ->
                SettingsUiState(
                    mode = base[0] as String,
                    theme = base[1] as String,
                    fontScale = base[2] as Float,
                    boldNumbers = base[3] as Boolean,
                    language = base[4] as String,
                    useEthiopianCalendar = extra.ethCal,
                    currencyDisplay = extra.curr,
                    appLockEnabled = extra.appLock.appLockEnabled,
                    hasAppPin = extra.appLock.hasAppPin,
                    appLockBiometricEnabled = extra.appLock.biometricEnabled,
                    appLockHideRecents = extra.appLock.hideRecents,
                    telebirrOnlineCommentsEnabled = extra.telebirrOnline,
                    budgetAlertsEnabled = extra.budgetAlerts,
                    largeTxAlertEnabled = extra.largeTxEnabled,
                    largeTxThresholdMinor = extra.largeTxThresholdMinor,
                    weeklySummaryEnabled = extra.weeklySummaryEnabled,
                    unusualSpendingEnabled = extra.unusualSpendingEnabled,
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
            is SettingsUiEvent.SetAppLockEnabled -> {
                viewModelScope.launch { settingsRepository.setAppLockEnabled(event.enabled) }
            }
            is SettingsUiEvent.SetAppLockBiometricEnabled -> {
                viewModelScope.launch { settingsRepository.setAppLockBiometricEnabled(event.enabled) }
            }
            is SettingsUiEvent.SetAppLockHideRecents -> {
                viewModelScope.launch { settingsRepository.setAppLockHideRecents(event.enabled) }
            }
            is SettingsUiEvent.SetAppPin -> {
                viewModelScope.launch {
                    settingsRepository.setAppPin(event.pin)
                    if (event.enableAppLock) {
                        settingsRepository.setAppLockEnabled(true)
                    }
                }
            }
            is SettingsUiEvent.ClearAppPin -> {
                viewModelScope.launch { settingsRepository.clearAppPin() }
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
            is SettingsUiEvent.SetLargeTxAlertEnabled -> {
                viewModelScope.launch {
                    settingsRepository.setLargeTxAlertEnabled(event.enabled)
                }
            }
            is SettingsUiEvent.SetLargeTxThresholdMinor -> {
                viewModelScope.launch {
                    settingsRepository.setLargeTxThresholdMinor(event.thresholdMinor)
                }
            }
            is SettingsUiEvent.SetWeeklySummaryEnabled -> {
                viewModelScope.launch {
                    settingsRepository.setWeeklySummaryEnabled(event.enabled)
                    if (event.enabled) {
                        weeklySummaryScheduler.scheduleNextSundayEvening()
                    } else {
                        weeklySummaryScheduler.cancel()
                    }
                }
            }
            is SettingsUiEvent.SetUnusualSpendingEnabled -> {
                viewModelScope.launch {
                    settingsRepository.setUnusualSpendingEnabled(event.enabled)
                    if (event.enabled) {
                        extraAlertChecker.checkUnusualSpending()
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

    suspend fun verifyAppPin(pin: String): Boolean {
        return settingsRepository.verifyAppPin(pin)
    }
}
