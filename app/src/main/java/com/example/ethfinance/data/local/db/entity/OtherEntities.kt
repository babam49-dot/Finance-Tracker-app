package com.example.ethfinance.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class RuleMatchType {
    COUNTERPARTY_CONTAINS,
    SMS_CONTAINS,
    AMOUNT_RANGE
}

@Entity(tableName = "user_rules")
data class UserRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val matchType: RuleMatchType,
    val pattern: String,
    val categoryId: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val timesApplied: Int = 0
)

@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val categoryId: Long?,
    val periodType: String = "MONTH",
    val limitMinor: Long,
    val alertThresholdPercent: Int = 80,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey
    val id: Int = 1,
    val lastInboxScanAt: Long? = null,
    val lastProcessedSmsId: Long? = null,
    val mode: String = "DEMO" // DEMO | LIVE
)

@Entity(tableName = "savings_goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val targetAmountMinor: Long,
    val savedAmountMinor: Long = 0L,
    val deadlineMillis: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val isCompleted: Boolean = false
)

enum class BillFrequency {
    ONE_TIME,
    WEEKLY,
    MONTHLY,
    QUARTERLY,
    YEARLY
}

@Entity(tableName = "bill_reminders")
data class BillReminderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val amountMinor: Long? = null,
    val categoryId: Long? = null,
    val frequency: BillFrequency = BillFrequency.MONTHLY,
    val nextDueDateMillis: Long,
    val remindDaysBefore: Int = 1,
    val isPaidOneTime: Boolean = false,
    val isEnabled: Boolean = true,
    val note: String? = null,
    val lastPaidAtMillis: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)
