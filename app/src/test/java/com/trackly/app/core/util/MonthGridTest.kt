package com.trackly.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.YearMonth

class MonthGridTest {
    @Test
    fun firstDayFollowsTheWeekStart() {
        // 2026 年 12 月 1 日是周二
        val monday = MonthGrid(YearMonth.of(2026, 12), DayOfWeek.MONDAY)
        assertEquals(1, monday.indexOf(1))
        assertNull(monday.dayAt(0))
        assertEquals(1, monday.dayAt(1))
        assertEquals(5, monday.rows)

        val sunday = MonthGrid(YearMonth.of(2026, 12), DayOfWeek.SUNDAY)
        assertEquals(2, sunday.indexOf(1))
        assertEquals(5, sunday.rows)
    }

    @Test
    fun rowsRangeFromFourToSix() {
        // 2027 年 2 月从周一开始，正好 28 天
        assertEquals(4, MonthGrid(YearMonth.of(2027, 2), DayOfWeek.MONDAY).rows)
        assertEquals(5, MonthGrid(YearMonth.of(2027, 2), DayOfWeek.SUNDAY).rows)
        // 2026 年 8 月 1 日是周六
        assertEquals(6, MonthGrid(YearMonth.of(2026, 8), DayOfWeek.MONDAY).rows)
    }

    @Test
    fun everyDayHasItsOwnCell() {
        for (first in listOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY)) {
            var month = YearMonth.of(2024, 1)
            repeat(36) {
                val grid = MonthGrid(month, first)
                val days = (0 until grid.rows * 7).mapNotNull(grid::dayAt)
                assertEquals("$month", (1..month.lengthOfMonth()).toList(), days)
                for (day in days) {
                    // 同一列永远是同一个星期几
                    assertEquals(month.atDay(day).dayOfWeek, first.plus((grid.indexOf(day) % 7).toLong()))
                }
                month = month.plusMonths(1)
            }
        }
    }

    @Test
    fun pagesAndMonthsMatch() {
        for (month in listOf(YearMonth.of(1970, 1), YearMonth.of(2026, 12), YearMonth.of(2199, 12))) {
            assertEquals(month, CalendarPages.monthAt(CalendarPages.pageOf(month)))
        }
        assertEquals(CalendarPages.pageOf(YearMonth.of(2026, 12)) + 1, CalendarPages.pageOf(YearMonth.of(2027, 1)))
        // 超出范围的月份停在两头，不会算出不存在的页
        assertEquals(0, CalendarPages.pageOf(YearMonth.of(1900, 1)))
        assertEquals(CalendarPages.count - 1, CalendarPages.pageOf(YearMonth.of(2300, 1)))
    }
}
