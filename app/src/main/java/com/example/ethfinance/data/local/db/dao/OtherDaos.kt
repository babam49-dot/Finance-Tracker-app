package com.example.ethfinance.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.ethfinance.data.local.db.entity.BillReminderEntity
import com.example.ethfinance.data.local.db.entity.BudgetEntity
import com.example.ethfinance.data.local.db.entity.CategoryEntity
import com.example.ethfinance.data.local.db.entity.GoalEntity
import com.example.ethfinance.data.local.db.entity.RuleMatchType
import com.example.ethfinance.data.local.db.entity.SyncStateEntity
import com.example.ethfinance.data.local.db.entity.UserRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {

    @Query("SELECT * FROM categories WHERE isArchived = 0 ORDER BY sortOrder ASC")
    fun getAllCategoriesFlow(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getCategoryById(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE `key` = :key LIMIT 1")
    suspend fun getCategoryByKey(key: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: CategoryEntity): Long

    @Update
    suspend fun updateCategory(category: CategoryEntity)
}

@Dao
interface UserRuleDao {

    @Query("SELECT * FROM user_rules ORDER BY timesApplied DESC, createdAt DESC")
    fun getAllRulesFlow(): Flow<List<UserRuleEntity>>

    @Query("SELECT * FROM user_rules ORDER BY LENGTH(pattern) DESC, timesApplied DESC, createdAt DESC")
    suspend fun getAllRules(): List<UserRuleEntity>

    @Query("SELECT * FROM user_rules WHERE matchType = :matchType AND LOWER(pattern) = LOWER(:pattern) LIMIT 1")
    suspend fun findByMatchTypeAndPattern(matchType: RuleMatchType, pattern: String): UserRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: UserRuleEntity): Long

    @Update
    suspend fun updateRule(rule: UserRuleEntity)

    @Query("UPDATE user_rules SET timesApplied = timesApplied + 1 WHERE id = :id")
    suspend fun incrementTimesApplied(id: Long)

    @Query("DELETE FROM user_rules WHERE id = :id")
    suspend fun deleteRule(id: Long)

    @Query("DELETE FROM user_rules")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {

    @Query("SELECT * FROM budgets ORDER BY CASE WHEN categoryId IS NULL THEN 0 ELSE 1 END, createdAt ASC")
    fun getAllBudgetsFlow(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY CASE WHEN categoryId IS NULL THEN 0 ELSE 1 END, createdAt ASC")
    suspend fun getAllBudgets(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE id = :id LIMIT 1")
    suspend fun getBudgetById(id: Long): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE categoryId IS NULL LIMIT 1")
    suspend fun getOverallBudget(): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE categoryId = :categoryId LIMIT 1")
    suspend fun getBudgetByCategoryId(categoryId: Long): BudgetEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBudget(budget: BudgetEntity): Long

    @Update
    suspend fun updateBudget(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteBudget(id: Long)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

@Dao
interface SyncStateDao {

    @Query("SELECT * FROM sync_state WHERE id = 1")
    fun getSyncStateFlow(): Flow<SyncStateEntity?>

    @Query("SELECT * FROM sync_state WHERE id = 1")
    suspend fun getSyncState(): SyncStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setSyncState(state: SyncStateEntity)

    @Query("UPDATE sync_state SET mode = :mode WHERE id = 1")
    suspend fun setMode(mode: String)
}

@Dao
interface GoalDao {

    @Query("SELECT * FROM savings_goals ORDER BY isCompleted ASC, deadlineMillis ASC, createdAt DESC")
    fun getAllGoalsFlow(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM savings_goals ORDER BY isCompleted ASC, deadlineMillis ASC, createdAt DESC")
    suspend fun getAllGoals(): List<GoalEntity>

    @Query("SELECT * FROM savings_goals WHERE id = :id LIMIT 1")
    suspend fun getGoalById(id: Long): GoalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: GoalEntity): Long

    @Update
    suspend fun updateGoal(goal: GoalEntity)

    @Query("DELETE FROM savings_goals WHERE id = :id")
    suspend fun deleteGoal(id: Long)

    @Query("DELETE FROM savings_goals")
    suspend fun deleteAll()
}

@Dao
interface BillReminderDao {

    @Query("SELECT * FROM bill_reminders ORDER BY isPaidOneTime ASC, isEnabled DESC, nextDueDateMillis ASC")
    fun getAllBillsFlow(): Flow<List<BillReminderEntity>>

    @Query("SELECT * FROM bill_reminders WHERE isEnabled = 1 AND isPaidOneTime = 0 ORDER BY nextDueDateMillis ASC")
    suspend fun getActiveBills(): List<BillReminderEntity>

    @Query("SELECT * FROM bill_reminders WHERE id = :id LIMIT 1")
    suspend fun getBillById(id: Long): BillReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBill(bill: BillReminderEntity): Long

    @Update
    suspend fun updateBill(bill: BillReminderEntity)

    @Query("DELETE FROM bill_reminders WHERE id = :id")
    suspend fun deleteBill(id: Long)

    @Query("DELETE FROM bill_reminders")
    suspend fun deleteAll()
}
