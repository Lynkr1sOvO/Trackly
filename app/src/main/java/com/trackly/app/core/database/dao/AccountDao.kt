package com.trackly.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.trackly.app.core.database.entity.AccountEntity
import com.trackly.app.core.database.model.AccountWithBalance
import kotlinx.coroutines.flow.Flow

/** 余额 = 初始余额 + 收入 − 支出 − 转出 + 转入，全部由流水实时计算。 */
private const val WITH_BALANCE_SELECT = """
    SELECT a.*, a.initialBalance + COALESCE((
        SELECT SUM(CASE
            WHEN t.type = 'INCOME' AND t.accountId = a.id THEN t.amount
            WHEN t.type = 'EXPENSE' AND t.accountId = a.id THEN -t.amount
            WHEN t.type = 'TRANSFER' AND t.accountId = a.id THEN -t.amount
            WHEN t.type = 'TRANSFER' AND t.toAccountId = a.id THEN t.amount
            ELSE 0 END)
        FROM transactions t
        WHERE t.accountId = a.id OR t.toAccountId = a.id
    ), 0) AS balance
    FROM accounts a
"""

@Dao
interface AccountDao {
    @Insert
    suspend fun insert(account: AccountEntity): Long

    @Insert
    suspend fun insertAll(accounts: List<AccountEntity>)

    @Update
    suspend fun update(account: AccountEntity)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: Long): AccountEntity?

    @Query("SELECT * FROM accounts ORDER BY sortOrder, id")
    suspend fun getAll(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE isArchived = 0 ORDER BY sortOrder, id")
    fun observeActive(): Flow<List<AccountEntity>>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM accounts")
    suspend fun nextSortOrder(): Int

    @Query("$WITH_BALANCE_SELECT ORDER BY a.isArchived, a.sortOrder, a.id")
    fun observeWithBalance(): Flow<List<AccountWithBalance>>

    @Query("$WITH_BALANCE_SELECT WHERE a.id = :id")
    fun observeWithBalance(id: Long): Flow<AccountWithBalance?>
}
