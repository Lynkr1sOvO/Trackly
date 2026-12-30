package com.trackly.app.core.data

import com.trackly.app.core.database.dao.AccountDao
import com.trackly.app.core.database.dao.TransactionDao
import com.trackly.app.core.database.entity.AccountEntity
import com.trackly.app.core.database.model.AccountWithBalance
import kotlinx.coroutines.flow.Flow

class AccountRepository(
    private val accountDao: AccountDao,
    private val transactionDao: TransactionDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun observeActive(): Flow<List<AccountEntity>> = accountDao.observeActive()

    /** 全部账户（含已归档）及余额，未归档的排在前面。 */
    fun observeWithBalance(): Flow<List<AccountWithBalance>> = accountDao.observeWithBalance()

    fun observeWithBalance(id: Long): Flow<AccountWithBalance?> = accountDao.observeWithBalance(id)

    suspend fun get(id: Long): AccountEntity? = accountDao.getById(id)

    /** 新建或更新账户，返回 id。名称为空时抛出 [IllegalArgumentException]。 */
    suspend fun save(account: AccountEntity): Long {
        val name = account.name.trim()
        require(name.isNotEmpty()) { "account name is empty" }
        return if (account.id == 0L) {
            accountDao.insert(
                account.copy(name = name, sortOrder = accountDao.nextSortOrder(), createdAt = clock()),
            )
        } else {
            accountDao.update(account.copy(name = name))
            account.id
        }
    }

    suspend fun setArchived(id: Long, archived: Boolean) {
        val account = accountDao.getById(id) ?: return
        accountDao.update(account.copy(isArchived = archived))
    }

    suspend fun deleteIfUnused(id: Long): DeleteResult {
        val count = transactionDao.countForAccount(id)
        if (count > 0) return DeleteResult.InUse(count)
        accountDao.deleteById(id)
        return DeleteResult.Deleted
    }

    suspend fun recordCount(id: Long): Int = transactionDao.countForAccount(id)
}
