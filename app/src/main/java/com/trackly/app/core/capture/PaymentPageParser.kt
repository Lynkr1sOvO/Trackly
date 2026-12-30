package com.trackly.app.core.capture

import com.trackly.app.core.model.TransactionType
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max

/**
 * 从微信、支付宝的付款页面文字里认出一笔付款。输入是 [ScreenLines] 整理好的行。
 *
 * 规则尽量写成下面的关键词表：微信、支付宝改版后改字时，多数情况只需要调整这些表。
 * 截图的文字来自文字识别，难免认错个别字（“支付方式”认成“支付万式”），标签按“只差一个字”容忍。
 */
object PaymentPageParser {

    /** 页面上出现这些字才值得细看。 */
    val TRIGGER_WORDS = listOf(
        "支付成功", "付款成功", "交易成功", "转账成功", "支付完成",
        "退款成功", "已退款", "收款到账", "已收款", "收款成功",
    )

    private val refundWords = listOf("退款成功", "已退款", "退款到账", "已全额退款", "退款完成")
    private val receiptWords = listOf("收款到账", "已收款", "收款成功", "已存入零钱", "已收钱")
    private val successWords = listOf("支付成功", "付款成功", "转账成功", "交易成功", "已支付", "支付完成")
    private val detailWords = listOf("交易单号", "订单号", "支付时间", "创建时间", "账单详情", "交易详情", "交易时间", "转账单号", "转账时间")

    private val timeLabels = listOf("支付时间", "付款时间", "交易时间", "创建时间", "到账时间", "退款时间", "转账时间", "收款时间")
    private val methodLabels = listOf("支付方式", "付款方式", "扣款方式", "退款方式", "收款方式")
    private val expenseMerchantLabels = listOf("收款方", "收款人", "商户名称", "商户", "转账给", "付款给")
    private val incomeMerchantLabels = listOf("付款方", "付款人", "对方", "退款方", "商户名称")

    /**
     * 找不到商户简称时才用：“商户全称”多是公司名（饿了么是“拉扎斯网络科技（上海）有限公司”），
     * 既不好认，也对不上分类关键词和记住的商户；“商品说明”是买的东西。
     */
    private val fallbackMerchantLabels = listOf("商户全称", "收款方全称", "商品说明", "商品")
    private val amountLabels = listOf("实付金额", "实付", "付款金额", "支付金额", "订单金额", "金额")

    /** 其他常见的“标签 值”行：不取它们的值，只用来认出这是标签行、不是商户名。 */
    private val otherLabels = listOf(
        "当前状态", "交易状态", "收单机构", "交易单号", "商户单号", "订单号", "账单分类", "转账单号", "转账说明",
    )

    private val knownLabels by lazy {
        (timeLabels + methodLabels + expenseMerchantLabels + incomeMerchantLabels + fallbackMerchantLabels +
            amountLabels + otherLabels).distinct()
    }
    private val knownLabelSet by lazy { knownLabels.toSet() }

    private val clockTime = Regex("""\d{1,2}:\d{2}""")
    private val labelSeparator = Regex("""[\s:：]+""")

    /** 支付方式后面的“ⓘ”图标常被认成“O”“(0”之类：紧跟在汉字后面的一两个字母数字去掉。 */
    private val methodTail = Regex("""(?<=[一-鿿])[\s(（]*[0-9A-Za-zⓘ①]{1,2}[)）]?$""")

    /** 支付方式后面跟着的链接文字：微信账单详情里是“零钱通 查看说明”。 */
    private val methodLinks = Regex("""\s*(查看说明|查看详情|更改|切换)$""")

    private val alipayHints = listOf("支付宝", "花呗", "余额宝", "账单分类", "收款方全称", "蚂蚁")
    private val wechatHints = listOf("微信", "零钱", "商户全称", "财付通")

