package com.trackly.app.core.capture

import com.trackly.app.core.model.TransactionType

/** 支持识别的付款 App。 */
enum class PaymentApp(val packageName: String?) {
    WECHAT("com.tencent.mm"),
    ALIPAY("com.eg.android.AlipayGphone"),
    OTHER(null),
    ;

    companion object {
        fun fromPackage(packageName: String?): PaymentApp =
            entries.firstOrNull { it.packageName != null && it.packageName == packageName } ?: OTHER
    }
}

/** 识别记录从哪来。 */
enum class CaptureSource { ACCESSIBILITY, SCREENSHOT }

enum class CaptureStatus { PENDING, RECORDED, IGNORED }

/** 认出来的是什么页面。 */
enum class PageKind {
    /** 付款成功页。 */
    PAYMENT_SUCCESS,

    /** 账单详情（可能是支出也可能是收入，看金额前的正负号）。 */
    BILL_DETAIL,

    /** 退款成功。 */
    REFUND,

    /** 收款到账。 */
    RECEIPT,
}

/** 屏幕上的一段文字和它的位置（像素）。来自无障碍节点或文字识别的一行。 */
data class TextPiece(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height: Int get() = bottom - top
    val centerY: Float get() = (top + bottom) / 2f
}

/**
 * 合并后的一行文字；[height] 是这一行里最高的片段，大致反映字号。
 * [left]、[right] 是整行的左右边界（不知道位置时都是 0），[pieces] 是合并进来的片段数：
 * 标签栏“服务 交易详情”这种左右两头的字会合成多片段的一行，商户名标题通常是单独一片。
 */
data class ScreenLine(
    val text: String,
    val height: Int,
    val left: Int = 0,
    val right: Int = 0,
    val pieces: Int = 1,
) {
    val hasPosition: Boolean get() = right > left
    val centerX: Float get() = (left + right) / 2f
}

/** 从一个页面里认出的一笔付款。 */
data class ParsedPayment(
    val app: PaymentApp,
    val kind: PageKind,
    /** 支出或收入（退款、收款）。 */
    val type: TransactionType,
    /** 金额，单位为分，总是正数。 */
    val amount: Long,
    val merchant: String = "",
    /** 支付方式原文，例如“零钱”“招商银行储蓄卡(1234)”“花呗”。 */
    val method: String = "",
    /** 页面上写的付款时间；没有就为空，由调用方用识别时间代替。 */
    val occurredAt: Long? = null,
)
