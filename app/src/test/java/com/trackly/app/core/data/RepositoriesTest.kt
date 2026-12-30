package com.trackly.app.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.trackly.app.R
import com.trackly.app.core.database.TracklyDatabase
import com.trackly.app.core.database.entity.AccountEntity
import com.trackly.app.core.database.entity.CategoryEntity
import com.trackly.app.core.model.AccountType
import com.trackly.app.core.model.CategoryType
import com.trackly.app.core.model.TransactionType
import com.trackly.app.core.util.DateRanges
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
class RepositoriesTest {
    private lateinit var db: TracklyDatabase
    private lateinit var transactions: TransactionRepository
    private lateinit var categories: CategoryRepository
    private lateinit var budgets: BudgetRepository
    private lateinit var messenger: AppMessenger
    private lateinit var alerts: BudgetAlerts

    private var cashId = 0L
    private var bankId = 0L
    private var foodId = 0L

    /** 本月中的某个时刻，保证落在 DateRanges.month(当前月) 里。 */
    private val now = DateRanges.month(YearMonth.now()).start + 3_600_000L

    @Before
    fun setUp() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, TracklyDatabase::class.java).allowMainThreadQueries().build()
        var clock = 1_000L
        transactions = TransactionRepository(db.transactionDao()) { clock++ }
        categories = CategoryRepository(db.categoryDao(), db.transactionDao())
        budgets = BudgetRepository(db.budgetDao())
        messenger = AppMessenger()
        alerts = BudgetAlerts(budgets, transactions, categories, messenger)

        cashId = db.accountDao().insert(
            AccountEntity(name = "现金", type = AccountType.CASH, iconKey = "cash", colorKey = "green", createdAt = 0),
        )
        bankId = db.accountDao().insert(
            AccountEntity(name = "银行卡", type = AccountType.DEBIT_CARD, iconKey = "card", colorKey = "indigo", createdAt = 0),
        )
        foodId = db.categoryDao().insert(
            CategoryEntity(name = "餐饮", type = CategoryType.EXPENSE, iconKey = "restaurant", colorKey = "orange"),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun expense(amount: Long, id: Long = 0) = TransactionInput(
        id = id,
        type = TransactionType.EXPENSE,
        amount = amount,
        accountId = cashId,
        categoryId = foodId,
        occurredAt = now,
    )

    @Test
    fun invalidInputIsRejected() = runTest {
        val zero = runCatching { transactions.save(expense(0)) }
        assertTrue(zero.exceptionOrNull() is IllegalArgumentException)

        val sameAccount = runCatching {
            transactions.save(
                TransactionInput(
                    type = TransactionType.TRANSFER,
                    amount = 100,
                    accountId = cashId,
                    toAccountId = cashId,
                    occurredAt = now,
                ),
            )
        }
        assertTrue(sameAccount.exceptionOrNull() is IllegalArgumentException)

        val noCategory = runCatching { transactions.save(expense(100).copy(categoryId = null)) }
        assertTrue(noCategory.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun saveNormalizesFieldsAndUpdateKeepsCreatedAt() = runTest {
        val id = transactions.save(expense(1_000).copy(toAccountId = bankId, note = "  午饭  "))
        val saved = requireNotNull(transactions.get(id))
        assertNull("支出不应带转入账户", saved.toAccountId)
        assertEquals("午饭", saved.note)

        transactions.save(expense(2_000, id = id))
        val updated = requireNotNull(transactions.get(id))
        assertEquals(2_000L, updated.amount)
        assertEquals(saved.createdAt, updated.createdAt)
        assertTrue(updated.updatedAt > saved.updatedAt)
    }

    @Test
    fun deleteThenRestoreBringsRecordBackWithSameId() = runTest {
        val id = transactions.save(expense(1_000))
        val deleted = requireNotNull(transactions.delete(id))
        assertNull(transactions.get(id))
        transactions.restore(deleted)
        assertEquals(1_000L, transactions.get(id)?.amount)
    }

    @Test
    fun totalBudgetIsKeptUnique() = runTest {
        budgets.setTotal(100_000)
        budgets.setTotal(200_000)
        val all = db.budgetDao().getAll()
        assertEquals(1, all.count { it.categoryId == null })
        assertEquals(200_000L, budgets.getTotal()?.amount)

        budgets.setForCategory(foodId, 30_000)
        budgets.setForCategory(foodId, 40_000)
        assertEquals(40_000L, budgets.getForCategory(foodId)?.amount)
        assertEquals(2, db.budgetDao().getAll().size)
    }

    @Test
    fun alertsWhenTotalBudgetCrossesWarningThenOver() = runTest {
        budgets.setTotal(100_000)
        transactions.save(expense(79_000))

        messenger.messages.test {
            val first = expense(2_000)
            val report = requireNotNull(alerts.beforeSave(first))
            transactions.save(first)
            report()
            val warning = awaitItem()
            assertEquals(R.string.alert_budget_total_warning, warning.text)
            assertEquals(listOf<Any>(81), warning.args)

            val second = expense(30_000)
            val report2 = requireNotNull(alerts.beforeSave(second))
            transactions.save(second)
            report2()
            val over = awaitItem()
            assertEquals(R.string.alert_budget_total_over, over.text)

            // 已经超支后再记一笔，不会重复提醒
            val third = expense(1_000)
            val report3 = requireNotNull(alerts.beforeSave(third))
            transactions.save(third)
            report3()
            expectNoEvents()
        }
    }

    @Test
    fun categoryBudgetAlertNamesTheCategory() = runTest {
        budgets.setForCategory(foodId, 10_000)
        messenger.messages.test {
            val input = expense(12_000)
            val report = requireNotNull(alerts.beforeSave(input))
            transactions.save(input)
            report()
            val message = awaitItem()
            assertEquals(R.string.alert_budget_category_over, message.text)
            assertEquals("餐饮", message.args.first())
        }
    }

    @Test
    fun noBudgetMeansNoObserverWork() = runTest {
        assertNull(alerts.beforeSave(expense(1_000)))
        assertNull(
            alerts.beforeSave(
                expense(1_000).copy(type = TransactionType.INCOME, occurredAt = LocalDate.now().toEpochDay()),
            ),
        )
    }

    // ---- 子分类 ----

    private suspend fun addSub(parentId: Long, name: String): Long =
        (categories.addSubcategory(parentId, name) as SaveCategoryResult.Saved).id

    @Test
    fun subcategoryIsKeptOnlyWhenItBelongsToTheCategory() = runTest {
        val lunch = addSub(foodId, "午餐")
        val transportId = db.categoryDao().insert(
            CategoryEntity(name = "交通", type = CategoryType.EXPENSE, iconKey = "bus", colorKey = "sky", sortOrder = 1),
        )
        val metro = addSub(transportId, "地铁")

        val kept = transactions.save(expense(2_800).copy(subcategoryId = lunch))
        assertEquals(lunch, transactions.get(kept)?.subcategoryId)
        assertEquals("午餐", db.transactionDao().getAllDetails().first { it.id == kept }.subcategoryName)

        // 子分类属于别的分类：忽略，记录仍记在餐饮下
        val mismatched = transactions.save(expense(1_000).copy(subcategoryId = metro))
        assertNull(transactions.get(mismatched)?.subcategoryId)

        // 转账没有分类，也就没有子分类
        val transfer = transactions.save(
            TransactionInput(
                type = TransactionType.TRANSFER,
                amount = 500,
                accountId = cashId,
                toAccountId = bankId,
                subcategoryId = lunch,
                occurredAt = now,
            ),
        )
        assertNull(transactions.get(transfer)?.subcategoryId)
    }

    @Test
    fun subcategoryNamesAreUniqueWithinTheirCategoryOnly() = runTest {
        addSub(foodId, "其他")
        assertEquals(SaveCategoryResult.DuplicateName, categories.addSubcategory(foodId, " 其他 "))
        assertEquals(SaveCategoryResult.EmptyName, categories.addSubcategory(foodId, "  "))
        val transportId = db.categoryDao().insert(
            CategoryEntity(name = "交通", type = CategoryType.EXPENSE, iconKey = "bus", colorKey = "sky", sortOrder = 1),
        )
        assertTrue(categories.addSubcategory(transportId, "其他") is SaveCategoryResult.Saved)
        // 子分类和顶层分类同名也没关系
        assertTrue(categories.addSubcategory(foodId, "交通") is SaveCategoryResult.Saved)
        assertTrue(categories.save(CategoryEntity(name = "午餐", type = CategoryType.EXPENSE, iconKey = "other", colorKey = "slate")) is SaveCategoryResult.Saved)
    }

    @Test
    fun topLevelListsDoNotIncludeSubcategories() = runTest {
        addSub(foodId, "午餐")
        categories.observeActive(CategoryType.EXPENSE).test {
            assertEquals(listOf("餐饮"), awaitItem().map { it.name })
        }
        categories.observeAll().test {
            assertEquals(listOf("餐饮"), awaitItem().map { it.name })
        }
        categories.observeSubcategories().test {
            assertEquals(mapOf(foodId to listOf("午餐")), awaitItem().mapValues { (_, list) -> list.map { it.name } })
        }
    }

    @Test
    fun savingSubcategoryEditsRenamesReordersAddsAndRemoves() = runTest {
        val breakfast = addSub(foodId, "早餐")
        val lunch = addSub(foodId, "午餐")
        val dinner = addSub(foodId, "晚餐")
        val record = transactions.save(expense(2_800).copy(subcategoryId = lunch))

        categories.saveSubcategories(
            foodId,
            listOf(
                SubcategoryDraft(dinner, "晚饭"),
                SubcategoryDraft(breakfast, "早餐"),
                SubcategoryDraft(-1, " 夜宵 "),
                SubcategoryDraft(-2, ""), // 空名称被忽略
            ),
        )

        val result = categories.subcategoriesOf(foodId)
        assertEquals(listOf("晚饭", "早餐", "夜宵"), result.map { it.name })
        assertEquals(listOf(0, 1, 2), result.map { it.sortOrder })
        assertEquals(listOf(dinner, breakfast), result.take(2).map { it.id })
        assertTrue(result.all { it.parentId == foodId && it.colorKey == "orange" && it.type == CategoryType.EXPENSE })
        // 删掉的“午餐”：记录还在，只是不再标注子分类
        assertNull(transactions.get(record)?.subcategoryId)
        assertEquals(foodId, transactions.get(record)?.categoryId)
    }

    @Test
    fun changingCategoryStyleIsCopiedToSubcategories() = runTest {
        addSub(foodId, "午餐")
        val food = requireNotNull(categories.get(foodId))
        categories.save(food.copy(colorKey = "teal", iconKey = "coffee"))
        val lunch = categories.subcategoriesOf(foodId).single()
        assertEquals("teal", lunch.colorKey)
        assertEquals("coffee", lunch.iconKey)
    }

    @Test
    fun deletingUnusedCategoryAlsoDeletesItsSubcategories() = runTest {
        addSub(foodId, "午餐")
        addSub(foodId, "晚餐")
        assertEquals(DeleteResult.Deleted, categories.deleteIfUnused(foodId))
        assertTrue(db.categoryDao().getAll().isEmpty())
    }

    @Test
    fun undoRestoresRecordEvenIfItsSubcategoryWasDeletedMeanwhile() = runTest {
        val lunch = addSub(foodId, "午餐")
        val id = transactions.save(expense(2_800).copy(subcategoryId = lunch))
        val deleted = requireNotNull(transactions.delete(id))
        categories.saveSubcategories(foodId, emptyList())
        transactions.restore(deleted)
        val restored = requireNotNull(transactions.get(id))
        assertNull(restored.subcategoryId)
        assertEquals(2_800L, restored.amount)
    }
}
