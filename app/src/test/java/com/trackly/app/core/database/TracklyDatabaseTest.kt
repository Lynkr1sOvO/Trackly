package com.trackly.app.core.database

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trackly.app.core.database.entity.AccountEntity
import com.trackly.app.core.database.entity.CategoryEntity
import com.trackly.app.core.database.entity.TransactionEntity
import com.trackly.app.core.model.AccountType
import com.trackly.app.core.model.CategoryType
import com.trackly.app.core.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TracklyDatabaseTest {
    private lateinit var db: TracklyDatabase
    private val context: Context = ApplicationProvider.getApplicationContext()

    private var cashId = 0L
    private var creditId = 0L
    private var foodId = 0L
    private var salaryId = 0L

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(context, TracklyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        cashId = db.accountDao().insert(
            AccountEntity(
                name = "现金",
                type = AccountType.CASH,
                initialBalance = 100_000,
                iconKey = "cash",
                colorKey = "green",
                createdAt = 0,
            ),
        )
        creditId = db.accountDao().insert(
            AccountEntity(
                name = "信用卡",
                type = AccountType.CREDIT_CARD,
                initialBalance = -50_000,
                iconKey = "credit",
                colorKey = "sky",
                sortOrder = 1,
                createdAt = 0,
            ),
        )
        foodId = db.categoryDao().insert(
            CategoryEntity(name = "餐饮", type = CategoryType.EXPENSE, iconKey = "restaurant", colorKey = "orange"),
        )
        salaryId = db.categoryDao().insert(
            CategoryEntity(name = "工资", type = CategoryType.INCOME, iconKey = "salary", colorKey = "green"),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun record(
        type: TransactionType,
        amount: Long,
        at: Long,
        accountId: Long = cashId,
        toAccountId: Long? = null,
        categoryId: Long? = null,
        note: String = "",
    ): Long = db.transactionDao().insert(
        TransactionEntity(
            type = type,
            amount = amount,
            accountId = accountId,
            toAccountId = toAccountId,
            categoryId = categoryId,
            occurredAt = at,
            note = note,
            createdAt = at,
            updatedAt = at,
        ),
    )

    @Test
    fun balanceIsComputedFromInitialBalanceAndAllMovements() = runTest {
        record(TransactionType.INCOME, 50_000, at = 1, categoryId = salaryId)
        record(TransactionType.EXPENSE, 20_000, at = 2, categoryId = foodId)
        record(TransactionType.TRANSFER, 30_000, at = 3, accountId = cashId, toAccountId = creditId)
        record(TransactionType.EXPENSE, 5_000, at = 4, accountId = creditId, categoryId = foodId)

        val balances = db.accountDao().observeWithBalance().first().associate { it.account.id to it.balance }
        // 现金：1000 + 500 − 200 − 300 = 1000
        assertEquals(100_000L, balances[cashId])
        // 信用卡：−500 + 300 − 50 = −250
        assertEquals(-25_000L, balances[creditId])
    }

    @Test
    fun detailsAreJoinedAndNewestFirst() = runTest {
        record(TransactionType.EXPENSE, 1_000, at = 10, categoryId = foodId, note = "早餐")
        record(TransactionType.TRANSFER, 2_000, at = 20, toAccountId = creditId)
        record(TransactionType.EXPENSE, 3_000, at = 99, categoryId = foodId)

        val details = db.transactionDao().observeDetailsBetween(0, 50).first()
        assertEquals(listOf(20L, 10L), details.map { it.occurredAt })
        assertEquals("信用卡", details[0].toAccountName)
        assertEquals(null, details[0].categoryName)
        assertEquals("餐饮", details[1].categoryName)
        assertEquals("现金", details[1].accountName)
        assertEquals("早餐", details[1].note)
    }

    @Test
    fun typeTotalsExcludeTransfers() = runTest {
        record(TransactionType.EXPENSE, 1_000, at = 1, categoryId = foodId)
        record(TransactionType.EXPENSE, 2_000, at = 2, categoryId = foodId)
        record(TransactionType.INCOME, 9_000, at = 3, categoryId = salaryId)
        record(TransactionType.TRANSFER, 50_000, at = 4, toAccountId = creditId)

        val totals = db.transactionDao().observeTypeTotals(0, 100).first().associate { it.type to it.total }
        assertEquals(mapOf(TransactionType.EXPENSE to 3_000L, TransactionType.INCOME to 9_000L), totals)
    }

    @Test
    fun categoryTotalsAreGroupedAndSortedByAmount() = runTest {
        val travelId = db.categoryDao().insert(
            CategoryEntity(name = "旅行", type = CategoryType.EXPENSE, iconKey = "travel", colorKey = "lime"),
        )
        record(TransactionType.EXPENSE, 1_000, at = 1, categoryId = foodId)
        record(TransactionType.EXPENSE, 1_500, at = 2, categoryId = foodId)
        record(TransactionType.EXPENSE, 9_000, at = 3, categoryId = travelId)

        val totals = db.transactionDao().observeCategoryTotals(TransactionType.EXPENSE, 0, 100).first()
        assertEquals(listOf(travelId, foodId), totals.map { it.categoryId })
        assertEquals(2_500L, totals[1].total)
        assertEquals(2, totals[1].count)
    }

    @Test
    fun expenseSumsForBudgets() = runTest {
        record(TransactionType.EXPENSE, 1_000, at = 1, categoryId = foodId)
        record(TransactionType.EXPENSE, 2_000, at = 2, categoryId = foodId)
        record(TransactionType.INCOME, 9_000, at = 3, categoryId = salaryId)

        assertEquals(3_000L, db.transactionDao().sumExpense(0, 100))
        assertEquals(1_000L, db.transactionDao().sumExpense(0, 2))
        assertEquals(3_000L, db.transactionDao().sumExpenseForCategory(foodId, 0, 100))
        assertEquals(0L, db.transactionDao().sumExpenseForCategory(salaryId, 0, 100))
    }

    @Test
    fun accountWithRecordsCannotBeDeleted() = runTest {
        record(TransactionType.EXPENSE, 1_000, at = 1, categoryId = foodId)
        val result = runCatching { db.accountDao().deleteById(cashId) }
        assertTrue("应当被外键阻止", result.exceptionOrNull() is SQLiteException)
        assertEquals(1, db.transactionDao().countForAccount(cashId))
    }

    @Test
    fun seedCallbackCreatesDefaultCategoriesAndAccounts() = runTest {
        val seeded = Room.inMemoryDatabaseBuilder(context, TracklyDatabase::class.java)
            .addCallback(SeedCallback(context))
            .allowMainThreadQueries()
            .build()
        try {
            val all = seeded.categoryDao().getAll()
            val categories = all.filter { it.parentId == null }
            assertEquals(12, categories.count { it.type == CategoryType.EXPENSE })
            assertEquals(6, categories.count { it.type == CategoryType.INCOME })
            // 预置子分类都挂在同类型的顶层分类下
            val subcategories = all.filter { it.parentId != null }
            assertTrue(subcategories.isNotEmpty())
            val byId = categories.associateBy { it.id }
            assertTrue(subcategories.all { byId[it.parentId]?.type == it.type })
            assertEquals(4, seeded.accountDao().getAll().size)
        } finally {
            seeded.close()
        }
    }
}
