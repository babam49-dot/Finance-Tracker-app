package com.example.ethfinance.presentation.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ethfinance.core.util.DateUtils
import com.example.ethfinance.core.util.MoneyFormatter
import com.example.ethfinance.data.local.db.dao.CategoryDao
import com.example.ethfinance.data.local.db.entity.CategoryEntity
import com.example.ethfinance.data.local.db.entity.TransactionType
import com.example.ethfinance.domain.goal.GoalAlertEvaluator
import com.example.ethfinance.domain.model.Budget
import com.example.ethfinance.domain.model.Goal
import com.example.ethfinance.domain.model.Transaction
import com.example.ethfinance.domain.repository.BudgetRepository
import com.example.ethfinance.domain.repository.GoalRepository
import com.example.ethfinance.domain.repository.SettingsRepository
import com.example.ethfinance.domain.repository.TransactionRepository
import com.example.ethfinance.presentation.transactions.CategoryPeriodFilter
import com.example.ethfinance.presentation.transactions.TransactionsFilterBridge
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs

data class MetricComparison(
    val hasPreviousData: Boolean,
    val percentChange: Double = 0.0,
    val isIncrease: Boolean = false
)

data class CategorySlice(
    val categoryIds: Set<Long?>,
    val categoryName: String,
    val colorHex: String,
    val amountMinor: Long,
    val percentage: Float,
    val comparison: MetricComparison? = null
)

data class TrendPoint(
    val label: String,
    val axisLabel: String = label,
    val amountMinor: Long
)

enum class BudgetStatusLevel {
    SAFE,
    WARNING,
    EXCEEDED
}

data class BudgetProgressUiModel(
    val id: Long,
    val categoryId: Long?,
    val categoryName: String,
    val categoryColorHex: String?,
    val spentMinor: Long,
    val limitMinor: Long,
    val percentUsed: Double,
    val progressFraction: Float,
    val statusLevel: BudgetStatusLevel,
    val overByMinor: Long,
    val remainingDays: Int,
    val dailyAllowanceMinor: Long,
    val isOverall: Boolean
)

data class GoalProgressReportUiModel(
    val id: Long,
    val name: String,
    val savedAmountMinor: Long,
    val targetAmountMinor: Long,
    val percentUsed: Double,
    val progressFraction: Float,
    val daysLeft: Int,
    val isOverdue: Boolean,
    val monthlyNeededMinor: Long,
    val isCompleted: Boolean
)

data class ReportsPeriodSelection(
    val period: DateUtils.ReportPeriod = DateUtils.ReportPeriod.MONTH,
    val offset: Int = 0,
    val customStartMillis: Long? = null,
    val customEndMillis: Long? = null
)

data class ReportsUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val selectedPeriod: DateUtils.ReportPeriod = DateUtils.ReportPeriod.MONTH,
    val periodOffset: Int = 0,
    val rangeStartMillis: Long = 0L,
    val rangeEndMillis: Long = 0L,
    val dateRangeLabel: String = "",
    val summaryTitle: String = "MONTHLY SUMMARY",
    val comparePeriodSuffix: String = "vs last month",
    val showCustomDatePicker: Boolean = false,
    val compareWithPrevious: Boolean = false,
    val hasPreviousPeriodData: Boolean = false,
    val totalIncomeMinor: Long = 0L,
    val totalExpenseMinor: Long = 0L,
    val netSavedMinor: Long = 0L,
    val expenseComparison: MetricComparison? = null,
    val savingsComparison: MetricComparison? = null,
    val categorySlices: List<CategorySlice> = emptyList(),
    val currentTrendPoints: List<TrendPoint> = emptyList(),
    val previousTrendPoints: List<TrendPoint> = emptyList(),
    val peakTrendLabel: String? = null,
    val budgetProgressList: List<BudgetProgressUiModel> = emptyList(),
    val goalProgressList: List<GoalProgressReportUiModel> = emptyList(),
    val remainingDaysInMonth: Int = 1,
    val insights: List<String> = emptyList(),
    val periodTransactions: List<Transaction> = emptyList(),
    val top10Expenses: List<Transaction> = emptyList(),
    val areAmountsHidden: Boolean = false
)

