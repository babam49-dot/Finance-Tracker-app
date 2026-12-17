package com.example.ethfinance.domain.alerts

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.ethfinance.core.util.DateUtils
import com.example.ethfinance.core.util.MoneyFormatter
import com.example.ethfinance.core.util.NotificationHelper
import com.example.ethfinance.data.local.db.dao.CategoryDao
import com.example.ethfinance.data.local.db.dao.TransactionDao
import com.example.ethfinance.data.local.db.entity.TransactionEntity
import com.example.ethfinance.data.local.db.entity.TransactionType
import com.example.ethfinance.data.local.prefs.SettingsDataStore
import com.example.ethfinance.domain.budget.BudgetAlertEvaluator
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class ExtraAlertCandidate(
    val notificationId: Int,
    val title: String,
    val message: String,
    val storageKey: String? = null,
    val navigateTo: String = NotificationHelper.DEST_REPORTS
)

object ExtraAlertEvaluator {

    private const val NOTIFICATION_LARGE_TX_BASE_ID = 8000
    private const val NOTIFICATION_UNUSUAL_BASE_ID = 9000
    const val NOTIFICATION_WEEKLY_SUMMARY_ID = 9500

    fun isExpenseTransaction(tx: TransactionEntity): Boolean {
        return !tx.isExcludedFromReports && (
            tx.type == TransactionType.EXPENSE ||
                tx.type == TransactionType.CASH_OUT ||
                tx.type == TransactionType.FEE
            )
    }

    fun evaluateLargeExpense(
        tx: TransactionEntity,
        txId: Long,
        thresholdMinor: Long
    ): ExtraAlertCandidate? {
        if (thresholdMinor <= 0L) return null
        if (!isExpenseTransaction(tx)) return null
        if (tx.amountMinor < thresholdMinor) return null

        val spentFormatted = MoneyFormatter.formatSantim(tx.amountMinor)
        val thresholdFormatted = MoneyFormatter.formatSantim(thresholdMinor)
        val atMerchant = tx.counterpartyName?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
        return ExtraAlertCandidate(
            notificationId = NOTIFICATION_LARGE_TX_BASE_ID + (txId % 500).toInt(),
            title = "Large Expense Alert",
            message = "$spentFormatted spent$atMerchant — at or above your $thresholdFormatted threshold.",
            navigateTo = NotificationHelper.DEST_TRANSACTIONS
        )
    }

    fun buildWeeklySummary(
        thisWeekExpenses: List<TransactionEntity>,
        lastWeekExpenses: List<TransactionEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): ExtraAlertCandidate {
        val thisWeekTotal = thisWeekExpenses.filter(::isExpenseTransaction).sumOf { it.amountMinor }
        val lastWeekTotal = lastWeekExpenses.filter(::isExpenseTransaction).sumOf { it.amountMinor }
        val spentStr = MoneyFormatter.formatSantim(thisWeekTotal)

        val changeSuffix = when {
            lastWeekTotal == 0L && thisWeekTotal == 0L -> "No spending this week or last week."
            lastWeekTotal == 0L -> "Total spent this week: $spentStr (no prior week spending to compare)."
            thisWeekTotal == lastWeekTotal -> "Total spent this week: $spentStr (same as last week)."
            else -> {
                val pct = ((thisWeekTotal - lastWeekTotal).toDouble() / lastWeekTotal.toDouble()) * 100.0
                val arrow = if (thisWeekTotal > lastWeekTotal) "▲" else "▼"
                "Total spent this week: $spentStr ($arrow ${"%.1f".format(Locale.US, abs(pct))}% vs last week)."
            }
        }

        return ExtraAlertCandidate(
            notificationId = NOTIFICATION_WEEKLY_SUMMARY_ID,
            title = "Weekly Spending Summary",
            message = changeSuffix,
            storageKey = weekKeyFor(nowMillis),
            navigateTo = NotificationHelper.DEST_REPORTS
        )
    }

