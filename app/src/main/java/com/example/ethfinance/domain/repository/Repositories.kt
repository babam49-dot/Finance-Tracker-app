package com.example.ethfinance.domain.repository

import com.example.ethfinance.data.local.db.dao.AccountSpending
import com.example.ethfinance.data.local.db.dao.CashFlowSummary
import com.example.ethfinance.data.local.db.dao.CategorySpending
import com.example.ethfinance.data.local.db.dao.MerchantSpend
import com.example.ethfinance.data.local.db.entity.AccountEntity
import com.example.ethfinance.data.local.db.entity.BillFrequency
import com.example.ethfinance.data.local.db.entity.CategoryEntity
import com.example.ethfinance.data.local.db.entity.TransactionEntity
import com.example.ethfinance.data.local.db.entity.UserRuleEntity
import com.example.ethfinance.domain.model.Account
import com.example.ethfinance.domain.model.BillReminder
import com.example.ethfinance.domain.model.Budget
import com.example.ethfinance.domain.model.Goal
import com.example.ethfinance.domain.model.LearnedRule
import com.example.ethfinance.domain.model.OverviewSummary
import com.example.ethfinance.domain.model.Transaction
import kotlinx.coroutines.flow.Flow

interface TransactionRepository {
    fun getTransactionsInRange(
        startEpoch: Long,
        endEpoch: Long,
        isSample: Boolean,
        needsReviewOnly: Boolean = false
    ): Flow<List<Transaction>>

    fun getReviewTransactions(isSample: Boolean): Flow<List<Transaction>>
    fun getPendingReviewCount(isSample: Boolean): Flow<Int>
    suspend fun getTransactionById(id: Long): Transaction?
    suspend fun insertTransaction(transaction: TransactionEntity): Long
    suspend fun updateTransaction(transaction: TransactionEntity)
    suspend fun deleteTransaction(id: Long)
    suspend fun updateCategory(transactionId: Long, categoryId: Long, createRule: Boolean): Int
    suspend fun updateTransactionDetails(
        transactionId: Long,
        categoryId: Long?,
        note: String?,
        isExcludedFromReports: Boolean,
        createRule: Boolean
    ): Int
    fun getLearnedRules(): Flow<List<LearnedRule>>
    suspend fun deleteLearnedRule(ruleId: Long)
}

interface AccountRepository {
    fun getAccounts(includeHidden: Boolean = false): Flow<List<Account>>
    suspend fun getAccountById(id: Long): Account?
    suspend fun updateBalance(id: Long, balanceMinor: Long, updatedAt: Long)
    suspend fun insertAccount(account: AccountEntity): Long
    suspend fun updateAccount(account: AccountEntity)
}

interface ReportRepository {
    fun getCashFlowSummary(startEpoch: Long, endEpoch: Long, isSample: Boolean): Flow<CashFlowSummary>
    fun getSpendingByCategory(startEpoch: Long, endEpoch: Long, isSample: Boolean): Flow<List<CategorySpending>>
    fun getSpendingByAccount(startEpoch: Long, endEpoch: Long, isSample: Boolean): Flow<List<AccountSpending>>
    fun getTopMerchants(startEpoch: Long, endEpoch: Long, limit: Int, isSample: Boolean): Flow<List<MerchantSpend>>
    fun getBiggestExpenses(startEpoch: Long, endEpoch: Long, limit: Int, isSample: Boolean): Flow<List<Transaction>>
}

interface SettingsRepository {
    val modeFlow: Flow<String>
    val themeFlow: Flow<String>
    val fontScaleFlow: Flow<Float>
    val boldNumbersFlow: Flow<Boolean>
    val languageFlow: Flow<String>
    val useEthiopianCalendarFlow: Flow<Boolean>
    val currencyDisplayFlow: Flow<String>
    val hideAmountsFlow: Flow<Boolean>
    val appLockEnabledFlow: Flow<Boolean>
    val hasAppPinFlow: Flow<Boolean>
    val appLockBiometricEnabledFlow: Flow<Boolean>
    val appLockHideRecentsFlow: Flow<Boolean>
    val appLockFailedAttemptsFlow: Flow<Int>
    val appLockLockoutUntilFlow: Flow<Long>
    val telebirrOnlineCommentsFlow: Flow<Boolean>
    val comparePreviousPeriodFlow: Flow<Boolean>
    val budgetAlertsEnabledFlow: Flow<Boolean>
    val largeTxAlertEnabledFlow: Flow<Boolean>
    val largeTxThresholdMinorFlow: Flow<Long>
    val weeklySummaryEnabledFlow: Flow<Boolean>
    val unusualSpendingEnabledFlow: Flow<Boolean>

