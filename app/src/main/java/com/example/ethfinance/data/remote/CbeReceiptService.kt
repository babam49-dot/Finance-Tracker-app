package com.example.ethfinance.data.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.regex.Pattern
import java.util.zip.Inflater
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure Kotlin PDF text stream extractor (zero external dependency overhead).
 * Decompresses FlateDecode streams using java.util.zip.Inflater and reads
 * PDF string operators (...) Tj / [...] TJ.
 */
object LightweightPdfTextExtractor {

    private val stringLiteralPattern = Pattern.compile("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)")

    fun extractText(pdfBytes: ByteArray): String {
        if (pdfBytes.isEmpty()) return ""
        val raw = String(pdfBytes, Charsets.ISO_8859_1)
        val out = StringBuilder()

        // 1. Extract text from compressed/uncompressed stream...endstream blocks
        var searchIdx = 0
        while (true) {
            val streamTag = raw.indexOf("stream", searchIdx)
            if (streamTag == -1) break
            var dataStart = streamTag + 6
            if (dataStart < raw.length && raw[dataStart] == '\r') dataStart++
            if (dataStart < raw.length && raw[dataStart] == '\n') dataStart++

            val endStreamTag = raw.indexOf("endstream", dataStart)
            if (endStreamTag == -1) break

            val streamBytes = pdfBytes.copyOfRange(dataStart, endStreamTag)
            val decompressed = tryInflate(streamBytes) ?: streamBytes
            val content = String(decompressed, Charsets.UTF_8)
            extractStringsFromContentStream(content, out)

            searchIdx = endStreamTag + 9
        }

        // 2. Fallback: extract direct BT...ET strings if no stream blocks yielded text
        if (out.isBlank()) {
            extractStringsFromContentStream(raw, out)
        }

        return out.toString()
    }

    private fun tryInflate(compressed: ByteArray): ByteArray? {
        return inflateWithNoWrap(compressed, nowrap = false)
            ?: inflateWithNoWrap(compressed, nowrap = true)
    }

    private fun inflateWithNoWrap(data: ByteArray, nowrap: Boolean): ByteArray? {
        val inflater = Inflater(nowrap)
        return try {
            inflater.setInput(data)
            val buffer = ByteArray(4096)
            val baos = ByteArrayOutputStream()
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    baos.write(buffer, 0, count)
                }
            }
            val result = baos.toByteArray()
            if (result.isNotEmpty()) result else null
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    private fun extractStringsFromContentStream(content: String, out: StringBuilder) {
        val btPattern = Pattern.compile("BT\\b(.*?)\\bET", Pattern.DOTALL)
        val opPattern = Pattern.compile(
            "(-?\\d+(?:\\.\\d+)?)\\s+(-?\\d+(?:\\.\\d+)?)\\s+(?:Td|TD)\\b" +
                "|(-?\\d+(?:\\.\\d+)?)\\s+(-?\\d+(?:\\.\\d+)?)\\s+(-?\\d+(?:\\.\\d+)?)\\s+(-?\\d+(?:\\.\\d+)?)\\s+(-?\\d+(?:\\.\\d+)?)\\s+(-?\\d+(?:\\.\\d+)?)\\s+Tm\\b" +
                "|\\bT\\*\\b" +
                "|\\[(.*?)\\]\\s*TJ\\b" +
                "|(\\((?:[^()\\\\]|\\\\.)*\\))\\s*(?:Tj|')\\b" +
                "|(\\r?\\n)",
            Pattern.DOTALL
        )
        val btMatcher = btPattern.matcher(content)
        while (btMatcher.find()) {
            val block = btMatcher.group(1) ?: continue
            val hasPositioning = Regex("\\b(?:Tm|Td|TD|T\\*)\\b").containsMatchIn(block)
            val matcher = opPattern.matcher(block)
            val lineBuilder = StringBuilder()
            var lastY: Double? = null

            fun flushLine() {
                val line = lineBuilder.toString().replace(Regex("[ \\t]+"), " ").replace(Regex("\\s*\\|\\s*"), " | ").trim().trim('|').trim()
                if (line.isNotBlank()) {
                    out.append(line).append('\n')
                }
                lineBuilder.setLength(0)
            }

            while (matcher.find()) {
                when {
                    // Td / TD: group(1)=tx, group(2)=ty
                    matcher.group(2) != null -> {
                        val ty = matcher.group(2)?.toDoubleOrNull() ?: 0.0
                        if (kotlin.math.abs(ty) > 0.5) {
                            flushLine()
                        } else if (lineBuilder.isNotEmpty() && !lineBuilder.endsWith("| ")) {
                            lineBuilder.append(" | ")
                        }
                    }
                    // Tm: group(7)=x, group(8)=y
                    matcher.group(8) != null -> {
                        val y = matcher.group(8)?.toDoubleOrNull()
                        if (lastY != null && y != null && kotlin.math.abs(y - lastY!!) > 0.5) {
                            flushLine()
                        } else if (lineBuilder.isNotEmpty() && !lineBuilder.endsWith("| ")) {
                            lineBuilder.append(" | ")
                        }
                        lastY = y
                    }
                    // TJ array: group(9)
                    matcher.group(9) != null -> {
                        val arr = matcher.group(9) ?: ""
                        val litMatcher = stringLiteralPattern.matcher(arr)
                        while (litMatcher.find()) {
                            lineBuilder.append(unescapePdfString(litMatcher.group(1) ?: ""))
                        }
                    }
                    // Tj / ': group(10)
                    matcher.group(10) != null -> {
                        val lit = matcher.group(10) ?: ""
                        val inner = if (lit.startsWith("(") && lit.endsWith(")")) lit.substring(1, lit.length - 1) else lit
                        val text = unescapePdfString(inner)
                        if (lineBuilder.isNotEmpty() && !lineBuilder.endsWith(" ") && !lineBuilder.endsWith("| ") && !text.startsWith(" ")) {
                            lineBuilder.append(' ')
                        }
                        lineBuilder.append(text)
                    }
                    // Raw newline group(11): only flush when block lacks explicit positioning
                    matcher.group(11) != null -> {
                        if (!hasPositioning) {
                            flushLine()
                        }
                    }
                    // T*: always flush
                    else -> {
                        flushLine()
                    }
                }
            }
            flushLine()
        }
    }

