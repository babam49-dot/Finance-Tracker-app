package com.example.ethfinance.domain.budget

import com.example.ethfinance.data.local.db.entity.BudgetEntity
import com.example.ethfinance.data.local.db.entity.TransactionEntity
import com.example.ethfinance.data.local.db.entity.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetAlertEvaluatorTest {

    private val categories = mapOf(
        1L to "Transport",
        2L to "Food & Dining"
    )

    private fun expenseTx(id: Long, categoryId: Long?, amountMinor: Long): TransactionEntity {
        return TransactionEntity(
            id = id,
            accountId = 1L,
            type = TransactionType.EXPENSE,
            amountMinor = amountMinor,
            categoryId = categoryId,
            occurredAt = 1_765_000_000_000L,
            isSample = false
        )
    }

    @Test
    fun `evaluate triggers threshold alert once per budget per month and resets on new month`() {
        val foodBudget = BudgetEntity(
            id = 5L,
            categoryId = 2L,
            limitMinor = 500_000L, // 5,000.00 ETB
            alertThresholdPercent = 80
        )

        val expensesAt80Pct = listOf(expenseTx(1L, 2L, 400_000L)) // 4,000.00 ETB (80%)
        val firstPass = BudgetAlertEvaluator.evaluate(
            budgets = listOf(foodBudget),
            categoryNamesById = categories,
            thisMonthExpenses = expensesAt80Pct,
            alreadySentKeys = emptySet(),
            monthKey = "2026-12",
            affectedCategoryIds = setOf(2L)
        )

        assertEquals(1, firstPass.size)
        val alert = firstPass.first()
        assertEquals(BudgetAlertStage.THRESHOLD, alert.stage)
        assertTrue(alert.message.contains("80%"))
        assertTrue(alert.message.contains("Food & Dining budget"))
        assertTrue(alert.message.contains("4,000.00 / 5,000.00 ETB"))

        // Second check in the same month must NOT duplicate
        val secondPass = BudgetAlertEvaluator.evaluate(
            budgets = listOf(foodBudget),
            categoryNamesById = categories,
            thisMonthExpenses = listOf(expenseTx(1L, 2L, 400_000L), expenseTx(2L, 2L, 25_000L)), // 85%
            alreadySentKeys = alert.sentKeysToRecord,
            monthKey = "2026-12",
            affectedCategoryIds = setOf(2L)
        )
        assertTrue(secondPass.isEmpty())

        // Crossing 100% triggers a separate exceeded alert in the same month
        val exceededPass = BudgetAlertEvaluator.evaluate(
            budgets = listOf(foodBudget),
            categoryNamesById = categories,
            thisMonthExpenses = listOf(expenseTx(1L, 2L, 525_000L)), // 5,250.00 ETB
            alreadySentKeys = alert.sentKeysToRecord,
            monthKey = "2026-12",
            affectedCategoryIds = setOf(2L)
        )
        assertEquals(1, exceededPass.size)
        assertEquals(BudgetAlertStage.EXCEEDED, exceededPass.first().stage)
        assertEquals("Food & Dining budget exceeded by 250.00 ETB", exceededPass.first().message)

        // New calendar month ignores previous month keys and alerts cleanly again
        val newMonthPass = BudgetAlertEvaluator.evaluate(
            budgets = listOf(foodBudget),
            categoryNamesById = categories,
            thisMonthExpenses = expensesAt80Pct,
            alreadySentKeys = alert.sentKeysToRecord + exceededPass.first().sentKeysToRecord,
            monthKey = "2027-01",
            affectedCategoryIds = setOf(2L)
        )
        assertEquals(1, newMonthPass.size)
        assertEquals(BudgetAlertStage.THRESHOLD, newMonthPass.first().stage)
    }

    @Test
    fun `evaluate checks affected category and overall budget only`() {
        val overallBudget = BudgetEntity(
            id = 1L,
            categoryId = null,
            limitMinor = 1_000_000L, // 10,000 ETB
            alertThresholdPercent = 80
        )
        val foodBudget = BudgetEntity(
            id = 2L,
            categoryId = 2L,
            limitMinor = 100_000L, // 1,000 ETB
            alertThresholdPercent = 80
        )
        val transportBudget = BudgetEntity(
            id = 3L,
            categoryId = 1L,
            limitMinor = 200_000L, // 2,000 ETB
            alertThresholdPercent = 80
        )

        val expenses = listOf(
            expenseTx(1L, 2L, 90_000L), // Food 90%
            expenseTx(2L, 1L, 800_000L) // Transport 400% (Overall 89%)
        )

        // When only Transport (1L) changes, Food (2L) should NOT be triggered by scoped recheck, Overall SHOULD!
        val results = BudgetAlertEvaluator.evaluate(
            budgets = listOf(overallBudget, foodBudget, transportBudget),
            categoryNamesById = categories,
            thisMonthExpenses = expenses,
            alreadySentKeys = emptySet(),
            monthKey = "2026-12",
            affectedCategoryIds = setOf(1L)
        )

        val alertedIds = results.map { it.budgetId }.toSet()
        assertEquals(setOf(1L, 3L), alertedIds)
        val overallAlert = results.first { it.budgetId == 1L }
        assertTrue(overallAlert.message.contains("Overall monthly budget"))
        val transportAlert = results.first { it.budgetId == 3L }
        assertEquals(BudgetAlertStage.EXCEEDED, transportAlert.stage)
    }
}
