package com.trackly.app.core.capture

import com.trackly.app.core.util.AmountExpression
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** 页面上的一个金额。[sign] 为 '+'、'-'，没写正负号时为空。 */
data class SignedAmount(val minor: Long, val sign: Char?)

/** 付款页面上的金额、时间和商户名的解析小工具。都是纯函数。 */
object PaymentText {

    // 识别出的 “¥” 有时会变成 “Y”；负号可能是全角或数学符号
    private const val SIGN = """([+\-−－]?)"""
    private const val CURRENCY = """[¥￥Y]?"""
    private const val NUMBER = """(\d{1,3}(?:,\d{3})+|\d+)(?:\.(\d{1,2}))?"""

    /** 整行只有一个金额，例如“¥28.00”“-28.00”“+1,250.00”“28.00元”。 */
    private val standalone = Regex("""^$SIGN\s*$CURRENCY\s*$NUMBER\s*元?$""")

    /** 一行里任意位置的金额，用于“实付金额 ¥28.00”这类带标签的行。 */
    private val anywhere = Regex("""$SIGN\s*[¥￥]\s*$NUMBER|$SIGN\s*$NUMBER\s*元""")

    /** 整行只有一个金额时返回它。 */
    fun standaloneAmount(line: String): SignedAmount? {
        val match = standalone.matchEntire(line.replace(" ", "")) ?: return null
        return toAmount(match.groupValues[1], match.groupValues[2], match.groupValues[3])
    }

    /** 找出行内第一个带货币符号或“元”的金额。 */
    fun amountIn(line: String): SignedAmount? {
        val match = anywhere.find(line) ?: return null
        val groups = match.groupValues
        return if (groups[2].isNotEmpty()) {
            toAmount(groups[1], groups[2], groups[3])
        } else {
            toAmount(groups[4], groups[5], groups[6])
        }
    }

    private fun toAmount(sign: String, integer: String, fraction: String): SignedAmount? {
        val value = BigDecimal("${integer.replace(",", "")}.${fraction.ifEmpty { "0" }}")
        val minor = value.movePointRight(2).toLong()
        if (minor <= 0 || minor > AmountExpression.MAX_AMOUNT) return null
        val normalizedSign = when (sign) {
            "+" -> '+'
            "-", "−", "－" -> '-'
            else -> null
        }
        return SignedAmount(minor, normalizedSign)
    }

    private val fullDateTime =
        Regex("""(\d{4})\s*[年\-/.]\s*(\d{1,2})\s*[月\-/.]\s*(\d{1,2})\s*日?\s*(\d{1,2}):(\d{2})(?::(\d{2}))?""")
    private val monthDayTime = Regex("""(\d{1,2})\s*[月\-/]\s*(\d{1,2})\s*日?\s+(\d{1,2}):(\d{2})(?::(\d{2}))?""")
    private val relativeDayTime = Regex("""(今天|昨天)\s*(\d{1,2}):(\d{2})(?::(\d{2}))?""")

    /**
     * 解析一行里的日期时间，返回 epoch 毫秒。没写年份时取今年；如果这样算出来在未来，就算作去年。
     */
    fun dateTimeIn(line: String, now: Long, zone: ZoneId): Long? {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        fullDateTime.find(line)?.let { m ->
            val (year, month, day, hour, minute) = m.destructured
            return at(year.toInt(), month.toInt(), day.toInt(), hour.toInt(), minute.toInt(), m.groupValues[6], zone)
        }
        relativeDayTime.find(line)?.let { m ->
            val date = if (m.groupValues[1] == "昨天") today.minusDays(1) else today
            return at(date.year, date.monthValue, date.dayOfMonth, m.groupValues[2].toInt(), m.groupValues[3].toInt(), m.groupValues[4], zone)
        }
        monthDayTime.find(line)?.let { m ->
            val month = m.groupValues[1].toInt()
            val day = m.groupValues[2].toInt()
            val hour = m.groupValues[3].toInt()
            val minute = m.groupValues[4].toInt()
            val thisYear = at(today.year, month, day, hour, minute, m.groupValues[5], zone) ?: return null
            return if (thisYear > now + 86_400_000L) at(today.year - 1, month, day, hour, minute, m.groupValues[5], zone) else thisYear
        }
        return null
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: String, zone: ZoneId): Long? =
        runCatching {
            LocalDateTime.of(year, month, day, hour, minute, second.ifEmpty { "0" }.toInt())
                .atZone(zone).toInstant().toEpochMilli()
        }.getOrNull()
}

