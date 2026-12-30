package com.trackly.app.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.trackly.app.core.model.AccountType
import com.trackly.app.core.model.CategoryType
import com.trackly.app.core.model.TransactionType

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType,
    /** 初始余额，单位：分。信用卡欠款记为负数。 */
    val initialBalance: Long = 0,
    /** 预留多币种，首版固定 CNY。 */
    val currency: String = "CNY",
    val iconKey: String,
    val colorKey: String,
    val includeInNetWorth: Boolean = true,
    val isArchived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long,
)

@Entity(
    tableName = "categories",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["parentId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("parentId"), Index("type")],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: CategoryType,
    val iconKey: String,
    val colorKey: String,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    /**
     * 子分类所属的顶层分类；顶层分类为空。子分类只用名称，类型、图标和颜色跟随父分类。
     * 记录的 categoryId 总是顶层分类，子分类另存在 [TransactionEntity.subcategoryId]，统计和预算都按顶层分类算。
     */
    val parentId: Long? = null,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["toAccountId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        // 删除子分类时记录仍留在原来的顶层分类下，只是不再标注子分类
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["subcategoryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index("occurredAt"),
        Index("accountId"),
        Index("toAccountId"),
        Index("categoryId"),
        Index("subcategoryId"),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TransactionType,
    /** 金额，单位：分，始终为正；正负由 [type] 决定。 */
    val amount: Long,
    /** 支出/收入的账户；转账时为转出账户。 */
    val accountId: Long,
    /** 仅转账：转入账户。 */
    val toAccountId: Long? = null,
    /** 顶层分类；转账没有分类。 */
    val categoryId: Long? = null,
    val occurredAt: Long,
    val note: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    /** 可选的子分类，必须属于 [categoryId]（数据库版本 2 加入）。 */
    val subcategoryId: Long? = null,
)

@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["categoryId"], unique = true)],
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 为空表示月度总预算；每个分类最多一条，由 Repository 保证。 */
    val categoryId: Long? = null,
    /** 每月预算金额，单位：分。 */
    val amount: Long,
)
