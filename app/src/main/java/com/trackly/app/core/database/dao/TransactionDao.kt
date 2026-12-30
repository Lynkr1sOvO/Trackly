package com.trackly.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.trackly.app.core.database.entity.TransactionEntity
import com.trackly.app.core.database.model.AmountAt
import com.trackly.app.core.database.model.CategoryTotal
import com.trackly.app.core.database.model.SubcategoryUsage
import com.trackly.app.core.database.model.TransactionDetail
import com.trackly.app.core.database.model.TypeTotal
import com.trackly.app.core.model.TransactionType
import kotlinx.coroutines.flow.Flow

private const val DETAIL_SELECT = """
    SELECT t.id, t.type, t.amount, t.accountId, t.toAccountId, t.categoryId, t.occurredAt, t.note,
           c.name AS categoryName, c.iconKey AS categoryIconKey, c.colorKey AS categoryColorKey,
           a.name AS accountName, ta.name AS toAccountName,
           t.subcategoryId, s.name AS subcategoryName
    FROM transactions t
    INNER JOIN accounts a ON a.id = t.accountId
    LEFT JOIN accounts ta ON ta.id = t.toAccountId
    LEFT JOIN categories c ON c.id = t.categoryId
    LEFT JOIN categories s ON s.id = t.subcategoryId
"""

@Dao
interface TransactionDao {
    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    @Insert
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions ORDER BY occurredAt, id")
    suspend fun getAll(): List<TransactionEntity>

    @Query("$DETAIL_SELECT ORDER BY t.occurredAt, t.id")
    suspend fun getAllDetails(): List<TransactionDetail>

    @Query("$DETAIL_SELECT WHERE t.occurredAt >= :start AND t.occurredAt < :end ORDER BY t.occurredAt DESC, t.id DESC")
    fun observeDetailsBetween(start: Long, end: Long): Flow<List<TransactionDetail>>

    @Query("$DETAIL_SELECT WHERE t.accountId = :accountId OR t.toAccountId = :accountId ORDER BY t.occurredAt DESC, t.id DESC")
    fun observeDetailsForAccount(accountId: Long): Flow<List<TransactionDetail>>

    @Query(
        "$DETAIL_SELECT WHERE t.categoryId = :categoryId AND t.occurredAt >= :start AND t.occurredAt < :end " +
            "ORDER BY t.occurredAt DESC, t.id DESC",
    )
    fun observeDetailsForCategory(categoryId: Long, start: Long, end: Long): Flow<List<TransactionDetail>>

    @Query(
        """
        SELECT type, SUM(amount) AS total FROM transactions
        WHERE occurredAt >= :start AND occurredAt < :end AND type != 'TRANSFER'
        GROUP BY type
        """,
    )
    fun observeTypeTotals(start: Long, end: Long): Flow<List<TypeTotal>>

    @Query(
        """
        SELECT t.categoryId AS categoryId, c.name AS name, c.iconKey AS iconKey, c.colorKey AS colorKey,
               SUM(t.amount) AS total, COUNT(*) AS count
        FROM transactions t
        INNER JOIN categories c ON c.id = t.categoryId
        WHERE t.type = :type AND t.occurredAt >= :start AND t.occurredAt < :end
        GROUP BY t.categoryId
        ORDER BY total DESC, c.sortOrder
        """,
    )
    fun observeCategoryTotals(type: TransactionType, start: Long, end: Long): Flow<List<CategoryTotal>>

    @Query("SELECT occurredAt, amount FROM transactions WHERE type = :type AND occurredAt >= :start AND occurredAt < :end")
    fun observeAmounts(type: TransactionType, start: Long, end: Long): Flow<List<AmountAt>>

    @Query(
        "SELECT COALESCE(SUM(amount), 0) FROM transactions " +
            "WHERE type = 'EXPENSE' AND occurredAt >= :start AND occurredAt < :end",
    )
    suspend fun sumExpense(start: Long, end: Long): Long

    @Query(
        "SELECT COALESCE(SUM(amount), 0) FROM transactions " +
            "WHERE type = 'EXPENSE' AND categoryId = :categoryId AND occurredAt >= :start AND occurredAt < :end",
    )
    suspend fun sumExpenseForCategory(categoryId: Long, start: Long, end: Long): Long

    @Query("SELECT COUNT(*) FROM transactions WHERE accountId = :accountId OR toAccountId = :accountId")
    suspend fun countForAccount(accountId: Long): Int

    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :categoryId")
    suspend fun countForCategory(categoryId: Long): Int

    /** 时间在 [from, to] 之间、同收支同金额的记录，最近的在前。用于“可能重复”提示。 */
    @Query(
        "SELECT * FROM transactions WHERE type = :type AND amount = :amount " +
            "AND occurredAt BETWEEN :from AND :to ORDER BY ABS(occurredAt - :around) LIMIT 1",
    )
    suspend fun findNear(type: TransactionType, amount: Long, from: Long, to: Long, around: Long): TransactionEntity?

    /** 某个顶层分类下，每个子分类被多少笔记录用到（没用到的不返回）。 */
    @Query(
        "SELECT subcategoryId, COUNT(*) AS count FROM transactions " +
            "WHERE categoryId = :categoryId AND subcategoryId IS NOT NULL GROUP BY subcategoryId",
    )
    suspend fun subcategoryUsage(categoryId: Long): List<SubcategoryUsage>

    @Query("SELECT EXISTS(SELECT 1 FROM categories WHERE id = :subcategoryId AND parentId = :categoryId)")
    suspend fun isSubcategoryOf(subcategoryId: Long, categoryId: Long): Boolean
}
