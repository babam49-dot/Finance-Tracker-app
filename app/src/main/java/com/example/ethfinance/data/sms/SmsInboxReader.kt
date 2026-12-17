package com.example.ethfinance.data.sms

import android.content.Context
import android.net.Uri
import com.example.ethfinance.core.util.NotificationHelper
import com.example.ethfinance.data.local.db.dao.AccountDao
import com.example.ethfinance.data.local.db.dao.TransactionDao
import com.example.ethfinance.domain.alerts.ExtraAlertChecker
import com.example.ethfinance.domain.budget.BudgetAlertChecker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SmsInboxReader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val senderRegistry: SenderRegistry,
    private val accountDao: AccountDao,
    private val transactionDao: TransactionDao,
    private val smsTransactionProcessor: SmsTransactionProcessor,
    private val telebirrReceiptSyncScheduler: TelebirrReceiptSyncScheduler,
    private val notificationHelper: NotificationHelper,
    private val budgetAlertChecker: BudgetAlertChecker,
    private val extraAlertChecker: ExtraAlertChecker
) {

    suspend fun importInbox(): Int = withContext(Dispatchers.IO) {
        // Clean up any remaining demo sample accounts so only real accounts exist
        accountDao.deleteSampleAccounts()
        transactionDao.deleteSampleTransactions()

        var importedCount = 0
        val uri = Uri.parse("content://sms/inbox")
        val projection = arrayOf("_id", "address", "body", "date")

        try {
            val cursor = context.contentResolver.query(
                uri,
                projection,
                null,
                null,
                "date DESC"
            )

            cursor?.use {
                val addressIdx = it.getColumnIndex("address")
                val bodyIdx = it.getColumnIndex("body")
                val dateIdx = it.getColumnIndex("date")

                while (it.moveToNext()) {
                    val sender = it.getString(addressIdx) ?: continue
                    val body = it.getString(bodyIdx) ?: continue
                    if (!senderRegistry.isTrackedSender(sender, body)) continue
                    val timestamp = it.getLong(dateIdx)

                    val result = smsTransactionProcessor.process(
                        sender = sender,
                        body = body,
                        timestamp = timestamp,
                        allowRecategorizeExisting = true,
                        triggerBudgetCheck = false
                    )
                    if (result != null) {
                        importedCount++
                    }
                }
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Schedule background Telebirr online receipt comment lookup when internet is available
        telebirrReceiptSyncScheduler.enqueue()

        // Post sync notification
        notificationHelper.notifySyncCompleted(importedCount)

        if (importedCount > 0) {
            budgetAlertChecker.recheckAllCurrentMonthBudgets(isSampleOverride = false)
            extraAlertChecker.checkUnusualSpending(txIsSample = false)
        }

        importedCount
    }
}
