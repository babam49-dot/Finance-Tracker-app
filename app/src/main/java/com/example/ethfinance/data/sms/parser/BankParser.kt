package com.example.ethfinance.data.sms.parser

import com.example.ethfinance.data.local.db.entity.TransactionType
import java.util.regex.Pattern

data class ParsedSms(
    val direction: TransactionType,
    val amountMinor: Long,
    val feeMinor: Long = 0L,
    val balanceAfterMinor: Long? = null,
    val counterparty: String? = null,
    val reference: String? = null,
    val accountHint: String? = null,
    val occurredAt: Long,
    val confidence: Float,
    val rawType: String,
    val note: String? = null,
    val receiptUrl: String? = null
)

interface BankParser {
    val id: String
    fun canParse(sender: String, body: String): Boolean
    fun parse(sender: String, body: String, receivedAt: Long): ParsedSms?
}

object SmsTextExtractor {
    private val commentLabelPattern = Pattern.compile(
        "(?:Reason|Remark|Remarks|Comment|Comments|Note|Narrative|Description|Memo|Purpose|ምክንያት|ማስታወሻ|መግለጫ)\\s*[:\\-]\\s*([^\\n.;]+)",
        Pattern.CASE_INSENSITIVE
    )

    private val trailingNoisePattern = Pattern.compile(
        "\\s+(?:Your\\s+Current\\s+Balance|Current\\s+Balance|Balance|Transaction\\s+(?:number|id|no)|Txn\\s*Id|Receipt|Ref(?:erence)?|Service\\s+charge|ቀሪ\\s+ሂሳብ|የግብይት\\s+ቁጥር|https?://).*$",
        Pattern.CASE_INSENSITIVE
    )

    fun extractComment(body: String): String? {
        val matcher = commentLabelPattern.matcher(body)
        if (!matcher.find()) return null
        val raw = matcher.group(1)?.trim() ?: return null
        val cleaned = trailingNoisePattern.matcher(raw).replaceAll("").trim().trimEnd(',', '.', '-', ':')
        if (cleaned.isBlank() || cleaned.equals("none", ignoreCase = true) || cleaned.equals("null", ignoreCase = true) || cleaned.equals("n/a", ignoreCase = true)) {
            return null
        }
        return cleaned
    }
}