    private fun unescapePdfString(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val next = s[i + 1]) {
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append(' '); i += 2 }
                    't' -> { sb.append(' '); i += 2 }
                    '(', ')', '\\' -> { sb.append(next); i += 2 }
                    else -> { sb.append(next); i += 2 }
                }
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}

object CbeReceiptParser {

    private val reasonPattern = Pattern.compile(
        "(?:Reason\\s*/\\s*Type\\s+of\\s+service|Payment\\s+Reason|Reason|Narrative|Remark|Remarks|Comment|Purpose|Description)\\s*[:\\|\\-]\\s*([^\\n\\|]+)",
        Pattern.CASE_INSENSITIVE
    )
    private val receiverPattern = Pattern.compile(
        "(?:Receiver|Beneficiary|Credited\\s+Party\\s+Name|To\\s+Account\\s+Name)\\s*[:\\|\\-]\\s*([^\\n\\|]+)",
        Pattern.CASE_INSENSITIVE
    )

    fun parsePdfBytes(pdfBytes: ByteArray): OnlineReceiptData? {
        val text = LightweightPdfTextExtractor.extractText(pdfBytes)
        return parsePlainText(text)
    }

    fun parsePlainText(text: String): OnlineReceiptData? {
        if (text.isBlank()) return null

        val reasonMatcher = reasonPattern.matcher(text)
        var reason: String? = null
        while (reasonMatcher.find()) {
            val candidate = cleanCbeComment(reasonMatcher.group(1))
            if (candidate != null) {
                reason = candidate
                break
            }
        }

        val recMatcher = receiverPattern.matcher(text)
        val receiver = if (recMatcher.find()) {
            recMatcher.group(1)?.trim()?.takeIf { it.isNotBlank() && !isNoise(it) }
        } else null

        if (reason == null && receiver == null) return null
        return OnlineReceiptData(comment = reason, counterpartyName = receiver)
    }

    fun parseModernJson(jsonBody: String): OnlineReceiptData? {
        if (jsonBody.isBlank()) return null
        return try {
            val root = Json.parseToJsonElement(jsonBody)
            val fields = mutableMapOf<String, String>()
            collectPrimitives(root, fields)

            val commentKeys = listOf(
                "reason", "paymentreason", "remark", "remarks",
                "narrative", "comment", "note", "purpose", "description", "typeofservice"
            )
            var comment: String? = null
            for (key in commentKeys) {
                val matched = fields.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
                val clean = cleanCbeComment(matched)
                if (clean != null) {
                    comment = clean
                    break
                }
            }

            val counterpartyKeys = listOf("receivername", "beneficiaryname", "creditedpartyname", "creditaccountname", "toaccountname")
            var receiver: String? = null
            for (key in counterpartyKeys) {
                val matched = fields.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
                if (!matched.isNullOrBlank() && !isNoise(matched)) {
                    receiver = matched.trim()
                    break
                }
            }

            if (comment == null && receiver == null) null else OnlineReceiptData(comment = comment, counterpartyName = receiver)
        } catch (_: Exception) {
            null
        }
    }

