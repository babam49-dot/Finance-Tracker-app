package com.example.ethfinance.domain.goal

import com.example.ethfinance.domain.model.Goal
import com.example.ethfinance.presentation.goals.GoalEditorViewModel
import com.example.ethfinance.presentation.goals.GoalValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavingsGoalTest {

    private val dayMillis = 86_400_000L
    private val now = 1_765_000_000_000L

    @Test
    fun `validateGoalInput rejects blank name, non-positive target, and past deadline`() {
        val futureDeadline = now + 10 * dayMillis

        val blankName = GoalEditorViewModel.validateGoalInput(
            name = "   ",
            targetInput = "5000",
            deadlineMillis = futureDeadline,
            nowMillis = now
        )
        assertTrue(blankName is GoalValidationResult.Invalid)

        val zeroTarget = GoalEditorViewModel.validateGoalInput(
            name = "Laptop",
            targetInput = "0",
            deadlineMillis = futureDeadline,
            nowMillis = now
        )
        assertTrue(zeroTarget is GoalValidationResult.Invalid)

        val pastDeadline = GoalEditorViewModel.validateGoalInput(
            name = "Laptop",
            targetInput = "5000",
            deadlineMillis = now - 2 * dayMillis,
            requireFutureOrToday = true,
            nowMillis = now
        )
        assertTrue(pastDeadline is GoalValidationResult.Invalid)

        val valid = GoalEditorViewModel.validateGoalInput(
            name = "  Emergency Fund ",
            targetInput = "25000",
            deadlineMillis = futureDeadline,
            nowMillis = now
        )
        assertTrue(valid is GoalValidationResult.Valid)
        val parsed = (valid as GoalValidationResult.Valid).value
        assertEquals("Emergency Fund", parsed.name)
        assertEquals(2_500_000L, parsed.targetMinor)
    }

    @Test
    fun `calculateProgress computes percent, days left, and monthly savings target`() {
        val goal = Goal(
            id = 1L,
            name = "Wedding",
            targetAmountMinor = 1_000_000L, // 10,000 ETB
            savedAmountMinor = 400_000L,   // 4,000 ETB (remaining 6,000 ETB)
            deadlineMillis = now + 60 * dayMillis,
            isCompleted = false
        )

        val metrics = GoalAlertEvaluator.calculateProgress(goal, nowMillis = now)
        assertEquals(40.0, metrics.percentUsed, 0.01)
        assertEquals(60, metrics.daysLeft)
        assertFalse(metrics.isOverdue)
        // 600,000 santim / (60/30 = 2.0 months) = 300,000 santim (3,000 ETB/month)
        assertEquals(300_000L, metrics.monthlyNeededMinor)
    }

    @Test
    fun `evaluate triggers 50 percent, 100 percent, and 7-day deadline alerts cleanly`() {
        val baseGoal = Goal(
            id = 7L,
            name = "Laptop",
            targetAmountMinor = 1_000_000L, // 10,000 ETB
            savedAmountMinor = 500_000L,   // 50%
            deadlineMillis = now + 5 * dayMillis, // within 7 days!
            isCompleted = false
        )

        val initialAlerts = GoalAlertEvaluator.evaluate(
            goal = baseGoal,
            alreadySentKeys = emptySet(),
            nowMillis = now
        )
        val types = initialAlerts.map { it.type }.toSet()
        assertEquals(setOf(GoalAlertType.HALFWAY_50, GoalAlertType.DEADLINE_7_DAYS), types)

        // Already recorded keys should not re-trigger
        val recorded = initialAlerts.flatMap { it.keysToRecord }.toSet()
        val repeatAlerts = GoalAlertEvaluator.evaluate(
            goal = baseGoal.copy(savedAmountMinor = 700_000L),
            alreadySentKeys = recorded,
            nowMillis = now
        )
        assertTrue(repeatAlerts.isEmpty())

        // Reaching 100% triggers COMPLETED_100 once
        val completedAlerts = GoalAlertEvaluator.evaluate(
            goal = baseGoal.copy(savedAmountMinor = 1_000_000L, isCompleted = true),
            alreadySentKeys = recorded,
            nowMillis = now
        )
        assertEquals(1, completedAlerts.size)
        assertEquals(GoalAlertType.COMPLETED_100, completedAlerts.first().type)
    }
}
