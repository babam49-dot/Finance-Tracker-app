package com.example.ethfinance.data.repository

import com.example.ethfinance.data.local.db.dao.AccountDao
import com.example.ethfinance.data.local.db.dao.AccountSpending
import com.example.ethfinance.data.local.db.dao.BillReminderDao
import com.example.ethfinance.data.local.db.dao.BudgetDao
import com.example.ethfinance.data.local.db.dao.CategoryDao
import com.example.ethfinance.data.local.db.dao.CategorySpending
import com.example.ethfinance.data.local.db.dao.CashFlowSummary
import com.example.ethfinance.data.local.db.dao.GoalDao
import com.example.ethfinance.data.local.db.dao.MerchantSpend
import com.example.ethfinance.data.local.db.dao.TransactionDao
import com.example.ethfinance.data.local.db.dao.UserRuleDao
import com.example.ethfinance.data.local.db.entity.AccountEntity
import com.example.ethfinance.data.local.db.entity.AccountType
import com.example.ethfinance.data.local.db.entity.BillFrequency
import com.example.ethfinance.data.local.db.entity.BillReminderEntity
import com.example.ethfinance.data.local.db.entity.BudgetEntity
import com.example.ethfinance.data.local.db.entity.CategoryEntity
import com.example.ethfinance.data.local.db.entity.GoalEntity
import com.example.ethfinance.data.local.prefs.SettingsDataStore
import com.example.ethfinance.core.util.MoneyFormatter
import com.example.ethfinance.domain.bill.BillScheduleCalculator
import com.example.ethfinance.domain.goal.GoalAlertChecker
import com.example.ethfinance.domain.model.Account
import com.example.ethfinance.domain.model.BillReminder
import com.example.ethfinance.domain.model.Budget
import com.example.ethfinance.domain.model.Goal
import com.example.ethfinance.domain.model.Transaction
import com.example.ethfinance.domain.repository.AccountRepository
import com.example.ethfinance.domain.repository.BillReminderRepository
import com.example.ethfinance.domain.repository.BudgetRepository
import com.example.ethfinance.domain.repository.GoalDepositResult
import com.example.ethfinance.domain.repository.GoalRepository
import com.example.ethfinance.domain.repository.ReportRepository
import com.example.ethfinance.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountRepositoryImpl @Inject constructor(
    private val accountDao: AccountDao
) : AccountRepository {

    override fun getAccounts(includeHidden: Boolean): Flow<List<Account>> {
        return accountDao.getAccountsFlow(includeHidden).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun getAccountById(id: Long): Account? {
        return accountDao.getAccountById(id)?.toDomain()
    }

    override suspend fun updateBalance(id: Long, balanceMinor: Long, updatedAt: Long) {
        accountDao.updateBalance(id, balanceMinor, updatedAt)
    }

    override suspend fun insertAccount(account: AccountEntity): Long {
        return accountDao.insertAccount(account)
    }

    override suspend fun updateAccount(account: AccountEntity) {
        accountDao.updateAccount(account)
    }

    private fun AccountEntity.toDomain() = Account(
        id = id,
        type = type,
        displayName = displayName,
        institutionName = institutionName,
        maskedNumber = maskedNumber,
        senderIds = senderIds,
        currentBalanceMinor = currentBalanceMinor,
        balanceUpdatedAt = balanceUpdatedAt,
        isSample = isSample,
        isHidden = isHidden
    )
}

@Singleton
class ReportRepositoryImpl @Inject constructor(
    private val transactionDao: TransactionDao,
    private val accountDao: AccountDao,
    private val categoryDao: CategoryDao
) : ReportRepository {

    override fun getCashFlowSummary(
        startEpoch: Long,
        endEpoch: Long,
        isSample: Boolean
    ): Flow<CashFlowSummary> {
        return transactionDao.getCashFlowSummary(startEpoch, endEpoch, isSample)
    }

    override fun getSpendingByCategory(
        startEpoch: Long,
        endEpoch: Long,
        isSample: Boolean
    ): Flow<List<CategorySpending>> {
        return transactionDao.getSpendingByCategory(startEpoch, endEpoch, isSample)
    }

    override fun getSpendingByAccount(
        startEpoch: Long,
        endEpoch: Long,
        isSample: Boolean
    ): Flow<List<AccountSpending>> {
        return transactionDao.getSpendingByAccount(startEpoch, endEpoch, isSample)
    }

    override fun getTopMerchants(
        startEpoch: Long,
        endEpoch: Long,
        limit: Int,
        isSample: Boolean
    ): Flow<List<MerchantSpend>> {
        return transactionDao.getTopMerchants(startEpoch, endEpoch, limit, isSample)
    }

    override fun getBiggestExpenses(
        startEpoch: Long,
        endEpoch: Long,
        limit: Int,
        isSample: Boolean
    ): Flow<List<Transaction>> {
        return combine(
            transactionDao.getBiggestExpenses(startEpoch, endEpoch, limit, isSample),
            accountDao.getAccountsFlow(includeHidden = true),
            categoryDao.getAllCategoriesFlow()
        ) { txEntities, accounts, categories ->
            val accountMap = accounts.associateBy { it.id }
            val categoryMap = categories.associateBy { it.id }

            txEntities.map { entity ->
                val account = accountMap[entity.accountId]
                val category = categoryMap[entity.categoryId]
                Transaction(
                    id = entity.id,
                    accountId = entity.accountId,
                    accountName = account?.displayName ?: "Account",
                    accountType = account?.type ?: AccountType.BANK_CBE,
                    type = entity.type,
                    amountMinor = entity.amountMinor,
                    feeMinor = entity.feeMinor,
                    balanceAfterMinor = entity.balanceAfterMinor,
                    counterpartyName = entity.counterpartyName,
                    counterpartyRef = entity.counterpartyRef,
                    reference = entity.reference,
                    categoryId = entity.categoryId,
                    categoryName = category?.nameResKey ?: "Uncategorized",
                    categoryColorHex = category?.colorHex ?: "#9CA3AF",
                    categoryIcon = category?.iconName ?: "help_outline",
                    categorySource = entity.categorySource,
                    confidence = entity.confidence,
                    needsReview = entity.needsReview,
                    note = entity.note,
                    occurredAt = entity.occurredAt,
                    rawSmsHash = entity.rawSmsHash,
                    rawSmsBody = entity.rawSmsBody,
                    sourceSender = entity.sourceSender,
                    isSample = entity.isSample,
                    isExcludedFromReports = entity.isExcludedFromReports
                )
            }
        }
    }
}

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val accountDao: AccountDao,
    private val transactionDao: TransactionDao,
    private val userRuleDao: UserRuleDao,
    private val budgetDao: BudgetDao,
    private val goalDao: GoalDao
) : SettingsRepository {

    override val modeFlow = settingsDataStore.modeFlow
    override val themeFlow = settingsDataStore.themeFlow
    override val fontScaleFlow = settingsDataStore.fontScaleFlow
    override val boldNumbersFlow = settingsDataStore.boldNumbersFlow
    override val languageFlow = settingsDataStore.languageFlow
    override val useEthiopianCalendarFlow = settingsDataStore.useEthiopianCalendarFlow
    override val currencyDisplayFlow = settingsDataStore.currencyDisplayFlow
    override val hideAmountsFlow = settingsDataStore.hideAmountsFlow
    override val appLockEnabledFlow = settingsDataStore.appLockEnabledFlow
    override val hasAppPinFlow = settingsDataStore.hasAppPinFlow
    override val appLockBiometricEnabledFlow = settingsDataStore.appLockBiometricEnabledFlow
    override val appLockHideRecentsFlow = settingsDataStore.appLockHideRecentsFlow
    override val appLockFailedAttemptsFlow = settingsDataStore.appLockFailedAttemptsFlow
    override val appLockLockoutUntilFlow = settingsDataStore.appLockLockoutUntilFlow
    override val telebirrOnlineCommentsFlow = settingsDataStore.telebirrOnlineCommentsFlow
    override val comparePreviousPeriodFlow = settingsDataStore.comparePreviousPeriodFlow
    override val budgetAlertsEnabledFlow = settingsDataStore.budgetAlertsEnabledFlow
    override val largeTxAlertEnabledFlow = settingsDataStore.largeTxAlertEnabledFlow
    override val largeTxThresholdMinorFlow = settingsDataStore.largeTxThresholdMinorFlow
    override val weeklySummaryEnabledFlow = settingsDataStore.weeklySummaryEnabledFlow
    override val unusualSpendingEnabledFlow = settingsDataStore.unusualSpendingEnabledFlow

    override suspend fun setMode(mode: String) = settingsDataStore.setMode(mode)
    override suspend fun setTheme(theme: String) = settingsDataStore.setTheme(theme)
    override suspend fun setFontScale(scale: Float) = settingsDataStore.setFontScale(scale)
    override suspend fun setBoldNumbers(bold: Boolean) = settingsDataStore.setBoldNumbers(bold)
    override suspend fun setLanguage(lang: String) = settingsDataStore.setLanguage(lang)
    override suspend fun setEthiopianCalendar(enabled: Boolean) = settingsDataStore.setEthiopianCalendar(enabled)
    override suspend fun setCurrencyDisplay(currency: String) = settingsDataStore.setCurrencyDisplay(currency)
    override suspend fun toggleHideAmounts() = settingsDataStore.toggleHideAmounts()
    override suspend fun setAppLockEnabled(enabled: Boolean) = settingsDataStore.setAppLockEnabled(enabled)
    override suspend fun setAppPin(pin: String) = settingsDataStore.setAppPin(pin)
    override suspend fun verifyAppPin(pin: String): Boolean = settingsDataStore.verifyAppPin(pin)
    override suspend fun clearAppPin() = settingsDataStore.clearAppPin()
    override suspend fun setAppLockBiometricEnabled(enabled: Boolean) = settingsDataStore.setAppLockBiometricEnabled(enabled)
    override suspend fun setAppLockHideRecents(enabled: Boolean) = settingsDataStore.setAppLockHideRecents(enabled)
    override suspend fun recordFailedPinAttempt(nowMs: Long): Long = settingsDataStore.recordFailedPinAttempt(nowMs)
    override suspend fun resetPinFailedAttempts() = settingsDataStore.resetPinFailedAttempts()
    override suspend fun setTelebirrOnlineComments(enabled: Boolean) = settingsDataStore.setTelebirrOnlineComments(enabled)
    override suspend fun setComparePreviousPeriod(enabled: Boolean) = settingsDataStore.setComparePreviousPeriod(enabled)
    override suspend fun setBudgetAlertsEnabled(enabled: Boolean) = settingsDataStore.setBudgetAlertsEnabled(enabled)
    override suspend fun setLargeTxAlertEnabled(enabled: Boolean) = settingsDataStore.setLargeTxAlertEnabled(enabled)
    override suspend fun setLargeTxThresholdMinor(thresholdMinor: Long) = settingsDataStore.setLargeTxThresholdMinor(thresholdMinor)
    override suspend fun setWeeklySummaryEnabled(enabled: Boolean) = settingsDataStore.setWeeklySummaryEnabled(enabled)
    override suspend fun setUnusualSpendingEnabled(enabled: Boolean) = settingsDataStore.setUnusualSpendingEnabled(enabled)

    override suspend fun switchToLiveMode() {
        // Clear demo sample data only; real data is never cleared
        accountDao.deleteSampleAccounts()
        transactionDao.deleteSampleTransactions()
        settingsDataStore.setMode("LIVE")
    }

    override suspend fun switchToDemoMode() {
        // Switching to Demo hides real data from active view without deleting it
        settingsDataStore.setMode("DEMO")
    }

    override suspend fun deleteAllUserData() {
        accountDao.deleteAll()
        transactionDao.deleteAll()
        userRuleDao.deleteAll()
        budgetDao.deleteAll()
        goalDao.deleteAll()
        settingsDataStore.clearCheckedReceipts()
        settingsDataStore.setMode("DEMO")
    }
}

