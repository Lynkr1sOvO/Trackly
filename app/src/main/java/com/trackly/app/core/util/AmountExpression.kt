package com.trackly.app.core.util

import androidx.compose.runtime.Immutable
import java.math.BigDecimal

/**
 * 记账键盘上的算式，例如 `12+8.5-3`。只支持加减；每个数最多 8 位整数、2 位小数。
 * 不可变，每次按键返回新实例。内部用 ASCII `+`/`-`，展示时换成真正的减号。
 */
@Immutable
data class AmountExpression(val text: String = "") {

    val isEmpty: Boolean get() = text.isEmpty()

    /** 是否包含运算（运算符不可能出现在开头）。 */
    val hasOperator: Boolean get() = text.any { it == '+' || it == '-' }

    val displayText: String get() = text.replace('-', '−')

    private val currentOperand: String
        get() {
            val index = text.indexOfLast { it == '+' || it == '-' }
            return if (index == -1) text else text.substring(index + 1)
        }

    fun inputDigit(digit: Char): AmountExpression {
        require(digit in '0'..'9') { "not a digit: $digit" }
        val operand = currentOperand
        val dotIndex = operand.indexOf('.')
        if (dotIndex >= 0) {
            val fractionDigits = operand.length - dotIndex - 1
            return if (fractionDigits >= MAX_FRACTION_DIGITS) this else copy(text = text + digit)
        }
        if (operand == "0") {
            // 避免前导零：0 后面再输入数字直接替换
            return if (digit == '0') this else copy(text = text.dropLast(1) + digit)
        }
        return if (operand.length >= MAX_INTEGER_DIGITS) this else copy(text = text + digit)
    }

    fun inputDot(): AmountExpression {
        val operand = currentOperand
        return when {
            operand.contains('.') -> this
            operand.isEmpty() -> copy(text = text + "0.")
            else -> copy(text = "$text.")
        }
    }

    fun inputOperator(operator: Char): AmountExpression {
        require(operator == '+' || operator == '-') { "not an operator: $operator" }
        if (text.isEmpty()) return this
        val base = when (text.last()) {
            '+', '-', '.' -> text.dropLast(1)
            else -> text
        }
        return if (base.isEmpty()) this else copy(text = base + operator)
    }

    fun backspace(): AmountExpression = if (text.isEmpty()) this else copy(text = text.dropLast(1))

    fun clear(): AmountExpression = AmountExpression()

    /** 计算结果（分）。空算式返回 null；结尾多余的运算符或小数点会被忽略。 */
    fun evaluate(): Long? {
        if (text.isEmpty()) return null
        var total = 0L
        var sign = 1L
        val number = StringBuilder()

        fun flush(): Boolean {
            val raw = number.toString().trimEnd('.')
            number.clear()
            if (raw.isEmpty()) return true
            val minor = runCatching { BigDecimal(raw).movePointRight(2).longValueExact() }.getOrNull()
                ?: return false
            total += sign * minor
            return true
        }

        for (char in text) {
            if (char == '+' || char == '-') {
                if (!flush()) return null
                sign = if (char == '+') 1L else -1L
            } else {
                number.append(char)
            }
        }
        return if (flush()) total else null
    }

    /** 把算式折叠成结果，例如 `12+8.5` → `20.5`。结果为负时保持原样。 */
    fun collapse(): AmountExpression {
        val result = evaluate() ?: return this
        return when {
            result < 0 -> this
            result == 0L -> AmountExpression("0")
            else -> fromMinor(result)
        }
    }

    companion object {
        const val MAX_INTEGER_DIGITS = 8
        const val MAX_FRACTION_DIGITS = 2

        /** 单笔金额上限：99,999,999.99 元。 */
        const val MAX_AMOUNT: Long = 9_999_999_999L

        fun fromMinor(minor: Long): AmountExpression {
            if (minor <= 0) return AmountExpression()
            val plain = BigDecimal.valueOf(minor).movePointLeft(2).stripTrailingZeros().toPlainString()
            return AmountExpression(plain)
        }
    }
}