object ReportsExportFormatter {

    fun buildCsv(transactions: List<Transaction>): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
            timeZone = DateUtils.ADDIS_TIME_ZONE
        }
        val sb = StringBuilder()
        sb.append("date,description,category,account,amount,type\n")
        for (tx in transactions) {
            val dateStr = dateFmt.format(Date(tx.occurredAt))
            val description = tx.note?.takeIf { it.isNotBlank() }
                ?: tx.counterpartyName?.takeIf { it.isNotBlank() }
                ?: tx.reference?.takeIf { it.isNotBlank() }
                ?: tx.type.name
            val category = tx.categoryName ?: "Uncategorized"
            val account = tx.accountName.ifBlank { "Account" }
            val amount = MoneyFormatter.formatSantim(tx.amountMinor)
            val type = tx.type.name

            sb.append(csvCell(dateStr)).append(',')
                .append(csvCell(description)).append(',')
                .append(csvCell(category)).append(',')
                .append(csvCell(account)).append(',')
                .append(csvCell(amount)).append(',')
                .append(csvCell(type)).append('\n')
        }
        return sb.toString()
    }

    private fun csvCell(value: String): String {
        val sanitized = value.replace("\r\n", " ").replace("\n", " ").replace("\"", "\"\"")
        return "\"$sanitized\""
    }
}

object ReportsAnalyticsCalculator {

    private val distinctPalette = listOf(
        "#0B6B3A", "#1C7FD6", "#F07A12", "#8B5CF6",
        "#EF4444", "#14B8A6", "#EAB308", "#EC4899",
        "#6366F1", "#059669", "#F97316", "#0D9488",
        "#3B82F6", "#A855F7", "#64748B"
    )

    fun buildSlices(
        expenseTxs: List<Transaction>,
        prevExpenseTxs: List<Transaction>?,
        categories: Map<Long, CategoryEntity>,
        compareEnabled: Boolean
    ): List<CategorySlice> {
        if (expenseTxs.isEmpty()) return emptyList()

        val grouped = expenseTxs.groupBy { it.categoryId }
        val totalExpense = expenseTxs.sumOf { it.amountMinor }
        if (totalExpense <= 0L) return emptyList()

        val prevGrouped = prevExpenseTxs?.groupBy { it.categoryId }?.mapValues { (_, list) ->
            list.sumOf { it.amountMinor }
        } ?: emptyMap()

        val usedColors = mutableSetOf<String>()
        fun pickDistinctColor(preferred: String?): String {
            val upperPref = preferred?.uppercase()
            if (upperPref != null && usedColors.add(upperPref)) return upperPref
            val fallback = distinctPalette.firstOrNull { usedColors.add(it.uppercase()) } ?: "#64748B"
            return fallback
        }

        val rawSlices = grouped.map { (catId, txs) ->
            val sum = txs.sumOf { it.amountMinor }
            val pct = (sum.toFloat() / totalExpense.toFloat()) * 100f
            val cat = catId?.let { categories[it] }
            val name = cat?.nameResKey ?: "Uncategorized"
            val color = pickDistinctColor(cat?.colorHex)
            val prevAmount = prevGrouped[catId] ?: 0L
            val comp = if (compareEnabled) computeComparison(sum, prevAmount, hasPrevPeriod = !prevExpenseTxs.isNullOrEmpty()) else null

            CategorySlice(
                categoryIds = setOf(catId),
                categoryName = name,
                colorHex = color,
                amountMinor = sum,
                percentage = pct,
                comparison = comp
            )
        }.sortedByDescending { it.amountMinor }

        val major = rawSlices.filter { it.percentage >= 3f }
        val tiny = rawSlices.filter { it.percentage < 3f }

        val merged = if (tiny.size >= 2 && major.isNotEmpty()) {
            val tinySum = tiny.sumOf { it.amountMinor }
            val tinyPct = (tinySum.toFloat() / totalExpense.toFloat()) * 100f
            val tinyIds = tiny.flatMap { it.categoryIds }.toSet()
            val prevTinySum = tinyIds.sumOf { id -> prevGrouped[id] ?: 0L }
            val tinyComp = if (compareEnabled) computeComparison(tinySum, prevTinySum, hasPrevPeriod = !prevExpenseTxs.isNullOrEmpty()) else null

            val otherSlice = CategorySlice(
                categoryIds = tinyIds,
                categoryName = "Other",
                colorHex = "#94A3B8",
                amountMinor = tinySum,
                percentage = tinyPct,
                comparison = tinyComp
            )
            (major + otherSlice).sortedByDescending { it.amountMinor }
        } else {
            rawSlices
        }

        return merged
    }

