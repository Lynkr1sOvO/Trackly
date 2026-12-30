package com.trackly.app.core.capture

import com.trackly.app.core.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 微信里给个人转账的几种页面。转账页是微信的原生页面，无障碍读不到，靠截图识别；账单详情是网页，无障碍能读到。
 * 标题“转账-转给…”“转账-来自…”是真机账单列表里的写法，姓名、金额和单号都是虚构的。
 */
class TransferPageTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = LocalDateTime.of(2026, 12, 11, 20, 30).atZone(zone).toInstant().toEpochMilli()

    private fun at(hour: Int, minute: Int, second: Int) =
        LocalDateTime.of(2026, 12, 11, hour, minute, second).atZone(zone).toInstant().toEpochMilli()

    /** 每行一段文字，居中、从上到下排列；带空格的是左标签右取值。 */
    private fun parse(vararg lines: String): ParsedPayment? {
        val pieces = lines.flatMapIndexed { index, line ->
            val top = 400 + index * 100
            val parts = line.split(' ', limit = 2)
            if (parts.size == 2) {
                listOf(TextPiece(parts[0], 72, top, 260, top + 48), TextPiece(parts[1], 400, top, 1200, top + 48))
            } else {
                val height = if (PaymentText.standaloneAmount(line) != null) 90 else 48
                listOf(TextPiece(line, 500, top, 780, top + height))
            }
        }
        return PaymentPageParser.parse(ScreenLines.build(pieces), PaymentApp.WECHAT, now = now, zone = zone)
    }

    @Test
    fun resultPageAfterSending() {
        val result = parse("支付成功", "待韩梅梅确认收款", "¥12.00", "完成")!!
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals(PageKind.PAYMENT_SUCCESS, result.kind)
        assertEquals(1_200L, result.amount)
        assertEquals("转给韩梅梅", result.merchant)
        // 认不出“支付成功”也没关系；昵称后面跟着打了星号的实名
        assertEquals("转给韩梅梅", parse("待韩梅梅(**梅)确认收款", "¥12.00", "完成")?.merchant)
    }

    @Test
    fun transferDetailAfterTheOtherSideAccepted() {
        val result = parse("韩梅梅已收款", "¥12.00", "转账时间 2026年12月11日 20:15:30", "收款时间 2026年12月11日 20:16:40")!!
        assertEquals("对方收了款，是我付出去的", TransactionType.EXPENSE, result.type)
        assertEquals("转给韩梅梅", result.merchant)
        assertEquals("按付出去的时间算，不是对方收款的时间", at(20, 15, 30), result.occurredAt)
    }

    @Test
    fun billDetailOfMoneySent() {
        val result = parse(
            "转账-转给韩梅梅", "-12.00", "当前状态 朋友已收钱", "转账说明 微信转账",
            "转账时间 2026年12月11日 20:15:30", "收款时间 2026年12月11日 20:16:40",
            "支付方式 零钱", "转账单号 10000500000000000000000000",
        )!!
        assertEquals("“已收钱”说的是对方", TransactionType.EXPENSE, result.type)
        assertEquals(PageKind.BILL_DETAIL, result.kind)
        assertEquals(1_200L, result.amount)
        assertEquals("转给韩梅梅", result.merchant)
        assertEquals("零钱", result.method)
        assertEquals(at(20, 15, 30), result.occurredAt)
    }

    @Test
    fun billDetailOfMoneyReceived() {
        val result = parse(
            "转账-来自韩梅梅", "+12.00", "当前状态 已存入零钱",
            "转账时间 2026年12月11日 20:15:30", "转账单号 10000500000000000000000000",
        )!!
        assertEquals(TransactionType.INCOME, result.type)
        assertEquals("来自韩梅梅", result.merchant)
    }

    @Test
    fun moneyIAccepted() {
        val result = parse("你已收款", "¥12.00", "转账时间 2026年12月11日 20:15:30", "收款时间 2026年12月11日 20:16:40")!!
        assertEquals(TransactionType.INCOME, result.type)
        assertEquals(1_200L, result.amount)
    }

    @Test
    fun collectingMoneyIsNotSendingIt() {
        // 收款码、商家收款页上的“……已收款”，页面上没有“转账”
        val result = parse("今日已收款", "¥12.00")!!
        assertEquals(TransactionType.INCOME, result.type)
        assertEquals(PageKind.RECEIPT, result.kind)
    }

    @Test
    fun moneyNotAcceptedYetIsNotRecorded() {
        assertNull(parse("待你收款", "¥12.00", "转账时间 2026年12月11日 20:15:30", "收款"))
    }
}
