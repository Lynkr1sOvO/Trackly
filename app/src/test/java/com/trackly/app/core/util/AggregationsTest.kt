package com.trackly.app.core.util

import com.trackly.app.core.database.model.AmountAt
import com.trackly.app.core.database.model.TransactionDetail
import com.trackly.app.core.database.model.TypeTotal
import com.trackly.app.core.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class AggregationsTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    private fun at(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0) =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun detail(id: Long, type: TransactionType, amount: Long, occurredAt: Long) = TransactionDetail(
        id = id,
        type = type,
        amount = amount,
        accountId = 1,
        toAccountId = if (type == TransactionType.TRANSFER) 2 else null,
        categoryId = if (type == TransactionType.TRANSFER) null else 1,
        occurredAt = occurredAt,
        note = "",
        categoryName = null,
        categoryIconKey = null,
        categoryColorKey = null,
        accountName = "A",
        toAccountName = null,
    )

    @Test
    fun groupsByLocalDayAndExcludesTransfersFromTotals() {
        val items = listOf(
            detail(4, TransactionType.EXPENSE, 2_800, at(2026, 12, 6, 10)),
            detail(3, TransactionType.TRANSFER, 50_000, at(2026, 12, 6, 9)),
            detail(2, TransactionType.INCOME, 800_000, at(2026, 12, 6, 8)),
            detail(1, TransactionType.EXPENSE, 1_550, at(2026, 12, 5, 23, 59)),
        )
        val groups = Aggregations.groupByDay(items, zone)

        assertEquals(2, groups.size)
        assertEquals(LocalDate.of(2026, 12, 6), groups[0].date)
        assertEquals(2_800L, groups[0].expense)
        assertEquals(800_000L, groups[0].income)
        assertEquals(listOf(4L, 3L, 2L), groups[0].items.map { it.id })
        assertEquals(LocalDate.of(2026, 12, 5), groups[1].date)
        assertEquals(1_550L, groups[1].expense)
    }

    @Test
    fun dailyTotalsKeepDaysThatOnlyHaveTransfers() {
        val totals = Aggregations.dailyTotals(
            listOf(
                detail(4, TransactionType.EXPENSE, 2_800, at(2026, 12, 6, 10)),
                detail(3, TransactionType.INCOME, 800_000, at(2026, 12, 6, 8)),
                detail(2, TransactionType.EXPENSE, 1_550, at(2026, 12, 5, 23, 59)),
                detail(1, TransactionType.TRANSFER, 50_000, at(2026, 12, 4)),
            ),
            zone,
        )
        assertEquals(
            mapOf(
                LocalDate.of(2026, 12, 6) to PeriodSummary(expense = 2_800, income = 800_000),
                LocalDate.of(2026, 12, 5) to PeriodSummary(expense = 1_550),
                LocalDate.of(2026, 12, 4) to PeriodSummary(),
            ),
            totals,
        )
    }

    @Test
    fun dailyBucketsCoverEveryDayOfMonth() {
        val month = YearMonth.of(2026, 12)
        val buckets = Aggregations.dailyBuckets(
            listOf(
                AmountAt(at(2026, 12, 1, 0, 0), 100),
                AmountAt(at(2026, 12, 1, 18), 50),
                AmountAt(at(2026, 12, 31, 23, 59), 300),
                AmountAt(at(2027, 1, 1, 0, 0), 999),
            ),
            month,
            zone,
        )
        assertEquals(31, buckets.size)
        assertEquals(150L, buckets[0])
        assertEquals(300L, buckets[30])
        assertEquals(450L, buckets.sum())
    }

    @Test
    fun monthlyBucketsCoverTwelveMonths() {
        val buckets = Aggregations.monthlyBuckets(
            listOf(
                AmountAt(at(2026, 1, 1, 0, 0), 100),
                AmountAt(at(2026, 12, 31, 23, 0), 200),
                AmountAt(at(2025, 12, 31, 23, 0), 999),
            ),
            2026,
            zone,
        )
        assertEquals(12, buckets.size)
        assertEquals(100L, buckets[0])
        assertEquals(200L, buckets[11])
        assertEquals(300L, buckets.sum())
    }

    @Test
    fun summarizesTypeTotals() {
        val summary = Aggregations.summarize(
            listOf(TypeTotal(TransactionType.EXPENSE, 3_000), TypeTotal(TransactionType.INCOME, 10_000)),
        )
        assertEquals(3_000L, summary.expense)
        assertEquals(10_000L, summary.income)
        assertEquals(7_000L, summary.balance)
    }

    @Test
    fun averagePerDayUsesElapsedDaysForCurrentMonth() {
        val month = YearMonth.of(2026, 12)
        assertEquals(1_000L, Aggregations.dailyAverage(6_000, month, today = LocalDate.of(2026, 12, 6)))
        assertEquals(1_000L, Aggregations.dailyAverage(31_000, month, today = LocalDate.of(2027, 3, 1)))
        assertEquals(0L, Aggregations.dailyAverage(31_000, month, today = LocalDate.of(2026, 11, 1)))
    }

    @Test
    fun averagePerDayRoundsToNearestCent() {
        val today = LocalDate.of(2026, 12, 6) // 2026 年已过 340 天
        assertEquals(2_353L, Aggregations.dailyAverage(800_000, 2026, today)) // 2352.94 分
        assertEquals(69L, Aggregations.dailyAverage(23_550, 2026, today)) // 69.26 分
    }

    @Test
    fun weekBucketsStartAtFirstDayAndIgnoreOtherWeeks() {
        val start = LocalDate.of(2026, 12, 6) // 周日开头的一周
        val amounts = listOf(
            AmountAt(at(2026, 12, 6, 0, 5), 100), // 第一天凌晨
            AmountAt(at(2026, 12, 9), 250),
            AmountAt(at(2026, 12, 12, 23, 59), 300), // 最后一天深夜
            AmountAt(at(2026, 12, 5, 23, 59), 999), // 上一周
            AmountAt(at(2026, 12, 13, 0, 0), 999), // 下一周
        )
        assertEquals(listOf(100L, 0, 0, 250, 0, 0, 300), Aggregations.weekBuckets(amounts, start, zone).toList())
    }

    @Test
    fun weeklyDailyAverageCountsElapsedDaysOfCurrentWeek() {
        val first = LocalDate.of(2026, 12, 7)
        val last = first.plusDays(6)
        // 本周过了 3 天：700 / 3 = 233.3 → 233
        assertEquals(233L, Aggregations.dailyAverage(700, first, last, LocalDate.of(2026, 12, 9)))
        // 过去的周按 7 天
        assertEquals(100L, Aggregations.dailyAverage(700, first, last, LocalDate.of(2026, 12, 20)))
        // 还没到的周为 0
        assertEquals(0L, Aggregations.dailyAverage(700, first, last, LocalDate.of(2026, 12, 1)))
    }
}
