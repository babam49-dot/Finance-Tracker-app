package com.example.ethfinance.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.ethfinance.data.local.db.converters.Converters
import com.example.ethfinance.data.local.db.dao.AccountDao
import com.example.ethfinance.data.local.db.dao.BillReminderDao
import com.example.ethfinance.data.local.db.dao.BudgetDao
import com.example.ethfinance.data.local.db.dao.CategoryDao
import com.example.ethfinance.data.local.db.dao.GoalDao
import com.example.ethfinance.data.local.db.dao.SyncStateDao
import com.example.ethfinance.data.local.db.dao.TransactionDao
import com.example.ethfinance.data.local.db.dao.UserRuleDao
import com.example.ethfinance.data.local.db.entity.AccountEntity
import com.example.ethfinance.data.local.db.entity.BillReminderEntity
import com.example.ethfinance.data.local.db.entity.BudgetEntity
import com.example.ethfinance.data.local.db.entity.CategoryEntity
import com.example.ethfinance.data.local.db.entity.GoalEntity
import com.example.ethfinance.data.local.db.entity.SyncStateEntity
import com.example.ethfinance.data.local.db.entity.TransactionEntity
import com.example.ethfinance.data.local.db.entity.UserRuleEntity

@Database(
    entities = [
        AccountEntity::class,
        TransactionEntity::class,
        CategoryEntity::class,
        UserRuleEntity::class,
        BudgetEntity::class,
        SyncStateEntity::class,
        GoalEntity::class,
        BillReminderEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun transactionDao(): TransactionDao
    abstract fun categoryDao(): CategoryDao
    abstract fun userRuleDao(): UserRuleDao
    abstract fun budgetDao(): BudgetDao
    abstract fun syncStateDao(): SyncStateDao
    abstract fun goalDao(): GoalDao
    abstract fun billReminderDao(): BillReminderDao

    companion object {
        const val DATABASE_NAME = "eth_finance.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE budgets ADD COLUMN alertThresholdPercent INTEGER NOT NULL DEFAULT 80"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `savings_goals` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `targetAmountMinor` INTEGER NOT NULL,
                        `savedAmountMinor` INTEGER NOT NULL,
                        `deadlineMillis` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bill_reminders` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `amountMinor` INTEGER,
                        `categoryId` INTEGER,
                        `frequency` TEXT NOT NULL,
                        `nextDueDateMillis` INTEGER NOT NULL,
                        `remindDaysBefore` INTEGER NOT NULL,
                        `isPaidOneTime` INTEGER NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `note` TEXT,
                        `lastPaidAtMillis` INTEGER,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }
    }
}