    fun computeComparison(current: Long, previous: Long, hasPrevPeriod: Boolean): MetricComparison {
        if (!hasPrevPeriod || previous == 0L) {
            return MetricComparison(hasPreviousData = false)
        }
        val pct = ((current - previous).toDouble() / abs(previous).toDouble()) * 100.0
        return MetricComparison(
            hasPreviousData = true,
            percentChange = abs(pct),
            isIncrease = current > previous
        )
    }

    fun buildTrendPoints(
        expenseTxs: List<Transaction>,
        range: DateUtils.DateRange,
        period: DateUtils.ReportPeriod = DateUtils.ReportPeriod.MONTH
    ): List<TrendPoint> {
        val addisTz = DateUtils.ADDIS_TIME_ZONE
        val dayFmt = SimpleDateFormat("d MMM", Locale.US).apply { timeZone = addisTz }
        val weekdayFmt = SimpleDateFormat("EEE", Locale.US).apply { timeZone = addisTz }
        val dayNumFmt = SimpleDateFormat("d", Locale.US).apply { timeZone = addisTz }
        val monthShortFmt = SimpleDateFormat("MMM", Locale.US).apply { timeZone = addisTz }
        val monthYearFmt = SimpleDateFormat("MMM yyyy", Locale.US).apply { timeZone = addisTz }

        if (period == DateUtils.ReportPeriod.YEAR) {
            val totals = LongArray(12)
            val cal = Calendar.getInstance(addisTz)
            for (tx in expenseTxs) {
                cal.timeInMillis = tx.occurredAt
                val monthIdx = cal.get(Calendar.MONTH).coerceIn(0, 11)
                totals[monthIdx] += tx.amountMinor
            }
            val startCal = Calendar.getInstance(addisTz).apply { timeInMillis = range.startEpochMillis }
            return List(12) { m ->
                val bucketCal = (startCal.clone() as Calendar).apply {
                    set(Calendar.MONTH, m)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                TrendPoint(
                    label = monthYearFmt.format(bucketCal.time),
                    axisLabel = monthShortFmt.format(bucketCal.time),
                    amountMinor = totals[m]
                )
            }
        }

        val dayMillis = 86_400_000L
        val totalDays = (((range.endEpochMillis - range.startEpochMillis) / dayMillis).toInt() + 1).coerceAtLeast(1)

        val useDailyBuckets = period == DateUtils.ReportPeriod.WEEK ||
            period == DateUtils.ReportPeriod.MONTH ||
            (period == DateUtils.ReportPeriod.CUSTOM && totalDays <= 31)

        if (useDailyBuckets) {
            val count = totalDays.coerceIn(2, 31)
            val totals = LongArray(count)
            for (tx in expenseTxs) {
                val idx = ((tx.occurredAt - range.startEpochMillis) / dayMillis).toInt().coerceIn(0, count - 1)
                totals[idx] += tx.amountMinor
            }
            return List(count) { i ->
                val dayStart = range.startEpochMillis + (i.toLong() * dayMillis)
                val date = Date(dayStart)
                val axis = when (period) {
                    DateUtils.ReportPeriod.WEEK -> weekdayFmt.format(date)
                    DateUtils.ReportPeriod.MONTH -> dayNumFmt.format(date)
                    else -> dayFmt.format(date)
                }
                TrendPoint(
                    label = dayFmt.format(date),
                    axisLabel = axis,
                    amountMinor = totals[i]
                )
            }
        }

        val count = 12
        val span = (range.endEpochMillis - range.startEpochMillis + 1L).coerceAtLeast(1L)
        val bucketWidth = span.toDouble() / count.toDouble()
        val totals = LongArray(count)
        for (tx in expenseTxs) {
            val offset = (tx.occurredAt - range.startEpochMillis).coerceAtLeast(0L)
            val idx = (offset / bucketWidth).toInt().coerceIn(0, count - 1)
            totals[idx] += tx.amountMinor
        }

        return List(count) { i ->
            val bucketStart = range.startEpochMillis + (i * bucketWidth).toLong()
            val lbl = dayFmt.format(Date(bucketStart))
            TrendPoint(
                label = lbl,
                axisLabel = lbl,
                amountMinor = totals[i]
            )
        }
    }

    fun buildInsights(
        expenseTxs: List<Transaction>,
        prevExpenseTxs: List<Transaction>,
        allTxs: List<Transaction>,
        slices: List<CategorySlice>,
        categories: Map<Long, CategoryEntity>,
        budgets: List<BudgetProgressUiModel>,
        range: DateUtils.DateRange,
        compareSuffix: String,
        areAmountsHidden: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): List<String> {
        val insights = mutableListOf<String>()

        // 1. Top category and its share of total spend
        val topSlice = slices.firstOrNull()
        if (topSlice != null && topSlice.amountMinor > 0L) {
            insights.add(
                "${topSlice.categoryName} accounts for ${"%.1f".format(Locale.US, topSlice.percentage)}% of your total spend."
            )
        }

        // 2. Highest spending day (of the week) and the amount
        if (expenseTxs.isNotEmpty()) {
            val weekdayFmt = SimpleDateFormat("EEEE", Locale.US).apply {
                timeZone = DateUtils.ADDIS_TIME_ZONE
            }
            val byWeekday = expenseTxs.groupBy { weekdayFmt.format(Date(it.occurredAt)) }
                .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
            val peakWeekday = byWeekday.maxByOrNull { it.value }
            if (peakWeekday != null && peakWeekday.value > 0L) {
                val amt = MoneyFormatter.formatSantim(peakWeekday.value, masked = areAmountsHidden)
                insights.add("Highest spending day is ${peakWeekday.key} ($amt).")
            }
        }

        // 3. Change vs previous period for the biggest category that changed
        if (expenseTxs.isNotEmpty() && prevExpenseTxs.isNotEmpty()) {
            val curByCat = expenseTxs.groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { it.amountMinor } }
            val prevByCat = prevExpenseTxs.groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { it.amountMinor } }
            val changedCategories = (curByCat.keys + prevByCat.keys).distinct().mapNotNull { catId ->
                val curAmt = curByCat[catId] ?: 0L
                val prevAmt = prevByCat[catId] ?: 0L
                if (prevAmt <= 0L || curAmt == prevAmt) return@mapNotNull null
                val deltaMinor = abs(curAmt - prevAmt)
                val pctChange = (deltaMinor.toDouble() / prevAmt.toDouble()) * 100.0
                if (pctChange < 0.1) return@mapNotNull null
                Triple(catId, deltaMinor, Pair(pctChange, curAmt > prevAmt))
            }
            val biggestChange = changedCategories.maxByOrNull { it.second }
            if (biggestChange != null) {
                val catName = biggestChange.first?.let { categories[it]?.nameResKey } ?: "Uncategorized"
                val (pctChange, isIncrease) = biggestChange.third
                val direction = if (isIncrease) "up" else "down"
                insights.add(
                    "$catName spending is $direction ${"%.1f".format(Locale.US, pctChange)}% $compareSuffix."
                )
            }
        }

