package com.example.ethfinance.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ethfinance.core.util.PinHasher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_settings")

class SettingsDataStore(private val context: Context) {

    companion object {
        val KEY_MODE = stringPreferencesKey("app_mode") // "DEMO" or "LIVE"
        val KEY_THEME = stringPreferencesKey("theme_mode") // "SYSTEM", "LIGHT", "DARK"
        val KEY_ACCENT = stringPreferencesKey("accent_palette")
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val KEY_AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val KEY_FONT_SCALE = floatPreferencesKey("font_scale")
        val KEY_BOLD_NUMBERS = booleanPreferencesKey("bold_numbers")
        val KEY_LANGUAGE = stringPreferencesKey("app_language")
        val KEY_ETHIOPIAN_CALENDAR = booleanPreferencesKey("ethiopian_calendar")
        val KEY_CURRENCY_DISPLAY = stringPreferencesKey("currency_display")
        val KEY_HIDE_AMOUNTS = booleanPreferencesKey("hide_amounts")
        val KEY_KEEP_ORIGINAL_SMS = booleanPreferencesKey("keep_original_sms")
        val KEY_APP_LOCK = booleanPreferencesKey("app_lock")
        val KEY_APP_LOCK_PIN_HASH = stringPreferencesKey("app_lock_pin_hash")
        val KEY_APP_LOCK_PIN_SALT = stringPreferencesKey("app_lock_pin_salt")
        val KEY_APP_LOCK_BIOMETRIC_ENABLED = booleanPreferencesKey("app_lock_biometric_enabled")
        val KEY_APP_LOCK_HIDE_RECENTS = booleanPreferencesKey("app_lock_hide_recents")
        val KEY_APP_LOCK_FAILED_ATTEMPTS = intPreferencesKey("app_lock_failed_attempts")
        val KEY_APP_LOCK_LOCKOUT_UNTIL = longPreferencesKey("app_lock_lockout_until")
        val KEY_TRACKED_SENDERS = stringSetPreferencesKey("tracked_senders")
        val KEY_TELEBIRR_ONLINE_COMMENTS = booleanPreferencesKey("telebirr_online_comments")
        val KEY_CHECKED_RECEIPTS = stringSetPreferencesKey("checked_telebirr_receipts")
        val KEY_COMPARE_PREVIOUS_PERIOD = booleanPreferencesKey("compare_previous_period")
        val KEY_BUDGET_ALERTS_ENABLED = booleanPreferencesKey("budget_alerts_enabled")
        val KEY_SENT_BUDGET_ALERTS = stringSetPreferencesKey("sent_budget_alerts")
        val KEY_SENT_GOAL_ALERTS = stringSetPreferencesKey("sent_goal_alerts")
        val KEY_NOTIFICATION_RATIONALE_SHOWN = booleanPreferencesKey("notification_rationale_shown")
        val KEY_LARGE_TX_ALERT_ENABLED = booleanPreferencesKey("large_tx_alert_enabled")
        val KEY_LARGE_TX_THRESHOLD_MINOR = androidx.datastore.preferences.core.longPreferencesKey("large_tx_threshold_minor")
        val KEY_WEEKLY_SUMMARY_ENABLED = booleanPreferencesKey("weekly_summary_enabled")
        val KEY_UNUSUAL_SPENDING_ENABLED = booleanPreferencesKey("unusual_spending_enabled")
        val KEY_SENT_UNUSUAL_ALERTS = stringSetPreferencesKey("sent_unusual_alerts")
        val KEY_SENT_WEEKLY_SUMMARY_WEEK = stringPreferencesKey("sent_weekly_summary_week")
        val KEY_SENT_BILL_ALERTS = stringSetPreferencesKey("sent_bill_alerts")
    }

