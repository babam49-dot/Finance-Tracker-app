package com.example.ethfinance.presentation.reports

import com.example.ethfinance.core.util.DateUtils
import com.example.ethfinance.data.local.db.entity.CategoryEntity
import com.example.ethfinance.data.local.db.entity.TransactionType
import com.example.ethfinance.domain.model.Budget
import com.example.ethfinance.domain.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportsAnalyticsCalculatorTest {

    private val categories = mapOf(
        1L to CategoryEntity(1L, "transport", "Transport", "directions_car", "#3B82F6", false, sortOrder = 1),
        2L to CategoryEntity(2L, "food", "Food & Dining", "restaurant", "#EF4444", false, sortOrder = 2),
        4L to CategoryEntity(4L, "airtime", "Airtime & Data", "phone_android", "#8B5CF6", false, sortOrder = 4),
        7L to CategoryEntity(7L, "health", "Health", "local_hospital", "#EC4899", false, sortOrder = 7)
    )

    private fun tx(id: Long, categoryId: Long?, amountMinor: Long, occurredAt: Long = 1_700_000_000_000L): Transaction {
        return Transaction(
            id = id,
            accountId = 1L,
            type = TransactionType.EXPENSE,
            amountMinor = amountMinor,
            categoryId = categoryId,
            occurredAt = occurredAt
        )
    }

    @Test
    fun buildSlices_groupsUnder3PercentIntoOtherAndSortsDescending() {
        val expenses = listOf(
            tx(1, 2L, 80000L), // 80.0% Food
            tx(2, 1L, 17000L), // 17.0% Transport
            tx(3, 4L, 2000L),  // 2.0% Airtime (<3%)
            tx(4, 7L, 1000L)   // 1.0% Health (<3%)
        )

        val slices = ReportsAnalyticsCalculator.buildSlices(
            expenseTxs = expenses,
            prevExpenseTxs = null,
            categories = categories,
            compareEnabled = false
        )

        assertEquals(3, slices.size)
        assertEquals("Food & Dining", slices[0].categoryName)
        assertEquals(80000L, slices[0].amountMinor)
        assertEquals("Transport", slices[1].categoryName)
        assertEquals("Other", slices[2].categoryName)
        assertEquals(3000L, slices[2].amountMinor)
        assertEquals(setOf(4L, 7L), slices[2].categoryIds)
    }

    @Test
    fun computeComparison_handlesZeroPreviousWithoutDivisionByZero() {
        val noPrev = ReportsAnalyticsCalculator.computeComparison(current = 50000L, previous = 0L, hasPrevPeriod = false)
        assertFalse(noPrev.hasPreviousData)

        val increase = ReportsAnalyticsCalculator.computeComparison(current = 12000L, previous = 10000L, hasPrevPeriod = true)
        assertTrue(increase.hasPreviousData)
        assertTrue(increase.isIncrease)
        assertEquals(20.0, increase.percentChange, 0.01)

        val decrease = ReportsAnalyticsCalculator.computeComparison(current = 8000L, previous = 10000L, hasPrevPeriod = true)
        assertTrue(decrease.hasPreviousData)
        assertFalse(decrease.isIncrease)
        assertEquals(20.0, decrease.percentChange, 0.01)
    }

    @Test
    fun getPreviousEqualPeriod_hasExactSameDuration() {
        val current = DateUtils.getReportPeriodRange(DateUtils.ReportPeriod.MONTH, offset = 0)
        val previous = DateUtils.getPreviousEqualPeriod(current)
        val currentLen = current.endEpochMillis - current.startEpochMillis
        val prevLen = previous.endEpochMillis - previous.startEpochMillis
        assertEquals(currentLen, prevLen)
        assertEquals(current.startEpochMillis - 1L, previous.endEpochMillis)
    }

    @Test
    fun buildTrendPoints_adaptsBucketsAndLabelsPerPeriod() {
        val weekRange = DateUtils.getReportPeriodRange(DateUtils.ReportPeriod.WEEK, offset = 0)
        val weekPoints = ReportsAnalyticsCalculator.buildTrendPoints(
            expenseTxs = listOf(tx(1, 2L, 45000L, weekRange.startEpochMillis + 86_400_000L)),
            range = weekRange,
            period = DateUtils.ReportPeriod.WEEK
        )
        assertEquals(7, weekPoints.size)
        assertEquals(45000L, weekPoints[1].amountMinor)

        val yearRange = DateUtils.getReportPeriodRange(DateUtils.ReportPeriod.YEAR, offset = 0)
        val yearPoints = ReportsAnalyticsCalculator.buildTrendPoints(
            expenseTxs = emptyList(),
            range = yearRange,
            period = DateUtils.ReportPeriod.YEAR
        )
        assertEquals(12, yearPoints.size)
        assertEquals("Jan", yearPoints[0].axisLabel)
        assertEquals("Dec", yearPoints[11].axisLabel)
    }

    @Test
    fun buildBudgetProgressItems_sortsOverallFirstAndComputesThresholdsAndAllowance() {
        val budgets = listOf(
            Budget(id = 2L, categoryId = 2L, categoryName = "Food & Dining", categoryColorHex = "#EF4444", limitAmountMinor = 100_000L), // 1,000 ETB
            Budget(id = 3L, categoryId = 1L, categoryName = "Transport", categoryColorHex = "#3B82F6", limitAmountMinor = 100_000L), // 1,000 ETB
            Budget(id = 1L, categoryId = null, categoryName = "Overall Monthly Budget", categoryColorHex = null, limitAmountMinor = 500_000L) // 5,000 ETB
        )
        val expenses = listOf(
            tx(1, 2L, 125_000L), // Food over by 250 ETB (125%)
            tx(2, 1L, 80_000L),  // Transport at 80% (orange)
            tx(3, 4L, 50_000L)   // Unbudgeted Airtime (included in Overall: total 255,000 / 500,000 = 51%)
        )

        val result = ReportsAnalyticsCalculator.buildBudgetProgressItems(
            budgets = budgets,
            thisMonthExpenseTxs = expenses,
            remainingDays = 10
        )

        assertEquals(3, result.size)
        // Overall budget is forced to index 0
        assertTrue(result[0].isOverall)
        assertEquals(255_000L, result[0].spentMinor)
        assertEquals(BudgetStatusLevel.SAFE, result[0].statusLevel)
        assertEquals(24_500L, result[0].dailyAllowanceMinor) // (500_000 - 255_000) / 10
        assertEquals(0L, result[0].overByMinor)

        // Food budget is exceeded -> red, 0 daily allowance, overBy = 250 ETB
        val food = result.first { it.categoryId == 2L }
        assertEquals(BudgetStatusLevel.EXCEEDED, food.statusLevel)
        assertEquals(25_000L, food.overByMinor)
        assertEquals(0L, food.dailyAllowanceMinor)

        // Transport budget is 80% -> orange, daily allowance = 20 ETB/day
        val transport = result.first { it.categoryId == 1L }
        assertEquals(BudgetStatusLevel.WARNING, transport.statusLevel)
        assertEquals(2_000L, transport.dailyAllowanceMinor)
    }

    @Test
    fun buildInsights_capsAt4AndHidesEmptyData() {
        val monthRange = DateUtils.getReportPeriodRange(DateUtils.ReportPeriod.MONTH, offset = 0)
        val emptyInsights = ReportsAnalyticsCalculator.buildInsights(
            expenseTxs = emptyList(),
            prevExpenseTxs = emptyList(),
            allTxs = emptyList(),
            slices = emptyList(),
            categories = categories,
            budgets = emptyList(),
            range = monthRange,
            compareSuffix = "vs last month",
            areAmountsHidden = false
        )
        assertTrue(emptyInsights.isEmpty())

        val curTxs = listOf(
            tx(1, 2L, 300_000L, monthRange.startEpochMillis + 86_400_000L).copy(feeMinor = 1_500L),
            tx(2, 1L, 100_000L, monthRange.startEpochMillis + 86_400_000L)
        )
        val prevTxs = listOf(
            tx(3, 2L, 150_000L, monthRange.startEpochMillis - 86_400_000L)
        )
        val slices = ReportsAnalyticsCalculator.buildSlices(curTxs, prevTxs, categories, compareEnabled = true)
        val budgets = listOf(
            BudgetProgressUiModel(
                id = 1L,
                categoryId = 2L,
                categoryName = "Food & Dining",
                categoryColorHex = "#EF4444",
                spentMinor = 300_000L,
                limitMinor = 350_000L,
                percentUsed = 85.7,
                progressFraction = 0.857f,
                statusLevel = BudgetStatusLevel.WARNING,
                overByMinor = 0L,
                remainingDays = 10,
                dailyAllowanceMinor = 5_000L,
                isOverall = false
            )
        )

        val generated = ReportsAnalyticsCalculator.buildInsights(
            expenseTxs = curTxs,
            prevExpenseTxs = prevTxs,
            allTxs = curTxs,
            slices = slices,
            categories = categories,
            budgets = budgets,
            range = monthRange,
            compareSuffix = "vs last month",
            areAmountsHidden = false,
            nowMillis = monthRange.startEpochMillis + 9L * 86_400_000L
        )

        assertEquals(4, generated.size)
        assertTrue(generated[0].contains("Food & Dining accounts for 75.0%"))
        assertTrue(generated[1].contains("Highest spending day is"))
        assertTrue(generated[2].contains("Food & Dining spending is up 100.0% vs last month"))
        assertTrue(generated[3].contains("Budget warning: Food & Dining reached 85%"))

        val withFeesAndDaily = ReportsAnalyticsCalculator.buildInsights(
            expenseTxs = curTxs,
            prevExpenseTxs = emptyList(),
            allTxs = curTxs,
            slices = slices,
            categories = categories,
            budgets = emptyList(),
            range = monthRange,
            compareSuffix = "vs last month",
            areAmountsHidden = false,
            nowMillis = monthRange.startEpochMillis + 9L * 86_400_000L
        )
        assertEquals(4, withFeesAndDaily.size)
        assertTrue(withFeesAndDaily[2].contains("Total fees and service charges paid: 15.00 ETB"))
        assertTrue(withFeesAndDaily[3].contains("Average daily spend:"))
    }

    @Test
    fun exportCsv_formatsRequiredColumnsAndEscapesQuotes() {
        val sampleTx = tx(id = 1L, categoryId = 2L, amountMinor = 124_000L).copy(
            accountName = "CBE Account",
            categoryName = "Food & Dining",
            note = "Lunch \"Tomoca\" Coffee"
        )

        val csv = ReportsExportFormatter.buildCsv(listOf(sampleTx))
        val lines = csv.trimEnd().lines()
        assertEquals(2, lines.size)
        assertEquals("date,description,category,account,amount,type", lines[0])
        assertTrue(lines[1].contains("\"Lunch \"\"Tomoca\"\" Coffee\""))
        assertTrue(lines[1].contains("\"Food & Dining\""))
        assertTrue(lines[1].contains("\"CBE Account\""))
        assertTrue(lines[1].contains("\"1,240.00 ETB\""))
        assertTrue(lines[1].contains("\"EXPENSE\""))
    }
}
