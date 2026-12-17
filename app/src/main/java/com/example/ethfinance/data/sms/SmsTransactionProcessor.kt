package com.example.ethfinance.data.sms

import com.example.ethfinance.data.local.db.dao.AccountDao
import com.example.ethfinance.data.local.db.dao.TransactionDao
import com.example.ethfinance.data.local.db.entity.AccountEntity
import com.example.ethfinance.data.local.db.entity.AccountType
import com.example.ethfinance.data.local.db.entity.CategorySource
import com.example.ethfinance.data.local.db.entity.TransactionEntity
import com.example.ethfinance.data.local.db.entity.TransactionType
import com.example.ethfinance.data.sms.parser.ParsedSms
import com.example.ethfinance.data.sms.parser.ParserEngine
import com.example.ethfinance.domain.alerts.ExtraAlertChecker
import com.example.ethfinance.domain.budget.BudgetAlertChecker
import com.example.ethfinance.domain.categorize.Categorizer
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class ProcessedSmsResult(
    val transactionId: Long,
    val amountMinor: Long,
    val displayCounterparty: String,
    val isInternalTransfer: Boolean,
    val hasTelebirrReceipt: Boolean = false
)

@Singleton
class SmsTransactionProcessor @Inject constructor(
    private val parserEngine: ParserEngine,
    private val categorizer: Categorizer,
    private val accountDao: AccountDao,
    private val transactionDao: TransactionDao,
    private val budgetAlertChecker: BudgetAlertChecker,
    private val extraAlertChecker: ExtraAlertChecker
) {

    suspend fun process(
        sender: String,
        body: String,
        timestamp: Long,
        allowRecategorizeExisting: Boolean = false,
        triggerBudgetCheck: Boolean = true
    ): ProcessedSmsResult? {
        val normalizedBody = body.trim().replace("\\s+".toRegex(), " ")
        val minuteTimestamp = timestamp / 60000L
        val hash = sha256("$sender:$normalizedBody:$minuteTimestamp")

        val existing = transactionDao.getTransactionByHash(hash)
        if (existing != null) {
            if (allowRecategorizeExisting) {
                refreshExistingIfNeeded(existing, sender, body, timestamp, triggerBudgetCheck)
            }
            return null
        }

        val parsed = parserEngine.parse(sender, body, timestamp) ?: return null

        val accountType = resolveAccountType(sender, body)
        var account = accountDao.getFirstRealAccountByType(accountType)

        if (account == null) {
            val name = when (accountType) {
                AccountType.BANK_CBE -> "CBE Account ${parsed.accountHint ?: "1********3667"}".trim()
                AccountType.TELEBIRR -> "Telebirr Wallet"
                else -> "${accountType.name.replace("BANK_", "")} Account"
            }
            val mask = when (accountType) {
                AccountType.BANK_CBE -> if (parsed.accountHint?.contains("3667") == true) parsed.accountHint else "1********3667"
                else -> parsed.accountHint ?: "****"
            }
            val newAccountId = accountDao.insertAccount(
                AccountEntity(
                    type = accountType,
                    displayName = name,
                    institutionName = name,
                    maskedNumber = mask,
                    senderIds = listOf(sender),
                    currentBalanceMinor = parsed.balanceAfterMinor,
                    balanceUpdatedAt = timestamp,
                    isSample = false
                )
            )
            account = accountDao.getAccountById(newAccountId)
        } else {
            if (accountType == AccountType.BANK_CBE && parsed.accountHint?.contains("3667") == true) {
                accountDao.updateAccount(
                    account.copy(
                        maskedNumber = parsed.accountHint,
                        displayName = "CBE Account ${parsed.accountHint}"
                    )
                )
            }
            if (parsed.balanceAfterMinor != null) {
                val lastUpdated = account.balanceUpdatedAt ?: 0L
                if (timestamp >= lastUpdated) {
                    accountDao.updateBalance(account.id, parsed.balanceAfterMinor, timestamp)
                }
            } else if (account.currentBalanceMinor != null) {
                val lastUpdated = account.balanceUpdatedAt ?: 0L
                if (timestamp >= lastUpdated) {
                    val newBal = if (parsed.direction == TransactionType.EXPENSE) {
                        account.currentBalanceMinor - parsed.amountMinor
                    } else {
                        account.currentBalanceMinor + parsed.amountMinor
                    }
                    accountDao.updateBalance(account.id, newBal, timestamp)
                }
            }
        }

        val accountId = account?.id ?: 1L
        val transferInfo = detectInternalTransfer(sender, accountType, body, parsed)

        // Update destination account balance if internal transfer and destination timestamp is older
        if (transferInfo.isTransferToBank) {
            val bankAccount = accountDao.getFirstRealAccountByType(AccountType.BANK_CBE)
            if (bankAccount != null && bankAccount.currentBalanceMinor != null && (bankAccount.balanceUpdatedAt ?: 0L) < timestamp) {
                accountDao.updateBalance(bankAccount.id, bankAccount.currentBalanceMinor + parsed.amountMinor, timestamp)
            }
        } else if (transferInfo.isTransferToTelebirr) {
            val telebirrAccount = accountDao.getFirstRealAccountByType(AccountType.TELEBIRR)
            if (telebirrAccount != null && telebirrAccount.currentBalanceMinor != null && (telebirrAccount.balanceUpdatedAt ?: 0L) < timestamp) {
                accountDao.updateBalance(telebirrAccount.id, telebirrAccount.currentBalanceMinor + parsed.amountMinor, timestamp)
            }
        }

        val txType = when {
            transferInfo.isInternalTransfer && parsed.direction == TransactionType.EXPENSE -> TransactionType.TRANSFER_OUT
            transferInfo.isInternalTransfer && parsed.direction == TransactionType.INCOME -> TransactionType.TRANSFER_IN
            else -> parsed.direction
        }

        val txCounterparty = when {
            transferInfo.isTransferToBank -> "Transfer: Telebirr → Bank"
            transferInfo.isTransferToTelebirr -> "Transfer: Bank → Telebirr"
            else -> parsed.counterparty
        }

        val catResult = if (transferInfo.isInternalTransfer) {
            null
        } else {
            categorizer.categorize(
                counterparty = txCounterparty,
                smsBody = body,
                amountMinor = parsed.amountMinor,
                note = parsed.note,
                transactionType = txType
            )
        }

        val transaction = TransactionEntity(
            accountId = accountId,
            type = txType,
            amountMinor = parsed.amountMinor,
            feeMinor = parsed.feeMinor,
            balanceAfterMinor = parsed.balanceAfterMinor,
            counterpartyName = txCounterparty,
            counterpartyRef = parsed.receiptUrl,
            reference = parsed.reference,
            categoryId = if (transferInfo.isInternalTransfer) 21L else catResult?.categoryId,
            categorySource = if (transferInfo.isInternalTransfer) CategorySource.AUTO else (catResult?.source ?: CategorySource.NONE),
            confidence = if (transferInfo.isInternalTransfer) 1.0f else (catResult?.confidence ?: 0f),
            needsReview = if (transferInfo.isInternalTransfer) false else ((catResult?.needsReview ?: true) || parsed.confidence < 0.5f),
            note = parsed.note,
            occurredAt = parsed.occurredAt,
            rawSmsHash = hash,
            rawSmsBody = null,
            sourceSender = sender,
            isSample = false,
            isExcludedFromReports = transferInfo.isInternalTransfer
        )

        val insertedId = transactionDao.insertTransaction(transaction)
        if (triggerBudgetCheck) {
            budgetAlertChecker.recheckAfterTransactionChange(
                affectedCategoryIds = setOfNotNull(transaction.categoryId),
                occurredAt = transaction.occurredAt,
                isSample = transaction.isSample
            )
            extraAlertChecker.checkLargeTransaction(transaction, insertedId)
            extraAlertChecker.checkUnusualSpending(
                affectedCategoryIds = transaction.categoryId?.let(::setOf),
                txOccurredAt = transaction.occurredAt,
                txIsSample = transaction.isSample
            )
        }
        return ProcessedSmsResult(
            transactionId = insertedId,
            amountMinor = parsed.amountMinor,
            displayCounterparty = txCounterparty ?: account?.displayName ?: "Bank",
            isInternalTransfer = transferInfo.isInternalTransfer,
            hasTelebirrReceipt = !transferInfo.isInternalTransfer && (
                !parsed.receiptUrl.isNullOrBlank() ||
                    (accountType == AccountType.TELEBIRR && !parsed.reference.isNullOrBlank())
                )
        )
    }

    private suspend fun refreshExistingIfNeeded(
        existing: TransactionEntity,
        sender: String,
        body: String,
        timestamp: Long,
        triggerBudgetCheck: Boolean = true
    ) {
        val canUpdateCategory = !existing.isExcludedFromReports &&
            existing.categoryId == null &&
            existing.categorySource == CategorySource.NONE
        val needsNoteOrAmountOrReceipt = existing.note.isNullOrBlank() ||
            existing.amountMinor == 0L ||
            existing.counterpartyRef.isNullOrBlank()
        if (!canUpdateCategory && !needsNoteOrAmountOrReceipt) return

        val parsed = parserEngine.parse(sender, body, timestamp) ?: return
        val effectiveNote = existing.note?.takeIf { it.isNotBlank() } ?: parsed.note
        val effectiveAmount = if (existing.amountMinor == 0L && parsed.amountMinor > 0L) parsed.amountMinor else existing.amountMinor
        val effectiveCounterparty = existing.counterpartyName ?: parsed.counterparty
        val effectiveCounterpartyRef = existing.counterpartyRef?.takeIf { it.isNotBlank() } ?: parsed.receiptUrl
        val effectiveReference = existing.reference?.takeIf { it.isNotBlank() } ?: parsed.reference

        val catResult = if (canUpdateCategory) {
            categorizer.categorize(
                counterparty = effectiveCounterparty,
                smsBody = body,
                amountMinor = effectiveAmount,
                note = effectiveNote,
                transactionType = existing.type
            )
        } else null

        val hasChanges = (catResult?.categoryId != null) ||
            (effectiveNote != existing.note) ||
            (effectiveAmount != existing.amountMinor) ||
            (effectiveCounterparty != existing.counterpartyName) ||
            (effectiveCounterpartyRef != existing.counterpartyRef) ||
            (effectiveReference != existing.reference)

        if (hasChanges) {
            val newCategoryId = catResult?.categoryId ?: existing.categoryId
            transactionDao.updateTransaction(
                existing.copy(
                    amountMinor = effectiveAmount,
                    counterpartyName = effectiveCounterparty,
                    counterpartyRef = effectiveCounterpartyRef,
                    reference = effectiveReference,
                    note = effectiveNote,
                    categoryId = newCategoryId,
                    categorySource = catResult?.let { if (it.categoryId != null) it.source else existing.categorySource } ?: existing.categorySource,
                    confidence = catResult?.let { if (it.categoryId != null) it.confidence else existing.confidence } ?: existing.confidence,
                    needsReview = catResult?.let { if (it.categoryId != null) it.needsReview else existing.needsReview } ?: existing.needsReview,
                    updatedAt = System.currentTimeMillis()
                )
            )
            if (triggerBudgetCheck) {
                val affectedCats = setOfNotNull(existing.categoryId, newCategoryId)
                budgetAlertChecker.recheckAfterTransactionChange(
                    affectedCategoryIds = affectedCats,
                    occurredAt = existing.occurredAt,
                    isSample = existing.isSample
                )
                extraAlertChecker.checkUnusualSpending(
                    affectedCategoryIds = affectedCats.takeIf { it.isNotEmpty() },
                    txOccurredAt = existing.occurredAt,
                    txIsSample = existing.isSample
                )
            }
        }
    }

    private fun resolveAccountType(sender: String, body: String): AccountType {
        val s = sender.lowercase()
        val b = body.lowercase()
        return when {
            s.contains("cbe") || s == "808" || s == "809" || b.contains("commercial bank") || b.contains("የኢትዮጵያ ንግድ ባንክ") -> AccountType.BANK_CBE
            s.contains("127") || s.contains("telebirr") || b.contains("telebirr") || b.contains("ቴሌብር") -> AccountType.TELEBIRR
            else -> AccountType.BANK_OTHER
        }
    }

    private data class TransferDetection(
        val isTransferToBank: Boolean,
        val isTransferToTelebirr: Boolean
    ) {
        val isInternalTransfer: Boolean get() = isTransferToBank || isTransferToTelebirr
    }

    private fun detectInternalTransfer(
        sender: String,
        accountType: AccountType,
        body: String,
        parsed: ParsedSms
    ): TransferDetection {
        val fullText = "${parsed.counterparty ?: ""} $body".lowercase()
        val isTelebirrSender = accountType == AccountType.TELEBIRR || sender.contains("127") || sender.contains("telebirr", ignoreCase = true)
        val isCbeSender = accountType == AccountType.BANK_CBE || sender.contains("cbe", ignoreCase = true)

        val isTransferToBank = isTelebirrSender && (
            fullText.contains("bank") || fullText.contains("cbe") || fullText.contains("commercial") ||
                fullText.contains("ንግድ ባንክ") || fullText.contains("ባንክ") || fullText.contains("cbebirr") ||
                fullText.contains("dashen") || fullText.contains("awash") || fullText.contains("boa")
            )

        val isTransferToTelebirr = isCbeSender && (
            fullText.contains("telebirr") || fullText.contains("ቴሌብር") || fullText.contains("127") || fullText.contains("cbebirr")
            )

        return TransferDetection(isTransferToBank = isTransferToBank, isTransferToTelebirr = isTransferToTelebirr)
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
