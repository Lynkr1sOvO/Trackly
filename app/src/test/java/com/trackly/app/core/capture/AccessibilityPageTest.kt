package com.trackly.app.core.capture

import com.trackly.app.core.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 按真机上无障碍读到的微信页面写的夹具（2026-12-12，微信账单详情的网页和轻应用付款弹窗）。
 * 文字和版式照原样，金额、商品和单号换成了虚构的。坐标按 1280 像素宽的屏幕。
 */
class AccessibilityPageTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = LocalDateTime.of(2026, 12, 8, 18, 6).atZone(zone).toInstant().toEpochMilli()

    /** 和无障碍服务一样：文字先经过 [AccessibilityText.normalize]。 */
    private fun piece(text: String, left: Int, top: Int, right: Int, bottom: Int = top + 48) =
        TextPiece(AccessibilityText.normalize(text), left, top, right, bottom)

    private fun row(label: String, value: String, top: Int) =
        listOf(piece(label, 72, top, 260), piece(value, 400, top, 1200))

    private fun parse(pieces: List<TextPiece>) =
        PaymentPageParser.parse(ScreenLines.build(pieces), PaymentApp.WECHAT, now = now, zone = zone)

    @Test
    fun spokenAmountsAndScreenReaderHintsAreCleaned() {
        assertEquals("46.80元", AccessibilityText.normalize("46点8 0元"))
        assertEquals("7.36元", AccessibilityText.normalize("7点36元"))
        assertEquals("5.5元", AccessibilityText.normalize("5点5元"))
        assertEquals("付款方式，已选择零钱通，更改", AccessibilityText.normalize("付款方式，已选择零钱通，更改，按钮，单指双击即可执行"))
        assertEquals(
            "时间里的“点”不是小数点",
            "美团,12月8日18点05分,支出7.36元",
            AccessibilityText.normalize("美团,12月8日18点05分,支出7.36元,按钮。点按两次并按住可长按"),
        )
        assertEquals("完成", AccessibilityText.normalize("完成，按钮，单指双击即可执行"))
    }

    @Test
    fun billDetailWebPage() {
        // 微信 → 账单 → 一笔的详情：网页，每个标签和取值是单独的节点；支付方式是按钮“零钱通 查看说明”
        val pieces = listOf(
            piece("美团", 584, 420, 696),
            piece("-12.34", 470, 500, 810, 590),
        ) + row("当前状态", "支付成功", 700) +
            row("支付时间", "2026年12月8日 18:05:09", 780) +
            listOf(piece("商品", 72, 860, 260), piece("某某饭（某某店）-美团App-0000000000000000", 400, 920, 1200)) +
            row("收单机构", "北京某某支付技术有限公司", 1000) +
            row("支付方式", "零钱通 查看说明", 1080) +
            row("交易单号", "4500000000202612080000000001", 1160) +
            row("商户单号", "20261208180503U00000000000000000", 1240) +
            listOf(piece("商家小程序 美团", 72, 1320, 1200), piece("账单服务", 72, 1420, 400))

        val result = parse(pieces)!!
        assertEquals(PageKind.BILL_DETAIL, result.kind)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals(1_234L, result.amount)
        assertEquals("美团", result.merchant)
        assertEquals("“查看说明”是链接，不是支付方式", "零钱通", result.method)
        assertEquals(LocalDateTime.of(2026, 12, 8, 18, 5, 9).atZone(zone).toInstant().toEpochMilli(), result.occurredAt)
    }

    @Test
    fun billListIsNotAPayment() {
        // 账单列表：每一笔是一个按钮，描述里有商户、时间和金额。不能当成一笔付款
        val pieces = listOf(
            piece("筛选交易", 72, 300, 300), piece("查找交易", 500, 300, 760), piece("收支统计", 960, 300, 1200),
            piece("2026年12月", 72, 420, 400), piece("支出", 72, 500, 160), piece("￥1000.00", 180, 500, 420),
            piece("收入", 480, 500, 560), piece("￥800.00", 580, 500, 800),
            piece("美团,12月8日18点05分,支出12.34元,按钮。点按两次并按住可长按", 0, 600, 1280, 760),
            piece("饿了么,12月6日12点10分,支出19.00元,按钮。点按两次并按住可长按", 0, 760, 1280, 920),
        )
        assertNull(parse(pieces))
    }

    @Test
    fun liteAppPaySheetBeforePayingIsNotAPayment() {
        // 美团跳到微信付款时的轻应用弹窗，还没付款
        val pieces = listOf(
            piece("关闭", 60, 1100, 160), piece("使用密码", 1000, 1100, 1220),
            piece("美团", 584, 1250, 696),
            piece("46点8 0元", 440, 1330, 840, 1440),
            piece("付款方式，已选择零钱通，更改，按钮，单指双击即可执行", 72, 1560, 1208),
            piece("支付", 72, 2400, 1208, 2520),
        )
        assertNull(parse(pieces))
    }

    @Test
    fun liteAppPaymentSuccess() {
        // 付款成功后同一个轻应用里的结果页：金额同样是念出来的说法
        val pieces = listOf(
            piece("支付成功", 520, 1000, 760),
            piece("美团", 584, 1250, 696),
            piece("46点8 0元", 440, 1330, 840, 1440),
            piece("完成，按钮，单指双击即可执行", 72, 2400, 1208, 2520),
        )
        val result = parse(pieces)!!
        assertEquals(PageKind.PAYMENT_SUCCESS, result.kind)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals(4_680L, result.amount)
        assertEquals("美团", result.merchant)
        assertNull("结果页没有时间，按识别时间算", result.occurredAt)
    }
}
