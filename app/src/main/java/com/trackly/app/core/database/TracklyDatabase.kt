package com.trackly.app.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.trackly.app.core.database.dao.AccountDao
import com.trackly.app.core.database.dao.BudgetDao
import com.trackly.app.core.database.dao.CaptureDao
import com.trackly.app.core.database.dao.RuleDao
import com.trackly.app.core.database.dao.CategoryDao
import com.trackly.app.core.database.dao.TransactionDao
import com.trackly.app.core.database.entity.AccountEntity
import com.trackly.app.core.database.entity.BudgetEntity
import com.trackly.app.core.database.entity.CapturedPaymentEntity
import com.trackly.app.core.database.entity.MerchantRuleEntity
import com.trackly.app.core.database.entity.PaymentMethodRuleEntity
import com.trackly.app.core.database.entity.CategoryEntity
import com.trackly.app.core.database.entity.TransactionEntity

/**
 * 账本数据库。schema 导出到 app/schemas，以后每次改表都要写 Migration 并补迁移测试，
 * 绝不使用 fallbackToDestructiveMigration —— 记账数据不能丢。
 */
@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        CapturedPaymentEntity::class,
        MerchantRuleEntity::class,
        PaymentMethodRuleEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class TracklyDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun captureDao(): CaptureDao
    abstract fun ruleDao(): RuleDao

    companion object {
        const val NAME = "trackly.db"

        fun build(context: Context): TracklyDatabase =
            Room.databaseBuilder(context, TracklyDatabase::class.java, NAME)
                .addMigrations(*TracklyMigrations.all(context.applicationContext.resources))
                .addCallback(SeedCallback(context.applicationContext))
                .build()
    }
}
