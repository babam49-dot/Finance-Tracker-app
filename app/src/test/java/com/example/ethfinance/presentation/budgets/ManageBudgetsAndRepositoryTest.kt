package com.example.ethfinance.presentation.budgets

import com.example.ethfinance.data.local.db.CategorySeed
import com.example.ethfinance.data.local.db.dao.BudgetDao
import com.example.ethfinance.data.local.db.dao.CategoryDao
import com.example.ethfinance.data.local.db.entity.BudgetEntity
import com.example.ethfinance.data.local.db.entity.CategoryEntity
import com.example.ethfinance.data.repository.BudgetRepositoryImpl
import com.example.ethfinance.domain.model.Budget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManageBudgetsAndRepositoryTest {

    @Test
    fun `validateBudgetInput rejects non-positive and malformed limits`() {
        val zeroResult = ManageBudgetsViewModel.validateBudgetInput(
            selectedCategoryId = null,
            limitInput = "0",
            alertThresholdInput = "80",
            existingBudgets = emptyList(),
            editingBudgetId = null
        )
        assertTrue(zeroResult is BudgetValidationResult.Invalid)

        val negativeResult = ManageBudgetsViewModel.validateBudgetInput(
            selectedCategoryId = 1L,
            limitInput = "-500",
            alertThresholdInput = "80",
            existingBudgets = emptyList(),
            editingBudgetId = null
        )
        assertTrue(negativeResult is BudgetValidationResult.Invalid)

        val blankResult = ManageBudgetsViewModel.validateBudgetInput(
            selectedCategoryId = 1L,
            limitInput = "",
            alertThresholdInput = "80",
            existingBudgets = emptyList(),
            editingBudgetId = null
        )
        assertTrue(blankResult is BudgetValidationResult.Invalid)
    }

    @Test
    fun `validateBudgetInput defaults empty threshold to 80 and rejects out of range`() {
        val defaultThresholdResult = ManageBudgetsViewModel.validateBudgetInput(
            selectedCategoryId = 2L,
            limitInput = "1240.50",
            alertThresholdInput = "",
            existingBudgets = emptyList(),
            editingBudgetId = null
        )
        assertTrue(defaultThresholdResult is BudgetValidationResult.Valid)
        val valid = (defaultThresholdResult as BudgetValidationResult.Valid).value
        assertEquals(124050L, valid.limitMinor)
        assertEquals(80, valid.alertThresholdPercent)

        val overHundred = ManageBudgetsViewModel.validateBudgetInput(
            selectedCategoryId = 2L,
            limitInput = "1000",
            alertThresholdInput = "105",
            existingBudgets = emptyList(),
            editingBudgetId = null
        )
        assertTrue(overHundred is BudgetValidationResult.Invalid)
    }

    @Test
    fun `validateBudgetInput prevents duplicate Overall and category budgets unless editing self`() {
        val existing = listOf(
            Budget(
                id = 10L,
                categoryId = null,
                categoryName = "Overall Monthly Budget",
                categoryColorHex = null,
                limitAmountMinor = 500000L,
                alertThresholdPercent = 80
            ),
            Budget(
                id = 11L,
                categoryId = 2L,
                categoryName = "Food & Dining",
                categoryColorHex = "#EF4444",
                limitAmountMinor = 200000L,
                alertThresholdPercent = 75
            )
        )

        val duplicateOverall = ManageBudgetsViewModel.validateBudgetInput(
            selectedCategoryId = null,
            limitInput = "6000",
            alertThresholdInput = "80",
            existingBudgets = existing,
            editingBudgetId = null
        )
        assertTrue(duplicateOverall is BudgetValidationResult.Invalid)

        val duplicateCategory = ManageBudgetsViewModel.validateBudgetInput(
            selectedCategoryId = 2L,
            limitInput = "3000",
            alertThresholdInput = "80",
            existingBudgets = existing,
            editingBudgetId = null
        )
        assertTrue(duplicateCategory is BudgetValidationResult.Invalid)

        val editSelf = ManageBudgetsViewModel.validateBudgetInput(
            selectedCategoryId = 2L,
            limitInput = "3000",
            alertThresholdInput = "85",
            existingBudgets = existing,
            editingBudgetId = 11L
        )
        assertTrue(editSelf is BudgetValidationResult.Valid)
    }

    @Test
    fun `BudgetRepositoryImpl supports CRUD and blocks duplicate categories and Overall`() = runBlocking {
        val repo = BudgetRepositoryImpl(
            budgetDao = FakeBudgetDao(),
            categoryDao = FakeCategoryDao()
        )

        val overallId = repo.createBudget(categoryId = null, limitAmountMinor = 1_000_000L, alertThresholdPercent = 80)
        val foodId = repo.createBudget(categoryId = 2L, limitAmountMinor = 250_000L, alertThresholdPercent = 75)

        val budgetsAfterCreate = repo.getBudgetsFlow().first()
        assertEquals(2, budgetsAfterCreate.size)
        assertEquals("Overall Monthly Budget", budgetsAfterCreate[0].categoryName)
        assertEquals("Food & Dining", budgetsAfterCreate[1].categoryName)

        var duplicateOverallThrown = false
        try {
            repo.createBudget(categoryId = null, limitAmountMinor = 800_000L, alertThresholdPercent = 80)
        } catch (_: IllegalStateException) {
            duplicateOverallThrown = true
        }
        assertTrue(duplicateOverallThrown)

        var duplicateCategoryThrown = false
        try {
            repo.createBudget(categoryId = 2L, limitAmountMinor = 300_000L, alertThresholdPercent = 80)
        } catch (_: IllegalStateException) {
            duplicateCategoryThrown = true
        }
        assertTrue(duplicateCategoryThrown)

        repo.updateBudget(id = foodId, categoryId = 2L, limitAmountMinor = 350_000L, alertThresholdPercent = 90)
        val updatedFood = repo.getBudgetsFlow().first().first { it.id == foodId }
        assertEquals(350_000L, updatedFood.limitAmountMinor)
        assertEquals(90, updatedFood.alertThresholdPercent)

        repo.deleteBudget(overallId)
        val afterDelete = repo.getBudgetsFlow().first()
        assertEquals(1, afterDelete.size)
        assertEquals(foodId, afterDelete.first().id)

        val expenseCategories = repo.getExpenseCategoriesFlow().first()
        assertTrue(expenseCategories.none { it.isIncomeCategory || it.key == "internal_transfer" || it.key == "uncategorized" })
    }

    private class FakeBudgetDao : BudgetDao {
        private val budgets = MutableStateFlow<List<BudgetEntity>>(emptyList())
        private var nextId = 1L

        override fun getAllBudgetsFlow(): Flow<List<BudgetEntity>> = budgets.map { list ->
            list.sortedWith(compareBy<BudgetEntity> { if (it.categoryId == null) 0 else 1 }.thenBy { it.createdAt })
        }

        override suspend fun getAllBudgets(): List<BudgetEntity> = budgets.value

        override suspend fun getBudgetById(id: Long): BudgetEntity? =
            budgets.value.firstOrNull { it.id == id }

        override suspend fun getOverallBudget(): BudgetEntity? =
            budgets.value.firstOrNull { it.categoryId == null }

        override suspend fun getBudgetByCategoryId(categoryId: Long): BudgetEntity? =
            budgets.value.firstOrNull { it.categoryId == categoryId }

        override suspend fun insertBudget(budget: BudgetEntity): Long {
            val id = if (budget.id == 0L) nextId++ else budget.id
            budgets.value = budgets.value + budget.copy(id = id)
            return id
        }

        override suspend fun updateBudget(budget: BudgetEntity) {
            budgets.value = budgets.value.map { if (it.id == budget.id) budget else it }
        }

        override suspend fun deleteBudget(id: Long) {
            budgets.value = budgets.value.filterNot { it.id == id }
        }

        override suspend fun deleteAll() {
            budgets.value = emptyList()
        }
    }

    private class FakeCategoryDao : CategoryDao {
        private val categories = MutableStateFlow(CategorySeed.getDefaultCategories())

        override fun getAllCategoriesFlow(): Flow<List<CategoryEntity>> = categories
        override suspend fun getCategoryById(id: Long): CategoryEntity? = categories.value.firstOrNull { it.id == id }
        override suspend fun getCategoryByKey(key: String): CategoryEntity? = categories.value.firstOrNull { it.key == key }
        override suspend fun insertCategories(categories: List<CategoryEntity>) {}
        override suspend fun insertCategory(category: CategoryEntity): Long = category.id
        override suspend fun updateCategory(category: CategoryEntity) {}
    }
}