    /** 这些行不会被当成商户名：状态、按钮、标签之类。 */
    private val noise = TRIGGER_WORDS + refundWords + receiptWords + detailWords + timeLabels + methodLabels + listOf(
        "完成", "返回", "返回商家", "查看账单", "账单", "详情", "微信支付", "支付宝", "当前状态", "商户单号",
        "备注", "更多", "联系商家", "电子发票", "对此订单有疑问", "订单详情", "交易状态", "关闭", "分享",
        "交易服务", "账单服务", "全部账单", "小程序", "喜欢", "转账", "转账单号", "转账说明",
    )

    /** 商户名标题离金额最多隔几行：上方多看一行，大标题和金额之间常隔着图标说明。 */
    private const val TITLE_RANGE_ABOVE = 4
    private const val TITLE_RANGE_BELOW = 3

    /**
     * @param app 已知来源 App（无障碍按包名判断）；截图时为空，按页面文字推断。
     * @param now 识别时间，用来补全没写年份的日期。
     */
    fun parse(lines: List<ScreenLine>, app: PaymentApp? = null, now: Long, zone: ZoneId = ZoneId.systemDefault()): ParsedPayment? {
        val texts = lines.map { it.text }
        val transfer = PersonTransfer.find(texts, values = texts.map { splitLabel(it)?.second ?: it })
        val kind = detectKind(texts, transfer) ?: return null

        val (amountIndex, amount) = mainAmount(lines) ?: return null
        val type = when (kind) {
            PageKind.REFUND, PageKind.RECEIPT -> TransactionType.INCOME
            PageKind.BILL_DETAIL -> if (amount.sign == '+') TransactionType.INCOME else TransactionType.EXPENSE
            PageKind.PAYMENT_SUCCESS -> TransactionType.EXPENSE
        }
        val merchantLabels = if (type == TransactionType.INCOME) incomeMerchantLabels else expenseMerchantLabels
        // 账单详情页金额旁边的标题就是商户简称，比“商户全称”的公司名好用
        val merchant = transfer?.title
            ?: labeledValue(texts, merchantLabels)
            ?: titleNear(lines, amountIndex)
            ?: labeledValue(texts, fallbackMerchantLabels)
        return ParsedPayment(
            app = app ?: detectApp(texts),
            kind = kind,
            type = type,
            amount = amount.minor,
            merchant = merchant?.let(::cleanMerchant).orEmpty(),
            method = labeledValue(texts, methodLabels)?.let(::cleanMethod).orEmpty(),
            occurredAt = occurredAt(texts, now, zone),
        )
    }

    fun detectApp(texts: List<String>): PaymentApp = when {
        texts.any { line -> alipayHints.any { it in line } } -> PaymentApp.ALIPAY
        texts.any { line -> wechatHints.any { it in line } } -> PaymentApp.WECHAT
        else -> PaymentApp.OTHER
    }

    /**
     * 一行开头的标签。容忍文字识别认错一个字（“支付万式”“支付时闻”）：长度相同、只差一个字、
     * 而且只和一个已知标签对得上才算。“商户至称”同时像“商户全称”和“商户名称”，就不认。两个字的标签必须一字不差。
     */
    fun canonicalLabel(head: String): String? {
        if (head in knownLabelSet) return head
        if (head.length < 3) return null
        return knownLabels
            .filter { label -> label.length == head.length && label.indices.count { label[it] != head[it] } == 1 }
            .singleOrNull()
    }

    private fun splitLabel(text: String): Pair<String, String>? {
        val parts = text.trim().split(labelSeparator, limit = 2)
        if (parts.size != 2) return null
        val label = canonicalLabel(parts[0]) ?: return null
        return label to parts[1].trim()
    }

