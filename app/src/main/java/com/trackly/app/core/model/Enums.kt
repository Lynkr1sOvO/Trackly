package com.trackly.app.core.model

/** 一笔记录的类型。转账不计入收支统计。 */
enum class TransactionType { EXPENSE, INCOME, TRANSFER }

enum class CategoryType {
    EXPENSE,
    INCOME,
    ;

    fun toTransactionType(): TransactionType =
        if (this == EXPENSE) TransactionType.EXPENSE else TransactionType.INCOME
}

fun TransactionType.toCategoryType(): CategoryType? = when (this) {
    TransactionType.EXPENSE -> CategoryType.EXPENSE
    TransactionType.INCOME -> CategoryType.INCOME
    TransactionType.TRANSFER -> null
}

enum class AccountType { CASH, DEBIT_CARD, CREDIT_CARD, ALIPAY, WECHAT, OTHER }
