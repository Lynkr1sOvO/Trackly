package com.trackly.app.core.util

import java.time.DayOfWeek
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** 月历的排版：一个月占几行，每天在第几格（从 0 数起，一行 7 格）。1 号前面和月末后面的格子空着。 */
class MonthGrid(private val month: YearMonth, firstDayOfWeek: DayOfWeek) {
    private val leading = Math.floorMod(month.atDay(1).dayOfWeek.value - firstDayOfWeek.value, 7)

    val rows: Int = (leading + month.lengthOfMonth() + 6) / 7

    fun indexOf(dayOfMonth: Int): Int = leading + dayOfMonth - 1

    /** 第 [index] 格是几号；空格返回 null。 */
    fun dayAt(index: Int): Int? = (index - leading + 1).takeIf { it in 1..month.lengthOfMonth() }
}

/** 月历左右翻页的页码，和月份一一对应。 */
object CalendarPages {
    private val first = YearMonth.of(1970, 1)
    private val last = YearMonth.of(2199, 12)

    val count: Int = ChronoUnit.MONTHS.between(first, last).toInt() + 1

    fun pageOf(month: YearMonth): Int = ChronoUnit.MONTHS.between(first, month).toInt().coerceIn(0, count - 1)

    fun monthAt(page: Int): YearMonth = first.plusMonths(page.toLong())
}
