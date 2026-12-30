package com.trackly.app.core.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class PaymentTextTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private fun millis(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0) =
        LocalDateTime.of(y, mo, d, h, mi, s).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun piecesOnTheSameRowAreJoinedLeftToRight() {
        val lines = ScreenLines.build(
            listOf(
                TextPiece("2026年12月9日 12:30:21", 600, 102, 1200, 138),
                TextPiece("支付时间", 40, 100, 240, 140),
                TextPiece("商品", 40, 170, 140, 210),
                TextPiece("生椰拿铁", 600, 172, 900, 208),
                // 父节点的描述和子节点文字重复时只留一份
                TextPiece("商品", 40, 170, 140, 210),
            ),
        )
        assertEquals(listOf("支付时间 2026年12月9日 12:30:21", "商品 生椰拿铁"), lines.map { it.text })
        assertEquals(40, lines[0].height)
    }

    @Test
    fun strayBarsAtLineEdgesAreDropped() {
        // 真机截图识别出的“|收款方”：竖线去掉后标签才对得上；金额前的符号不能动
        val lines = ScreenLines.build(
            listOf(
                TextPiece("|收款方", 100, 1100, 220, 1140),
                TextPiece("滴滴出行 丨", 900, 1100, 1180, 1140),
                TextPiece("-18.00", 400, 700, 880, 820),
            ),
        )
        assertEquals(listOf("-18.00", "收款方 滴滴出行"), lines.map { it.text })
    }

    @Test
    fun standaloneAmountsInEveryCommonForm() {
        assertEquals(SignedAmount(2_800, null), PaymentText.standaloneAmount("¥28.00"))
        assertEquals(SignedAmount(2_800, null), PaymentText.standaloneAmount("¥ 28.00"))
        assertEquals(SignedAmount(2_800, null), PaymentText.standaloneAmount("Y28.00")) // 识别把 ¥ 认成了 Y
        assertEquals(SignedAmount(2_850, '-'), PaymentText.standaloneAmount("-28.5"))
        assertEquals(SignedAmount(2_800, '-'), PaymentText.standaloneAmount("−28.00"))
        assertEquals(SignedAmount(125_000, '+'), PaymentText.standaloneAmount("+1,250.00"))
        assertEquals(SignedAmount(900, null), PaymentText.standaloneAmount("9元"))
        assertNull(PaymentText.standaloneAmount("优惠 ¥2.00"))
        assertNull(PaymentText.standaloneAmount("0.00"))
        assertNull(PaymentText.standaloneAmount("4200002345202612091234"))
    }

    @Test
    fun amountsInsideLabelledLines() {
        assertEquals(SignedAmount(2_800, null), PaymentText.amountIn("实付金额 ¥28.00"))
        assertEquals(SignedAmount(3_000, null), PaymentText.amountIn("订单金额 30.00元"))
        assertNull(PaymentText.amountIn("交易单号 4200002345"))
    }

    @Test
    fun dateTimesInSeveralFormats() {
        val now = millis(2026, 12, 9, 13, 0)
        assertEquals(millis(2026, 12, 9, 12, 30, 21), PaymentText.dateTimeIn("支付时间 2026年12月9日 12:30:21", now, zone))
        assertEquals(millis(2026, 12, 9, 12, 30, 21), PaymentText.dateTimeIn("2026-12-09 12:30:21", now, zone))
        assertEquals(millis(2026, 12, 9, 12, 30), PaymentText.dateTimeIn("2026/12/09 12:30", now, zone))
        assertEquals(millis(2026, 12, 8, 9, 5), PaymentText.dateTimeIn("12月8日 09:05", now, zone))
        assertEquals(millis(2026, 12, 8, 20, 0), PaymentText.dateTimeIn("昨天 20:00", now, zone))
        assertNull(PaymentText.dateTimeIn("商户单号 可在支持的商户扫码退款", now, zone))
        assertNull(PaymentText.dateTimeIn("2026年2月30日 12:00", now, zone))
    }

    @Test
    fun dateWithoutYearInTheFutureMeansLastYear() {
        val newYear = millis(2027, 1, 2, 10, 0)
        assertEquals(millis(2026, 12, 31, 23, 0), PaymentText.dateTimeIn("12月31日 23:00", newYear, zone))
    }

    @Test
    fun merchantNamesNormalizeForMatching() {
        assertEquals("瑞幸咖啡", MerchantName.normalize("瑞幸咖啡（科技园店）"))
        assertEquals("瑞幸咖啡", MerchantName.normalize("瑞幸 咖啡 (Kexing)"))
        assertEquals("luckincoffee", MerchantName.normalize("Luckin Coffee"))
        assertEquals("招商银行储蓄卡(1234)", MerchantName.normalizeMethod("招商银行储蓄卡 (1234)"))
    }
}
