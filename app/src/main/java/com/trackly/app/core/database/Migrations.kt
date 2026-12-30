package com.trackly.app.core.database

import android.content.res.Resources
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 数据库迁移。SQL 必须与 app/schemas 里导出的新版本 schema 完全一致，否则 Room 打开数据库时会校验失败。
 * 每个迁移都要在 MigrationTest 里覆盖。
 */
object TracklyMigrations {
    fun all(resources: Resources): Array<Migration> = arrayOf(Migration1To2(resources), Migration2To3)
}

/** 1 → 2：记录可以带一个子分类；给预置分类补上默认子分类。 */
class Migration1To2(private val resources: Resources) : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE `transactions` ADD COLUMN `subcategoryId` INTEGER " +
                "REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_subcategoryId` ON `transactions` (`subcategoryId`)")
        DefaultData.insertSubcategoriesForExisting(db, resources)
    }
}

/** 2 → 3：识别到的付款，以及记住的“商户 → 分类”“支付方式 → 账户”规则。只加新表，不动旧数据。 */
object Migration2To3 : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `captured_payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`source` TEXT NOT NULL, `app` TEXT NOT NULL, `kind` TEXT NOT NULL, `type` TEXT NOT NULL, " +
                "`amount` INTEGER NOT NULL, " +
                "`merchant` TEXT NOT NULL, `method` TEXT NOT NULL, `occurredAt` INTEGER NOT NULL, " +
                "`capturedAt` INTEGER NOT NULL, `status` TEXT NOT NULL, `transactionId` INTEGER, " +
                "FOREIGN KEY(`transactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_captured_payments_status` ON `captured_payments` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_captured_payments_occurredAt` ON `captured_payments` (`occurredAt`)")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_captured_payments_transactionId` ON `captured_payments` (`transactionId`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `merchant_rules` (`merchant` TEXT NOT NULL, `categoryId` INTEGER NOT NULL, " +
                "`subcategoryId` INTEGER, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`merchant`), " +
                "FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`subcategoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_merchant_rules_categoryId` ON `merchant_rules` (`categoryId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_merchant_rules_subcategoryId` ON `merchant_rules` (`subcategoryId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `payment_method_rules` (`app` TEXT NOT NULL, `method` TEXT NOT NULL, " +
                "`accountId` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`app`, `method`), " +
                "FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_payment_method_rules_accountId` ON `payment_method_rules` (`accountId`)",
        )
    }
}