@Singleton
class BudgetRepositoryImpl @Inject constructor(
    private val budgetDao: BudgetDao,
    private val categoryDao: CategoryDao
) : BudgetRepository {

    override fun getBudgetsFlow(): Flow<List<Budget>> {
        return combine(
            budgetDao.getAllBudgetsFlow(),
            categoryDao.getAllCategoriesFlow()
        ) { budgets, categories ->
            val categoryMap = categories.associateBy { it.id }
            budgets.map { entity ->
                val category = entity.categoryId?.let { categoryMap[it] }
                Budget(
                    id = entity.id,
                    categoryId = entity.categoryId,
                    categoryName = category?.nameResKey ?: "Overall Monthly Budget",
                    categoryColorHex = category?.colorHex,
                    limitAmountMinor = entity.limitMinor,
                    period = entity.periodType,
                    alertThresholdPercent = entity.alertThresholdPercent,
                    createdAt = entity.createdAt
                )
            }
        }
    }

    override fun getExpenseCategoriesFlow(): Flow<List<CategoryEntity>> {
        return categoryDao.getAllCategoriesFlow().map { categories ->
            categories.filter {
                !it.isIncomeCategory && it.key != "internal_transfer" && it.key != "uncategorized"
            }
        }
    }

    override suspend fun createBudget(
        categoryId: Long?,
        limitAmountMinor: Long,
        alertThresholdPercent: Int
    ): Long {
        validateBudgetInput(limitAmountMinor, alertThresholdPercent)
        ensureNoDuplicateCategory(categoryId = categoryId, excludeBudgetId = null)
        return budgetDao.insertBudget(
            BudgetEntity(
                categoryId = categoryId,
                periodType = "MONTH",
                limitMinor = limitAmountMinor,
                alertThresholdPercent = alertThresholdPercent
            )
        )
    }

    override suspend fun updateBudget(
        id: Long,
        categoryId: Long?,
        limitAmountMinor: Long,
        alertThresholdPercent: Int
    ) {
        validateBudgetInput(limitAmountMinor, alertThresholdPercent)
        val existing = budgetDao.getBudgetById(id)
            ?: throw IllegalArgumentException("Budget not found.")
        ensureNoDuplicateCategory(categoryId = categoryId, excludeBudgetId = id)
        budgetDao.updateBudget(
            existing.copy(
                categoryId = categoryId,
                limitMinor = limitAmountMinor,
                alertThresholdPercent = alertThresholdPercent
            )
        )
    }

    override suspend fun deleteBudget(id: Long) {
        budgetDao.deleteBudget(id)
    }

    private fun validateBudgetInput(limitAmountMinor: Long, alertThresholdPercent: Int) {
        require(limitAmountMinor > 0L) { "Monthly limit must be greater than 0." }
        require(alertThresholdPercent in 1..100) { "Alert threshold must be between 1% and 100%." }
    }

    private suspend fun ensureNoDuplicateCategory(categoryId: Long?, excludeBudgetId: Long?) {
        val conflict = if (categoryId == null) {
            budgetDao.getOverallBudget()
        } else {
            budgetDao.getBudgetByCategoryId(categoryId)
        }
        if (conflict != null && conflict.id != excludeBudgetId) {
            val label = if (categoryId == null) "Overall" else "that category"
            throw IllegalStateException("A monthly budget for $label already exists.")
        }
    }
}