        // 4. Budget warning if any budget is above 80%
        val highestWarningBudget = budgets
            .filter { it.percentUsed > 80.0 }
            .maxByOrNull { it.percentUsed }
        if (highestWarningBudget != null) {
            val pctInt = highestWarningBudget.percentUsed.toInt()
            if (highestWarningBudget.overByMinor > 0L) {
                insights.add(
                    "Budget alert: ${highestWarningBudget.categoryName} is at $pctInt% (over by ${MoneyFormatter.formatSantim(highestWarningBudget.overByMinor, masked = areAmountsHidden)})."
                )
            } else {
                val spentStr = MoneyFormatter.formatAmountOnly(highestWarningBudget.spentMinor, masked = areAmountsHidden)
                val limitStr = MoneyFormatter.formatSantim(highestWarningBudget.limitMinor, masked = areAmountsHidden)
                insights.add(
                    "Budget warning: ${highestWarningBudget.categoryName} reached $pctInt% ($spentStr / $limitStr)."
                )
            }
        }

        // 5. Total fees and service charges paid
        val totalFees = allTxs.filter { !it.isExcludedFromReports }.sumOf { it.feeMinor }
        if (totalFees > 0L) {
            insights.add(
                "Total fees and service charges paid: ${MoneyFormatter.formatSantim(totalFees, masked = areAmountsHidden)}."
            )
        }

