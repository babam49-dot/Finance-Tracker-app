package com.example.ethfinance.data.sms

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.ethfinance.data.local.db.dao.TransactionDao
import com.example.ethfinance.data.local.db.entity.CategorySource
import com.example.ethfinance.data.local.prefs.SettingsDataStore
import com.example.ethfinance.data.remote.ReceiptFetchResult
import com.example.ethfinance.data.remote.TelebirrReceiptClient
import com.example.ethfinance.domain.categorize.Categorizer
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TelebirrReceiptSyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val UNIQUE_WORK_NAME = "telebirr_receipt_comment_sync"
    }

    fun enqueue() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<TelebirrReceiptSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}

@HiltWorker
class TelebirrReceiptSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val transactionDao: TransactionDao,
    private val settingsDataStore: SettingsDataStore,
    private val receiptClient: TelebirrReceiptClient,
    private val categorizer: Categorizer
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val enabled = settingsDataStore.telebirrOnlineCommentsFlow.first()
        if (!enabled) return Result.success()

        val checkedReceipts = settingsDataStore.checkedReceiptsFlow.first()
        val pendingTxs = transactionDao.getPendingTelebirrReceiptTransactions()
            .filter { tx ->
                val key = receiptCacheKey(tx.id, tx.rawSmsHash, tx.reference)
                !checkedReceipts.contains(key) && (tx.note.isNullOrBlank() || tx.categoryId == null)
            }
            .take(40)

        if (pendingTxs.isEmpty()) return Result.success()

        var encounteredNetworkError = false

        for (tx in pendingTxs) {
            val target = tx.counterpartyRef?.takeIf { it.contains("transactioninfo.ethiotelecom.et", ignoreCase = true) }
                ?: tx.reference?.takeIf { it.isNotBlank() }
                ?: continue

            val key = receiptCacheKey(tx.id, tx.rawSmsHash, tx.reference)

            when (val result = receiptClient.fetchReceipt(target)) {
                is ReceiptFetchResult.Success -> {
                    settingsDataStore.markReceiptChecked(key)
                    val receipt = result.data
                    val comment = receipt.effectiveComment
                    val updatedNote = tx.note?.takeIf { it.isNotBlank() } ?: comment
                    val updatedCounterparty = tx.counterpartyName?.takeIf { it.isNotBlank() } ?: receipt.creditedPartyName

                    val canCategorize = tx.categoryId == null || tx.categorySource != CategorySource.USER
                    val catResult = if (canCategorize && !updatedNote.isNullOrBlank()) {
                        categorizer.categorize(
                            counterparty = updatedCounterparty,
                            smsBody = updatedNote,
                            amountMinor = tx.amountMinor,
                            note = updatedNote,
                            transactionType = tx.type
                        )
                    } else null

                    val newCategoryId = if (catResult?.categoryId != null) catResult.categoryId else tx.categoryId
                    val newCategorySource = if (catResult?.categoryId != null) catResult.source else tx.categorySource
                    val newConfidence = if (catResult?.categoryId != null) catResult.confidence else tx.confidence
                    val newNeedsReview = if (catResult?.categoryId != null) catResult.needsReview else tx.needsReview

                    val receiptUrl = if (target.startsWith("http", ignoreCase = true)) {
                        target
                    } else {
                        "https://transactioninfo.ethiotelecom.et/receipt/$target"
                    }

                    if (updatedNote != tx.note ||
                        updatedCounterparty != tx.counterpartyName ||
                        newCategoryId != tx.categoryId ||
                        tx.counterpartyRef == null
                    ) {
                        transactionDao.updateTransaction(
                            tx.copy(
                                counterpartyName = updatedCounterparty,
                                counterpartyRef = tx.counterpartyRef ?: receiptUrl,
                                note = updatedNote,
                                categoryId = newCategoryId,
                                categorySource = newCategorySource,
                                confidence = newConfidence,
                                needsReview = newNeedsReview,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                }
                ReceiptFetchResult.NotAvailable -> {
                    settingsDataStore.markReceiptChecked(key)
                }
                ReceiptFetchResult.NetworkError -> {
                    encounteredNetworkError = true
                }
            }
        }

        return if (encounteredNetworkError) Result.retry() else Result.success()
    }

    private fun receiptCacheKey(id: Long, hash: String?, reference: String?): String {
        return hash ?: reference ?: "tx_$id"
    }
}