/** 商户名和支付方式的规范化：用来当“记住的规则”的键。 */
object MerchantName {
    private val bracketed = Regex("""[（(【\[].*?[）)】\]]""")
    private val separators = Regex("""[\s·•\-—_,，.。:：/|*＊]""")

    /** “瑞幸咖啡（科技园店）” → “瑞幸咖啡”。只用作匹配的键，不用于显示。 */
    fun normalize(merchant: String): String =
        merchant.replace(bracketed, "").replace(separators, "").lowercase().take(40)

    /** 支付方式保留卡号尾号（同一家银行可能有两张卡），只去掉空白。 */
    fun normalizeMethod(method: String): String = method.replace(Regex("""\s"""), "").take(40)
}

/**
 * 截图文字识别结果的清理。识别模型同时认繁体，微信、支付宝的页面却都是简体：
 * 常把“商户”认成“商戶”、“银行”认成“銀行”，标签就对不上了。只用于截图识别，无障碍读到的是原文。
 */
object OcrText {
    private const val TRADITIONAL = "戶銀狀詳時間單務費號額錢賬帳訂購寶實東華區廣門雲開關達會體億種類業電話網絡與為個來對發動運進過還現飲樂車據碼鐵長蘇漢鄭寧貴廈縣樓館價優紅綠藍黃馬魚雞麵湯燒點貨買賣聯繫際門診療藥醫學課書遊戲劇場園遊確認轉給說備營員"
    private const val SIMPLIFIED = "户银状详时间单务费号额钱账账订购宝实东华区广门云开关达会体亿种类业电话网络与为个来对发动运进过还现饮乐车据码铁长苏汉郑宁贵厦县楼馆价优红绿蓝黄马鱼鸡面汤烧点货买卖联系际门诊疗药医学课书游戏剧场园游确认转给说备营员"

    private val map: Map<Char, Char> = TRADITIONAL.zip(SIMPLIFIED).toMap()

    fun normalize(text: String): String = buildString(text.length) {
        text.forEach { append(map[it] ?: it) }
    }
}

/**
 * 无障碍读到的文字的清理。微信的轻应用页面（付款弹窗、支付结果）把文字写在给读屏软件的描述里：
 * 金额是念出来的说法“46点8 0元”，按钮后面跟着“按钮，单指双击即可执行”这类操作提示。
 */
object AccessibilityText {
    /** “46点8 0元”“7点36元”“5点5元” → “46.80元”“7.36元”“5.5元”。不带“元”的“18点05分”是时间，不动。 */
    private val spokenAmount = Regex("""(\d+)点\s*(\d)\s*(\d)?\s*元""")

    /** 读屏提示：整段去掉。 */
    private val hints = listOf("单指双击即可执行", "点按两次并按住可长按", "点按两次即可激活", "双击即可激活", "双击以激活")
    private val trailingButton = Regex("""[，,。、\s]*按钮[，,。、\s]*$""")
    private val trailingPunctuation = Regex("""[，,。、\s]+$""")

    fun normalize(text: String): String {
        var result = spokenAmount.replace(text) { match ->
            val (integer, tenth, hundredth) = match.destructured
            "${integer}.${tenth}${hundredth}元"
        }
        hints.forEach { result = result.replace(it, "") }
        result = result.replace(trailingPunctuation, "").replace(trailingButton, "")
        return result.replace(trailingPunctuation, "")
    }
}
