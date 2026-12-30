package com.trackly.app.core.util

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** 半开区间 [start, endExclusive)，单位为 epoch 毫秒。 */
data class TimeRange(val start: Long, val endExclusive: Long) {
    operator fun contains(millis: Long): Boolean = millis >= start && millis < endExclusive
}

/** 记录存 epoch 毫秒；按日/月/年统计时按系统时区换算。 */
object DateRanges {
    fun day(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()) =
        TimeRange(date.startMillis(zone), date.plusDays(1).startMillis(zone))

    /** 从 [start] 开始的 7 天。 */
    fun week(start: LocalDate, zone: ZoneId = ZoneId.systemDefault()) =
        TimeRange(start.startMillis(zone), start.plusDays(7).startMillis(zone))

    fun month(month: YearMonth, zone: ZoneId = ZoneId.systemDefault()) =
        TimeRange(month.atDay(1).startMillis(zone), month.plusMonths(1).atDay(1).startMillis(zone))

    fun year(year: Int, zone: ZoneId = ZoneId.systemDefault()) =
        TimeRange(LocalDate.of(year, 1, 1).startMillis(zone), LocalDate.of(year + 1, 1, 1).startMillis(zone))

    /** 日期 + 一天中的毫秒数 → 时间戳。用于“改了日期但保留原来的时刻”。 */
    fun combine(date: LocalDate, millisOfDay: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val time = LocalTime.ofNanoOfDay(millisOfDay.coerceIn(0, MILLIS_PER_DAY - 1) * 1_000_000)
        return date.atTime(time).atZone(zone).toInstant().toEpochMilli()
    }

    const val MILLIS_PER_DAY = 86_400_000L
}

/** 这一天所在的那一周的第一天。 */
fun LocalDate.startOfWeek(firstDayOfWeek: DayOfWeek): LocalDate =
    with(TemporalAdjusters.previousOrSame(firstDayOfWeek))

fun LocalDate.startMillis(zone: ZoneId = ZoneId.systemDefault()): Long =
    atStartOfDay(zone).toInstant().toEpochMilli()

fun Long.toLocalDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(this).atZone(zone).toLocalDate()

fun Long.toLocalDateTime(zone: ZoneId = ZoneId.systemDefault()): LocalDateTime =
    Instant.ofEpochMilli(this).atZone(zone).toLocalDateTime()

fun Long.millisOfDay(zone: ZoneId = ZoneId.systemDefault()): Long =
    toLocalDateTime(zone).toLocalTime().toNanoOfDay() / 1_000_000
