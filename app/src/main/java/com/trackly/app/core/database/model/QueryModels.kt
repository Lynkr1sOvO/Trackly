package com.trackly.app.core.database.model

import androidx.room.Embedded
import com.trackly.app.core.database.entity.AccountEntity
import com.trackly.app.core.model.TransactionType

/** 列表展示用：一笔记录连同分类、账户名称。 */
data class TransactionDetail(
    val id: Long,
    val type: TransactionType,
    val amount: Long,
    val accountId: Long,
    val toAccountId: Long?,
    val categoryId: Long?,
    val occurredAt: Long,
    val note: String,
    val categoryName: String?,
    val categoryIconKey: String?,
    val categoryColorKey: String?,
    val accountName: String,
    val toAccountName: String?,
    val subcategoryId: Long? = null,
    val subcategoryName: String? = null,
)

/** 账户及其由流水实时计算出的余额（分）。 */
data class AccountWithBalance(
    @Embedded val account: AccountEntity,
    val balance: Long,
)

data class CategoryTotal(
    val categoryId: Long,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val total: Long,
    val count: Int,
)

/** 某个子分类被多少笔记录用到。 */
data class SubcategoryUsage(
    val subcategoryId: Long,
    val count: Int,
)

data class TypeTotal(
    val type: TransactionType,
    val total: Long,
)

data class AmountAt(
    val occurredAt: Long,
    val amount: Long,
)
