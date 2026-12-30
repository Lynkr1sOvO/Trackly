package com.trackly.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.trackly.app.core.database.entity.BudgetEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class BudgetDao {
    @Query("SELECT * FROM budgets")
    abstract fun observeAll(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets")
    abstract suspend fun getAll(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE categoryId IS NULL LIMIT 1")
    abstract suspend fun getTotal(): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE categoryId = :categoryId LIMIT 1")
    abstract suspend fun getForCategory(categoryId: Long): BudgetEntity?

    @Insert
    abstract suspend fun insert(budget: BudgetEntity): Long

    @Insert
    abstract suspend fun insertAll(budgets: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE categoryId IS NULL")
    abstract suspend fun deleteTotal()

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId")
    abstract suspend fun deleteForCategory(categoryId: Long)

    @Query("DELETE FROM budgets")
    abstract suspend fun deleteAll()

    /** 总预算只保留一条（SQLite 的唯一索引允许多个 NULL，所以在这里保证）。 */
    @Transaction
    open suspend fun replaceTotal(amount: Long) {
        deleteTotal()
        insert(BudgetEntity(categoryId = null, amount = amount))
    }

    @Transaction
    open suspend fun replaceForCategory(categoryId: Long, amount: Long) {
        deleteForCategory(categoryId)
        insert(BudgetEntity(categoryId = categoryId, amount = amount))
    }
}
