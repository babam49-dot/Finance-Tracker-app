package com.example.ethfinance.data.repository

import com.example.ethfinance.data.local.db.dao.AccountDao
import com.example.ethfinance.data.local.db.dao.CategoryDao
import com.example.ethfinance.data.local.db.dao.TransactionDao
import com.example.ethfinance.data.local.db.dao.UserRuleDao
import com.example.ethfinance.data.local.db.entity.AccountEntity
import com.example.ethfinance.data.local.db.entity.AccountType
import com.example.ethfinance.data.local.db.entity.CategoryEntity
import com.example.ethfinance.data.local.db.entity.CategorySource
import com.example.ethfinance.data.local.db.entity.RuleMatchType
import com.example.ethfinance.data.local.db.entity.TransactionEntity
import com.example.ethfinance.data.local.db.entity.UserRuleEntity
import com.example.ethfinance.domain.alerts.ExtraAlertChecker
import com.example.ethfinance.domain.budget.BudgetAlertChecker
import com.example.ethfinance.domain.model.LearnedRule
import com.example.ethfinance.domain.model.Transaction
import com.example.ethfinance.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransactionRepositoryImpl @Inject constructor(
    private val transactionDao: TransactionDao,
    private val accountDao: AccountDao,
    private val categoryDao: CategoryDao,
    private val userRuleDao: UserRuleDao,
    private val budgetAlertChecker: BudgetAlertChecker,
    private val extraAlertChecker: ExtraAlertChecker
) : TransactionRepository {

    override fun getTransactionsInRange(
        startEpoch: Long,
        endEpoch: Long,
        isSample: Boolean,
        needsReviewOnly: Boolean
    ): Flow<List<Transaction>> {
        return combine(
            transactionDao.getTransactionsInRange(startEpoch, endEpoch, isSample, needsReviewOnly),
            accountDao.getAccountsFlow(includeHidden = true),
            categoryDao.getAllCategoriesFlow()
        ) { txEntities, accounts, categories ->
            val accountMap = accounts.associateBy { it.id }
            val categoryMap = categories.associateBy { it.id }

            txEntities.map { entity ->
                val account = accountMap[entity.accountId]
                val category = categoryMap[entity.categoryId]
                entity.toDomain(account, category)
            }
        }
    }

    override fun getReviewTransactions(isSample: Boolean): Flow<List<Transaction>> {
        return combine(
            transactionDao.getReviewTransactionsFlow(isSample),
            accountDao.getAccountsFlow(includeHidden = true),
            categoryDao.getAllCategoriesFlow()
        ) { txEntities, accounts, categories ->
            val accountMap = accounts.associateBy { it.id }
            val categoryMap = categories.associateBy { it.id }

            txEntities.map { entity ->
                val account = accountMap[entity.accountId]
                val category = categoryMap[entity.categoryId]
                entity.toDomain(account, category)
            }
        }
    }

    override fun getPendingReviewCount(isSample: Boolean): Flow<Int> {
        return transactionDao.getPendingReviewCountFlow(isSample)
    }

    override suspend fun getTransactionById(id: Long): Transaction? {
        val entity = transactionDao.getTransactionById(id) ?: return null
        val account = accountDao.getAccountById(entity.accountId)
        val category = entity.categoryId?.let { categoryDao.getCategoryById(it) }
        return entity.toDomain(account, category)
    }

    override suspend fun insertTransaction(transaction: TransactionEntity): Long {
        val insertedId = transactionDao.insertTransaction(transaction)
        budgetAlertChecker.recheckAfterTransactionChange(
            affectedCategoryIds = setOfNotNull(transaction.categoryId),
            occurredAt = transaction.occurredAt,
            isSample = transaction.isSample
        )
        extraAlertChecker.checkLargeTransaction(transaction, insertedId)
        extraAlertChecker.checkUnusualSpending(
            affectedCategoryIds = transaction.categoryId?.let(::setOf),
            txOccurredAt = transaction.occurredAt,
            txIsSample = transaction.isSample
        )
        return insertedId
    }

    override suspend fun updateTransaction(transaction: TransactionEntity) {
        val previous = transactionDao.getTransactionById(transaction.id)
        transactionDao.updateTransaction(transaction)
        val affectedCategories = setOfNotNull(previous?.categoryId, transaction.categoryId)
        val isThisMonthSample = transaction.isSample
        budgetAlertChecker.recheckAfterTransactionChange(
            affectedCategoryIds = affectedCategories,
            occurredAt = transaction.occurredAt,
            isSample = isThisMonthSample
        )
        if (affectedCategories.isNotEmpty()) {
            extraAlertChecker.checkUnusualSpending(
                affectedCategoryIds = affectedCategories,
                txOccurredAt = transaction.occurredAt,
                txIsSample = isThisMonthSample
            )
        }
        if (previous != null && previous.occurredAt != transaction.occurredAt) {
            budgetAlertChecker.recheckAfterTransactionChange(
                affectedCategoryIds = affectedCategories,
                occurredAt = previous.occurredAt,
                isSample = previous.isSample
            )
        }
    }

    override suspend fun deleteTransaction(id: Long) {
        val existing = transactionDao.getTransactionById(id)
        transactionDao.deleteTransaction(id)
        if (existing != null) {
            budgetAlertChecker.recheckAfterTransactionChange(
                affectedCategoryIds = setOfNotNull(existing.categoryId),
                occurredAt = existing.occurredAt,
                isSample = existing.isSample
            )
        }
    }

    override suspend fun updateCategory(transactionId: Long, categoryId: Long, createRule: Boolean): Int {
        val entity = transactionDao.getTransactionById(transactionId) ?: return 0
        val updated = entity.copy(
            categoryId = categoryId,
            categorySource = CategorySource.USER,
            confidence = 1.0f,
            needsReview = false,
            updatedAt = System.currentTimeMillis()
        )
        transactionDao.updateTransaction(updated)

        val appliedCount = if (createRule && categoryId != 22L) {
            learnAndApplyRule(entity, entity.note, categoryId)
        } else {
            0
        }
        val affectedCats = setOfNotNull(entity.categoryId, categoryId)
        budgetAlertChecker.recheckAfterTransactionChange(
            affectedCategoryIds = affectedCats,
            occurredAt = if (appliedCount > 0) null else entity.occurredAt,
            isSample = entity.isSample
        )
        extraAlertChecker.checkUnusualSpending(
            affectedCategoryIds = affectedCats,
            txOccurredAt = if (appliedCount > 0) null else entity.occurredAt,
            txIsSample = entity.isSample
        )
        return appliedCount
    }

    override suspend fun updateTransactionDetails(
        transactionId: Long,
        categoryId: Long?,
        note: String?,
        isExcludedFromReports: Boolean,
        createRule: Boolean
    ): Int {
        val entity = transactionDao.getTransactionById(transactionId) ?: return 0
        val hasCategory = categoryId != null
        val cleanNote = note?.trim()?.takeIf { it.isNotBlank() }
        val updated = entity.copy(
            categoryId = categoryId,
            categorySource = if (hasCategory) CategorySource.USER else CategorySource.NONE,
            confidence = if (hasCategory) 1.0f else 0f,
            needsReview = !hasCategory && !isExcludedFromReports,
            note = cleanNote,
            isExcludedFromReports = isExcludedFromReports,
            updatedAt = System.currentTimeMillis()
        )
        transactionDao.updateTransaction(updated)

        val appliedCount = if (createRule && categoryId != null && categoryId != 22L) {
            learnAndApplyRule(entity, cleanNote, categoryId)
        } else {
            0
        }
        val affectedCats = setOfNotNull(entity.categoryId, categoryId)
        budgetAlertChecker.recheckAfterTransactionChange(
            affectedCategoryIds = affectedCats,
            occurredAt = if (appliedCount > 0) null else entity.occurredAt,
            isSample = entity.isSample
        )
        extraAlertChecker.checkUnusualSpending(
            affectedCategoryIds = affectedCats,
            txOccurredAt = if (appliedCount > 0) null else entity.occurredAt,
            txIsSample = entity.isSample
        )
        return appliedCount
    }

    override fun getLearnedRules(): Flow<List<LearnedRule>> {
        return combine(
            userRuleDao.getAllRulesFlow(),
            categoryDao.getAllCategoriesFlow()
        ) { rules, categories ->
            val categoryMap = categories.associateBy { it.id }
            rules.map { rule ->
                LearnedRule(
                    id = rule.id,
                    pattern = rule.pattern,
                    matchType = rule.matchType,
                    categoryId = rule.categoryId,
                    categoryName = categoryMap[rule.categoryId]?.nameResKey ?: "Category #${rule.categoryId}",
                    timesApplied = rule.timesApplied
                )
            }
        }
    }

    override suspend fun deleteLearnedRule(ruleId: Long) {
        userRuleDao.deleteRule(ruleId)
    }

    private suspend fun learnAndApplyRule(
        sourceEntity: TransactionEntity,
        note: String?,
        categoryId: Long
    ): Int {
        val merchantPattern = sourceEntity.counterpartyName?.trim()?.takeIf {
            it.length >= 2 && !it.startsWith("Transfer:", ignoreCase = true)
        }
        val keywordPattern = note?.trim()?.takeIf { it.length >= 2 }
        val pattern = merchantPattern ?: keywordPattern ?: return 0
        val matchType = if (merchantPattern != null) {
            RuleMatchType.COUNTERPARTY_CONTAINS
        } else {
            RuleMatchType.SMS_CONTAINS
        }

        val existing = userRuleDao.findByMatchTypeAndPattern(matchType, pattern)
        val ruleId = if (existing != null) {
            userRuleDao.updateRule(
                existing.copy(
                    pattern = pattern,
                    categoryId = categoryId,
                    createdAt = System.currentTimeMillis()
                )
            )
            existing.id
        } else {
            userRuleDao.insertRule(
                UserRuleEntity(
                    matchType = matchType,
                    pattern = pattern,
                    categoryId = categoryId
                )
            )
        }

        // Retroactively apply the learned rule to matching pending uncategorized items
        val pending = transactionDao.getUncategorizedPendingTransactions(sourceEntity.isSample)
        var appliedCount = 0
        val now = System.currentTimeMillis()
        for (tx in pending) {
            if (tx.id == sourceEntity.id) continue
            val matches = when (matchType) {
                RuleMatchType.COUNTERPARTY_CONTAINS -> {
                    (!tx.counterpartyName.isNullOrBlank() && tx.counterpartyName.contains(pattern, ignoreCase = true)) ||
                        (!tx.note.isNullOrBlank() && tx.note.contains(pattern, ignoreCase = true))
                }
                RuleMatchType.SMS_CONTAINS -> {
                    (!tx.note.isNullOrBlank() && tx.note.contains(pattern, ignoreCase = true)) ||
                        (!tx.counterpartyName.isNullOrBlank() && tx.counterpartyName.contains(pattern, ignoreCase = true))
                }
                RuleMatchType.AMOUNT_RANGE -> false
            }
            if (matches) {
                transactionDao.updateTransaction(
                    tx.copy(
                        categoryId = categoryId,
                        categorySource = CategorySource.RULE,
                        confidence = 1.0f,
                        needsReview = false,
                        updatedAt = now
                    )
                )
                userRuleDao.incrementTimesApplied(ruleId)
                appliedCount++
            }
        }
        return appliedCount
    }

    private fun TransactionEntity.toDomain(
        account: AccountEntity?,
        category: CategoryEntity?
    ): Transaction {
        return Transaction(
            id = id,
            accountId = accountId,
            accountName = account?.displayName ?: "Account",
            accountType = account?.type ?: AccountType.BANK_CBE,
            type = type,
            amountMinor = amountMinor,
            feeMinor = feeMinor,
            balanceAfterMinor = balanceAfterMinor,
            counterpartyName = counterpartyName,
            counterpartyRef = counterpartyRef,
            reference = reference,
            categoryId = categoryId,
            categoryName = category?.nameResKey ?: "Uncategorized",
            categoryColorHex = category?.colorHex ?: "#9CA3AF",
            categoryIcon = category?.iconName ?: "help_outline",
            categorySource = categorySource,
            confidence = confidence,
            needsReview = needsReview,
            note = note,
            occurredAt = occurredAt,
            rawSmsHash = rawSmsHash,
            rawSmsBody = rawSmsBody,
            sourceSender = sourceSender,
            isSample = isSample,
            isExcludedFromReports = isExcludedFromReports
        )
    }
}