    fun evaluateUnusualSpending(
        thisMonthExpenses: List<TransactionEntity>,
        prev3MonthsExpenses: List<TransactionEntity>,
        categoryNamesById: Map<Long, String>,
        alreadySentKeys: Set<String>,
        monthKey: String,
        affectedCategoryIds: Set<Long>? = null
    ): List<ExtraAlertCandidate> {
        val activeSent = alreadySentKeys.filter { it.startsWith("$monthKey:") }.toSet()

        val currentByCat = thisMonthExpenses
            .filter { isExpenseTransaction(it) && it.categoryId != null }
            .groupBy { it.categoryId!! }
            .mapValues { (_, txs) -> txs.sumOf { it.amountMinor } }

        val prev3ByCat = prev3MonthsExpenses
            .filter { isExpenseTransaction(it) && it.categoryId != null }
            .groupBy { it.categoryId!! }
            .mapValues { (_, txs) -> txs.sumOf { it.amountMinor } }

        val candidates = mutableListOf<ExtraAlertCandidate>()

        for ((catId, currentMinor) in currentByCat) {
            if (affectedCategoryIds != null && catId !in affectedCategoryIds) continue
            val prev3Total = prev3ByCat[catId] ?: 0L
            if (prev3Total <= 0L || currentMinor <= 0L) continue

            val storageKey = "$monthKey:$catId"
            if (storageKey in activeSent) continue

            val average3Months = prev3Total.toDouble() / 3.0
            if (currentMinor.toDouble() > 1.5 * average3Months) {
                val ratio = currentMinor.toDouble() / average3Months
                val catName = categoryNamesById[catId] ?: "Category #$catId"
                val avgMinor = average3Months.toLong()
                candidates.add(
                    ExtraAlertCandidate(
                        notificationId = NOTIFICATION_UNUSUAL_BASE_ID + (catId % 400).toInt(),
                        title = "Unusual Spending: $catName",
                        message = "You've spent ${MoneyFormatter.formatSantim(currentMinor)} on $catName this month (${"%.1f".format(Locale.US, ratio)}x your 3-month average of ${MoneyFormatter.formatSantim(avgMinor)}).",
                        storageKey = storageKey,
                        navigateTo = NotificationHelper.DEST_REPORTS
                    )
                )
            }
        }

        return candidates
    }

    fun weekKeyFor(epochMillis: Long): String {
        val sdf = SimpleDateFormat("YYYY-'W'ww", Locale.US).apply {
            timeZone = DateUtils.ADDIS_TIME_ZONE
        }
        return sdf.format(Date(epochMillis))
    }

    /**
     * Returns delay in milliseconds from [nowMillis] until the next Sunday at 19:00 (7:00 PM) in Africa/Addis_Ababa.
     */
    fun computeDelayUntilNextSundayEveningMillis(nowMillis: Long): Long {
        val next = Calendar.getInstance(DateUtils.ADDIS_TIME_ZONE).apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY)
            set(Calendar.HOUR_OF_DAY, 19)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMillis) {
                add(Calendar.WEEK_OF_YEAR, 1)
            }
        }
        return (next.timeInMillis - nowMillis).coerceAtLeast(60_000L)
    }
}