    val modeFlow: Flow<String> = context.dataStore.data.map { it[KEY_MODE] ?: "DEMO" }
    val themeFlow: Flow<String> = context.dataStore.data.map { it[KEY_THEME] ?: "SYSTEM" }
    val fontScaleFlow: Flow<Float> = context.dataStore.data.map { it[KEY_FONT_SCALE] ?: 1.0f }
    val boldNumbersFlow: Flow<Boolean> = context.dataStore.data.map { it[KEY_BOLD_NUMBERS] ?: false }
    val languageFlow: Flow<String> = context.dataStore.data.map { it[KEY_LANGUAGE] ?: "en" }
    val useEthiopianCalendarFlow: Flow<Boolean> = context.dataStore.data.map { it[KEY_ETHIOPIAN_CALENDAR] ?: false }
    val currencyDisplayFlow: Flow<String> = context.dataStore.data.map { it[KEY_CURRENCY_DISPLAY] ?: "ETB" }
    val hideAmountsFlow: Flow<Boolean> = context.dataStore.data.map { it[KEY_HIDE_AMOUNTS] ?: false }
    val keepOriginalSmsFlow: Flow<Boolean> = context.dataStore.data.map { it[KEY_KEEP_ORIGINAL_SMS] ?: false }
    val appLockEnabledFlow: Flow<Boolean> = context.dataStore.data.map { it[KEY_APP_LOCK] ?: false }
    val hasAppPinFlow: Flow<Boolean> = context.dataStore.data.map {
        !it[KEY_APP_LOCK_PIN_HASH].isNullOrBlank() && !it[KEY_APP_LOCK_PIN_SALT].isNullOrBlank()
    }
    val appLockBiometricEnabledFlow: Flow<Boolean> = context.dataStore.data.map {
        it[KEY_APP_LOCK_BIOMETRIC_ENABLED] ?: true
    }
    val appLockHideRecentsFlow: Flow<Boolean> = context.dataStore.data.map {
        it[KEY_APP_LOCK_HIDE_RECENTS] ?: false
    }
    val appLockFailedAttemptsFlow: Flow<Int> = context.dataStore.data.map {
        it[KEY_APP_LOCK_FAILED_ATTEMPTS] ?: 0
    }
    val appLockLockoutUntilFlow: Flow<Long> = context.dataStore.data.map {
        it[KEY_APP_LOCK_LOCKOUT_UNTIL] ?: 0L
    }
    val telebirrOnlineCommentsFlow: Flow<Boolean> = context.dataStore.data.map { it[KEY_TELEBIRR_ONLINE_COMMENTS] ?: true }
    val checkedReceiptsFlow: Flow<Set<String>> = context.dataStore.data.map { it[KEY_CHECKED_RECEIPTS] ?: emptySet() }
    val comparePreviousPeriodFlow: Flow<Boolean> = context.dataStore.data.map { it[KEY_COMPARE_PREVIOUS_PERIOD] ?: false }
    val budgetAlertsEnabledFlow: Flow<Boolean> = context.dataStore.data.map { it[KEY_BUDGET_ALERTS_ENABLED] ?: true }
    val sentBudgetAlertsFlow: Flow<Set<String>> = context.dataStore.data.map { it[KEY_SENT_BUDGET_ALERTS] ?: emptySet() }
    val sentGoalAlertsFlow: Flow<Set<String>> = context.dataStore.data.map { it[KEY_SENT_GOAL_ALERTS] ?: emptySet() }
    val notificationRationaleShownFlow: Flow<Boolean> = context.dataStore.data.map { it[KEY_NOTIFICATION_RATIONALE_SHOWN] ?: false }
    val largeTxAlertEnabledFlow: Flow<Boolean> = context.dataStore.data.map { it[KEY_LARGE_TX_ALERT_ENABLED] ?: false }
    val largeTxThresholdMinorFlow: Flow<Long> = context.dataStore.data.map { it[KEY_LARGE_TX_THRESHOLD_MINOR] ?: 200_000L }
    val weeklySummaryEnabledFlow: Flow<Boolean> = context.dataStore.data.map { it[KEY_WEEKLY_SUMMARY_ENABLED] ?: false }
    val unusualSpendingEnabledFlow: Flow<Boolean> = context.dataStore.data.map { it[KEY_UNUSUAL_SPENDING_ENABLED] ?: false }
    val sentUnusualAlertsFlow: Flow<Set<String>> = context.dataStore.data.map { it[KEY_SENT_UNUSUAL_ALERTS] ?: emptySet() }
    val sentWeeklySummaryWeekFlow: Flow<String?> = context.dataStore.data.map { it[KEY_SENT_WEEKLY_SUMMARY_WEEK] }
    val sentBillAlertsFlow: Flow<Set<String>> = context.dataStore.data.map { it[KEY_SENT_BILL_ALERTS] ?: emptySet() }