    private fun detectKind(texts: List<String>, transfer: PersonTransfer?): PageKind? {
        fun has(words: List<String>) = texts.any { line -> words.any { it in line } }
        val signs = texts.mapNotNull { PaymentText.standaloneAmount(it)?.sign }
        val detail = (transfer != null || has(detailWords)) && signs.isNotEmpty()
        return when {
            has(refundWords) -> PageKind.REFUND
            // 转给别人的钱：“对方已收钱”“韩梅梅已收款”说的是对方，不是我收到了钱
            transfer?.sent == true -> if (detail) PageKind.BILL_DETAIL else PageKind.PAYMENT_SUCCESS
            has(receiptWords) && '-' !in signs -> PageKind.RECEIPT
            detail -> PageKind.BILL_DETAIL
            has(successWords) -> PageKind.PAYMENT_SUCCESS
            else -> null
        }
    }

    /** 页面上最主要的金额：单独成行、字最大的那个；没有就找“实付金额 ¥28.00”这类行。 */
    private fun mainAmount(lines: List<ScreenLine>): Pair<Int, SignedAmount>? {
        val standalone = lines.mapIndexedNotNull { index, line ->
            PaymentText.standaloneAmount(line.text)?.let { Triple(index, it, line.height) }
        }
        standalone.maxWithOrNull(compareBy<Triple<Int, SignedAmount, Int>> { it.third }.thenByDescending { it.first })
            ?.let { return it.first to it.second }
        for (label in amountLabels) {
            lines.forEachIndexed { index, line ->
                if (line.text.replace(" ", "").startsWith(label)) {
                    PaymentText.amountIn(line.text)?.let { return index to it }
                }
            }
        }
        return null
    }

    /** “商户全称 瑞幸咖啡” → “瑞幸咖啡”。按标签优先级找；标签必须是这一行的第一个词。 */
    private fun labeledValue(texts: List<String>, labels: List<String>): String? {
        val pairs = texts.mapNotNull(::splitLabel)
        for (label in labels) {
            for ((head, value) in pairs) {
                if (head == label && value.isNotEmpty() && PaymentText.standaloneAmount(value) == null) return value
            }
        }
        return null
    }

    /**
     * 没有标签时，商户名是金额旁边的标题：微信账单详情在金额上方，商家服务页的“交易详情”在金额下方，
     * 上方紧挨着的反而是“服务 交易详情”标签栏。从近到远找，优先单独一片、和金额对齐的那行。
     */
    private fun titleNear(lines: List<ScreenLine>, amountIndex: Int): String? {
        val amount = lines[amountIndex]
        val nearby = (1..TITLE_RANGE_ABOVE)
            .flatMap { distance ->
                listOfNotNull(
                    amountIndex - distance,
                    (amountIndex + distance).takeIf { distance <= TITLE_RANGE_BELOW },
                )
            }
            .filter { it in lines.indices }
            .map { lines[it] }
            .filter { looksLikeName(it.text) }
        return (
            nearby.firstOrNull { it.pieces == 1 && it.alignsWith(amount) }
                ?: nearby.firstOrNull { it.pieces == 1 }
                ?: nearby.firstOrNull()
            )?.text
    }

    /** 和金额居中对齐或左对齐。不知道位置时不算对齐。 */
    private fun ScreenLine.alignsWith(other: ScreenLine): Boolean {
        if (!hasPosition || !other.hasPosition) return false
        val tolerance = max(24f, max(right - left, other.right - other.left) * 0.25f)
        return abs(centerX - other.centerX) <= tolerance || abs(left - other.left) <= tolerance
    }

    private fun looksLikeName(line: String): Boolean {
        val text = line.trim()
        if (text.length !in 2..40) return false
        // “商户全称 xxx有限公司”这类“标签 值”的行不是标题
        if (splitLabel(text) != null) return false
        // 状态、按钮和“交易单号 …”这类标签行都不是商户名
        if (noise.any { text == it || text.startsWith(it) || (text.length <= it.length + 2 && it in text) }) return false
        // 合并进来的标签栏、按钮：有一段是这类词就不是标题（“服务 交易详情”“饿了么 喜欢”）
        if (text.split(' ').any { it in noise }) return false
        if (PaymentText.standaloneAmount(text) != null || PaymentText.amountIn(text) != null) return false
        if (clockTime.containsMatchIn(text)) return false
        if (text.none { it.isLetter() }) return false
        return true
    }

