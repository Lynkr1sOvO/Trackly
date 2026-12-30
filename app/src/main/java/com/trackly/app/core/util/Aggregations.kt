package com.trackly.app.core.util

import com.trackly.app.core.database.model.AmountAt
import com.trackly.app.core.database.model.TransactionDetail
import com.trackly.app.core.database.model.TypeTotal
import com.trackly.app.core.model.TransactionType
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class DayGroup(
    val date: LocalDate,
    val expense: Long,
    val income: Long,
    val items: List<TransactionDetail>,
)

data class PeriodSummary(val expense: Long = 0, val income: Long = 0) {
    val balance: Long get() = income - expense
}

/** 纯函数：分组、分桶、汇总。转账不计入收支。 */
object Aggregations {

    /** 按本地日期分组；输入已按时间倒序，输出保持同样顺序。 */
    fun groupByDay(items: List<TransactionDetail>, zone: ZoneId = ZoneId.systemDefault()): List<DayGroup> =
        items.groupBy { it.occurredAt.toLocalDate(zone) }.map { (date, records) ->
            DayGroup(
                date = date,
                expense = records.sumOf { if (it.type == TransactionType.EXPENSE) it.amount else 0L },
                income = records.sumOf { if (it.type == TransactionType.INCOME) it.amount else 0L },
                items = records,
            )
        }

    /** 有记录的每一天的收支合计。只有转账的日子也在里面，合计为 0。 */
    fun dailyTotals(items: List<TransactionDetail>, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, PeriodSummary> =
        items.groupBy { it.occurredAt.toLocalDate(zone) }.mapValues { (_, records) -> summarize(records) }

    fun summarize(items: List<TransactionDetail>): PeriodSummary = PeriodSummary(
        expense = items.sumOf { if (it.type == TransactionType.EXPENSE) it.amount else 0L },
        income = items.sumOf { if (it.type == TransactionType.INCOME) it.amount else 0L },
    )

    @JvmName("summarizeTotals")
    fun summarize(totals: List<TypeTotal>): PeriodSummary = PeriodSummary(
        expense = totals.filter { it.type == TransactionType.EXPENSE }.sumOf { it.total },
        income = totals.filter { it.type == TransactionType.INCOME }.sumOf { it.total },
    )

    /** 一个月里每天的金额，下标 0 是 1 号。不在该月的数据会被忽略。 */
    fun dailyBuckets(amounts: List<AmountAt>, month: YearMonth, zone: ZoneId = ZoneId.systemDefault()): LongArray {
        val buckets = LongArray(month.lengthOfMonth())
        for (entry in amounts) {
            val date = entry.occurredAt.toLocalDate(zone)
            if (YearMonth.from(date) == month) buckets[date.dayOfMonth - 1] += entry.amount
        }
        return buckets
    }

    /** 一周里每天的金额，下标 0 是 [weekStart] 那天。 */
    fun weekBuckets(amounts: List<AmountAt>, weekStart: LocalDate, zone: ZoneId = ZoneId.systemDefault()): LongArray {
        val buckets = LongArray(7)
        for (entry in amounts) {
            val index = ChronoUnit.DAYS.between(weekStart, entry.occurredAt.toLocalDate(zone))
            if (index in 0..6) buckets[index.toInt()] += entry.amount
        }
        return buckets
    }

    /** 一年里每月的金额，下标 0 是 1 月。 */
    fun monthlyBuckets(amounts: List<AmountAt>, year: Int, zone: ZoneId = ZoneId.systemDefault()): LongArray {
        val buckets = LongArray(12)
        for (entry in amounts) {
            val date = entry.occurredAt.toLocalDate(zone)
            if (date.year == year) buckets[date.monthValue - 1] += entry.amount
        }
        return buckets
    }

    /** 日均：进行中的周期按已过天数（含今天），过去的周期按全部天数，未来的周期为 0。 */
    fun dailyAverage(total: Long, first: LocalDate, last: LocalDate, today: LocalDate): Long =
        average(total, elapsedDays(first, last, today))

    fun dailyAverage(total: Long, month: YearMonth, today: LocalDate): Long =
        dailyAverage(total, month.atDay(1), month.atEndOfMonth(), today)

    fun dailyAverage(total: Long, year: Int, today: LocalDate): Long =
        dailyAverage(total, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), today)

    /** 四舍五入到分（金额总是非负）。 */
    private fun average(total: Long, days: Long): Long = if (days <= 0) 0 else (total + days / 2) / days

    private fun elapsedDays(first: LocalDate, last: LocalDate, today: LocalDate): Long = when {
        today.isBefore(first) -> 0
        today.isAfter(last) -> ChronoUnit.DAYS.between(first, last) + 1
        else -> ChronoUnit.DAYS.between(first, today) + 1
    }
}