@Singleton
class ExtraAlertChecker @Inject constructor(
    private val transactionDao: TransactionDao,
    private val categoryDao: CategoryDao,
    private val settingsDataStore: SettingsDataStore,
    private val notificationHelper: NotificationHelper
) {
    private val unusualMutex = Mutex()
    private val weeklyMutex = Mutex()

    suspend fun checkLargeTransaction(tx: TransactionEntity, txId: Long) {
        val enabled = settingsDataStore.largeTxAlertEnabledFlow.first()
        if (!enabled) return

        val isDemoMode = settingsDataStore.modeFlow.first() == "DEMO"
        if (tx.isSample != isDemoMode) return

        val thresholdMinor = settingsDataStore.largeTxThresholdMinorFlow.first()
        val candidate = ExtraAlertEvaluator.evaluateLargeExpense(tx, txId, thresholdMinor) ?: return
        notificationHelper.notifyExtraAlert(
            notificationId = candidate.notificationId,
            title = candidate.title,
            message = candidate.message,
            navigateTo = candidate.navigateTo
        )
    }

    suspend fun checkUnusualSpending(
        affectedCategoryIds: Set<Long>? = null,
        txOccurredAt: Long? = null,
        txIsSample: Boolean? = null
    ) {
        unusualMutex.withLock {
            val enabled = settingsDataStore.unusualSpendingEnabledFlow.first()
            if (!enabled) return

            val now = System.currentTimeMillis()
            val monthKey = BudgetAlertEvaluator.monthKeyFor(now)
            settingsDataStore.pruneSentUnusualAlertsIfNewMonth(monthKey)

            val thisMonthRange = DateUtils.getReportPeriodRange(DateUtils.ReportPeriod.MONTH, offset = 0, referenceMillis = now)
            if (txOccurredAt != null &&
                (txOccurredAt < thisMonthRange.startEpochMillis || txOccurredAt > thisMonthRange.endEpochMillis)
            ) {
                return
            }

            val isDemoMode = settingsDataStore.modeFlow.first() == "DEMO"
            if (txIsSample != null && txIsSample != isDemoMode) return

            val prev3Start = DateUtils.getReportPeriodRange(DateUtils.ReportPeriod.MONTH, offset = -3, referenceMillis = now).startEpochMillis
            val prev1End = DateUtils.getReportPeriodRange(DateUtils.ReportPeriod.MONTH, offset = -1, referenceMillis = now).endEpochMillis

            val thisMonthExpenses = transactionDao.getExpensesInRangeOnce(
                startEpoch = thisMonthRange.startEpochMillis,
                endEpoch = thisMonthRange.endEpochMillis,
                isSample = isDemoMode
            )
            if (thisMonthExpenses.isEmpty()) return

            val prev3Expenses = transactionDao.getExpensesInRangeOnce(
                startEpoch = prev3Start,
                endEpoch = prev1End,
                isSample = isDemoMode
            )
            if (prev3Expenses.isEmpty()) return

            val categoryNames = categoryDao.getAllCategoriesFlow().first().associate { it.id to it.nameResKey }
            val alreadySent = settingsDataStore.sentUnusualAlertsFlow.first()

            val alerts = ExtraAlertEvaluator.evaluateUnusualSpending(
                thisMonthExpenses = thisMonthExpenses,
                prev3MonthsExpenses = prev3Expenses,
                categoryNamesById = categoryNames,
                alreadySentKeys = alreadySent,
                monthKey = monthKey,
                affectedCategoryIds = affectedCategoryIds
            )
            if (alerts.isEmpty()) return

            val recordedKeys = mutableSetOf<String>()
            for (alert in alerts) {
                val posted = notificationHelper.notifyExtraAlert(
                    notificationId = alert.notificationId,
                    title = alert.title,
                    message = alert.message,
                    navigateTo = alert.navigateTo
                )
                if (posted && alert.storageKey != null) {
                    recordedKeys.add(alert.storageKey)
                }
            }
            if (recordedKeys.isNotEmpty()) {
                settingsDataStore.recordSentUnusualAlerts(monthKey, recordedKeys)
            }
        }
    }

    suspend fun sendWeeklySummaryIfDue(forceIgnoreWeekDedup: Boolean = false) {
        weeklyMutex.withLock {
            val enabled = settingsDataStore.weeklySummaryEnabledFlow.first()
            if (!enabled) return

            val now = System.currentTimeMillis()
            val weekKey = ExtraAlertEvaluator.weekKeyFor(now)
            if (!forceIgnoreWeekDedup) {
                val lastSentWeek = settingsDataStore.sentWeeklySummaryWeekFlow.first()
                if (lastSentWeek == weekKey) return
            }

            val isDemoMode = settingsDataStore.modeFlow.first() == "DEMO"
            val thisWeekRange = DateUtils.getReportPeriodRange(DateUtils.ReportPeriod.WEEK, offset = 0, referenceMillis = now)
            val lastWeekRange = DateUtils.getReportPeriodRange(DateUtils.ReportPeriod.WEEK, offset = -1, referenceMillis = now)

            val thisWeekExpenses = transactionDao.getExpensesInRangeOnce(
                startEpoch = thisWeekRange.startEpochMillis,
                endEpoch = thisWeekRange.endEpochMillis,
                isSample = isDemoMode
            )
            val lastWeekExpenses = transactionDao.getExpensesInRangeOnce(
                startEpoch = lastWeekRange.startEpochMillis,
                endEpoch = lastWeekRange.endEpochMillis,
                isSample = isDemoMode
            )

            val candidate = ExtraAlertEvaluator.buildWeeklySummary(thisWeekExpenses, lastWeekExpenses, now)
            val posted = notificationHelper.notifyExtraAlert(
                notificationId = candidate.notificationId,
                title = candidate.title,
                message = candidate.message,
                navigateTo = candidate.navigateTo
            )
            if (posted) {
                settingsDataStore.markWeeklySummarySent(weekKey)
            }
        }
    }
}

@Singleton
class WeeklySummaryScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val UNIQUE_WORK_NAME = "weekly_spending_summary"
    }

    fun scheduleNextSundayEvening() {
        val initialDelayMillis = ExtraAlertEvaluator.computeDelayUntilNextSundayEveningMillis(System.currentTimeMillis())
        val request = PeriodicWorkRequestBuilder<WeeklySummaryWorker>(7, TimeUnit.DAYS)
            .setInitialDelay(initialDelayMillis, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
}

@HiltWorker
class WeeklySummaryWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val extraAlertChecker: ExtraAlertChecker
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        extraAlertChecker.sendWeeklySummaryIfDue()
        return Result.success()
    }
}
