package com.example.ethfinance.domain.bill

import com.example.ethfinance.data.local.db.entity.BillFrequency
import com.example.ethfinance.domain.model.BillReminder
import com.example.ethfinance.domain.model.BillStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class BillScheduleCalculatorTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun dateMillis(year: Int, month: Int, day: Int): Long {
        return Calendar.getInstance(utc).apply {
            set(year, month - 1, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun computeStatus_returnsExpectedStatusForOverdueDueTodayUpcomingAndPaid() {
        val today = dateMillis(2026, 6, 15)
        assertEquals(BillStatus.OVERDUE, BillScheduleCalculator.computeStatus(dateMillis(2026, 6, 14), false, today, utc))
        assertEquals(BillStatus.DUE_TODAY, BillScheduleCalculator.computeStatus(dateMillis(2026, 6, 15), false, today, utc))
        assertEquals(BillStatus.UPCOMING, BillScheduleCalculator.computeStatus(dateMillis(2026, 6, 18), false, today, utc))
        assertEquals(BillStatus.PAID, BillScheduleCalculator.computeStatus(dateMillis(2026, 6, 10), true, today, utc))
    }

    @Test
    fun computeNextDueDate_handlesMonthlyMonthEndClamping() {
        val jan31 = dateMillis(2026, 1, 31)
        val next = BillScheduleCalculator.computeNextDueDate(jan31, BillFrequency.MONTHLY, utc)
        assertEquals(dateMillis(2026, 2, 28), next)
    }

    @Test
    fun computeNextDueDate_handlesWeeklyQuarterlyYearlyAndOneTime() {
        val base = dateMillis(2026, 3, 10)
        assertEquals(dateMillis(2026, 3, 17), BillScheduleCalculator.computeNextDueDate(base, BillFrequency.WEEKLY, utc))
        assertEquals(dateMillis(2026, 6, 10), BillScheduleCalculator.computeNextDueDate(base, BillFrequency.QUARTERLY, utc))
        assertEquals(dateMillis(2027, 3, 10), BillScheduleCalculator.computeNextDueDate(base, BillFrequency.YEARLY, utc))
        assertEquals(base, BillScheduleCalculator.computeNextDueDate(base, BillFrequency.ONE_TIME, utc))
    }

    @Test
    fun shouldRemindToday_respectsEnabledPaidAndLeadDays() {
        val today = dateMillis(2026, 6, 15)
        val bill = BillReminder(
            id = 1,
            name = "Rent",
            amountMinor = 800_000L,
            frequency = BillFrequency.MONTHLY,
            nextDueDateMillis = dateMillis(2026, 6, 17),
            remindDaysBefore = 2,
            isEnabled = true
        )
        assertTrue(BillScheduleCalculator.shouldRemindToday(bill, today, utc))
        assertFalse(BillScheduleCalculator.shouldRemindToday(bill.copy(remindDaysBefore = 1), today, utc))
        assertFalse(BillScheduleCalculator.shouldRemindToday(bill.copy(isEnabled = false), today, utc))
        assertFalse(BillScheduleCalculator.shouldRemindToday(bill.copy(isPaidOneTime = true), today, utc))
    }
}
