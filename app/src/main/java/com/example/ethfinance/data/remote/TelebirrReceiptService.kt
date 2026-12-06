package com.example.ethfinance.data.remote

import java.net.HttpURLConnection
import java.net.URL
import java.util.regex.Pattern
import javax.inject.Inject
import javax.inject.Singleton

data class TelebirrReceiptData(
    val customerNote: String? = null,
    val paymentReason: String? = null,
    val creditedPartyName: String? = null
) {
    val effectiveComment: String?
        get() {
            val noteClean = cleanField(customerNote)
            val reasonClean = cleanField(paymentReason)?.takeUnless { isGenericReason(it) }
            return when {
                noteClean != null && reasonClean != null && !noteClean.equals(reasonClean, ignoreCase = true) ->
                    "$noteClean ($reasonClean)"
                noteClean != null -> noteClean
                reasonClean != null -> reasonClean
                else -> null
            }
        }

    private fun cleanField(value: String?): String? {
        val v = value?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val lower = v.lowercase()
        if (lower in setOf("-", "--", "n/a", "na", "null", "none", "completed")) return null
        return v
    }

    private fun isGenericReason(reason: String): Boolean {
        val lower = reason.trim().lowercase()
        return lower in setOf(
            "transfer", "customer transfer", "send money", "p2p transfer",
            "payment", "deposit", "cash in", "cash out"
        )
    }
}

object TelebirrReceiptParser {

    private val scriptOrStylePattern = Pattern.compile("<(script|style)[^>]*>.*?</\\1>", Pattern.CASE_INSENSITIVE or Pattern.DOTALL)
    private val cellEndPattern = Pattern.compile("</(?:td|th)\\s*>", Pattern.CASE_INSENSITIVE)
    private val rowOrBreakPattern = Pattern.compile("</?(?:tr|br|div|p|li)[^>]*>", Pattern.CASE_INSENSITIVE)
    private val htmlTagPattern = Pattern.compile("<[^>]+>")

    private val customerNotePattern = Pattern.compile(
        "(?:Customer\\s+Note|የደንበኛ\\s+መልዕክት|Customer\\s+Remark|Remark|Comment)\\s*(?:[/\\|:]\\s*(?:Customer\\s+Note|የደንበኛ\\s+መልዕክት|Remark|Note))?\\s*[\\|:]\\s*([^\\n\\|]+)",
        Pattern.CASE_INSENSITIVE
    )
    private val paymentReasonPattern = Pattern.compile(
        "(?:Payment\\s+Reason|የክፍያ\\s+ምክንያት)\\s*(?:[/\\|:]\\s*(?:Payment\\s+Reason|የክፍያ\\s+ምክንያት))?\\s*[\\|:]\\s*([^\\n\\|]+)",
        Pattern.CASE_INSENSITIVE
    )
    private val creditedPartyPattern = Pattern.compile(
        "(?:Credited\\s+Party\\s+name|የገንዘብ\\s+ተቀባይ\\s+ስም)\\.?\\s*(?:[/\\|:]\\s*(?:Credited\\s+Party\\s+name|የገንዘብ\\s+ተቀባይ\\s+ስም)\\.?)?\\s*[\\|:]\\s*([^\\n\\|]+)",
        Pattern.CASE_INSENSITIVE
    )

    fun parseHtml(html: String): TelebirrReceiptData? {
        if (html.isBlank()) return null

        var text = scriptOrStylePattern.matcher(html).replaceAll(" ")
        text = cellEndPattern.matcher(text).replaceAll(" | ")
        text = rowOrBreakPattern.matcher(text).replaceAll("\n")
        text = htmlTagPattern.matcher(text).replaceAll("")
        text = decodeHtmlEntities(text)

        val lines = text.lines()
            .map { line -> line.replace(Regex("[ \\t]+"), " ").replace(Regex("\\s*\\|\\s*"), " | ").trim().trim('|').trim() }
            .filter { it.isNotBlank() }

        val normalizedText = lines.joinToString("\n")
        if (!normalizedText.contains("telebirr", ignoreCase = true) &&
            !normalizedText.contains("Payment", ignoreCase = true) &&
            !normalizedText.contains("የክፍያ", ignoreCase = true)
        ) {
            return null
        }

        val customerNote = extractAfterLabel(normalizedText, customerNotePattern)
        val paymentReason = extractAfterLabel(normalizedText, paymentReasonPattern)
        val creditedParty = extractAfterLabel(normalizedText, creditedPartyPattern)

        return TelebirrReceiptData(
            customerNote = customerNote,
            paymentReason = paymentReason,
            creditedPartyName = creditedParty
        )
    }

    private fun extractAfterLabel(text: String, pattern: Pattern): String? {
        val matcher = pattern.matcher(text)
        if (!matcher.find()) return null
        val value = matcher.group(1)?.trim() ?: return null
        return value.takeIf { it.isNotBlank() }
    }

    private fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
    }
}

data class OnlineReceiptData(
    val comment: String? = null,
    val counterpartyName: String? = null
)

sealed interface ReceiptFetchResult {
    data class Success(val data: OnlineReceiptData) : ReceiptFetchResult
    data object NotAvailable : ReceiptFetchResult
    data object NetworkError : ReceiptFetchResult
}

@Singleton
class TelebirrReceiptClient @Inject constructor() {

    fun fetchReceipt(urlOrRef: String): ReceiptFetchResult {
        val urlString = when {
            urlOrRef.startsWith("https://transactioninfo.ethiotelecom.et/", ignoreCase = true) -> urlOrRef
            urlOrRef.startsWith("http://transactioninfo.ethiotelecom.et/", ignoreCase = true) -> "https://" + urlOrRef.substring(7)
            urlOrRef.matches(Regex("[A-Za-z0-9]{6,24}")) -> "https://transactioninfo.ethiotelecom.et/receipt/$urlOrRef"
            else -> return ReceiptFetchResult.NotAvailable
        }

        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlString)
            if (!url.host.equals("transactioninfo.ethiotelecom.et", ignoreCase = true)) {
                return ReceiptFetchResult.NotAvailable
            }
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36")
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
            }

            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                val html = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val parsed = TelebirrReceiptParser.parseHtml(html)
                if (parsed != null) {
                    ReceiptFetchResult.Success(
                        OnlineReceiptData(
                            comment = parsed.effectiveComment,
                            counterpartyName = parsed.creditedPartyName
                        )
                    )
                } else {
                    ReceiptFetchResult.NotAvailable
                }
            } else if (code in listOf(400, 404, 410)) {
                ReceiptFetchResult.NotAvailable
            } else {
                ReceiptFetchResult.NetworkError
            }
        } catch (e: Exception) {
            ReceiptFetchResult.NetworkError
        } finally {
            conn?.disconnect()
        }
    }
}
