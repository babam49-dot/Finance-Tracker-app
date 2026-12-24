package com.example.ethfinance.domain.bill

import com.example.ethfinance.data.local.db.entity.BillFrequency
import com.example.ethfinance.domain.model.BillReminder
import com.example.ethfinance.domain.model.BillStatus
import java.util.Calendar
import java.util.TimeZone

/**
 * Pure date and status helper for recurring and one-time bill reminders.
 */
object BillScheduleCalculator {

    private const val MILLIS_PER_DAY = 86_400_000L

    fun startOfDayMillis(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun daysUntilDue(
        dueDateMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        val dueStart = startOfDayMillis(dueDateMillis, timeZone)
        val todayStart = startOfDayMillis(nowMillis, timeZone)
        return ((dueStart - todayStart) / MILLIS_PER_DAY).toInt()
    }

    fun computeStatus(
        dueDateMillis: Long,
        isPaidOneTime: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): BillStatus {
        if (isPaidOneTime) return BillStatus.PAID
        val days = daysUntilDue(dueDateMillis, nowMillis, timeZone)
        return when {
            days < 0 -> BillStatus.OVERDUE
            days == 0 -> BillStatus.DUE_TODAY
            else -> BillStatus.UPCOMING
        }
    }

    fun computeNextDueDate(
        currentDueDateMillis: Long,
        frequency: BillFrequency,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        if (frequency == BillFrequency.ONE_TIME) return currentDueDateMillis
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = startOfDayMillis(currentDueDateMillis, timeZone)
        }
        val originalDay = cal.get(Calendar.DAY_OF_MONTH)
        when (frequency) {
            BillFrequency.WEEKLY -> cal.add(Calendar.DAY_OF_YEAR, 7)
            BillFrequency.MONTHLY -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.MONTH, 1)
                val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                cal.set(Calendar.DAY_OF_MONTH, originalDay.coerceAtMost(maxDay))
            }
            BillFrequency.QUARTERLY -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.MONTH, 3)
                val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                cal.set(Calendar.DAY_OF_MONTH, originalDay.coerceAtMost(maxDay))
            }
            BillFrequency.YEARLY -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.YEAR, 1)
                val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                cal.set(Calendar.DAY_OF_MONTH, originalDay.coerceAtMost(maxDay))
            }
            BillFrequency.ONE_TIME -> Unit
        }
        return cal.timeInMillis
    }

    fun shouldRemindToday(
        bill: BillReminder,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        if (!bill.isEnabled || bill.isPaidOneTime) return false
        val days = daysUntilDue(bill.nextDueDateMillis, nowMillis, timeZone)
        return days <= bill.remindDaysBefore.coerceAtLeast(0)
    }
}
