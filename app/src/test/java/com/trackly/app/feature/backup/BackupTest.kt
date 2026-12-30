package com.trackly.app.feature.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trackly.app.core.database.TracklyDatabase
import com.trackly.app.core.database.entity.AccountEntity
import com.trackly.app.core.database.entity.BudgetEntity
import com.trackly.app.core.capture.PaymentApp
import com.trackly.app.core.database.entity.CategoryEntity
import com.trackly.app.core.database.entity.MerchantRuleEntity
import com.trackly.app.core.database.entity.PaymentMethodRuleEntity
import com.trackly.app.core.database.entity.TransactionEntity
import com.trackly.app.core.model.AccountType
import com.trackly.app.core.model.CategoryType
import com.trackly.app.core.model.TransactionType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "zh-rCN")
class BackupTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var source: TracklyDatabase
    private lateinit var target: TracklyDatabase

    private fun newDb() = Room.inMemoryDatabaseBuilder(context, TracklyDatabase::class.java).allowMainThreadQueries().build()

    @Before
    fun setUp() = runTest {
        source = newDb()
        target = newDb()
        val cash = source.accountDao().insert(
            AccountEntity(name = "现金", type = AccountType.CASH, initialBalance = 10_000, iconKey = "cash", colorKey = "green", createdAt = 1),
        )
        val card = source.accountDao().insert(
            AccountEntity(name = "信用卡", type = AccountType.CREDIT_CARD, initialBalance = -5_000, iconKey = "credit", colorKey = "violet", isArchived = true, createdAt = 2),
        )
        val food = source.categoryDao().insert(
            CategoryEntity(name = "餐饮", type = CategoryType.EXPENSE, iconKey = "restaurant", colorKey = "orange"),
        )
        val lunch = source.categoryDao().insert(
            CategoryEntity(name = "午餐", type = CategoryType.EXPENSE, iconKey = "restaurant", colorKey = "orange", parentId = food),
        )
        source.categoryDao().insert(
            CategoryEntity(name = "晚餐", type = CategoryType.EXPENSE, iconKey = "restaurant", colorKey = "orange", sortOrder = 1, parentId = food),
        )
        source.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amount = 2_850,
                accountId = cash,
                categoryId = food,
                subcategoryId = lunch,
                occurredAt = 10,
                note = "午饭, \"加蛋\"",
                createdAt = 10,
                updatedAt = 11,
            ),
        )
        source.transactionDao().insert(
            TransactionEntity(type = TransactionType.TRANSFER, amount = 1_000, accountId = cash, toAccountId = card, occurredAt = 20, createdAt = 20, updatedAt = 20),
        )
        source.budgetDao().insert(BudgetEntity(categoryId = null, amount = 300_000))
        source.budgetDao().insert(BudgetEntity(categoryId = food, amount = 80_000))
        source.ruleDao().upsertMerchantRule(MerchantRuleEntity("瑞幸咖啡", food, lunch, updatedAt = 5))
        source.ruleDao().upsertMethodRule(PaymentMethodRuleEntity(PaymentApp.WECHAT, "零钱", cash, updatedAt = 5))
    }

    @After
    fun tearDown() {
        source.close()
        target.close()
    }

    @Test
    fun exportThenRestoreReproducesAllData() = runTest {
        val exporter = BackupManager(context, source, "test")
        val text = exporter.encode(exporter.createBackup())

        // 目标库里先放一些会被替换掉的数据，包括带子分类的分类（要先删子分类才能删父分类）
        target.accountDao().insert(AccountEntity(name = "旧账户", type = AccountType.OTHER, iconKey = "", colorKey = "", createdAt = 0))
        val oldParent = target.categoryDao().insert(CategoryEntity(name = "旧分类", type = CategoryType.EXPENSE, iconKey = "", colorKey = ""))
        target.categoryDao().insert(CategoryEntity(name = "旧子类", type = CategoryType.EXPENSE, iconKey = "", colorKey = "", parentId = oldParent))

        val importer = BackupManager(context, target, "test")
        importer.restore(importer.decode(text))

        assertEquals(source.accountDao().getAll(), target.accountDao().getAll())
        assertEquals(source.categoryDao().getAll(), target.categoryDao().getAll())
        assertEquals(source.transactionDao().getAll(), target.transactionDao().getAll())
        assertEquals("午餐", target.transactionDao().getAllDetails().first { it.type == TransactionType.EXPENSE }.subcategoryName)
        assertEquals(source.ruleDao().allMerchantRules(), target.ruleDao().allMerchantRules())
        assertEquals(source.ruleDao().allMethodRules(), target.ruleDao().allMethodRules())
        assertEquals(source.budgetDao().getAll().sortedBy { it.id }, target.budgetDao().getAll().sortedBy { it.id })
        assertTrue("恢复前应保存安全备份", importer.safetyCopies().isNotEmpty())
    }

    @Test
    fun rejectsForeignFilesAndBrokenReferences() = runTest {
        val manager = BackupManager(context, source, "test")
        expectInvalid { manager.decode("""{"hello":"world"}""") }
        expectInvalid { manager.decode("not json at all") }

        val backup = manager.createBackup()
        expectInvalid { manager.decode(manager.encode(backup.copy(format = "other-app"))) }
        expectInvalid { manager.decode(manager.encode(backup.copy(version = 99))) }
        val dangling = backup.copy(transactions = backup.transactions.map { it.copy(accountId = 999) })
        expectInvalid { manager.decode(manager.encode(dangling)) }
        val badType = backup.copy(accounts = backup.accounts.map { it.copy(type = "SPACESHIP") })
        expectInvalid { manager.decode(manager.encode(badType)) }
    }

    @Test
    fun rejectsSubcategoriesThatDoNotFit() = runTest {
        val manager = BackupManager(context, source, "test")
        val backup = manager.createBackup()
        val food = backup.categories.first { it.name == "餐饮" }
        val lunch = backup.categories.first { it.name == "午餐" }
        val other = CategoryDto(id = 99, name = "交通", type = "EXPENSE", iconKey = "bus", colorKey = "sky")
        val metro = CategoryDto(id = 100, name = "地铁", type = "EXPENSE", iconKey = "bus", colorKey = "sky", parentId = 99)
        val withTransport = backup.copy(categories = backup.categories + other + metro)
        // 记录的子分类属于另一个分类
        expectInvalid {
            manager.decode(manager.encode(withTransport.copy(transactions = withTransport.transactions.map { it.copy(subcategoryId = it.subcategoryId?.let { 100L }) })))
        }
        // 转账带子分类
        expectInvalid {
            manager.decode(manager.encode(backup.copy(transactions = backup.transactions.map { it.copy(subcategoryId = lunch.id) })))
        }
        // 记录直接记在子分类上
        expectInvalid {
            manager.decode(manager.encode(backup.copy(transactions = backup.transactions.map { if (it.categoryId == food.id) it.copy(categoryId = lunch.id, subcategoryId = null) else it })))
        }
        // 子分类下面再挂子分类
        val nested = CategoryDto(id = 101, name = "加餐", type = "EXPENSE", iconKey = "restaurant", colorKey = "orange", parentId = lunch.id)
        expectInvalid { manager.decode(manager.encode(backup.copy(categories = backup.categories + nested))) }
        // 子分类和父分类类型不同
        val wrongType = CategoryDto(id = 102, name = "奖金", type = "INCOME", iconKey = "bonus", colorKey = "amber", parentId = food.id)
        expectInvalid { manager.decode(manager.encode(backup.copy(categories = backup.categories + wrongType))) }
    }

    @Test
    fun rejectsRulesThatPointNowhere() = runTest {
        val manager = BackupManager(context, source, "test")
        val backup = manager.createBackup()
        val lunch = backup.categories.first { it.name == "午餐" }
        expectInvalid {
            manager.decode(manager.encode(backup.copy(merchantRules = listOf(MerchantRuleDto("x", categoryId = 999)))))
        }
        expectInvalid {
            // 规则只能指向顶层分类
            manager.decode(manager.encode(backup.copy(merchantRules = listOf(MerchantRuleDto("x", categoryId = lunch.id)))))
        }
        expectInvalid {
            manager.decode(manager.encode(backup.copy(paymentMethodRules = listOf(PaymentMethodRuleDto("WECHAT", "零钱", 999)))))
        }
        expectInvalid {
            manager.decode(manager.encode(backup.copy(paymentMethodRules = listOf(PaymentMethodRuleDto("PAYPAL", "", 1)))))
        }
        expectInvalid {
            // 同一个商户出现两次
            manager.decode(manager.encode(backup.copy(merchantRules = backup.merchantRules + backup.merchantRules)))
        }
    }

    @Test
    fun readsVersionTwoBackupsWithoutRules() = runTest {
        val manager = BackupManager(context, source, "test")
        val v2 = manager.createBackup().copy(version = 2, merchantRules = emptyList(), paymentMethodRules = emptyList())
        val text = manager.encode(v2)
            .replace(",\"merchantRules\":[]", "")
            .replace(",\"paymentMethodRules\":[]", "")
        assertTrue(!text.contains("Rules"))
        val importer = BackupManager(context, target, "test")
        importer.restore(importer.decode(text))
        assertEquals(source.transactionDao().getAll(), target.transactionDao().getAll())
        assertTrue(target.ruleDao().allMerchantRules().isEmpty())
    }

    @Test
    fun readsVersionOneBackupsWithoutSubcategories() = runTest {
        val manager = BackupManager(context, source, "test")
        val current = manager.createBackup()
        // 旧版本备份：没有子分类，记录上也没有 subcategoryId 字段
        val v1 = current.copy(
            version = 1,
            categories = current.categories.filter { it.parentId == null },
            transactions = current.transactions.map { it.copy(subcategoryId = null) },
            merchantRules = emptyList(),
            paymentMethodRules = emptyList(),
        )
        val text = manager.encode(v1)
            .replace(",\"subcategoryId\":null", "")
            .replace(",\"merchantRules\":[]", "")
            .replace(",\"paymentMethodRules\":[]", "")
        assertTrue(!text.contains("subcategoryId"))

        val importer = BackupManager(context, target, "test")
        importer.restore(importer.decode(text))
        assertEquals(1, target.categoryDao().getAll().size)
        assertTrue(target.transactionDao().getAll().all { it.subcategoryId == null })
    }

    @Test
    fun failedRestoreLeavesCurrentDataUntouched() = runTest {
        val manager = BackupManager(context, source, "test")
        val before = source.transactionDao().getAll()
        val broken = manager.createBackup().let { it.copy(transactions = it.transactions.map { t -> t.copy(categoryId = 12345) }) }
        expectInvalid { manager.restore(broken) }
        assertEquals(before, source.transactionDao().getAll())
    }

    @Test
    fun csvHasBomCrlfAndEscapedFields() = runTest {
        val csv = CsvExporter(context, source.transactionDao())
            .buildCsv(source.transactionDao().getAllDetails(), ZoneId.of("UTC"))
        assertTrue("UTF-8 BOM 让 Excel 正确识别中文", csv.startsWith(UTF8_BOM + "日期,时间,类型,金额"))
        val lines = csv.removePrefix(UTF8_BOM).split("\r\n").filter { it.isNotEmpty() }
        assertEquals(3, lines.size)
        val date = LocalDateTime.of(1970, 1, 1, 0, 0).toLocalDate().toString()
        assertEquals("$date,00:00,支出,-28.50,餐饮,午餐,现金,,\"午饭, \"\"加蛋\"\"\"", lines[1])
        assertEquals("$date,00:00,转账,10.00,,,现金,信用卡,", lines[2])
    }

    @Test
    fun csvGuardsAgainstFormulas() {
        assertEquals("'=SUM(A1)", Csv.escape("=SUM(A1)"))
        assertEquals("-28.50", Csv.escape("-28.50", guardFormula = false))
        assertEquals("\"a,b\"", Csv.escape("a,b"))
        assertEquals("plain", Csv.escape("plain"))
    }

    private suspend fun expectInvalid(block: suspend () -> Unit) {
        val error = runCatching { block() }.exceptionOrNull()
        assertTrue("应当抛出 InvalidBackupException，实际：$error", error is InvalidBackupException)
    }
}