    private fun collectPrimitives(element: kotlinx.serialization.json.JsonElement, out: MutableMap<String, String>) {
        when (element) {
            is JsonObject -> {
                for ((k, v) in element) {
                    if (v is JsonPrimitive) {
                        v.contentOrNull?.takeIf { it.isNotBlank() }?.let { out[k] = it }
                    } else {
                        collectPrimitives(v, out)
                    }
                }
            }
            is JsonArray -> element.forEach { collectPrimitives(it, out) }
            else -> Unit
        }
    }

    private fun cleanCbeComment(raw: String?): String? {
        val cleaned = raw?.trim()?.trimEnd('.', ',', ';', '-')?.takeIf { it.isNotBlank() } ?: return null
        if (isNoise(cleaned)) return null
        return cleaned
    }

    private fun isNoise(value: String): Boolean {
        val lower = value.trim().lowercase()
        if (lower in setOf("-", "--", "n/a", "na", "null", "none", "completed", "success", "transfer", "mobile banking")) {
            return true
        }
        // Standard CBE auto-suffix when user left comment blank
        if (lower.contains("done via mobil") || lower.matches(Regex("^0\\s+.*"))) {
            return true
        }
        return false
    }
}

@Singleton
class CbeReceiptClient @Inject constructor() {

    private val modernIdPattern = Pattern.compile("https?://mbrec(?:ei|ie)pt\\.cbe\\.com\\.et/([^/?#\\s]+)", Pattern.CASE_INSENSITIVE)

    fun fetchReceipt(receiptUrl: String): ReceiptFetchResult {
        val normalizedUrl = if (receiptUrl.startsWith("http://", ignoreCase = true)) {
            "https://" + receiptUrl.substring(7)
        } else {
            receiptUrl
        }

        // Modern CBE Mobile Banking SPA receipt -> query JSON detail API
        val modernMatcher = modernIdPattern.matcher(normalizedUrl)
        if (modernMatcher.find()) {
            val shortId = modernMatcher.group(1) ?: return ReceiptFetchResult.NotAvailable
            return fetchModernJsonReceipt(shortId)
        }

        // Legacy PDF receipt (apps.cbe.com.et:100/?id=...) or CBEBirr HTML/PDF receipt (cbepay1.cbe.com.et)
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(normalizedUrl)
            if (!url.host.endsWith(".cbe.com.et", ignoreCase = true) && !url.host.equals("cbe.com.et", ignoreCase = true)) {
                return ReceiptFetchResult.NotAvailable
            }

            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 18_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36")
            }

            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                val bytes = conn.inputStream.use { it.readBytes() }
                val header = String(bytes.take(16).toByteArray(), Charsets.ISO_8859_1)
                val parsed = if (header.startsWith("%PDF")) {
                    CbeReceiptParser.parsePdfBytes(bytes)
                } else {
                    val html = String(bytes, Charsets.UTF_8)
                    val tbHtml = TelebirrReceiptParser.parseHtml(html)
                    if (tbHtml != null && (tbHtml.effectiveComment != null || tbHtml.creditedPartyName != null)) {
                        OnlineReceiptData(comment = tbHtml.effectiveComment, counterpartyName = tbHtml.creditedPartyName)
                    } else {
                        val plain = html.replace(Regex("</?(?:td|th|tr|br|div|p)[^>]*>", RegexOption.IGNORE_CASE), "\n")
                            .replace(Regex("<[^>]+>"), " ")
                        CbeReceiptParser.parsePlainText(plain)
                    }
                }
                if (parsed != null) ReceiptFetchResult.Success(parsed) else ReceiptFetchResult.NotAvailable
            } else if (code in listOf(400, 404, 410)) {
                ReceiptFetchResult.NotAvailable
            } else {
                ReceiptFetchResult.NetworkError
            }
        } catch (_: Exception) {
            ReceiptFetchResult.NetworkError
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchModernJsonReceipt(shortId: String): ReceiptFetchResult {
        var conn: HttpURLConnection? = null
        return try {
            val apiUrl = URL("https://mb.cbe.com.et/api/v1/transactions/public/transaction-detail/$shortId")
            conn = (apiUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36")
                setRequestProperty("X-App-ID", "d1292e42-7400-49de-a2d3-9731caa4c819")
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                val json = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val parsed = CbeReceiptParser.parseModernJson(json)
                if (parsed != null) ReceiptFetchResult.Success(parsed) else ReceiptFetchResult.NotAvailable
            } else if (code in listOf(400, 404, 410)) {
                ReceiptFetchResult.NotAvailable
            } else {
                ReceiptFetchResult.NetworkError
            }
        } catch (_: Exception) {
            ReceiptFetchResult.NetworkError
        } finally {
            conn?.disconnect()
        }
    }
}
