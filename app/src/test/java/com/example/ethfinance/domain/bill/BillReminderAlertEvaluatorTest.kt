package com.example.ethfinance.domain.bill

import com.example.ethfinance.data.local.db.entity.BillFrequency
import com.example.ethfinance.domain.model.BillReminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class BillReminderAlertEvaluatorTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun millis(year: Int, month: Int, day: Int, hour: Int = 9): Long {
        return Calendar.getInstance(utc).apply {
            set(year, month - 1, day, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun evaluateDueBills_generatesUpcomingDueTodayAndOverdueMessages() {
        val today = millis(2026, 6, 15, hour = 9)
        val bills = listOf(
            BillReminder(
                id = 1,
                name = "Rent",
                amountMinor = 800_000L,
                frequency = BillFrequency.MONTHLY,
                nextDueDateMillis = millis(2026, 6, 14, hour = 0),
                remindDaysBefore = 1
            ),
            BillReminder(
                id = 2,
                name = "Wi-Fi",
                amountMinor = 100_000L,
                frequency = BillFrequency.MONTHLY,
                nextDueDateMillis = millis(2026, 6, 15, hour = 0),
                remindDaysBefore = 0
            ),
            BillReminder(
                id = 3,
                name = "Water",
                amountMinor = null,
                frequency = BillFrequency.MONTHLY,
                nextDueDateMillis = millis(2026, 6, 17, hour = 0),
                remindDaysBefore = 3
            ),
            BillReminder(
                id = 4,
                name = "Insurance",
                amountMinor = 500_000L,
                frequency = BillFrequency.YEARLY,
                nextDueDateMillis = millis(2026, 7, 1, hour = 0),
                remindDaysBefore = 3
            )
        )

        val candidates = BillReminderAlertEvaluator.evaluateDueBills(
            bills = bills,
            alreadySentKeys = emptySet(),
            nowMillis = today,
            timeZone = utc
        )

        assertEquals(3, candidates.size)
        assertTrue(candidates[0].title.contains("Overdue Bill"))
        assertTrue(candidates[1].title.contains("Bill Due Today"))
        assertTrue(candidates[2].title.contains("Upcoming Bill"))
    }

    @Test
    fun evaluateDueBills_skipsAlreadySentBillsForSameDay() {
        val today = millis(2026, 6, 15, hour = 9)
        val bill = BillReminder(
            id = 10,
            name = "Electricity",
            amountMinor = 50_000L,
            frequency = BillFrequency.MONTHLY,
            nextDueDateMillis = millis(2026, 6, 15, hour = 0),
            remindDaysBefore = 1
        )
        val dateKey = BillReminderAlertEvaluator.dateKeyFor(today, utc)

        val candidates = BillReminderAlertEvaluator.evaluateDueBills(
            bills = listOf(bill),
            alreadySentKeys = setOf("$dateKey:10"),
            nowMillis = today,
            timeZone = utc
        )

        assertTrue(candidates.isEmpty())
    }

    @Test
    fun computeDelayUntilNextMorningMillis_schedulesNextDayAfter9Am() {
        val at10Am = millis(2026, 6, 15, hour = 10)
        val delay = BillReminderAlertEvaluator.computeDelayUntilNextMorningMillis(at10Am, utc)
        val expected23Hours = 23L * 60L * 60L * 1000L
        assertEquals(expected23Hours, delay)
    }
}