    suspend fun setMode(mode: String)
    suspend fun setTheme(theme: String)
    suspend fun setFontScale(scale: Float)
    suspend fun setBoldNumbers(bold: Boolean)
    suspend fun setLanguage(lang: String)
    suspend fun setEthiopianCalendar(enabled: Boolean)
    suspend fun setCurrencyDisplay(currency: String)
    suspend fun toggleHideAmounts()
    suspend fun setAppLockEnabled(enabled: Boolean)
    suspend fun setAppPin(pin: String)
    suspend fun verifyAppPin(pin: String): Boolean
    suspend fun clearAppPin()
    suspend fun setAppLockBiometricEnabled(enabled: Boolean)
    suspend fun setAppLockHideRecents(enabled: Boolean)
    suspend fun recordFailedPinAttempt(nowMs: Long = System.currentTimeMillis()): Long
    suspend fun resetPinFailedAttempts()
    suspend fun setTelebirrOnlineComments(enabled: Boolean)
    suspend fun setComparePreviousPeriod(enabled: Boolean)
    suspend fun setBudgetAlertsEnabled(enabled: Boolean)
    suspend fun setLargeTxAlertEnabled(enabled: Boolean)
    suspend fun setLargeTxThresholdMinor(thresholdMinor: Long)
    suspend fun setWeeklySummaryEnabled(enabled: Boolean)
    suspend fun setUnusualSpendingEnabled(enabled: Boolean)
    suspend fun switchToLiveMode()
    suspend fun switchToDemoMode()
    suspend fun deleteAllUserData()
}

interface BudgetRepository {
    fun getBudgetsFlow(): Flow<List<Budget>>
    fun getExpenseCategoriesFlow(): Flow<List<CategoryEntity>>
    suspend fun createBudget(categoryId: Long?, limitAmountMinor: Long, alertThresholdPercent: Int): Long
    suspend fun updateBudget(id: Long, categoryId: Long?, limitAmountMinor: Long, alertThresholdPercent: Int)
    suspend fun deleteBudget(id: Long)
}

data class GoalDepositResult(
    val updatedGoal: Goal,
    val justCompleted: Boolean
)

interface GoalRepository {
    fun getGoalsFlow(): Flow<List<Goal>>
    suspend fun getGoalById(id: Long): Goal?
    suspend fun createGoal(name: String, targetAmountMinor: Long, deadlineMillis: Long): Long
    suspend fun updateGoal(id: Long, name: String, targetAmountMinor: Long, deadlineMillis: Long)
    suspend fun depositToGoal(id: Long, amountMinor: Long): GoalDepositResult
    suspend fun withdrawFromGoal(id: Long, amountMinor: Long): Goal
    suspend fun deleteGoal(id: Long)
}

interface BillReminderRepository {
    fun getBillsFlow(): Flow<List<BillReminder>>
    suspend fun getActiveBills(): List<BillReminder>
    suspend fun getBillById(id: Long): BillReminder?
    suspend fun createBill(
        name: String,
        amountMinor: Long?,
        categoryId: Long?,
        frequency: BillFrequency,
        nextDueDateMillis: Long,
        remindDaysBefore: Int,
        note: String?
    ): Long
    suspend fun updateBill(
        id: Long,
        name: String,
        amountMinor: Long?,
        categoryId: Long?,
        frequency: BillFrequency,
        nextDueDateMillis: Long,
        remindDaysBefore: Int,
        isEnabled: Boolean,
        note: String?
    )
    suspend fun markBillPaid(id: Long, paidAtMillis: Long = System.currentTimeMillis()): BillReminder
    suspend fun setBillEnabled(id: Long, enabled: Boolean)
    suspend fun deleteBill(id: Long)
}
