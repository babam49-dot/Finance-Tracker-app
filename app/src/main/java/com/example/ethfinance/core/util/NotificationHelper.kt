package com.example.ethfinance.core.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.ethfinance.MainActivity
import com.example.ethfinance.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {

    companion object {
        const val CHANNEL_TRANSACTIONS = "channel_transactions"
        const val CHANNEL_SYNC = "channel_sync"
        const val CHANNEL_BUDGET_ALERTS = "channel_budget_alerts"
        const val CHANNEL_GOAL_ALERTS = "channel_goal_alerts"
        const val CHANNEL_EXTRA_ALERTS = "channel_extra_alerts"
        const val CHANNEL_BILL_REMINDERS = "channel_bill_reminders"
        const val EXTRA_NAVIGATE_TO = "extra_navigate_to"
        const val DEST_REPORTS = "reports"
        const val DEST_GOALS = "manage_goals"
        const val DEST_BILLS = "manage_bills"
        const val DEST_TRANSACTIONS = "transactions"
        private const val NOTIFICATION_SYNC_ID = 1001
        private const val NOTIFICATION_TEST_ID = 1002
        private const val NOTIFICATION_TX_BASE_ID = 2000
    }

    fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val txChannel = NotificationChannel(
                CHANNEL_TRANSACTIONS,
                "Bank & Wallet Transactions",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time alerts when new bank or mobile money transactions are received"
                enableVibration(true)
            }

            val syncChannel = NotificationChannel(
                CHANNEL_SYNC,
                "Auto-Sync & Connection",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications when bank messages are auto-synced with CBE & 127"
            }

            val budgetChannel = NotificationChannel(
                CHANNEL_BUDGET_ALERTS,
                "Budget Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when monthly spending approaches or exceeds a budget limit"
                enableVibration(true)
            }

            val goalChannel = NotificationChannel(
                CHANNEL_GOAL_ALERTS,
                "Savings Goal Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Milestones and deadline reminders for your savings goals"
                enableVibration(true)
            }

            val extraChannel = NotificationChannel(
                CHANNEL_EXTRA_ALERTS,
                "Spending Alerts & Weekly Summary",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Large transaction alerts, unusual spending warnings, and weekly summaries"
                enableVibration(true)
            }

            val billChannel = NotificationChannel(
                CHANNEL_BILL_REMINDERS,
                "Bill Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Reminders for upcoming, due today, and overdue bills"
                enableVibration(true)
            }

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(txChannel)
            manager.createNotificationChannel(syncChannel)
            manager.createNotificationChannel(budgetChannel)
            manager.createNotificationChannel(goalChannel)
            manager.createNotificationChannel(extraChannel)
            manager.createNotificationChannel(billChannel)
        }
    }

    fun notifyNewTransaction(
        title: String,
        message: String,
        txId: Long
    ) {
        if (!hasNotificationPermission()) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            txId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_TRANSACTIONS)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(0xFF0B6B3A.toInt())
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify((NOTIFICATION_TX_BASE_ID + (txId % 1000)).toInt(), notification)
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    fun notifySyncCompleted(importedCount: Int) {
        if (!hasNotificationPermission()) return

        val message = if (importedCount > 0) {
            "Auto-synced: $importedCount new bank message(s) imported from CBE & Telebirr."
        } else {
            "Auto-sync connected: Checked CBE & Telebirr. All balances are up to date."
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SYNC)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(0xFF0B6B3A.toInt())
            .setContentTitle("Ethiopian Finance Tracker")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_SYNC_ID, notification)
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    fun sendTestNotification(): Boolean {
        if (!hasNotificationPermission()) return false

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_TEST_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_TRANSACTIONS)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(0xFF0B6B3A.toInt())
            .setContentTitle("Bank Alert: CBE +1,500.00 ETB")
            .setContentText("Salary deposit • Current Balance: 12,334.84 ETB")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_TEST_ID, notification)
            return true
        } catch (e: SecurityException) {
            e.printStackTrace()
            return false
        }
    }

    fun notifyBudgetAlert(
        notificationId: Int,
        title: String,
        message: String
    ): Boolean = postTargetedAlert(
        channelId = CHANNEL_BUDGET_ALERTS,
        notificationId = notificationId,
        title = title,
        message = message,
        navigateTo = DEST_REPORTS
    )

    fun notifyGoalAlert(
        notificationId: Int,
        title: String,
        message: String
    ): Boolean = postTargetedAlert(
        channelId = CHANNEL_GOAL_ALERTS,
        notificationId = notificationId,
        title = title,
        message = message,
        navigateTo = DEST_GOALS
    )

    fun notifyBillReminder(
        notificationId: Int,
        title: String,
        message: String
    ): Boolean = postTargetedAlert(
        channelId = CHANNEL_BILL_REMINDERS,
        notificationId = notificationId,
        title = title,
        message = message,
        navigateTo = DEST_BILLS
    )

    fun notifyExtraAlert(
        notificationId: Int,
        title: String,
        message: String,
        navigateTo: String = DEST_REPORTS
    ): Boolean = postTargetedAlert(
        channelId = CHANNEL_EXTRA_ALERTS,
        notificationId = notificationId,
        title = title,
        message = message,
        navigateTo = navigateTo
    )

    private fun postTargetedAlert(
        channelId: String,
        notificationId: Int,
        title: String,
        message: String,
        navigateTo: String
    ): Boolean {
        if (!hasNotificationPermission()) return false

        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(EXTRA_NAVIGATE_TO, navigateTo)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(0xFF0B6B3A.toInt())
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (e: SecurityException) {
            e.printStackTrace()
            false
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
