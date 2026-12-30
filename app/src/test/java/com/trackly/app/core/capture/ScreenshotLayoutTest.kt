package com.trackly.app.core.capture

import com.trackly.app.core.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 按真机截图的版式（文字位置、文字识别真实认错的字）写的夹具。金额、时间、商品和单号都换成了虚构的。
 * 坐标取自 914 像素宽的截图。
 */
class ScreenshotLayoutTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = LocalDateTime.of(2026, 12, 9, 12, 40).atZone(zone).toInstant().toEpochMilli()

    private fun piece(text: String, left: Int, top: Int, right: Int, bottom: Int = top + 36) =
        TextPiece(text, left, top, right, bottom)

    /** 左边标签、右边取值的一行。 */
    private fun row(label: String, value: String, top: Int) =
        listOf(piece(label, 68, top, 180), piece(value, 242, top, 760))

    private fun parse(pieces: List<TextPiece>) =
        PaymentPageParser.parse(ScreenLines.build(pieces), app = null, now = now, zone = zone)

    @Test
    fun merchantBelowTheAmountOnAServiceAccountPage() {
        // 微信里商家服务号的“交易详情”：金额上方紧挨着的是“服务 交易详情”标签栏，商户名在金额下方
        val pieces = listOf(
            piece("饿了么", 196, 262, 312, 304), piece("喜欢", 800, 266, 858, 300),
            piece("等83万+人喜欢", 272, 322, 436, 352),
            piece("小程序", 106, 484, 194, 518), piece("准时必达〉", 706, 484, 850, 518),
            piece("服务", 36, 654, 92, 688), piece("交易详情", 752, 654, 870, 688),
            piece("-23.40", 376, 806, 538, 858),
            piece("饿了么", 414, 880, 500, 912),
        ) + row("当前状态", "支付成功", 1036) +
            row("支付时闻", "2026年12月9日12:30:21", 1092) +
            row("商品", "汉堡店外卖订单", 1148) +
            row("商户全称", "拉扎斯网络科料技(上海)有限公司", 1204) +
            row("收单机构", "财付通支付料技有限公司", 1260) +
            row("支付万式", "零钱线通", 1316) +
            row("交易单号", "4200001234202612090000000001", 1372)

        val result = parse(pieces)!!
        assertEquals("不能把“服务 交易详情”当成商户", "饿了么", result.merchant)
        assertEquals(PageKind.BILL_DETAIL, result.kind)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals(2_340L, result.amount)
        assertEquals(PaymentApp.WECHAT, result.app)
        assertEquals("认错一个字的“支付万式”也是支付方式", "零钱线通", result.method)
        assertEquals(LocalDateTime.of(2026, 12, 9, 12, 30, 21).atZone(zone).toInstant().toEpochMilli(), result.occurredAt)
    }

    @Test
    fun merchantAboveTheAmountOnABillDetailPage() {
        // 微信账单详情（深色模式截图反色后识别）：商户名在金额上方，支付方式后面的“ⓘ”被认成了“O”
        val pieces = listOf(
            piece("X", 28, 130, 60, 172), piece("全部账单", 732, 130, 876, 172),
            piece("杭州深度求索", 346, 392, 566, 432),
            piece("-30.00", 356, 488, 556, 552),
        ) + row("当前状态", "支付成功", 726) +
            row("支付时间", "2026年12月9日 12:30:21", 786) +
            row("商品", "API服务", 846) +
            row("商户全称", "抗州深度求索人工智能基础技术研究有限公", 906) +
            listOf(piece("司", 258, 952, 286, 986)) +
            row("收单机构", "招商银行股份有限公司", 1012) +
            row("支付方式", "零钱通O", 1072) +
            row("交易单号", "4200001234202612090000000002", 1134)

        val result = parse(pieces)!!
        assertEquals("杭州深度求索", result.merchant)
        assertEquals(3_000L, result.amount)
        assertEquals("零钱通", result.method)
    }

    @Test
    fun labelsSurviveOneMisreadCharacter() {
        assertEquals("支付方式", PaymentPageParser.canonicalLabel("支付万式"))
        assertEquals("支付时间", PaymentPageParser.canonicalLabel("支付时闻"))
        assertEquals("商户全称", PaymentPageParser.canonicalLabel("商户全称"))
        // 同时像“商户全称”和“商户名称”：不猜
        assertNull(PaymentPageParser.canonicalLabel("商户至称"))
        // 两个字的标签必须一字不差
        assertEquals("商品", PaymentPageParser.canonicalLabel("商品"))
        assertNull(PaymentPageParser.canonicalLabel("商晶"))
        assertNull(PaymentPageParser.canonicalLabel("交易服务"))
    }

    @Test
    fun ocrTextIsNormalizedToSimplifiedChinese() {
        assertEquals("商户全称 招商银行股份有限公司", OcrText.normalize("商戶全称 招商銀行股份有限公司"))
        assertEquals("当前状态", OcrText.normalize("当前狀态"))
        assertEquals("瑞幸咖啡（科技园店）", OcrText.normalize("瑞幸咖啡（科技园店）"))
    }

    @Test
    fun bankCardNumbersInTheMethodAreKept() {
        val pieces = listOf(
            piece("支付成功", 360, 300, 554, 350),
            piece("¥28.00", 340, 400, 574, 470),
        ) + row("付款方式", "招商银行储蓄卡(1234)", 600) + row("收款方", "瑞幸咖啡", 660)
        assertEquals("招商银行储蓄卡(1234)", parse(pieces)!!.method)
    }

    @Test
    fun linesKeepTheirHorizontalExtentAndPieceCount() {
        val lines = ScreenLines.build(listOf(piece("服务", 36, 654, 92), piece("交易详情", 752, 654, 870), piece("饿了么", 414, 880, 500)))
        assertEquals(listOf(2, 1), lines.map { it.pieces })
        assertEquals(36, lines[0].left)
        assertEquals(870, lines[0].right)
        assertEquals(457f, lines[1].centerX)
    }
}
