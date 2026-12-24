package com.example.ethfinance.domain.bill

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
import com.example.ethfinance.data.local.prefs.SettingsDataStore
import com.example.ethfinance.domain.model.BillReminder
import com.example.ethfinance.domain.repository.BillReminderRepository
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
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class BillAlertCandidate(
    val notificationId: Int,
    val title: String,
    val message: String,
    val storageKey: String
)

object BillReminderAlertEvaluator {

    private const val NOTIFICATION_BILL_BASE_ID = 7000

    fun dateKeyFor(epochMillis: Long, timeZone: TimeZone = DateUtils.ADDIS_TIME_ZONE): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            this.timeZone = timeZone
        }
        return sdf.format(Date(epochMillis))
    }

    fun evaluateDueBills(
        bills: List<BillReminder>,
        alreadySentKeys: Set<String>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = DateUtils.ADDIS_TIME_ZONE
    ): List<BillAlertCandidate> {
        val todayKey = dateKeyFor(nowMillis, timeZone)
        val activeSent = alreadySentKeys.filter { it.startsWith("$todayKey:") }.toSet()
        val candidates = mutableListOf<BillAlertCandidate>()

        for (bill in bills) {
            if (!BillScheduleCalculator.shouldRemindToday(bill, nowMillis, timeZone)) continue

            val storageKey = "$todayKey:${bill.id}"
            if (storageKey in activeSent) continue

            val days = BillScheduleCalculator.daysUntilDue(bill.nextDueDateMillis, nowMillis, timeZone)
            val amountPart = bill.amountMinor?.let { " (${MoneyFormatter.formatSantim(it)})" }.orEmpty()

            val (title, message) = when {
                days < 0 -> {
                    val overdueDays = -days
                    "Overdue Bill: ${bill.name}" to
                        "${bill.name}$amountPart was due $overdueDays day${if (overdueDays == 1) "" else "s"} ago. Tap to mark paid."
                }
                days == 0 -> {
                    "Bill Due Today: ${bill.name}" to
                        "${bill.name}$amountPart is due today. Tap to view or mark paid."
                }
                else -> {
                    "Upcoming Bill: ${bill.name}" to
                        "${bill.name}$amountPart is due in $days day${if (days == 1) "" else "s"}."
                }
            }

            candidates.add(
                BillAlertCandidate(
                    notificationId = NOTIFICATION_BILL_BASE_ID + (bill.id % 500).toInt(),
                    title = title,
                    message = message,
                    storageKey = storageKey
                )
            )
        }

        return candidates
    }

    /**
     * Returns delay in milliseconds from [nowMillis] until the next 09:00 AM in [timeZone].
     */
    fun computeDelayUntilNextMorningMillis(
        nowMillis: Long,
        timeZone: TimeZone = DateUtils.ADDIS_TIME_ZONE
    ): Long {
        val next = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return (next.timeInMillis - nowMillis).coerceAtLeast(60_000L)
    }
}

@Singleton
class BillReminderChecker @Inject constructor(
    private val billReminderRepository: BillReminderRepository,
    private val settingsDataStore: SettingsDataStore,
    private val notificationHelper: NotificationHelper
) {
    private val checkMutex = Mutex()

    suspend fun checkAndNotifyDueBills(nowMillis: Long = System.currentTimeMillis()) {
        checkMutex.withLock {
            val activeBills = billReminderRepository.getActiveBills()
            if (activeBills.isEmpty()) return

            val alreadySent = settingsDataStore.sentBillAlertsFlow.first()
            val candidates = BillReminderAlertEvaluator.evaluateDueBills(
                bills = activeBills,
                alreadySentKeys = alreadySent,
                nowMillis = nowMillis
            )
            if (candidates.isEmpty()) return

            val postedKeys = mutableSetOf<String>()
            for (candidate in candidates) {
                val posted = notificationHelper.notifyBillReminder(
                    notificationId = candidate.notificationId,
                    title = candidate.title,
                    message = candidate.message
                )
                if (posted) {
                    postedKeys.add(candidate.storageKey)
                }
            }
            if (postedKeys.isNotEmpty()) {
                val dateKey = BillReminderAlertEvaluator.dateKeyFor(nowMillis)
                settingsDataStore.recordSentBillAlerts(dateKey, postedKeys)
            }
        }
    }
}

@Singleton
class BillReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val UNIQUE_WORK_NAME = "daily_bill_reminder_check"
    }

    fun scheduleDailyCheck() {
        val initialDelayMillis = BillReminderAlertEvaluator.computeDelayUntilNextMorningMillis(
            System.currentTimeMillis()
        )
        val request = PeriodicWorkRequestBuilder<BillReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMillis, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}

@HiltWorker
class BillReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val billReminderChecker: BillReminderChecker
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        billReminderChecker.checkAndNotifyDueBills()
        return Result.success()
    }
}
