package com.example.ethfinance.data.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.example.ethfinance.core.common.DispatcherProvider
import com.example.ethfinance.core.util.MoneyFormatter
import com.example.ethfinance.core.util.NotificationHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SmsReceiver : BroadcastReceiver() {

    @Inject
    lateinit var senderRegistry: SenderRegistry

    @Inject
    lateinit var smsTransactionProcessor: SmsTransactionProcessor

    @Inject
    lateinit var telebirrReceiptSyncScheduler: TelebirrReceiptSyncScheduler

    @Inject
    lateinit var notificationHelper: NotificationHelper

    @Inject
    lateinit var dispatcherProvider: DispatcherProvider

    private val scope = CoroutineScope(SupervisorJob())

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val sender = messages[0].displayOriginatingAddress ?: return
        val fullBody = messages.joinToString("") { it.displayMessageBody ?: "" }
        if (!senderRegistry.isTrackedSender(sender, fullBody)) return
        val timestamp = messages[0].timestampMillis

        val pendingResult = goAsync()

        scope.launch(dispatcherProvider.io) {
            try {
                val result = smsTransactionProcessor.process(
                    sender = sender,
                    body = fullBody,
                    timestamp = timestamp,
                    allowRecategorizeExisting = false
                )
                if (result != null) {
                    if (result.hasTelebirrReceipt) {
                        telebirrReceiptSyncScheduler.enqueue()
                    }
                    val amountFormatted = MoneyFormatter.formatSantim(result.amountMinor)
                    val notifTitle = if (result.isInternalTransfer) {
                        "Transfer: $amountFormatted"
                    } else {
                        "New Transaction: $amountFormatted"
                    }
                    notificationHelper.notifyNewTransaction(
                        title = notifTitle,
                        message = "${result.displayCounterparty} • ${sender.uppercase()}",
                        txId = result.transactionId
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
