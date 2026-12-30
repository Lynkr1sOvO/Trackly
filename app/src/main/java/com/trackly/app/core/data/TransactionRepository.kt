package com.trackly.app.core.data

import com.trackly.app.core.database.dao.TransactionDao
import com.trackly.app.core.database.entity.TransactionEntity
import com.trackly.app.core.database.model.AmountAt
import com.trackly.app.core.database.model.CategoryTotal
import com.trackly.app.core.database.model.TransactionDetail
import com.trackly.app.core.model.TransactionType
import com.trackly.app.core.util.AmountExpression
import com.trackly.app.core.util.TimeRange
import kotlinx.coroutines.flow.Flow

/** 新建或修改一笔记录时的输入。[id] 为 0 表示新建。 */
data class TransactionInput(
    val id: Long = 0,
    val type: TransactionType,
    val amount: Long,
    val accountId: Long,
    val toAccountId: Long? = null,
    val categoryId: Long? = null,
    val occurredAt: Long,
    val note: String = "",
    /** 可选的子分类；不属于 [categoryId] 的会在保存时被忽略。 */
    val subcategoryId: Long? = null,
)

class TransactionRepository(
    private val transactionDao: TransactionDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun observeDetails(range: TimeRange): Flow<List<TransactionDetail>> =
        transactionDao.observeDetailsBetween(range.start, range.endExclusive)

    fun observeDetailsForAccount(accountId: Long): Flow<List<TransactionDetail>> =
        transactionDao.observeDetailsForAccount(accountId)

    fun observeDetailsForCategory(categoryId: Long, range: TimeRange): Flow<List<TransactionDetail>> =
        transactionDao.observeDetailsForCategory(categoryId, range.start, range.endExclusive)

    fun observeCategoryTotals(type: TransactionType, range: TimeRange): Flow<List<CategoryTotal>> =
        transactionDao.observeCategoryTotals(type, range.start, range.endExclusive)

    fun observeAmounts(type: TransactionType, range: TimeRange): Flow<List<AmountAt>> =
        transactionDao.observeAmounts(type, range.start, range.endExclusive)

    suspend fun get(id: Long): TransactionEntity? = transactionDao.getById(id)

    suspend fun sumExpense(range: TimeRange): Long = transactionDao.sumExpense(range.start, range.endExclusive)

    suspend fun sumExpenseForCategory(categoryId: Long, range: TimeRange): Long =
        transactionDao.sumExpenseForCategory(categoryId, range.start, range.endExclusive)

    /** 保存（新建或更新），返回记录 id。输入不合法时抛出 [IllegalArgumentException]。 */
    suspend fun save(input: TransactionInput): Long {
        validate(input)
        val now = clock()
        val categoryId = input.categoryId.takeIf { input.type != TransactionType.TRANSFER }
        val normalized = input.copy(
            toAccountId = input.toAccountId.takeIf { input.type == TransactionType.TRANSFER },
            categoryId = categoryId,
            subcategoryId = validSubcategory(input.subcategoryId, categoryId),
            note = input.note.trim(),
        )
        return if (normalized.id == 0L) {
            transactionDao.insert(normalized.toEntity(createdAt = now, updatedAt = now))
        } else {
            val existing = requireNotNull(transactionDao.getById(normalized.id)) { "record ${normalized.id} not found" }
            transactionDao.update(normalized.toEntity(createdAt = existing.createdAt, updatedAt = now))
            normalized.id
        }
    }

    /** 删除并返回被删除的记录，便于“撤销”。 */
    suspend fun delete(id: Long): TransactionEntity? {
        val existing = transactionDao.getById(id) ?: return null
        transactionDao.deleteById(id)
        return existing
    }

    /** 撤销删除：原样（含原 id）插回。期间子分类被删掉的话，只是不再标注它。 */
    suspend fun restore(entity: TransactionEntity) {
        transactionDao.insert(entity.copy(subcategoryId = validSubcategory(entity.subcategoryId, entity.categoryId)))
    }

    private suspend fun validSubcategory(subcategoryId: Long?, categoryId: Long?): Long? =
        subcategoryId?.takeIf { categoryId != null && transactionDao.isSubcategoryOf(it, categoryId) }

    private fun validate(input: TransactionInput) {
        require(input.amount in 1..AmountExpression.MAX_AMOUNT) { "amount out of range: ${input.amount}" }
        when (input.type) {
            TransactionType.TRANSFER -> {
                requireNotNull(input.toAccountId) { "transfer needs a destination account" }
                require(input.toAccountId != input.accountId) { "transfer accounts must differ" }
            }
            TransactionType.EXPENSE, TransactionType.INCOME ->
                requireNotNull(input.categoryId) { "category is required" }
        }
    }

    private fun TransactionInput.toEntity(createdAt: Long, updatedAt: Long) = TransactionEntity(
        id = id,
        type = type,
        amount = amount,
        accountId = accountId,
        toAccountId = toAccountId,
        categoryId = categoryId,
        occurredAt = occurredAt,
        note = note,
        createdAt = createdAt,
        updatedAt = updatedAt,
        subcategoryId = subcategoryId,
    )
}