@Singleton
class GoalRepositoryImpl @Inject constructor(
    private val goalDao: GoalDao,
    private val settingsDataStore: SettingsDataStore,
    private val goalAlertChecker: GoalAlertChecker
) : GoalRepository {

    override fun getGoalsFlow(): Flow<List<Goal>> {
        return goalDao.getAllGoalsFlow().map { entities -> entities.map { it.toDomain() } }
    }

    override suspend fun getGoalById(id: Long): Goal? {
        return goalDao.getGoalById(id)?.toDomain()
    }

    override suspend fun createGoal(name: String, targetAmountMinor: Long, deadlineMillis: Long): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Goal name cannot be empty." }
        require(targetAmountMinor > 0L) { "Target amount must be greater than 0." }
        require(deadlineMillis > 0L) { "Please pick a valid deadline date." }

        val id = goalDao.insertGoal(
            GoalEntity(
                name = cleanName,
                targetAmountMinor = targetAmountMinor,
                savedAmountMinor = 0L,
                deadlineMillis = deadlineMillis,
                isCompleted = false
            )
        )
        goalDao.getGoalById(id)?.toDomain()?.let { goalAlertChecker.checkGoal(it) }
        return id
    }

    override suspend fun updateGoal(id: Long, name: String, targetAmountMinor: Long, deadlineMillis: Long) {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Goal name cannot be empty." }
        require(targetAmountMinor > 0L) { "Target amount must be greater than 0." }
        require(deadlineMillis > 0L) { "Please pick a valid deadline date." }

        val existing = goalDao.getGoalById(id)
            ?: throw IllegalArgumentException("Savings goal not found.")
        val updatedEntity = existing.copy(
            name = cleanName,
            targetAmountMinor = targetAmountMinor,
            deadlineMillis = deadlineMillis,
            isCompleted = existing.savedAmountMinor >= targetAmountMinor
        )
        goalDao.updateGoal(updatedEntity)
        goalAlertChecker.checkGoal(updatedEntity.toDomain())
    }

    override suspend fun depositToGoal(id: Long, amountMinor: Long): GoalDepositResult {
        require(amountMinor > 0L) { "Deposit amount must be greater than 0." }
        val existing = goalDao.getGoalById(id)
            ?: throw IllegalArgumentException("Savings goal not found.")
        val newSaved = (existing.savedAmountMinor + amountMinor).coerceAtLeast(0L)
        val completed = newSaved >= existing.targetAmountMinor
        val updatedEntity = existing.copy(
            savedAmountMinor = newSaved,
            isCompleted = completed
        )
        goalDao.updateGoal(updatedEntity)
        val domainGoal = updatedEntity.toDomain()
        goalAlertChecker.checkGoal(domainGoal)
        return GoalDepositResult(
            updatedGoal = domainGoal,
            justCompleted = !existing.isCompleted && completed
        )
    }

    override suspend fun withdrawFromGoal(id: Long, amountMinor: Long): Goal {
        require(amountMinor > 0L) { "Withdrawal amount must be greater than 0." }
        val existing = goalDao.getGoalById(id)
            ?: throw IllegalArgumentException("Savings goal not found.")
        if (amountMinor > existing.savedAmountMinor) {
            throw IllegalArgumentException(
                "Cannot withdraw more than current savings (${MoneyFormatter.formatSantim(existing.savedAmountMinor)})."
            )
        }
        val newSaved = (existing.savedAmountMinor - amountMinor).coerceAtLeast(0L)
        val updatedEntity = existing.copy(
            savedAmountMinor = newSaved,
            isCompleted = newSaved >= existing.targetAmountMinor
        )
        goalDao.updateGoal(updatedEntity)
        return updatedEntity.toDomain()
    }

    override suspend fun deleteGoal(id: Long) {
        goalDao.deleteGoal(id)
        settingsDataStore.clearGoalAlertsForGoal(id)
    }

    private fun GoalEntity.toDomain() = Goal(
        id = id,
        name = name,
        targetAmountMinor = targetAmountMinor,
        savedAmountMinor = savedAmountMinor,
        deadlineMillis = deadlineMillis,
        createdAt = createdAt,
        isCompleted = isCompleted
    )
}

