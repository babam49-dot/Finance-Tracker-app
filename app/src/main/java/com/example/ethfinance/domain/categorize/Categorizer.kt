package com.example.ethfinance.domain.categorize

import com.example.ethfinance.data.local.db.dao.UserRuleDao
import com.example.ethfinance.data.local.db.entity.CategorySource
import com.example.ethfinance.data.local.db.entity.RuleMatchType
import com.example.ethfinance.data.local.db.entity.TransactionType
import javax.inject.Inject
import javax.inject.Singleton

data class CategorizationResult(
    val categoryId: Long?,
    val source: CategorySource,
    val confidence: Float,
    val needsReview: Boolean
)

@Singleton
class Categorizer @Inject constructor(
    private val userRuleDao: UserRuleDao
) {
    private data class KeywordRule(
        val categoryId: Long,
        val isIncome: Boolean = false,
        val keywords: List<String>
    )

    // Mapped directly to CategorySeed IDs; ordered specifically before generic
    private val knownKeywordRules = listOf(
        // 4: Airtime & Data (airtime, ethio telecom packages/bundles, safaricom)
        KeywordRule(
            categoryId = 4L,
            keywords = listOf(
                "airtime", "package", "packages", "bundle", "bundles",
                "voice package", "internet package", "data package", "night package", "morning package",
                "mobile card", "topup", "top-up", "recharge", "safaricom",
                "የአየር ሰዓት", "ጥቅል", "ፓኬጅ", "ኢንተርኔት"
            )
        ),
        // 5: Bills & Utilities
        KeywordRule(
            categoryId = 5L,
            keywords = listOf(
                "eeu", "ethiopian electric", "electric", "electricity", "elpa",
                "aawsa", "water bill", "water supply", "sewerage",
                "dstv", "canal+", "canal plus", "websprix", "broadband", "wifi", "wi-fi",
                "utility", "utilities", "መብራት", "ውሃ"
            )
        ),
        // 1: Transport (only when explicit ride-hailing/fuel/transport text or comment exists)
        KeywordRule(
            categoryId = 1L,
            keywords = listOf(
                "ride", "feres", "yango", "zayride", "fuel", "petrol", "diesel", "benzine",
                "gas station", "totalenergies", "ola energy", "oil libya", "noc",
                "ethiopian airlines", "airlines", "taxi", "bajaj", "transport", "flight",
                "ነዳጅ", "ታክሲ", "ትራንስፖርት"
            )
        ),
        // 2: Food & Dining
        KeywordRule(
            categoryId = 2L,
            keywords = listOf(
                "restaurant", "cafe", "coffee", "pizza", "burger", "food", "dining",
                "lunch", "dinner", "breakfast", "bakery", "pastry", "beu", "deliver addis",
                "ምግብ", "ካፌ", "ቡና", "ምሳ", "እራት", "ቁርስ"
            )
        ),
        // 3: Groceries
        KeywordRule(
            categoryId = 3L,
            keywords = listOf(
                "supermarket", "grocery", "groceries", "shoa", "fresh corner",
                "queens", "safeway", "bambis", "minimarket", "mini market",
                "ሱፐርማርኬት", "ግሮሰሪ", "አትክልት"
            )
        ),
        // 6: Rent
        KeywordRule(
            categoryId = 6L,
            keywords = listOf(
                "rent", "house rent", "apartment rent", "room rent", "lease",
                "ኪራይ", "ቤት ኪራይ"
            )
        ),
        // 7: Health
        KeywordRule(
            categoryId = 7L,
            keywords = listOf(
                "pharmacy", "hospital", "clinic", "medical", "medicine", "doctor",
                "dental", "kenema", "diagnostic", "laboratory",
                "ፋርማሲ", "ሆስፒታል", "ክሊኒክ", "ህክምና", "መድሃኒት"
            )
        ),
        // 8: Education
        KeywordRule(
            categoryId = 8L,
            keywords = listOf(
                "school", "university", "college", "tuition", "academy",
                "course", "training", "bookshop", "stationery",
                "ትምህርት", "ዩኒቨርሲቲ", "ኮሌጅ"
            )
        ),
        // 9: Shopping
        KeywordRule(
            categoryId = 9L,
            keywords = listOf(
                "shopping", "boutique", "clothing", "clothes", "shoes", "electronics", "mall",
                "ልብስ", "ጫማ", "ገበያ"
            )
        ),
        // 10: Entertainment
        KeywordRule(
            categoryId = 10L,
            keywords = listOf(
                "cinema", "movie", "netflix", "spotify", "youtube", "concert", "stadium",
                "ሲኒማ", "ፊልም"
            )
        ),
        // 11: Family & Gifts
        KeywordRule(
            categoryId = 11L,
            keywords = listOf(
                "gift", "family", "mother", "father", "mom", "dad", "donation", "charity",
                "ስጦታ", "ቤተሰብ", "እርዳታ"
            )
        ),
        // 12: Savings & Equb
        KeywordRule(
            categoryId = 12L,
            keywords = listOf(
                "equb", "ekub", "idir", "iddir", "saving", "savings",
                "እቁብ", "እድር", "ቁጠባ"
            )
        ),
        // 14: Cash Withdrawal
        KeywordRule(
            categoryId = 14L,
            keywords = listOf(
                "atm withdrawal", "cash withdrawal", "withdrawn from atm", "agent cash out", "cash out",
                "ኤቲኤም"
            )
        ),
        // 13: Fees & Charges (standalone fees/penalties)
        KeywordRule(
            categoryId = 13L,
            keywords = listOf(
                "bank charge", "monthly fee", "sms charge", "stamp duty", "traffic penalty", "penalty"
            )
        ),
        // Income categories
        KeywordRule(
            categoryId = 16L,
            isIncome = true,
            keywords = listOf("salary", "payroll", "wage", "stipend", "bonus", "allowance", "ደመወዝ")
        ),
        KeywordRule(
            categoryId = 19L,
            isIncome = true,
            keywords = listOf("refund", "reversal", "reversed", "cashback", "ተመላሽ")
        ),
        KeywordRule(
            categoryId = 17L,
            isIncome = true,
            keywords = listOf("business", "invoice", "sales", "merchant settlement", "ንግድ", "ሽያጭ")
        )
    )

    suspend fun categorize(
        counterparty: String?,
        smsBody: String,
        amountMinor: Long,
        note: String? = null,
        transactionType: TransactionType = TransactionType.EXPENSE
    ): CategorizationResult {
        // 1. User-defined rules always take highest precedence
        val userRules = userRuleDao.getAllRules()
        for (rule in userRules) {
            val pattern = rule.pattern.trim()
            if (pattern.isBlank()) continue
            val matched = when (rule.matchType) {
                RuleMatchType.COUNTERPARTY_CONTAINS -> {
                    (!counterparty.isNullOrBlank() && counterparty.contains(pattern, ignoreCase = true)) ||
                        (!note.isNullOrBlank() && note.contains(pattern, ignoreCase = true))
                }
                RuleMatchType.SMS_CONTAINS -> {
                    smsBody.contains(pattern, ignoreCase = true) ||
                        (!note.isNullOrBlank() && note.contains(pattern, ignoreCase = true)) ||
                        (!counterparty.isNullOrBlank() && counterparty.contains(pattern, ignoreCase = true))
                }
                RuleMatchType.AMOUNT_RANGE -> false
            }

            if (matched) {
                userRuleDao.incrementTimesApplied(rule.id)
                return CategorizationResult(
                    categoryId = rule.categoryId,
                    source = CategorySource.RULE,
                    confidence = 1.0f,
                    needsReview = false
                )
            }
        }

        val isIncomeTx = transactionType == TransactionType.INCOME || transactionType == TransactionType.CASH_IN

        // 2. Match payment comment/note first (if the bank/Telebirr SMS or user included one)
        if (!note.isNullOrBlank()) {
            matchKeywordRule(note, isIncomeTx)?.let { categoryId ->
                return CategorizationResult(
                    categoryId = categoryId,
                    source = CategorySource.AUTO,
                    confidence = 0.92f,
                    needsReview = false
                )
            }
        }

        // 3. Match known merchant/product text in counterparty or SMS body (e.g. airtime, packages, utilities)
        val combinedText = listOfNotNull(counterparty, smsBody).joinToString(" ")
        if (combinedText.isNotBlank()) {
            matchKeywordRule(combinedText, isIncomeTx)?.let { categoryId ->
                return CategorizationResult(
                    categoryId = categoryId,
                    source = CategorySource.AUTO,
                    confidence = 0.88f,
                    needsReview = false
                )
            }
        }

        // 4. Unknown person-to-person transfer without comment or known text -> keep null for review
        return CategorizationResult(
            categoryId = null,
            source = CategorySource.NONE,
            confidence = 0.0f,
            needsReview = true
        )
    }

    private fun matchKeywordRule(text: String, isIncomeTx: Boolean): Long? {
        for (rule in knownKeywordRules) {
            if (rule.isIncome != isIncomeTx) continue
            if (rule.keywords.any { kw -> matchesKeyword(text, kw) }) {
                return rule.categoryId
            }
        }
        return null
    }

    private fun matchesKeyword(text: String, keyword: String): Boolean {
        val isAsciiSingleOrSimple = keyword.all { it.code < 128 }
        return if (isAsciiSingleOrSimple) {
            Regex("\\b${Regex.escape(keyword)}\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
        } else {
            text.contains(keyword, ignoreCase = true)
        }
    }
}
