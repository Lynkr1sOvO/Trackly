package com.trackly.app.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.trackly.app.core.capture.CaptureSource
import com.trackly.app.core.capture.CaptureStatus
import com.trackly.app.core.capture.PageKind
import com.trackly.app.core.capture.PaymentApp
import com.trackly.app.core.model.TransactionType

/**
 * 一条识别到的付款（数据库版本 3 加入）。确认入账前是“待确认”；入账后保留一段时间用来去重，
 * 不进备份。
 */
@Entity(
    tableName = "captured_payments",
    foreignKeys = [
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("status"), Index("occurredAt"), Index("transactionId")],
)
data class CapturedPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val source: CaptureSource,
    val app: PaymentApp,
    /** 认出来的页面类型：付款成功、账单详情、退款、收款。 */
    val kind: PageKind,
    /** 支出，或退款、收款这类收入。 */
    val type: TransactionType,
    /** 金额，单位为分。 */
    val amount: Long,
    val merchant: String = "",
    /** 支付方式原文。 */
    val method: String = "",
    val occurredAt: Long,
    val capturedAt: Long,
    val status: CaptureStatus = CaptureStatus.PENDING,
    /** 入账后对应的记录；记录被删除时置空。 */
    val transactionId: Long? = null,
)

/** 记住的“商户 → 分类和子分类”。[merchant] 是规范化后的商户名。 */
@Entity(
    tableName = "merchant_rules",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["subcategoryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("categoryId"), Index("subcategoryId")],
)
data class MerchantRuleEntity(
    @PrimaryKey val merchant: String,
    val categoryId: Long,
    val subcategoryId: Long? = null,
    val updatedAt: Long,
)

/** 记住的“付款 App + 支付方式 → 账户”，例如“支付宝 · 花呗 → 花呗账户”。 */
@Entity(
    tableName = "payment_method_rules",
    primaryKeys = ["app", "method"],
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("accountId")],
)
data class PaymentMethodRuleEntity(
    val app: PaymentApp,
    /** 规范化后的支付方式（保留卡号尾号）。 */
    val method: String,
    val accountId: Long,
    val updatedAt: Long,
)
