package com.trackly.app.core.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trackly.app.R
import com.trackly.app.core.capture.CaptureSource
import com.trackly.app.core.capture.CaptureStatus
import com.trackly.app.core.capture.PageKind
import com.trackly.app.core.capture.PaymentApp
import com.trackly.app.core.database.entity.CapturedPaymentEntity
import com.trackly.app.core.database.entity.MerchantRuleEntity
import com.trackly.app.core.database.entity.PaymentMethodRuleEntity
import com.trackly.app.core.model.CategoryType
import com.trackly.app.core.model.TransactionType
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * 用导出的旧版本 schema 建出和当时的 App 一模一样的数据库，写入数据后用当前代码打开：
 * Room 会执行迁移并逐表校验结构，SQL 写错时打开就会失败。
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "zh-rCN")
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "migration-test.db"

    @After
    fun tearDown() {
        context.deleteDatabase(name)
    }

    @Test
    fun migrate1To2KeepsRecordsAndAddsDefaultSubcategories() = runBlocking {
        createDatabase(version = 1) { db ->
            // 预置分类：餐饮被用户改过名字，但图标没变；宠物是用户自己加的
            val food = db.insertCategory("吃饭", "EXPENSE", "restaurant", "orange", sortOrder = 0)
            db.insertCategory("交通", "EXPENSE", "bus", "sky", sortOrder = 1)
            val pets = db.insertCategory("宠物", "EXPENSE", "pets", "amber", sortOrder = 2)
            db.insertCategory("工资", "INCOME", "salary", "green", sortOrder = 0)
            db.insertCategory("红包", "INCOME", "red_packet", "coral", sortOrder = 1)
            val cash = db.insert(
                "accounts",
                null,
                ContentValues().apply {
                    put("name", "现金")
                    put("type", "CASH")
                    put("initialBalance", 0L)
                    put("currency", "CNY")
                    put("iconKey", "cash")
                    put("colorKey", "green")
                    put("includeInNetWorth", 1)
                    put("isArchived", 0)
                    put("sortOrder", 0)
                    put("createdAt", 1L)
                },
            )
            for ((category, amount) in listOf(food to 2_800L, pets to 5_000L)) {
                db.insert(
                    "transactions",
                    null,
                    ContentValues().apply {
                        put("type", "EXPENSE")
                        put("amount", amount)
                        put("accountId", cash)
                        put("categoryId", category)
                        put("occurredAt", 100L)
                        put("note", "午饭")
                        put("createdAt", 100L)
                        put("updatedAt", 100L)
                    },
                )
            }
        }

        val db = openCurrent()
        try {
            val categories = db.categoryDao().getAll()
            fun subcategoryNames(parent: String) =
                categories.first { it.name == parent && it.parentId == null }.let { parentRow ->
                    categories.filter { it.parentId == parentRow.id }.sortedBy { it.sortOrder }.map { it.name }
                }
            val resources = context.resources
            assertEquals(resources.getStringArray(R.array.seed_sub_food).toList(), subcategoryNames("吃饭"))
            assertEquals(resources.getStringArray(R.array.seed_sub_transport).toList(), subcategoryNames("交通"))
            assertEquals(resources.getStringArray(R.array.seed_sub_salary).toList(), subcategoryNames("工资"))
            assertTrue("自建分类不加子分类", subcategoryNames("宠物").isEmpty())
            assertTrue("预置里本来就没有子分类的保持原样", subcategoryNames("红包").isEmpty())
            // 子分类沿用父分类的类型和颜色
            val lunch = categories.first { it.name == "午餐" }
            assertEquals(CategoryType.EXPENSE, lunch.type)
            assertEquals("orange", lunch.colorKey)

            // 旧记录原样保留，还没有子分类
            val records = db.transactionDao().getAll()
            assertEquals(listOf(2_800L, 5_000L), records.map { it.amount })
            assertTrue(records.all { it.subcategoryId == null })

            // 新加的列带着外键：给记录标上子分类，删掉子分类后记录只是不再标注
            val record = records.first()
            db.transactionDao().update(record.copy(subcategoryId = lunch.id))
            assertEquals("午餐", db.transactionDao().getAllDetails().first { it.id == record.id }.subcategoryName)
            db.categoryDao().deleteById(lunch.id)
            assertNull(db.transactionDao().getById(record.id)?.subcategoryId)
        } finally {
            db.close()
        }
    }

    @Test
    fun migrate2To3AddsCaptureTablesAndKeepsRecords() = runBlocking {
        createDatabase(version = 2) { db ->
            val food = db.insertCategory("餐饮", "EXPENSE", "restaurant", "orange", sortOrder = 0)
            val cash = db.insertAccount("现金")
            db.insert(
                "transactions",
                null,
                ContentValues().apply {
                    put("type", "EXPENSE")
                    put("amount", 2_800L)
                    put("accountId", cash)
                    put("categoryId", food)
                    put("occurredAt", 100L)
                    put("note", "")
                    put("createdAt", 100L)
                    put("updatedAt", 100L)
                },
            )
        }

        val db = openCurrent()
        try {
            val record = db.transactionDao().getAll().single()
            assertEquals(2_800L, record.amount)
            val food = db.categoryDao().getAll().first { it.name == "餐饮" }

            val captureId = db.captureDao().insert(
                CapturedPaymentEntity(
                    source = CaptureSource.SCREENSHOT,
                    app = PaymentApp.WECHAT,
                    kind = PageKind.BILL_DETAIL,
                    type = TransactionType.EXPENSE,
                    amount = 2_800,
                    merchant = "瑞幸咖啡",
                    occurredAt = 100,
                    capturedAt = 100,
                    status = CaptureStatus.RECORDED,
                    transactionId = record.id,
                ),
            )
            db.ruleDao().upsertMerchantRule(MerchantRuleEntity("瑞幸咖啡", food.id, null, 1))
            db.ruleDao().upsertMethodRule(PaymentMethodRuleEntity(PaymentApp.WECHAT, "零钱", record.accountId, 1))
            assertEquals(food.id, db.ruleDao().merchantRule("瑞幸咖啡")?.categoryId)

            // 新表的外键也生效：删掉记录后，识别记录只是不再关联它
            db.transactionDao().deleteById(record.id)
            assertNull(db.captureDao().getById(captureId)?.transactionId)
        } finally {
            db.close()
        }
    }

    @Test
    fun freshInstallSeedsSubcategories() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, TracklyDatabase::class.java)
            .addCallback(SeedCallback(context))
            .allowMainThreadQueries()
            .build()
        try {
            val categories = db.categoryDao().getAll()
            val food = categories.first { it.iconKey == "restaurant" && it.parentId == null }
            val children = categories.filter { it.parentId == food.id }
            assertEquals(context.resources.getStringArray(R.array.seed_sub_food).toList(), children.map { it.name })
            // 记账页和分类管理只看顶层分类
            val active = db.categoryDao().getAll().filter { it.parentId == null && it.type == CategoryType.EXPENSE }
            assertEquals(12, active.size)
        } finally {
            db.close()
        }
    }

    /** 按 app/schemas 里导出的 schema 建库（单元测试的工作目录是 app 模块）。 */
    private fun createDatabase(version: Int, fill: (SQLiteDatabase) -> Unit) {
        val schema = Json.parseToJsonElement(
            File("schemas/com.trackly.app.core.database.TracklyDatabase/$version.json").readText(),
        ).jsonObject.getValue("database").jsonObject
        val file = context.getDatabasePath(name).apply {
            parentFile?.mkdirs()
            delete()
        }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            schema.getValue("entities").jsonArray.forEach { element ->
                val entity = element.jsonObject
                val table = entity.getValue("tableName").jsonPrimitive.content
                db.execSQL(entity.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                entity["indices"]?.jsonArray?.forEach { index ->
                    db.execSQL(index.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
            schema.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
            fill(db)
            db.version = version
        }
    }

    private fun openCurrent(): TracklyDatabase =
        Room.databaseBuilder(context, TracklyDatabase::class.java, name)
            .addMigrations(*TracklyMigrations.all(context.resources))
            .allowMainThreadQueries()
            .build()

    private fun SQLiteDatabase.insertAccount(name: String): Long =
        insert(
            "accounts",
            null,
            ContentValues().apply {
                put("name", name)
                put("type", "CASH")
                put("initialBalance", 0L)
                put("currency", "CNY")
                put("iconKey", "cash")
                put("colorKey", "green")
                put("includeInNetWorth", 1)
                put("isArchived", 0)
                put("sortOrder", 0)
                put("createdAt", 1L)
            },
        )

    private fun SQLiteDatabase.insertCategory(name: String, type: String, iconKey: String, colorKey: String, sortOrder: Int): Long =
        insert(
            "categories",
            null,
            ContentValues().apply {
                put("name", name)
                put("type", type)
                put("iconKey", iconKey)
                put("colorKey", colorKey)
                put("sortOrder", sortOrder)
                put("isArchived", 0)
            },
        )
}