    suspend fun setMode(mode: String) {
        context.dataStore.edit { it[KEY_MODE] = mode }
    }

    suspend fun setTheme(theme: String) {
        context.dataStore.edit { it[KEY_THEME] = theme }
    }

    suspend fun setFontScale(scale: Float) {
        context.dataStore.edit { it[KEY_FONT_SCALE] = scale }
    }

    suspend fun setBoldNumbers(bold: Boolean) {
        context.dataStore.edit { it[KEY_BOLD_NUMBERS] = bold }
    }

    suspend fun setLanguage(lang: String) {
        context.dataStore.edit { it[KEY_LANGUAGE] = lang }
    }

    suspend fun setEthiopianCalendar(enabled: Boolean) {
        context.dataStore.edit { it[KEY_ETHIOPIAN_CALENDAR] = enabled }
    }

    suspend fun setCurrencyDisplay(currency: String) {
        context.dataStore.edit { it[KEY_CURRENCY_DISPLAY] = currency }
    }

    suspend fun toggleHideAmounts() {
        context.dataStore.edit {
            val current = it[KEY_HIDE_AMOUNTS] ?: false
            it[KEY_HIDE_AMOUNTS] = !current
        }
    }

    suspend fun setKeepOriginalSms(keep: Boolean) {
        context.dataStore.edit { it[KEY_KEEP_ORIGINAL_SMS] = keep }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_APP_LOCK] = enabled }
    }

    suspend fun setAppPin(pin: String) {
        val (saltHex, hashHex) = PinHasher.hashPin(pin)
        context.dataStore.edit {
            it[KEY_APP_LOCK_PIN_SALT] = saltHex
            it[KEY_APP_LOCK_PIN_HASH] = hashHex
            it[KEY_APP_LOCK_FAILED_ATTEMPTS] = 0
            it[KEY_APP_LOCK_LOCKOUT_UNTIL] = 0L
        }
    }

    suspend fun verifyAppPin(pin: String): Boolean {
        val prefs = context.dataStore.data.first()
        return PinHasher.verifyPin(
            pin = pin,
            saltHex = prefs[KEY_APP_LOCK_PIN_SALT],
            expectedHashHex = prefs[KEY_APP_LOCK_PIN_HASH]
        )
    }

    suspend fun clearAppPin() {
        context.dataStore.edit {
            it.remove(KEY_APP_LOCK_PIN_SALT)
            it.remove(KEY_APP_LOCK_PIN_HASH)
            it[KEY_APP_LOCK_FAILED_ATTEMPTS] = 0
            it[KEY_APP_LOCK_LOCKOUT_UNTIL] = 0L
        }
    }

    suspend fun setAppLockBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_APP_LOCK_BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setAppLockHideRecents(enabled: Boolean) {
        context.dataStore.edit { it[KEY_APP_LOCK_HIDE_RECENTS] = enabled }
    }

    suspend fun recordFailedPinAttempt(nowMs: Long = System.currentTimeMillis()): Long {
        var lockoutUntil = 0L
        context.dataStore.edit { prefs ->
            val attempts = (prefs[KEY_APP_LOCK_FAILED_ATTEMPTS] ?: 0) + 1
            if (attempts >= PinHasher.MAX_FAILED_ATTEMPTS) {
                lockoutUntil = nowMs + PinHasher.LOCKOUT_DURATION_MS
                prefs[KEY_APP_LOCK_FAILED_ATTEMPTS] = 0
                prefs[KEY_APP_LOCK_LOCKOUT_UNTIL] = lockoutUntil
            } else {
                prefs[KEY_APP_LOCK_FAILED_ATTEMPTS] = attempts
            }
        }
        return lockoutUntil
    }

    suspend fun resetPinFailedAttempts() {
        context.dataStore.edit {
            it[KEY_APP_LOCK_FAILED_ATTEMPTS] = 0
            it[KEY_APP_LOCK_LOCKOUT_UNTIL] = 0L
        }
    }

    suspend fun setTelebirrOnlineComments(enabled: Boolean) {
        context.dataStore.edit { it[KEY_TELEBIRR_ONLINE_COMMENTS] = enabled }
    }

    suspend fun markReceiptChecked(key: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_CHECKED_RECEIPTS] ?: emptySet()
            prefs[KEY_CHECKED_RECEIPTS] = current + key
        }
    }

    suspend fun clearCheckedReceipts() {
        context.dataStore.edit {
            it.remove(KEY_CHECKED_RECEIPTS)
            it.remove(KEY_SENT_BUDGET_ALERTS)
            it.remove(KEY_SENT_GOAL_ALERTS)
            it.remove(KEY_SENT_UNUSUAL_ALERTS)
            it.remove(KEY_SENT_WEEKLY_SUMMARY_WEEK)
        }
    }

    suspend fun setComparePreviousPeriod(enabled: Boolean) {
        context.dataStore.edit { it[KEY_COMPARE_PREVIOUS_PERIOD] = enabled }
    }

    suspend fun setBudgetAlertsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_BUDGET_ALERTS_ENABLED] = enabled }
    }

    suspend fun recordSentBudgetAlerts(monthKey: String, newAlertKeys: Set<String>) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_SENT_BUDGET_ALERTS] ?: emptySet()
            // Automatically prune previous months so alerts reset on the new month
            val currentMonthOnly = current.filter { it.startsWith("$monthKey:") }.toSet()
            prefs[KEY_SENT_BUDGET_ALERTS] = currentMonthOnly + newAlertKeys
        }
    }

    suspend fun pruneSentBudgetAlertsIfNewMonth(monthKey: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_SENT_BUDGET_ALERTS] ?: return@edit
            val filtered = current.filter { it.startsWith("$monthKey:") }.toSet()
            if (filtered.size != current.size) {
                prefs[KEY_SENT_BUDGET_ALERTS] = filtered
            }
        }
    }

    suspend fun setNotificationRationaleShown(shown: Boolean) {
        context.dataStore.edit { it[KEY_NOTIFICATION_RATIONALE_SHOWN] = shown }
    }

    suspend fun recordSentGoalAlerts(newKeys: Set<String>) {
        if (newKeys.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_SENT_GOAL_ALERTS] ?: emptySet()
            prefs[KEY_SENT_GOAL_ALERTS] = current + newKeys
        }
    }

    suspend fun clearGoalAlertsForGoal(goalId: Long) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_SENT_GOAL_ALERTS] ?: return@edit
            prefs[KEY_SENT_GOAL_ALERTS] = current.filterNot { it.startsWith("$goalId:") }.toSet()
        }
    }

    suspend fun setLargeTxAlertEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_LARGE_TX_ALERT_ENABLED] = enabled }
    }

    suspend fun setLargeTxThresholdMinor(thresholdMinor: Long) {
        context.dataStore.edit { it[KEY_LARGE_TX_THRESHOLD_MINOR] = thresholdMinor.coerceAtLeast(100L) }
    }

    suspend fun setWeeklySummaryEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_WEEKLY_SUMMARY_ENABLED] = enabled }
    }

    suspend fun setUnusualSpendingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_UNUSUAL_SPENDING_ENABLED] = enabled }
    }

    suspend fun recordSentUnusualAlerts(monthKey: String, newKeys: Set<String>) {
        if (newKeys.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_SENT_UNUSUAL_ALERTS] ?: emptySet()
            val currentMonthOnly = current.filter { it.startsWith("$monthKey:") }.toSet()
            prefs[KEY_SENT_UNUSUAL_ALERTS] = currentMonthOnly + newKeys
        }
    }

    suspend fun pruneSentUnusualAlertsIfNewMonth(monthKey: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_SENT_UNUSUAL_ALERTS] ?: return@edit
            val filtered = current.filter { it.startsWith("$monthKey:") }.toSet()
            if (filtered.size != current.size) {
                prefs[KEY_SENT_UNUSUAL_ALERTS] = filtered
            }
        }
    }

    suspend fun markWeeklySummarySent(weekKey: String) {
        context.dataStore.edit { it[KEY_SENT_WEEKLY_SUMMARY_WEEK] = weekKey }
    }

    suspend fun recordSentBillAlerts(dateKey: String, newKeys: Set<String>) {
        if (newKeys.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_SENT_BILL_ALERTS] ?: emptySet()
            val todayOnly = current.filter { it.startsWith("$dateKey:") }.toSet()
            prefs[KEY_SENT_BILL_ALERTS] = todayOnly + newKeys
        }
    }
}
