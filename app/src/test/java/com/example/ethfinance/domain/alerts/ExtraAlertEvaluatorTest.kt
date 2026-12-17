package com.example.ethfinance.domain.alerts

import com.example.ethfinance.core.util.DateUtils
import com.example.ethfinance.data.local.db.entity.TransactionEntity
import com.example.ethfinance.data.local.db.entity.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ExtraAlertEvaluatorTest {

    private val categories = mapOf(
        1L to "Transport",
        2L to "Food & Dining"
    )

    private fun tx(
        id: Long,
        amountMinor: Long,
        categoryId: Long? = 2L,
        type: TransactionType = TransactionType.EXPENSE,
        excluded: Boolean = false
    ): TransactionEntity {
        return TransactionEntity(
            id = id,
            accountId = 1L,
            type = type,
            amountMinor = amountMinor,
            categoryId = categoryId,
            counterpartyName = "Cafe Addis",
            occurredAt = 1_765_000_000_000L,
            isExcludedFromReports = excluded,
            isSample = false
        )
    }

    @Test
    fun `evaluateLargeExpense notifies at or above threshold and ignores income or transfers`() {
        val threshold = 200_000L // 2,000.00 ETB

        val below = ExtraAlertEvaluator.evaluateLargeExpense(tx(1L, 199_900L), 1L, threshold)
        assertNull(below)

        val atThreshold = ExtraAlertEvaluator.evaluateLargeExpense(tx(2L, 200_000L), 2L, threshold)
        assertNotNull(atThreshold)
        assertTrue(atThreshold!!.message.contains("2,000.00 ETB"))

        val incomeIgnored = ExtraAlertEvaluator.evaluateLargeExpense(
            tx(3L, 500_000L, type = TransactionType.INCOME),
            3L,
            threshold
        )
        assertNull(incomeIgnored)

        val excludedTransferIgnored = ExtraAlertEvaluator.evaluateLargeExpense(
            tx(4L, 500_000L, excluded = true),
            4L,
            threshold
        )
        assertNull(excludedTransferIgnored)
    }

    @Test
    fun `buildWeeklySummary formats total spent and percentage change vs last week`() {
        val thisWeek = listOf(tx(1L, 150_000L)) // 1,500.00 ETB
        val lastWeek = listOf(tx(2L, 100_000L)) // 1,000.00 ETB (+50.0%)

        val summaryUp = ExtraAlertEvaluator.buildWeeklySummary(thisWeek, lastWeek)
        assertTrue(summaryUp.message.contains("1,500.00 ETB"))
        assertTrue(summaryUp.message.contains("▲ 50.0% vs last week"))

        val summaryNoPrev = ExtraAlertEvaluator.buildWeeklySummary(thisWeek, emptyList())
        assertTrue(summaryNoPrev.message.contains("1,500.00 ETB"))
        assertTrue(summaryNoPrev.message.contains("no prior week"))
    }

    @Test
    fun `evaluateUnusualSpending alerts once per category per month above 1_5x 3-month average`() {
        // Previous 3 months: 300_000 / 3 = 100_000 (1,000 ETB avg per month) for Food (2L)
        // Transport (1L): 600_000 / 3 = 200_000 (2,000 ETB avg per month)
        val prev3Months = listOf(
            tx(1L, 100_000L, categoryId = 2L),
            tx(2L, 100_000L, categoryId = 2L),
            tx(3L, 100_000L, categoryId = 2L),
            tx(4L, 600_000L, categoryId = 1L)
        )

        // Food = 160_000 (> 1.5x of 100_000 = 150_000) -> alert!
        // Transport = 300_000 (exactly 1.5x of 200_000, not strictly exceeding 1.5x) -> no alert
        val thisMonth = listOf(
            tx(10L, 160_000L, categoryId = 2L),
            tx(11L, 300_000L, categoryId = 1L)
        )

        val firstPass = ExtraAlertEvaluator.evaluateUnusualSpending(
            thisMonthExpenses = thisMonth,
            prev3MonthsExpenses = prev3Months,
            categoryNamesById = categories,
            alreadySentKeys = emptySet(),
            monthKey = "2026-12"
        )
        assertEquals(1, firstPass.size)
        assertEquals("2026-12:2", firstPass.first().storageKey)
        assertTrue(firstPass.first().title.contains("Food & Dining"))

        // Second check in same month does not repeat
        val secondPass = ExtraAlertEvaluator.evaluateUnusualSpending(
            thisMonthExpenses = thisMonth,
            prev3MonthsExpenses = prev3Months,
            categoryNamesById = categories,
            alreadySentKeys = setOf("2026-12:2"),
            monthKey = "2026-12"
        )
        assertTrue(secondPass.isEmpty())

        // New month resets deduplication
        val nextMonthPass = ExtraAlertEvaluator.evaluateUnusualSpending(
            thisMonthExpenses = thisMonth,
            prev3MonthsExpenses = prev3Months,
            categoryNamesById = categories,
            alreadySentKeys = setOf("2026-12:2"),
            monthKey = "2027-01"
        )
        assertEquals(1, nextMonthPass.size)
        assertEquals("2027-01:2", nextMonthPass.first().storageKey)
    }

    @Test
    fun `computeDelayUntilNextSundayEveningMillis schedules upcoming Sunday 19_00 Addis time`() {
        val sundayMorning = Calendar.getInstance(DateUtils.ADDIS_TIME_ZONE).apply {
            set(2026, Calendar.DECEMBER, 20, 10, 0, 0) // Sunday 10:00 AM
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val delayFromMorning = ExtraAlertEvaluator.computeDelayUntilNextSundayEveningMillis(sundayMorning)
        assertEquals(9L * 60L * 60L * 1000L, delayFromMorning) // 9 hours until 19:00

        val sundayNight = Calendar.getInstance(DateUtils.ADDIS_TIME_ZONE).apply {
            set(2026, Calendar.DECEMBER, 20, 20, 0, 0) // Sunday 8:00 PM
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val delayFromNight = ExtraAlertEvaluator.computeDelayUntilNextSundayEveningMillis(sundayNight)
        // Next Sunday 19:00 = 7 days - 1 hour = 167 hours
        assertEquals(167L * 60L * 60L * 1000L, delayFromNight)
    }
}
