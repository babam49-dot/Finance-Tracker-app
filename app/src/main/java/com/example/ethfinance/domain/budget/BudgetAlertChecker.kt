package com.example.ethfinance.domain.budget

import com.example.ethfinance.core.util.DateUtils
import com.example.ethfinance.core.util.MoneyFormatter
import com.example.ethfinance.core.util.NotificationHelper
import com.example.ethfinance.data.local.db.dao.BudgetDao
import com.example.ethfinance.data.local.db.dao.CategoryDao
import com.example.ethfinance.data.local.db.dao.TransactionDao
import com.example.ethfinance.data.local.db.entity.BudgetEntity
import com.example.ethfinance.data.local.db.entity.TransactionEntity
import com.example.ethfinance.data.local.prefs.SettingsDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

enum class BudgetAlertStage {
    THRESHOLD,
    EXCEEDED
}

data class BudgetAlertCandidate(
    val budgetId: Long,
    val notificationId: Int,
    val stage: BudgetAlertStage,
    val sentKeysToRecord: Set<String>,
    val title: String,
    val message: String
)

object BudgetAlertEvaluator {

    private const val NOTIFICATION_BUDGET_BASE_ID = 5000

    fun monthKeyFor(epochMillis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US).apply {
            timeZone = DateUtils.ADDIS_TIME_ZONE
        }
        return sdf.format(Date(epochMillis))
    }

    fun alertStorageKey(monthKey: String, budgetId: Long, stage: BudgetAlertStage): String {
        return "$monthKey:$budgetId:${stage.name}"
    }

    /**
     * Evaluates the given budgets against current calendar-month expenses and returns
     * only the alerts that haven't been sent yet in [monthKey].
     */
    fun evaluate(
        budgets: List<BudgetEntity>,
        categoryNamesById: Map<Long, String>,
        thisMonthExpenses: List<TransactionEntity>,
        alreadySentKeys: Set<String>,
        monthKey: String,
        affectedCategoryIds: Set<Long>? = null
    ): List<BudgetAlertCandidate> {
        if (budgets.isEmpty()) return emptyList()

        val activeMonthSentKeys = alreadySentKeys
            .filter { it.startsWith("$monthKey:") }
            .toSet()

        val relevantBudgets = budgets.filter { budget ->
            if (affectedCategoryIds == null) {
                true
            } else {
                budget.categoryId == null || budget.categoryId in affectedCategoryIds
            }
        }

        val totalSpentMinor = thisMonthExpenses.sumOf { it.amountMinor }
        val spendByCategory = thisMonthExpenses
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }

        val candidates = mutableListOf<BudgetAlertCandidate>()

        for (budget in relevantBudgets) {
            val limitMinor = budget.limitMinor
            if (limitMinor <= 0L) continue

            val spentMinor = if (budget.categoryId == null) {
                totalSpentMinor
            } else {
                spendByCategory[budget.categoryId] ?: 0L
            }
            if (spentMinor <= 0L) continue

            val percentUsed = (spentMinor.toDouble() / limitMinor.toDouble()) * 100.0
            val thresholdKey = alertStorageKey(monthKey, budget.id, BudgetAlertStage.THRESHOLD)
            val exceededKey = alertStorageKey(monthKey, budget.id, BudgetAlertStage.EXCEEDED)

            val budgetLabel = if (budget.categoryId == null) {
                "Overall monthly"
            } else {
                categoryNamesById[budget.categoryId] ?: "Category"
            }
            val budgetTitlePrefix = if (budget.categoryId == null) {
                "Overall Monthly"
            } else {
                budgetLabel
            }

            if (spentMinor >= limitMinor || percentUsed >= 100.0) {
                if (exceededKey !in activeMonthSentKeys) {
                    val overMinor = (spentMinor - limitMinor).coerceAtLeast(0L)
                    val message = if (overMinor > 0L) {
                        "$budgetTitlePrefix budget exceeded by ${MoneyFormatter.formatSantim(overMinor)}"
                    } else {
                        "$budgetTitlePrefix budget reached 100% (${MoneyFormatter.formatAmountOnly(spentMinor)} / ${MoneyFormatter.formatSantim(limitMinor)})"
                    }
                    candidates.add(
                        BudgetAlertCandidate(
                            budgetId = budget.id,
                            notificationId = NOTIFICATION_BUDGET_BASE_ID + (budget.id.toInt() * 2) + 1,
                            stage = BudgetAlertStage.EXCEEDED,
                            sentKeysToRecord = setOf(exceededKey, thresholdKey),
                            title = "Budget Exceeded: $budgetTitlePrefix",
                            message = message
                        )
                    )
                }
            } else if (percentUsed >= budget.alertThresholdPercent.toDouble()) {
                if (thresholdKey !in activeMonthSentKeys) {
                    val usedPct = percentUsed.roundToInt().coerceAtLeast(budget.alertThresholdPercent)
                    val spentOnly = MoneyFormatter.formatAmountOnly(spentMinor)
                    val limitWithCurrency = MoneyFormatter.formatSantim(limitMinor)
                    candidates.add(
                        BudgetAlertCandidate(
                            budgetId = budget.id,
                            notificationId = NOTIFICATION_BUDGET_BASE_ID + (budget.id.toInt() * 2),
                            stage = BudgetAlertStage.THRESHOLD,
                            sentKeysToRecord = setOf(thresholdKey),
                            title = "Budget Alert: $budgetTitlePrefix",
                            message = "You've used $usedPct% of your $budgetLabel budget ($spentOnly / $limitWithCurrency)"
                        )
                    )
                }
            }
        }

        return candidates
    }
}

