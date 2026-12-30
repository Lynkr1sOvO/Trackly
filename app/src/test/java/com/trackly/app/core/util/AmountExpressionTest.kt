package com.trackly.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountExpressionTest {

    /** 用字符模拟按键：数字、'.'、'+'、'-'，'<' 表示退格。 */
    private fun type(keys: String): AmountExpression = keys.fold(AmountExpression()) { expression, key ->
        when (key) {
            '.' -> expression.inputDot()
            '+', '-' -> expression.inputOperator(key)
            '<' -> expression.backspace()
            else -> expression.inputDigit(key)
        }
    }

    @Test
    fun digitsAndDecimal() {
        assertEquals("12.5", type("12.5").text)
        assertEquals(1250L, type("12.5").evaluate())
    }

    @Test
    fun atMostTwoFractionDigits() {
        assertEquals("1.23", type("1.234").text)
    }

    @Test
    fun leadingZeroIsReplaced() {
        assertEquals("5", type("05").text)
        assertEquals("0", type("00").text)
        assertEquals("3+5", type("3+05").text)
    }

    @Test
    fun dotOnEmptyOperandAddsZero() {
        assertEquals("0.5", type(".5").text)
        assertEquals("3+0.5", type("3+.5").text)
    }

    @Test
    fun secondDotIsIgnored() {
        assertEquals("1.5", type("1.5.").text)
        assertEquals("1.5", type("1..5").text)
    }

    @Test
    fun integerDigitsAreLimited() {
        assertEquals("12345678", type("123456789").text)
    }

    @Test
    fun addsAndSubtracts() {
        assertEquals(2050L, type("12+8.5").evaluate())
        assertEquals(350L, type("5-1.5").evaluate())
        assertEquals(1001L, type("0.01+10").evaluate())
    }

    @Test
    fun operatorCannotStartExpression() {
        assertEquals("", type("+").text)
        assertEquals("", type("-").text)
    }

    @Test
    fun repeatedOperatorReplacesPrevious() {
        assertEquals("12-", type("12+-").text)
    }

    @Test
    fun operatorAfterDotDropsTheDot() {
        assertEquals("12+", type("12.+").text)
    }

    @Test
    fun trailingOperatorOrDotIsIgnoredWhenEvaluating() {
        assertEquals(1200L, type("12+").evaluate())
        assertEquals(1200L, type("12.").evaluate())
    }

    @Test
    fun backspaceRemovesLastKey() {
        assertEquals("12", type("123<").text)
        assertEquals("", type("1<").text)
        assertEquals("", type("<").text)
    }

    @Test
    fun emptyEvaluatesToNull() {
        assertNull(AmountExpression().evaluate())
    }

    @Test
    fun negativeResultIsReportedAsIs() {
        assertEquals(-300L, type("5-8").evaluate())
    }

    @Test
    fun collapseReplacesExpressionWithResult() {
        assertEquals("20.5", type("12+8.5").collapse().text)
        assertEquals("20", type("12+8").collapse().text)
        assertEquals("0", type("5-5").collapse().text)
    }

    @Test
    fun negativeResultIsNotCollapsed() {
        assertEquals("5-8", type("5-8").collapse().text)
    }

    @Test
    fun fromMinorProducesShortestText() {
        assertEquals("28.5", AmountExpression.fromMinor(2850).text)
        assertEquals("28", AmountExpression.fromMinor(2800).text)
        assertEquals("28.05", AmountExpression.fromMinor(2805).text)
        assertEquals("0.05", AmountExpression.fromMinor(5).text)
        assertEquals("", AmountExpression.fromMinor(0).text)
    }

    @Test
    fun hasOperatorOnlyWhenTermsAreCombined() {
        assertTrue(type("1+2").hasOperator)
        assertTrue(type("1+").hasOperator)
        assertFalse(type("12").hasOperator)
        assertFalse(AmountExpression().hasOperator)
    }

    @Test
    fun displayUsesTrueMinusSign() {
        assertEquals("5−1", type("5-1").displayText)
    }
}