    private fun cleanMerchant(name: String): String =
        name.removePrefix("付款给").removePrefix("支付给").removePrefix("转账给").trim().take(60)

    private fun cleanMethod(method: String): String = method.replace(methodLinks, "").replace(methodTail, "").trim()

    private fun occurredAt(texts: List<String>, now: Long, zone: ZoneId): Long? {
        for (label in timeLabels) {
            texts.firstOrNull { text -> splitLabel(text)?.first == label || text.trim().startsWith(label) }
                ?.let { PaymentText.dateTimeIn(it, now, zone) }
                ?.let { return it }
        }
        return texts.firstNotNullOfOrNull { PaymentText.dateTimeIn(it, now, zone) }
    }
}

/**
 * 微信里给个人转账。对方的名字不在“收款方”这类标签里，而在标题或状态句里：
 * 账单详情是“转账-转给韩梅梅”“转账-来自韩梅梅”，结果页是“待韩梅梅确认收款”，转账详情是“韩梅梅已收款”。
 *
 * @param sent true 是我转出去的，false 是别人转给我的
 * @param peer 对方的名字，页面上只写“对方”“朋友”时为空
 */
internal class PersonTransfer private constructor(val sent: Boolean, private val peer: String) {

    /** 用作商户名和备注：“转给韩梅梅”“来自韩梅梅”。 */
    val title: String get() = if (peer.isEmpty()) "转账" else (if (sent) "转给" else "来自") + peer

    companion object {
        private val sentTitle = Regex("""^转[账帐]\s*[-—－–一]?\s*转?给\s*(.+)$""")
        private val receivedTitle = Regex("""^转[账帐]\s*[-—－–一]?\s*来自\s*(.+)$""")
        private val waiting = Regex("""^[待侍]\s*(.+?)\s*(?:确认)?\s*收(?:款|钱)$""")
        private val accepted = Regex("""^(.+?)\s*已\s*(?:确认)?收(?:款|钱)$""")

        /** 昵称后面打了星号的实名：“韩梅梅(**梅)”。 */
        private val maskedName = Regex("""\s*[(（][^()（）]*[*＊][^()（）]*[)）]$""")

        /** “待你收款”“你已收款”：收钱的是我，不是转给别人。 */
        private val me = setOf("你", "您", "确认")
        private val unnamed = setOf("对方", "朋友", "收款人", "商家")

        /**
         * @param texts 页面上的各行
         * @param values 同样的各行，“标签 值”的行只留值（“当前状态 朋友已收钱” → “朋友已收钱”）
         */
        fun find(texts: List<String>, values: List<String>): PersonTransfer? {
            val lines = values.map { it.trim() }
            fun first(regex: Regex) = lines.firstNotNullOfOrNull { regex.find(it)?.groupValues?.get(1)?.trim() }

            first(receivedTitle)?.let { return PersonTransfer(sent = false, peer = clean(it)) }
            fun all(regex: Regex) = lines.mapNotNull { regex.find(it)?.groupValues?.get(1)?.trim() }.filterNot { it in me }
            // “今日已收款”这类收款页也是“某某已收款”的样子：页面上写着“转账”才算
            val aboutTransfer = texts.any { "转账" in it }
            val names = listOfNotNull(first(sentTitle)) + all(waiting) +
                all(accepted).filter { aboutTransfer || it in unnamed }
            if (names.isEmpty()) return null
            return PersonTransfer(sent = true, peer = names.map(::clean).firstOrNull { it.isNotEmpty() }.orEmpty())
        }

        private fun clean(name: String): String = name.replace(maskedName, "").trim().takeUnless { it in unnamed }.orEmpty().take(30)
    }
}