        // 6. Average daily spending and projected month-end total
        val totalSpent = expenseTxs.sumOf { it.amountMinor }
        if (totalSpent > 0L) {
            val dayMillis = 86_400_000L
            val effectiveEnd = minOf(nowMillis, range.endEpochMillis).coerceAtLeast(range.startEpochMillis)
            val elapsedDays = (((effectiveEnd - range.startEpochMillis) / dayMillis).toInt() + 1).coerceAtLeast(1)
            val avgDailyMinor = totalSpent / elapsedDays
            val calRef = if (nowMillis in range.startEpochMillis..range.endEpochMillis) nowMillis else range.startEpochMillis
            val cal = Calendar.getInstance(DateUtils.ADDIS_TIME_ZONE).apply { timeInMillis = calRef }
            val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH).coerceAtLeast(28)
            val projectedMonthEndMinor = avgDailyMinor * daysInMonth
            insights.add(
                "Average daily spend: ${MoneyFormatter.formatSantim(avgDailyMinor, masked = areAmountsHidden)} (projected month-end: ${MoneyFormatter.formatSantim(projectedMonthEndMinor, masked = areAmountsHidden)})."
            )
        }

        return insights.take(4)
    }

    fun buildBudgetProgressItems(
        budgets: List<Budget>,
        thisMonthExpenseTxs: List<Transaction>,
        remainingDays: Int
    ): List<BudgetProgressUiModel> {
        if (budgets.isEmpty()) return emptyList()
        val days = remainingDays.coerceAtLeast(1)
        val sortedBudgets = budgets.sortedWith(
            compareBy<Budget> { if (it.categoryId == null) 0 else 1 }.thenBy { it.createdAt }
        )

        val totalMonthlySpend = thisMonthExpenseTxs.sumOf { it.amountMinor }
        val spendByCategory = thisMonthExpenseTxs
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }

        return sortedBudgets.map { budget ->
            val spentMinor = if (budget.categoryId == null) {
                totalMonthlySpend
            } else {
                spendByCategory[budget.categoryId] ?: 0L
            }
            val limitMinor = budget.limitAmountMinor.coerceAtLeast(1L)
            val percentUsed = (spentMinor.toDouble() / limitMinor.toDouble()) * 100.0
            val progressFraction = (spentMinor.toFloat() / limitMinor.toFloat()).coerceIn(0f, 1f)
            val statusLevel = when {
                spentMinor >= limitMinor || percentUsed >= 100.0 -> BudgetStatusLevel.EXCEEDED
                percentUsed >= 70.0 -> BudgetStatusLevel.WARNING
                else -> BudgetStatusLevel.SAFE
            }
            val overByMinor = (spentMinor - budget.limitAmountMinor).coerceAtLeast(0L)
            val remainingMinor = (budget.limitAmountMinor - spentMinor).coerceAtLeast(0L)
            val dailyAllowanceMinor = if (remainingMinor <= 0L) 0L else remainingMinor / days

            BudgetProgressUiModel(
                id = budget.id,
                categoryId = budget.categoryId,
                categoryName = budget.categoryName,
                categoryColorHex = budget.categoryColorHex,
                spentMinor = spentMinor,
                limitMinor = budget.limitAmountMinor,
                percentUsed = percentUsed,
                progressFraction = progressFraction,
                statusLevel = statusLevel,
                overByMinor = overByMinor,
                remainingDays = days,
                dailyAllowanceMinor = dailyAllowanceMinor,
                isOverall = budget.categoryId == null
            )
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReportsViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val categoryDao: CategoryDao,
    private val budgetRepository: BudgetRepository,
    private val goalRepository: GoalRepository,
    private val settingsRepository: SettingsRepository,
    private val filterBridge: TransactionsFilterBridge
) : ViewModel() {

    private val _periodSelection = MutableStateFlow(ReportsPeriodSelection())
    private val _uiState = MutableStateFlow(ReportsUiState())
    val uiState: StateFlow<ReportsUiState> = _uiState.asStateFlow()

    init {
        loadData()
    }

    private fun loadData() {
        viewModelScope.launch {
            combine(
                _periodSelection,
                settingsRepository.modeFlow,
                settingsRepository.hideAmountsFlow,
                settingsRepository.comparePreviousPeriodFlow
            ) { selection, mode, hideAmounts, compareEnabled ->
                Triple(selection, mode == "DEMO", Pair(hideAmounts, compareEnabled))
            }.flatMapLatest { (selection, isSample, flags) ->
                val (hideAmounts, compareEnabled) = flags
                val range = DateUtils.getReportPeriodRange(
                    period = selection.period,
                    offset = selection.offset,
                    customStartMillis = selection.customStartMillis,
                    customEndMillis = selection.customEndMillis
                )
                val prevRange = DateUtils.getPreviousEqualPeriod(range)

                val currentFlow = transactionRepository.getTransactionsInRange(
                    range.startEpochMillis,
                    range.endEpochMillis,
                    isSample = isSample
                )
                val prevFlow = transactionRepository.getTransactionsInRange(
                    prevRange.startEpochMillis,
                    prevRange.endEpochMillis,
                    isSample = isSample
                )
                val thisMonthRange = DateUtils.getPeriodRange(DateUtils.PeriodType.THIS_MONTH)
                val thisMonthFlow = transactionRepository.getTransactionsInRange(
                    thisMonthRange.startEpochMillis,
                    thisMonthRange.endEpochMillis,
                    isSample = isSample
                )
                val planningFlow = combine(
                    budgetRepository.getBudgetsFlow(),
                    goalRepository.getGoalsFlow()
                ) { budgets, goals ->
                    budgets to goals
                }

                combine(
                    currentFlow,
                    prevFlow,
                    categoryDao.getAllCategoriesFlow(),
                    planningFlow,
                    thisMonthFlow
                ) { currentTxs, prevTxs, categories, (budgets, goals), thisMonthTxs ->
                    val catMap = categories.associateBy { it.id }

                    val validCurrent = currentTxs.filter { !it.isExcludedFromReports }
                    val expenseTxs = validCurrent.filter {
                        it.type == TransactionType.EXPENSE || it.type == TransactionType.CASH_OUT || it.type == TransactionType.FEE
                    }
                    val incomeTxs = validCurrent.filter {
                        it.type == TransactionType.INCOME || it.type == TransactionType.CASH_IN
                    }

                    val thisMonthExpenseTxs = thisMonthTxs.filter {
                        !it.isExcludedFromReports && (
                            it.type == TransactionType.EXPENSE ||
                                it.type == TransactionType.CASH_OUT ||
                                it.type == TransactionType.FEE
                            )
                    }
                    val remainingDays = DateUtils.getRemainingDaysInMonth()
                    val budgetProgressList = ReportsAnalyticsCalculator.buildBudgetProgressItems(
                        budgets = budgets,
                        thisMonthExpenseTxs = thisMonthExpenseTxs,
                        remainingDays = remainingDays
                    )
                    val goalProgressList = goals.map { goal ->
                        val metrics = GoalAlertEvaluator.calculateProgress(goal)
                        GoalProgressReportUiModel(
                            id = goal.id,
                            name = goal.name,
                            savedAmountMinor = goal.savedAmountMinor,
                            targetAmountMinor = goal.targetAmountMinor,
                            percentUsed = metrics.percentUsed,
                            progressFraction = metrics.progressFraction,
                            daysLeft = metrics.daysLeft,
                            isOverdue = metrics.isOverdue,
                            monthlyNeededMinor = metrics.monthlyNeededMinor,
                            isCompleted = goal.isCompleted
                        )
                    }

                    val totalExpense = expenseTxs.sumOf { it.amountMinor }
                    val totalIncome = incomeTxs.sumOf { it.amountMinor }
                    val netSaved = totalIncome - totalExpense

                    val validPrev = prevTxs.filter { !it.isExcludedFromReports }
                    val prevExpenseTxs = validPrev.filter {
                        it.type == TransactionType.EXPENSE || it.type == TransactionType.CASH_OUT || it.type == TransactionType.FEE
                    }
                    val prevIncomeTxs = validPrev.filter {
                        it.type == TransactionType.INCOME || it.type == TransactionType.CASH_IN
                    }
                    val prevTotalExpense = prevExpenseTxs.sumOf { it.amountMinor }
                    val prevTotalIncome = prevIncomeTxs.sumOf { it.amountMinor }
                    val prevNetSaved = prevTotalIncome - prevTotalExpense
                    val hasPrevData = validPrev.isNotEmpty()

                    val expenseComp = if (compareEnabled) {
                        ReportsAnalyticsCalculator.computeComparison(totalExpense, prevTotalExpense, hasPrevPeriod = prevExpenseTxs.isNotEmpty())
                    } else null

                    val savingsComp = if (compareEnabled) {
                        ReportsAnalyticsCalculator.computeComparison(netSaved, prevNetSaved, hasPrevPeriod = hasPrevData)
                    } else null

                    val slices = ReportsAnalyticsCalculator.buildSlices(
                        expenseTxs = expenseTxs,
                        prevExpenseTxs = if (compareEnabled) prevExpenseTxs else null,
                        categories = catMap,
                        compareEnabled = compareEnabled
                    )

                    val currentTrend = ReportsAnalyticsCalculator.buildTrendPoints(expenseTxs, range, selection.period)
                    val prevTrend = if (compareEnabled && prevExpenseTxs.isNotEmpty()) {
                        ReportsAnalyticsCalculator.buildTrendPoints(prevExpenseTxs, prevRange, selection.period)
                    } else {
                        emptyList()
                    }

                    val peakPoint = currentTrend.maxByOrNull { it.amountMinor }?.takeIf { it.amountMinor > 0L }
                    val peakLabel = peakPoint?.let {
                        "Peak: ${it.label} (${MoneyFormatter.formatSantim(it.amountMinor, masked = hideAmounts)})"
                    }

                    val compareSuffix = when (selection.period) {
                        DateUtils.ReportPeriod.WEEK -> "vs last week"
                        DateUtils.ReportPeriod.MONTH -> "vs last month"
                        DateUtils.ReportPeriod.THREE_MONTHS -> "vs prev 3 months"
                        DateUtils.ReportPeriod.YEAR -> "vs last year"
                        DateUtils.ReportPeriod.CUSTOM -> "vs prev period"
                    }

                    val summaryTitle = when (selection.period) {
                        DateUtils.ReportPeriod.WEEK -> "WEEKLY SUMMARY"
                        DateUtils.ReportPeriod.MONTH -> "MONTHLY SUMMARY"
                        DateUtils.ReportPeriod.THREE_MONTHS -> "3-MONTH SUMMARY"
                        DateUtils.ReportPeriod.YEAR -> "YEARLY SUMMARY"
                        DateUtils.ReportPeriod.CUSTOM -> "CUSTOM SUMMARY"
                    }

                    val insights = ReportsAnalyticsCalculator.buildInsights(
                        expenseTxs = expenseTxs,
                        prevExpenseTxs = prevExpenseTxs,
                        allTxs = validCurrent,
                        slices = slices,
                        categories = catMap,
                        budgets = budgetProgressList,
                        range = range,
                        compareSuffix = compareSuffix,
                        areAmountsHidden = hideAmounts
                    )

                    _uiState.value.copy(
                        isLoading = false,
                        errorMessage = null,
                        selectedPeriod = selection.period,
                        periodOffset = selection.offset,
                        rangeStartMillis = range.startEpochMillis,
                        rangeEndMillis = range.endEpochMillis,
                        dateRangeLabel = DateUtils.formatRangeLabel(range.startEpochMillis, range.endEpochMillis),
                        summaryTitle = summaryTitle,
                        comparePeriodSuffix = compareSuffix,
                        compareWithPrevious = compareEnabled,
                        hasPreviousPeriodData = hasPrevData,
                        totalIncomeMinor = totalIncome,
                        totalExpenseMinor = totalExpense,
                        netSavedMinor = netSaved,
                        expenseComparison = expenseComp,
                        savingsComparison = savingsComp,
                        categorySlices = slices,
                        currentTrendPoints = currentTrend,
                        previousTrendPoints = prevTrend,
                        peakTrendLabel = peakLabel,
                        budgetProgressList = budgetProgressList,
                        goalProgressList = goalProgressList,
                        remainingDaysInMonth = remainingDays,
                        insights = insights,
                        periodTransactions = validCurrent.sortedByDescending { it.occurredAt },
                        top10Expenses = expenseTxs.sortedByDescending { it.amountMinor }.take(10),
                        areAmountsHidden = hideAmounts
                    )
                }
            }.catch { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Unable to load report data"
                    )
                }
            }.collect { newState ->
                _uiState.value = newState
            }
        }
    }

    fun selectPeriod(period: DateUtils.ReportPeriod) {
        if (period == DateUtils.ReportPeriod.CUSTOM) {
            _uiState.update { it.copy(showCustomDatePicker = true) }
        } else {
            _periodSelection.value = ReportsPeriodSelection(period = period, offset = 0)
        }
    }

    fun applyCustomRange(startMillis: Long, endMillis: Long) {
        _uiState.update { it.copy(showCustomDatePicker = false) }
        _periodSelection.value = ReportsPeriodSelection(
            period = DateUtils.ReportPeriod.CUSTOM,
            offset = 0,
            customStartMillis = startMillis,
            customEndMillis = endMillis
        )
    }

    fun dismissCustomDatePicker() {
        _uiState.update { it.copy(showCustomDatePicker = false) }
    }

    fun shiftPeriod(delta: Int) {
        _periodSelection.update { current ->
            current.copy(offset = current.offset + delta)
        }
    }

    fun toggleCompare() {
        val next = !_uiState.value.compareWithPrevious
        viewModelScope.launch {
            settingsRepository.setComparePreviousPeriod(next)
        }
    }

    fun openCategoryTransactions(slice: CategorySlice) {
        val current = _uiState.value
        filterBridge.setFilter(
            CategoryPeriodFilter(
                categoryIds = slice.categoryIds,
                label = "${slice.categoryName} • ${current.dateRangeLabel}",
                startEpochMillis = current.rangeStartMillis,
                endEpochMillis = current.rangeEndMillis
            )
        )
    }

    fun retry() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        loadData()
    }
}