@Singleton
class BudgetAlertChecker @Inject constructor(
    private val budgetDao: BudgetDao,
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao,
    private val settingsDataStore: SettingsDataStore,
    private val notificationHelper: NotificationHelper
) {
    private val checkMutex = Mutex()

    suspend fun recheckAfterTransactionChange(
        affectedCategoryIds: Set<Long>,
        occurredAt: Long?,
        isSample: Boolean?
    ) {
        recheckBudgetsInternal(
            affectedCategoryIds = affectedCategoryIds,
            txOccurredAt = occurredAt,
            txIsSample = isSample
        )
    }

    suspend fun recheckAllCurrentMonthBudgets(isSampleOverride: Boolean? = null) {
        recheckBudgetsInternal(
            affectedCategoryIds = null,
            txOccurredAt = null,
            txIsSample = isSampleOverride
        )
    }

    private suspend fun recheckBudgetsInternal(
        affectedCategoryIds: Set<Long>?,
        txOccurredAt: Long?,
        txIsSample: Boolean?
    ) {
        checkMutex.withLock {
            val alertsEnabled = settingsDataStore.budgetAlertsEnabledFlow.first()
            if (!alertsEnabled) return

            val now = System.currentTimeMillis()
            val monthKey = BudgetAlertEvaluator.monthKeyFor(now)
            settingsDataStore.pruneSentBudgetAlertsIfNewMonth(monthKey)

            val thisMonthRange = DateUtils.getPeriodRange(DateUtils.PeriodType.THIS_MONTH, referenceMillis = now)
            if (txOccurredAt != null &&
                (txOccurredAt < thisMonthRange.startEpochMillis || txOccurredAt > thisMonthRange.endEpochMillis)
            ) {
                return
            }

            val isDemoMode = settingsDataStore.modeFlow.first() == "DEMO"
            if (txIsSample != null && txIsSample != isDemoMode) {
                return
            }

            val budgets = budgetDao.getAllBudgets()
            if (budgets.isEmpty()) return

            val categories = categoryDao.getAllCategoriesFlow().first().associate { it.id to it.nameResKey }
            val expenses = transactionDao.getExpensesInRangeOnce(
                startEpoch = thisMonthRange.startEpochMillis,
                endEpoch = thisMonthRange.endEpochMillis,
                isSample = isDemoMode
            )
            val alreadySent = settingsDataStore.sentBudgetAlertsFlow.first()

            val alertsToSend = BudgetAlertEvaluator.evaluate(
                budgets = budgets,
                categoryNamesById = categories,
                thisMonthExpenses = expenses,
                alreadySentKeys = alreadySent,
                monthKey = monthKey,
                affectedCategoryIds = affectedCategoryIds
            )
            if (alertsToSend.isEmpty()) return

            val newlyRecorded = mutableSetOf<String>()
            for (alert in alertsToSend) {
                val posted = notificationHelper.notifyBudgetAlert(
                    notificationId = alert.notificationId,
                    title = alert.title,
                    message = alert.message
                )
                if (posted) {
                    newlyRecorded.addAll(alert.sentKeysToRecord)
                }
            }
            if (newlyRecorded.isNotEmpty()) {
                settingsDataStore.recordSentBudgetAlerts(monthKey, newlyRecorded)
            }
        }
    }
}