@Singleton
class BillReminderRepositoryImpl @Inject constructor(
    private val billReminderDao: BillReminderDao,
    private val categoryDao: CategoryDao
) : BillReminderRepository {

    override fun getBillsFlow(): Flow<List<BillReminder>> {
        return combine(
            billReminderDao.getAllBillsFlow(),
            categoryDao.getAllCategoriesFlow()
        ) { bills, categories ->
            val categoryMap = categories.associateBy { it.id }
            bills.map { it.toDomain(categoryMap[it.categoryId]?.nameResKey) }
        }
    }

    override suspend fun getActiveBills(): List<BillReminder> {
        return billReminderDao.getActiveBills().map { entity ->
            val categoryName = entity.categoryId?.let { categoryDao.getCategoryById(it)?.nameResKey }
            entity.toDomain(categoryName)
        }
    }

    override suspend fun getBillById(id: Long): BillReminder? {
        val entity = billReminderDao.getBillById(id) ?: return null
        val categoryName = entity.categoryId?.let { categoryDao.getCategoryById(it)?.nameResKey }
        return entity.toDomain(categoryName)
    }

    override suspend fun createBill(
        name: String,
        amountMinor: Long?,
        categoryId: Long?,
        frequency: BillFrequency,
        nextDueDateMillis: Long,
        remindDaysBefore: Int,
        note: String?
    ): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Bill name cannot be empty." }
        if (amountMinor != null) {
            require(amountMinor > 0L) { "Bill amount must be greater than 0." }
        }
        require(nextDueDateMillis > 0L) { "Please pick a valid due date." }

        return billReminderDao.insertBill(
            BillReminderEntity(
                name = cleanName,
                amountMinor = amountMinor,
                categoryId = categoryId,
                frequency = frequency,
                nextDueDateMillis = BillScheduleCalculator.startOfDayMillis(nextDueDateMillis),
                remindDaysBefore = remindDaysBefore.coerceIn(0, 30),
                note = note?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
    }

    override suspend fun updateBill(
        id: Long,
        name: String,
        amountMinor: Long?,
        categoryId: Long?,
        frequency: BillFrequency,
        nextDueDateMillis: Long,
        remindDaysBefore: Int,
        isEnabled: Boolean,
        note: String?
    ) {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Bill name cannot be empty." }
        if (amountMinor != null) {
            require(amountMinor > 0L) { "Bill amount must be greater than 0." }
        }
        require(nextDueDateMillis > 0L) { "Please pick a valid due date." }

        val existing = billReminderDao.getBillById(id)
            ?: throw IllegalArgumentException("Bill reminder not found.")

        billReminderDao.updateBill(
            existing.copy(
                name = cleanName,
                amountMinor = amountMinor,
                categoryId = categoryId,
                frequency = frequency,
                nextDueDateMillis = BillScheduleCalculator.startOfDayMillis(nextDueDateMillis),
                remindDaysBefore = remindDaysBefore.coerceIn(0, 30),
                isEnabled = isEnabled,
                note = note?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
    }

    override suspend fun markBillPaid(id: Long, paidAtMillis: Long): BillReminder {
        val existing = billReminderDao.getBillById(id)
            ?: throw IllegalArgumentException("Bill reminder not found.")

        val updated = if (existing.frequency == BillFrequency.ONE_TIME) {
            existing.copy(
                isPaidOneTime = true,
                lastPaidAtMillis = paidAtMillis
            )
        } else {
            existing.copy(
                nextDueDateMillis = BillScheduleCalculator.computeNextDueDate(
                    currentDueDateMillis = existing.nextDueDateMillis,
                    frequency = existing.frequency
                ),
                isPaidOneTime = false,
                lastPaidAtMillis = paidAtMillis
            )
        }
        billReminderDao.updateBill(updated)
        val categoryName = updated.categoryId?.let { categoryDao.getCategoryById(it)?.nameResKey }
        return updated.toDomain(categoryName)
    }

    override suspend fun setBillEnabled(id: Long, enabled: Boolean) {
        val existing = billReminderDao.getBillById(id)
            ?: throw IllegalArgumentException("Bill reminder not found.")
        billReminderDao.updateBill(existing.copy(isEnabled = enabled))
    }

    override suspend fun deleteBill(id: Long) {
        billReminderDao.deleteBill(id)
    }

    private fun BillReminderEntity.toDomain(categoryName: String?) = BillReminder(
        id = id,
        name = name,
        amountMinor = amountMinor,
        categoryId = categoryId,
        categoryName = categoryName,
        frequency = frequency,
        nextDueDateMillis = nextDueDateMillis,
        remindDaysBefore = remindDaysBefore,
        isPaidOneTime = isPaidOneTime,
        isEnabled = isEnabled,
        note = note,
        lastPaidAtMillis = lastPaidAtMillis,
        createdAt = createdAt
    )
}
