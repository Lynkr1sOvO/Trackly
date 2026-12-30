package com.trackly.app.feature.backup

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
import kotlinx.serialization.Serializable

/**
 * 备份文件（JSON）。字段与数据库实体分开定义：以后改表结构时，旧备份仍按这里的格式读取。
 * 枚举以名称字符串保存，金额单位为分。
 */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAt: Long,
    val appVersion: String,
    val accounts: List<AccountDto>,
    val categories: List<CategoryDto>,
    val transactions: List<TransactionDto>,
    val budgets: List<BudgetDto>,
    /** 第 3 版加入：自动记账记住的“商户 → 分类”。 */
    val merchantRules: List<MerchantRuleDto> = emptyList(),
    /** 第 3 版加入：自动记账记住的“支付方式 → 账户”。 */
    val paymentMethodRules: List<PaymentMethodRuleDto> = emptyList(),
) {
    companion object {
        const val FORMAT = "trackly-backup"

        /**
         * 2：记录加入 subcategoryId。3：加入自动记账记住的规则。
         * 旧版本的 App 会拒绝读取比自己新的备份。
         */
        const val VERSION = 3
    }
}

@Serializable
data class AccountDto(
    val id: Long,
    val name: String,
    val type: String,
    val initialBalance: Long,
    val currency: String = "CNY",
    val iconKey: String,
    val colorKey: String,
    val includeInNetWorth: Boolean = true,
    val isArchived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = 0,
)

@Serializable
data class CategoryDto(
    val id: Long,
    val name: String,
    val type: String,
    val iconKey: String,
    val colorKey: String,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val parentId: Long? = null,
)

@Serializable
data class TransactionDto(
    val id: Long,
    val type: String,
    val amount: Long,
    val accountId: Long,
    val toAccountId: Long? = null,
    val categoryId: Long? = null,
    val occurredAt: Long,
    val note: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val subcategoryId: Long? = null,
)

@Serializable
data class MerchantRuleDto(
    val merchant: String,
    val categoryId: Long,
    val subcategoryId: Long? = null,
    val updatedAt: Long = 0,
)

@Serializable
data class PaymentMethodRuleDto(
    val app: String,
    val method: String,
    val accountId: Long,
    val updatedAt: Long = 0,
)

@Serializable
data class BudgetDto(
    val id: Long,
    val categoryId: Long? = null,
    val amount: Long,
)

class InvalidBackupException(message: String) : Exception(message)

internal fun AccountEntity.toDto() = AccountDto(
    id, name, type.name, initialBalance, currency, iconKey, colorKey, includeInNetWorth, isArchived, sortOrder, createdAt,
)

internal fun CategoryEntity.toDto() = CategoryDto(id, name, type.name, iconKey, colorKey, sortOrder, isArchived, parentId)

internal fun TransactionEntity.toDto() = TransactionDto(
    id, type.name, amount, accountId, toAccountId, categoryId, occurredAt, note, createdAt, updatedAt, subcategoryId,
)

internal fun BudgetEntity.toDto() = BudgetDto(id, categoryId, amount)

internal fun AccountDto.toEntity() = AccountEntity(
    id = id,
    name = name,
    type = enumOrThrow<AccountType>(type, "account type"),
    initialBalance = initialBalance,
    currency = currency,
    iconKey = iconKey,
    colorKey = colorKey,
    includeInNetWorth = includeInNetWorth,
    isArchived = isArchived,
    sortOrder = sortOrder,
    createdAt = createdAt,
)

internal fun CategoryDto.toEntity() = CategoryEntity(
    id = id,
    name = name,
    type = enumOrThrow<CategoryType>(type, "category type"),
    iconKey = iconKey,
    colorKey = colorKey,
    sortOrder = sortOrder,
    isArchived = isArchived,
    parentId = parentId,
)

internal fun TransactionDto.toEntity() = TransactionEntity(
    id = id,
    type = enumOrThrow<TransactionType>(type, "record type"),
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

internal fun BudgetDto.toEntity() = BudgetEntity(id = id, categoryId = categoryId, amount = amount)

internal fun MerchantRuleEntity.toDto() = MerchantRuleDto(merchant, categoryId, subcategoryId, updatedAt)

internal fun MerchantRuleDto.toEntity() = MerchantRuleEntity(merchant, categoryId, subcategoryId, updatedAt)

internal fun PaymentMethodRuleEntity.toDto() = PaymentMethodRuleDto(app.name, method, accountId, updatedAt)

internal fun PaymentMethodRuleDto.toEntity() = PaymentMethodRuleEntity(
    app = enumOrThrow<PaymentApp>(app, "payment app"),
    method = method,
    accountId = accountId,
    updatedAt = updatedAt,
)

private inline fun <reified T : Enum<T>> enumOrThrow(name: String, what: String): T =
    enumValues<T>().firstOrNull { it.name == name } ?: throw InvalidBackupException("unknown $what: $name")
