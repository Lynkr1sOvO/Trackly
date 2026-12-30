package com.trackly.app.core.capture

import com.trackly.app.core.model.AccountType
import com.trackly.app.core.model.CategoryType
import com.trackly.app.core.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 夹具按微信、支付宝页面的结构编写（行的顺序、标签、字号关系），金额和商户都是虚构的。
 */
class PaymentPageParserTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = LocalDateTime.of(2026, 12, 9, 12, 31).atZone(zone).toInstant().toEpochMilli()
    private fun millis(h: Int, mi: Int, s: Int) =
        LocalDateTime.of(2026, 12, 9, h, mi, s).atZone(zone).toInstant().toEpochMilli()

    /** 每行一段文字；金额那一行字号大。 */
    private fun page(vararg lines: String) = lines.map { text ->
        ScreenLine(text, if (PaymentText.standaloneAmount(text) != null) 60 else 20)
    }

    private fun parse(app: PaymentApp?, vararg lines: String) = PaymentPageParser.parse(page(*lines), app, now, zone)

    @Test
    fun wechatPaymentSuccessPage() {
        val result = parse(PaymentApp.WECHAT, "支付成功", "瑞幸咖啡", "¥28.00", "完成")!!
        assertEquals(PageKind.PAYMENT_SUCCESS, result.kind)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals(2_800L, result.amount)
        assertEquals("瑞幸咖啡", result.merchant)
        assertNull("页面上没有时间，由调用方用识别时间", result.occurredAt)
    }

    @Test
    fun wechatBillDetail() {
        val result = parse(
            null,
            "账单详情",
            "瑞幸咖啡（科技园店）",
            "-28.00",
            "当前状态 支付成功",
            "支付时间 2026年12月9日 12:30:21",
            "商品 生椰拿铁",
            "商户全称 瑞幸咖啡（深圳）有限公司",
            "支付方式 零钱",
            "交易单号 4200002345202612091234567890",
        )!!
        assertEquals(PaymentApp.WECHAT, result.app)
        assertEquals(PageKind.BILL_DETAIL, result.kind)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals(2_800L, result.amount)
        assertEquals("用顶部的简称，不用公司全称", "瑞幸咖啡（科技园店）", result.merchant)
        assertEquals("零钱", result.method)
        assertEquals(millis(12, 30, 21), result.occurredAt)
    }

    @Test
    fun alipayPaymentSuccessPage() {
        val result = parse(PaymentApp.ALIPAY, "支付成功", "¥ 28.00", "收款方 瑞幸咖啡", "付款方式 余额宝", "完成")!!
        assertEquals(PageKind.PAYMENT_SUCCESS, result.kind)
        assertEquals(2_800L, result.amount)
        assertEquals("瑞幸咖啡", result.merchant)
        assertEquals("余额宝", result.method)
    }

    @Test
    fun alipayBillDetail() {
        val result = parse(
            null,
            "瑞幸咖啡",
            "-28.00",
            "交易成功",
            "支付时间 2026-12-09 12:30:21",
            "付款方式 花呗",
            "商品说明 生椰拿铁",
            "收款方全称 瑞幸咖啡（中国）有限公司",
            "账单分类 餐饮美食",
            "创建时间 2026-12-09 12:30:15",
        )!!
        assertEquals(PaymentApp.ALIPAY, result.app)
        assertEquals(PageKind.BILL_DETAIL, result.kind)
        assertEquals("瑞幸咖啡", result.merchant)
        assertEquals("花呗", result.method)
        assertEquals("付款时间优先于创建时间", millis(12, 30, 21), result.occurredAt)
    }

    @Test
    fun fullNameIsOnlyAFallback() {
        // 金额上方只有页面标题，没有商户简称：退回到“商户全称”
        val result = parse(
            PaymentApp.WECHAT,
            "账单详情",
            "-28.00",
            "当前状态 支付成功",
            "商户全称 瑞幸咖啡（深圳）有限公司",
            "支付方式 零钱",
        )!!
        assertEquals("瑞幸咖啡（深圳）有限公司", result.merchant)
    }

    @Test
    fun refundIsIncome() {
        val result = parse(
            PaymentApp.WECHAT,
            "瑞幸咖啡",
            "+28.00",
            "当前状态 已全额退款",
            "退款方式 退回零钱",
            "退款时间 2026年12月9日 15:00:00",
        )!!
        assertEquals(PageKind.REFUND, result.kind)
        assertEquals(TransactionType.INCOME, result.type)
        assertEquals("瑞幸咖啡", result.merchant)
        assertEquals(millis(15, 0, 0), result.occurredAt)
    }

    @Test
    fun receiptIsIncome() {
        val result = parse(PaymentApp.WECHAT, "已收款", "¥100.00", "付款方 小王")!!
        assertEquals(PageKind.RECEIPT, result.kind)
        assertEquals(TransactionType.INCOME, result.type)
        assertEquals(10_000L, result.amount)
        assertEquals("小王", result.merchant)
    }

    @Test
    fun incomeBillDetailUsesThePlusSign() {
        val result = parse(PaymentApp.ALIPAY, "小王", "+50.00", "交易成功", "创建时间 2026-12-09 10:00:00")!!
        assertEquals(PageKind.BILL_DETAIL, result.kind)
        assertEquals(TransactionType.INCOME, result.type)
    }

    @Test
    fun picksTheBiggestAmountWhenThereAreSeveral() {
        val lines = listOf(
            ScreenLine("支付成功", 20),
            ScreenLine("¥30.00", 20), // 原价，小字
            ScreenLine("¥28.00", 60),
            ScreenLine("瑞幸咖啡", 20),
        )
        assertEquals(2_800L, PaymentPageParser.parse(lines, PaymentApp.WECHAT, now, zone)?.amount)
    }

    @Test
    fun pagesThatAreNotPaymentsAreIgnored() {
        assertNull(parse(PaymentApp.WECHAT, "聊天", "¥28.00", "好的"))
        assertNull(parse(PaymentApp.WECHAT, "支付成功", "完成"))
    }

    @Test
    fun suggestsCategoriesFromMerchantKeywords() {
        fun hint(merchant: String, hour: Int = 12) =
            CategorySuggester.suggest(TransactionType.EXPENSE, PageKind.PAYMENT_SUCCESS, merchant, hour)
        assertEquals(CategoryHint(CategoryType.EXPENSE, "restaurant", 4), hint("美团外卖"))
        assertEquals(CategoryHint(CategoryType.EXPENSE, "restaurant", 8), hint("瑞幸咖啡（科技园店）"))
        assertEquals(CategoryHint(CategoryType.EXPENSE, "bus", 2), hint("滴滴出行"))
        assertEquals(CategoryHint(CategoryType.EXPENSE, "basket", 0), hint("全家便利店"))
        assertEquals(CategoryHint(CategoryType.EXPENSE, "phone", 0), hint("中国移动"))
        // 一般餐厅按时间推荐三餐
        assertEquals(1, hint("老乡鸡", hour = 12)?.subcategoryIndex)
        assertEquals(2, hint("老乡鸡", hour = 19)?.subcategoryIndex)
        assertEquals(3, hint("老乡鸡", hour = 23)?.subcategoryIndex)
        assertNull(hint("张三"))
        assertNull(hint(""))
    }

    @Test
    fun refundsSuggestTheRefundCategory() {
        assertEquals(
            CategoryHint(CategoryType.INCOME, "refund"),
            CategorySuggester.suggest(TransactionType.INCOME, PageKind.REFUND, "瑞幸咖啡", 12),
        )
        assertNull(CategorySuggester.suggest(TransactionType.INCOME, PageKind.RECEIPT, "小王", 12))
    }

    @Test
    fun suggestsAccountTypeFromPaymentMethod() {
        assertEquals(AccountType.WECHAT, CategorySuggester.accountType(PaymentApp.WECHAT, "零钱"))
        assertEquals(AccountType.DEBIT_CARD, CategorySuggester.accountType(PaymentApp.WECHAT, "招商银行储蓄卡(1234)"))
        assertEquals(AccountType.CREDIT_CARD, CategorySuggester.accountType(PaymentApp.ALIPAY, "花呗"))
        assertEquals(AccountType.ALIPAY, CategorySuggester.accountType(PaymentApp.ALIPAY, "余额宝"))
        assertNull(CategorySuggester.accountType(PaymentApp.OTHER, ""))
    }
}
