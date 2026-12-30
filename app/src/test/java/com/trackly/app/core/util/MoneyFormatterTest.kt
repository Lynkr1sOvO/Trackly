package com.trackly.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyFormatterTest {

    @Test
    fun formatsWithGroupingAndTwoDecimals() {
        assertEquals("¥1,234.50", MoneyFormatter.format(123_450))
        assertEquals("¥0.00", MoneyFormatter.format(0))
        assertEquals("¥0.05", MoneyFormatter.format(5))
        assertEquals("¥12,345,678.90", MoneyFormatter.format(1_234_567_890))
    }

    @Test
    fun negativeUsesTrueMinusSign() {
        assertEquals("−¥12.30", MoneyFormatter.format(-1_230))
    }

    @Test
    fun signedAddsPlusForPositive() {
        assertEquals("+¥8,000.00", MoneyFormatter.format(800_000, signed = true))
        assertEquals("¥0.00", MoneyFormatter.format(0, signed = true))
    }

    @Test
    fun canOmitSymbol() {
        assertEquals("1,000,000.01", MoneyFormatter.format(100_000_001, withSymbol = false))
    }

    @Test
    fun plainIsMachineReadable() {
        assertEquals("1234.50", MoneyFormatter.plain(123_450))
        assertEquals("-0.05", MoneyFormatter.plain(-5))
        assertEquals("0.00", MoneyFormatter.plain(0))
    }

    @Test
    fun compactChinese() {
        assertEquals("1.2万", MoneyFormatter.compact(1_234_500, chinese = true))
        assertEquals("9999", MoneyFormatter.compact(999_900, chinese = true))
        assertEquals("3亿", MoneyFormatter.compact(30_000_000_000, chinese = true))
        assertEquals("0", MoneyFormatter.compact(0, chinese = true))
    }

    @Test
    fun compactEnglish() {
        assertEquals("12.3k", MoneyFormatter.compact(1_234_500, chinese = false))
        assertEquals("999", MoneyFormatter.compact(99_900, chinese = false))
        assertEquals("10k", MoneyFormatter.compact(999_900, chinese = false))
        assertEquals("1.5M", MoneyFormatter.compact(150_000_000, chinese = false))
    }

    @Test
    fun briefIsSignedAndKeepsCentsUntilTenThousand() {
        assertEquals("−38.5", MoneyFormatter.brief(-3_850, chinese = true))
        assertEquals("+7.36", MoneyFormatter.brief(736, chinese = true))
        assertEquals("−1200", MoneyFormatter.brief(-120_000, chinese = true))
        assertEquals("+9999.99", MoneyFormatter.brief(999_999, chinese = true))
        assertEquals("−1.2万", MoneyFormatter.brief(-1_234_500, chinese = true))
        assertEquals("+12.3k", MoneyFormatter.brief(1_234_500, chinese = false))
    }

    @Test
    fun parsesUserInput() {
        assertEquals(123_450L, MoneyFormatter.parse("1234.5"))
        assertEquals(123_450L, MoneyFormatter.parse(" 1,234.50 "))
        assertEquals(-500L, MoneyFormatter.parse("-5"))
        assertEquals(0L, MoneyFormatter.parse("0"))
        assertNull(MoneyFormatter.parse("abc"))
        assertNull(MoneyFormatter.parse("1.234"))
        assertNull(MoneyFormatter.parse(""))
    }
}
