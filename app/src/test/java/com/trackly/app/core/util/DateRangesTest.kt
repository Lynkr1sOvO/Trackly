package com.trackly.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class DateRangesTest {
    private val shanghai = ZoneId.of("Asia/Shanghai")

    private fun millis(dateTime: LocalDateTime, zone: ZoneId = shanghai) =
        dateTime.atZone(zone).toInstant().toEpochMilli()

    @Test
    fun monthRangeCoversWholeMonthInZone() {
        val range = DateRanges.month(YearMonth.of(2026, 12), shanghai)
        assertEquals(millis(LocalDateTime.of(2026, 12, 1, 0, 0)), range.start)
        assertEquals(millis(LocalDateTime.of(2027, 1, 1, 0, 0)), range.endExclusive)
    }

    @Test
    fun yearRangeCoversWholeYear() {
        val range = DateRanges.year(2026, shanghai)
        assertEquals(millis(LocalDateTime.of(2026, 1, 1, 0, 0)), range.start)
        assertEquals(millis(LocalDateTime.of(2027, 1, 1, 0, 0)), range.endExclusive)
    }

    @Test
    fun startOfWeekFollowsConfiguredFirstDay() {
        val thursday = LocalDate.of(2026, 12, 10)
        assertEquals(LocalDate.of(2026, 12, 7), thursday.startOfWeek(DayOfWeek.MONDAY))
        assertEquals(LocalDate.of(2026, 12, 6), thursday.startOfWeek(DayOfWeek.SUNDAY))
        // 起始日当天就是这一周的第一天；周日在“周一开头”时属于上一周
        val sunday = LocalDate.of(2026, 12, 6)
        assertEquals(sunday, sunday.startOfWeek(DayOfWeek.SUNDAY))
        assertEquals(LocalDate.of(2026, 11, 30), sunday.startOfWeek(DayOfWeek.MONDAY))
    }

    @Test
    fun weekRangeCoversSevenDaysAcrossYearEnd() {
        val range = DateRanges.week(LocalDate.of(2026, 12, 28), shanghai)
        assertEquals(millis(LocalDateTime.of(2026, 12, 28, 0, 0)), range.start)
        assertEquals(millis(LocalDateTime.of(2027, 1, 4, 0, 0)), range.endExclusive)
    }

    @Test
    fun rangeContainsIsHalfOpen() {
        val range = DateRanges.month(YearMonth.of(2026, 2), shanghai)
        assertEquals(true, millis(LocalDateTime.of(2026, 2, 28, 23, 59)) in range)
        assertEquals(false, range.endExclusive in range)
        assertEquals(true, range.start in range)
    }

    @Test
    fun epochMillisToLocalDateUsesZone() {
        val lateNight = millis(LocalDateTime.of(2026, 12, 31, 23, 30))
        assertEquals(LocalDate.of(2026, 12, 31), lateNight.toLocalDate(shanghai))
        assertEquals(LocalDate.of(2026, 12, 31), lateNight.toLocalDate(ZoneId.of("UTC")))
        assertEquals(LocalDate.of(2027, 1, 1), lateNight.toLocalDate(ZoneId.of("Asia/Tokyo")))
    }

    @Test
    fun combinesDateWithTimeOfDay() {
        val result = DateRanges.combine(LocalDate.of(2026, 12, 6), 13 * 3_600_000L + 5 * 60_000L, shanghai)
        assertEquals(millis(LocalDateTime.of(2026, 12, 6, 13, 5)), result)
    }
}
