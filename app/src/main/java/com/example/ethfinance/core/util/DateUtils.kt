package com.example.ethfinance.core.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DateUtils {

    val ADDIS_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Africa/Addis_Ababa")

    fun formatRelativeTime(epochMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diffMillis = Math.max(0L, nowMillis - epochMillis)
        val minutes = diffMillis / (60 * 1000)
        val hours = minutes / 60
        val days = hours / 24

        return when {
            minutes < 1 -> "Just now"
            minutes < 60 -> "$minutes min ago"
            hours < 24 -> "$hours h ago"
            days == 1L -> "Yesterday"
            days < 7 -> "$days days ago"
            else -> formatDateShort(epochMillis)
        }
    }

    fun formatDateGroup(epochMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val calThen = Calendar.getInstance(ADDIS_TIME_ZONE).apply { timeInMillis = epochMillis }
        val calNow = Calendar.getInstance(ADDIS_TIME_ZONE).apply { timeInMillis = nowMillis }

        val thenYear = calThen.get(Calendar.YEAR)
        val thenDayOfYear = calThen.get(Calendar.DAY_OF_YEAR)

        val nowYear = calNow.get(Calendar.YEAR)
        val nowDayOfYear = calNow.get(Calendar.DAY_OF_YEAR)

        return when {
            thenYear == nowYear && thenDayOfYear == nowDayOfYear -> "Today"
            thenYear == nowYear && thenDayOfYear == nowDayOfYear - 1 -> "Yesterday"
            else -> {
                val sdf = SimpleDateFormat("EEE, dd MMM", Locale.US).apply {
                    timeZone = ADDIS_TIME_ZONE
                }
                sdf.format(Date(epochMillis))
            }
        }
    }

    fun formatDateShort(epochMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy", Locale.US).apply {
            timeZone = ADDIS_TIME_ZONE
        }
        return sdf.format(Date(epochMillis))
    }

    fun formatTime(epochMillis: Long): String {
        val sdf = SimpleDateFormat("HH:mm", Locale.US).apply {
            timeZone = ADDIS_TIME_ZONE
        }
        return sdf.format(Date(epochMillis))
    }

    data class DateRange(val startEpochMillis: Long, val endEpochMillis: Long)

    fun getPeriodRange(period: PeriodType, referenceMillis: Long = System.currentTimeMillis()): DateRange {
        val cal = Calendar.getInstance(ADDIS_TIME_ZONE).apply {
            timeInMillis = referenceMillis
        }

        return when (period) {
            PeriodType.DAYS_7 -> {
                val end = cal.timeInMillis
                cal.add(Calendar.DAY_OF_YEAR, -7)
                DateRange(cal.timeInMillis, end)
            }
            PeriodType.DAYS_30 -> {
                val end = cal.timeInMillis
                cal.add(Calendar.DAY_OF_YEAR, -30)
                DateRange(cal.timeInMillis, end)
            }
            PeriodType.THIS_MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                cal.add(Calendar.MONTH, 1)
                val end = cal.timeInMillis - 1
                DateRange(start, end)
            }
            PeriodType.LAST_MONTH -> {
                cal.add(Calendar.MONTH, -1)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                cal.add(Calendar.MONTH, 1)
                val end = cal.timeInMillis - 1
                DateRange(start, end)
            }
            PeriodType.CUSTOM -> {
                DateRange(0, Long.MAX_VALUE)
            }
        }
    }

    enum class PeriodType {
        DAYS_7, DAYS_30, THIS_MONTH, LAST_MONTH, CUSTOM
    }

    enum class ReportPeriod(val label: String) {
        WEEK("Week"),
        MONTH("Month"),
        THREE_MONTHS("3 Months"),
        YEAR("Year"),
        CUSTOM("Custom")
    }

    fun getReportPeriodRange(
        period: ReportPeriod,
        offset: Int = 0,
        customStartMillis: Long? = null,
        customEndMillis: Long? = null,
        referenceMillis: Long = System.currentTimeMillis()
    ): DateRange {
        val cal = Calendar.getInstance(ADDIS_TIME_ZONE).apply {
            timeInMillis = referenceMillis
        }

        return when (period) {
            ReportPeriod.WEEK -> {
                cal.firstDayOfWeek = Calendar.MONDAY
                cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                setStartOfDay(cal)
                cal.add(Calendar.WEEK_OF_YEAR, offset)
                val start = cal.timeInMillis
                cal.add(Calendar.DAY_OF_YEAR, 6)
                setEndOfDay(cal)
                DateRange(start, cal.timeInMillis)
            }
            ReportPeriod.MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                setStartOfDay(cal)
                cal.add(Calendar.MONTH, offset)
                val start = cal.timeInMillis
                cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                setEndOfDay(cal)
                DateRange(start, cal.timeInMillis)
            }
            ReportPeriod.THREE_MONTHS -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                setStartOfDay(cal)
                cal.add(Calendar.MONTH, (offset * 3) - 2)
                val start = cal.timeInMillis
                cal.add(Calendar.MONTH, 2)
                cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                setEndOfDay(cal)
                DateRange(start, cal.timeInMillis)
            }
            ReportPeriod.YEAR -> {
                cal.set(Calendar.MONTH, Calendar.JANUARY)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                setStartOfDay(cal)
                cal.add(Calendar.YEAR, offset)
                val start = cal.timeInMillis
                cal.set(Calendar.MONTH, Calendar.DECEMBER)
                cal.set(Calendar.DAY_OF_MONTH, 31)
                setEndOfDay(cal)
                DateRange(start, cal.timeInMillis)
            }
            ReportPeriod.CUSTOM -> {
                val baseStart = customStartMillis ?: run {
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    setStartOfDay(cal)
                    cal.timeInMillis
                }
                val baseEnd = customEndMillis ?: run {
                    val endCal = Calendar.getInstance(ADDIS_TIME_ZONE).apply { timeInMillis = referenceMillis }
                    setEndOfDay(endCal)
                    endCal.timeInMillis
                }
                val sCal = Calendar.getInstance(ADDIS_TIME_ZONE).apply { timeInMillis = minOf(baseStart, baseEnd) }
                setStartOfDay(sCal)
                val eCal = Calendar.getInstance(ADDIS_TIME_ZONE).apply { timeInMillis = maxOf(baseStart, baseEnd) }
                setEndOfDay(eCal)
                val span = (eCal.timeInMillis - sCal.timeInMillis + 1L).coerceAtLeast(86_400_000L)
                DateRange(
                    startEpochMillis = sCal.timeInMillis + (offset * span),
                    endEpochMillis = eCal.timeInMillis + (offset * span)
                )
            }
        }
    }

    fun getPreviousEqualPeriod(range: DateRange): DateRange {
        val duration = (range.endEpochMillis - range.startEpochMillis + 1L).coerceAtLeast(86_400_000L)
        val prevEnd = range.startEpochMillis - 1L
        val prevStart = prevEnd - duration + 1L
        return DateRange(prevStart, prevEnd)
    }

    fun formatRangeLabel(startMillis: Long, endMillis: Long): String {
        val startCal = Calendar.getInstance(ADDIS_TIME_ZONE).apply { timeInMillis = startMillis }
        val endCal = Calendar.getInstance(ADDIS_TIME_ZONE).apply { timeInMillis = endMillis }
        val sameYear = startCal.get(Calendar.YEAR) == endCal.get(Calendar.YEAR)
        val startFmt = SimpleDateFormat(if (sameYear) "d MMM" else "d MMM yyyy", Locale.US).apply {
            timeZone = ADDIS_TIME_ZONE
        }
        val endFmt = SimpleDateFormat("d MMM yyyy", Locale.US).apply {
            timeZone = ADDIS_TIME_ZONE
        }
        return "${startFmt.format(Date(startMillis))} - ${endFmt.format(Date(endMillis))}"
    }

    fun getRemainingDaysInMonth(referenceMillis: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance(ADDIS_TIME_ZONE).apply {
            timeInMillis = referenceMillis
        }
        val currentDay = cal.get(Calendar.DAY_OF_MONTH)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return (maxDay - currentDay + 1).coerceAtLeast(1)
    }

    private fun setStartOfDay(cal: Calendar) {
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
    }

    private fun setEndOfDay(cal: Calendar) {
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
    }
}
