package com.example.ethfinance.domain.categorize

import com.example.ethfinance.data.local.db.dao.UserRuleDao
import com.example.ethfinance.data.local.db.entity.CategorySource
import com.example.ethfinance.data.local.db.entity.RuleMatchType
import com.example.ethfinance.data.local.db.entity.TransactionType
import com.example.ethfinance.data.local.db.entity.UserRuleEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategorizerTest {

    private val userRuleDao: UserRuleDao = mockk(relaxed = true)
    private val categorizer = Categorizer(userRuleDao)

    @Test
    fun airtimeAndPackageSms_autoCategorizedAsAirtimeAndData() = runTest {
        coEvery { userRuleDao.getAllRules() } returns emptyList<UserRuleEntity>()

        val airtimeRes = categorizer.categorize(
            counterparty = "Ethio telecom Airtime",
            smsBody = "You have bought airtime of ETB 50.00",
            amountMinor = 5000L,
            note = "Airtime",
            transactionType = TransactionType.EXPENSE
        )
        assertEquals(4L, airtimeRes.categoryId)
        assertEquals(CategorySource.AUTO, airtimeRes.source)
        assertFalse(airtimeRes.needsReview)

        val pkgRes = categorizer.categorize(
            counterparty = "Monthly Internet Package",
            smsBody = "You have bought Monthly Internet Package for ETB 100.00",
            amountMinor = 10000L,
            note = "Monthly Internet Package",
            transactionType = TransactionType.EXPENSE
        )
        assertEquals(4L, pkgRes.categoryId)
        assertFalse(pkgRes.needsReview)
    }

    @Test
    fun commentInSms_categorizesTransferAutomatically() = runTest {
        coEvery { userRuleDao.getAllRules() } returns emptyList()

        val result = categorizer.categorize(
            counterparty = "Abebe Kebede",
            smsBody = "You have transferred ETB 250.00 to Abebe Kebede. Reason: Lunch",
            amountMinor = 25000L,
            note = "Lunch",
            transactionType = TransactionType.EXPENSE
        )
        assertEquals(2L, result.categoryId) // Food & Dining
        assertEquals(CategorySource.AUTO, result.source)
        assertFalse(result.needsReview)
    }

    @Test
    fun plainPersonTransferWithoutComment_staysUncategorized() = runTest {
        coEvery { userRuleDao.getAllRules() } returns emptyList()

        val result = categorizer.categorize(
            counterparty = "Abebe Kebede",
            smsBody = "You have transferred ETB 500.00 to Abebe Kebede on 2026-12-05.",
            amountMinor = 50000L,
            note = null,
            transactionType = TransactionType.EXPENSE
        )
        assertNull(result.categoryId)
        assertEquals(CategorySource.NONE, result.source)
        assertTrue(result.needsReview)
    }

    @Test
    fun learnedMerchantRule_autoAppliesNextTimeAndIncrementsCounter() = runTest {
        val learnedRule = UserRuleEntity(
            id = 10L,
            matchType = RuleMatchType.COUNTERPARTY_CONTAINS,
            pattern = "Abebe Kebede",
            categoryId = 6L // Rent
        )
        coEvery { userRuleDao.getAllRules() } returns listOf(learnedRule)

        val result = categorizer.categorize(
            counterparty = "Abebe Kebede",
            smsBody = "You have transferred ETB 5,000.00 to Abebe Kebede.",
            amountMinor = 500000L,
            note = null,
            transactionType = TransactionType.EXPENSE
        )

        assertEquals(6L, result.categoryId)
        assertEquals(CategorySource.RULE, result.source)
        assertFalse(result.needsReview)
        coVerify { userRuleDao.incrementTimesApplied(10L) }
    }
}
