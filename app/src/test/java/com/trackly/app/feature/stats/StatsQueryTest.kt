package com.trackly.app.feature.stats

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class StatsQueryTest {
    private val today = LocalDate.of(2026, 12, 9) // 周三

    @Test
    fun weekFollowsFirstDayOfWeek() {
        val monday = StatsQuery(period = StatsPeriod.WEEK, anchor = today, firstDayOfWeek = DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2026, 12, 7), monday.firstDay)
        assertEquals(LocalDate.of(2026, 12, 13), monday.lastDay)

        val sunday = monday.copy(firstDayOfWeek = DayOfWeek.SUNDAY)
        assertEquals(LocalDate.of(2026, 12, 6), sunday.firstDay)
        assertEquals(LocalDate.of(2026, 12, 12), sunday.lastDay)
    }

    @Test
    fun shiftingMovesByOnePeriod() {
        val week = StatsQuery(period = StatsPeriod.WEEK, anchor = today)
        assertEquals(LocalDate.of(2026, 11, 30), week.shifted(-1, today).firstDay)
        assertEquals(LocalDate.of(2026, 12, 14), week.shifted(1, today).firstDay)

        val october = StatsQuery(period = StatsPeriod.MONTH, anchor = today).shifted(-2, today)
        assertEquals(LocalDate.of(2026, 10, 1), october.anchor)
        // 翻回本月时回到今天，再切到周视图看到的就是本周
        assertEquals(today, october.shifted(2, today).anchor)

        val year = StatsQuery(period = StatsPeriod.YEAR, anchor = today)
        assertEquals(LocalDate.of(2025, 1, 1), year.shifted(-1, today).anchor)
        assertEquals(today, year.shifted(-1, today).shifted(1, today).anchor)
    }

    @Test
    fun switchingFromPastMonthToWeekShowsItsFirstWeek() {
        val october = StatsQuery(period = StatsPeriod.MONTH, anchor = today).shifted(-2, today)
        // 10 月 1 日是周四，周一开头的那一周从 9 月 28 日开始
        assertEquals(LocalDate.of(2026, 9, 28), october.copy(period = StatsPeriod.WEEK).firstDay)
    }

    @Test
    fun weekTitleIsCompact() {
        val zh = Locale.SIMPLIFIED_CHINESE
        val monthDay = DateTimeFormatter.ofPattern("M月d日", zh)
        val fullDate = DateTimeFormatter.ofPattern("yyyy年M月d日", zh)
        val day = DateTimeFormatter.ofPattern("d日", zh)
        fun title(start: LocalDate) = weekTitle(start, start.plusDays(6), today, monthDay, fullDate, day)

        assertEquals("12月7日 – 13日", title(LocalDate.of(2026, 12, 7)))
        assertEquals("11月30日 – 12月6日", title(LocalDate.of(2026, 11, 30)))
        assertEquals("2025年3月3日 – 3月9日", title(LocalDate.of(2025, 3, 3)))
        assertEquals("2025年12月29日 – 2026年1月4日", title(LocalDate.of(2025, 12, 29)))
    }

    @Test
    fun currentPeriodFollowsTheDate() {
        val lastDay = LocalDate.of(2026, 12, 31) // 周四
        val newYear = lastDay.plusDays(1)
        val month = StatsQuery(period = StatsPeriod.MONTH, anchor = lastDay)
        assertEquals(LocalDate.of(2027, 1, 1), month.following(lastDay, newYear).firstDay)
        assertEquals(2027, month.copy(period = StatsPeriod.YEAR).following(lastDay, newYear).year)
        // 1 月 1 日还在同一周；过了周日才换
        val week = month.copy(period = StatsPeriod.WEEK)
        assertEquals(week.firstDay, week.following(lastDay, newYear).firstDay)
        assertEquals(LocalDate.of(2027, 1, 4), week.following(lastDay, LocalDate.of(2027, 1, 4)).firstDay)

        // 特意翻到的别的时间不变
        val november = month.shifted(-1, lastDay)
        assertEquals(november, november.following(lastDay, newYear))
        val lastYear = month.copy(period = StatsPeriod.YEAR).shifted(-1, lastDay)
        assertEquals(lastYear, lastYear.following(lastDay, newYear))
    }
}
