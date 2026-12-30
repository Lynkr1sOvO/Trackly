package com.trackly.app.core.util

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/** 金额（以“分”为单位的 Long）与文本之间的转换。首版只有人民币。 */
object MoneyFormatter {
    const val SYMBOL = "¥"
    const val MINUS = '−'

    /**
     * `123450` → `¥1,234.50`。负数用真正的减号 “−”；[signed] 为 true 时正数加 “+”。
     */
    fun format(minor: Long, signed: Boolean = false, withSymbol: Boolean = true): String {
        val absolute = abs(minor)
        val builder = StringBuilder()
        when {
            minor < 0 -> builder.append(MINUS)
            signed && minor > 0 -> builder.append('+')
        }
        if (withSymbol) builder.append(SYMBOL)
        appendGrouped(builder, absolute / 100)
        builder.append('.')
        val cents = absolute % 100
        if (cents < 10) builder.append('0')
        builder.append(cents)
        return builder.toString()
    }

    /** 机器可读格式，用于 CSV 和输入框：`1234.50`、`-0.05`。 */
    fun plain(minor: Long): String =
        BigDecimal.valueOf(minor).movePointLeft(2).setScale(2, RoundingMode.UNNECESSARY).toPlainString()

    /** 图表坐标等紧凑场景：中文 `1.2万`、`3亿`；英文 `12.3k`、`1.5M`。 */
    fun compact(minor: Long, chinese: Boolean): String {
        val yuan = BigDecimal.valueOf(minor).movePointLeft(2)
        val absolute = yuan.abs()

        fun scaled(divisor: Long, suffix: String): String =
            yuan.divide(BigDecimal.valueOf(divisor))
                .setScale(1, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString() + suffix

        val whole = { yuan.setScale(0, RoundingMode.HALF_UP).toPlainString() }
        return if (chinese) {
            when {
                absolute >= BigDecimal.valueOf(100_000_000) -> scaled(100_000_000, "亿")
                absolute >= BigDecimal.valueOf(10_000) -> scaled(10_000, "万")
                else -> whole()
            }
        } else {
            when {
                absolute >= BigDecimal.valueOf(1_000_000) -> scaled(1_000_000, "M")
                absolute >= BigDecimal.valueOf(1_000) -> scaled(1_000, "k")
                else -> whole()
            }
        }
    }

    /** 日历格子里的金额，总带正负号：一万元以内写全、去掉末尾的 0（`−38.5`、`+1200`），再大就用 [compact] 缩写。 */
    fun brief(minor: Long, chinese: Boolean): String {
        val absolute = abs(minor)
        val number = if (absolute < 10_000_00L) {
            BigDecimal.valueOf(absolute).movePointLeft(2).stripTrailingZeros().toPlainString()
        } else {
            compact(absolute, chinese)
        }
        return (if (minor < 0) MINUS else '+') + number
    }

    /** 解析用户输入的金额（元），最多两位小数；无效时返回 null。 */
    fun parse(input: String): Long? {
        val cleaned = input.trim()
            .replace(",", "")
            .replace("，", "")
            .replace(SYMBOL, "")
            .replace(MINUS, '-')
        if (cleaned.isEmpty()) return null
        val value = cleaned.toBigDecimalOrNull() ?: return null
        if (value.stripTrailingZeros().scale() > 2) return null
        return runCatching { value.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact() }
            .getOrNull()
    }

    private fun appendGrouped(builder: StringBuilder, value: Long) {
        val digits = value.toString()
        digits.forEachIndexed { index, char ->
            if (index > 0 && (digits.length - index) % 3 == 0) builder.append(',')
            builder.append(char)
        }
    }
}
