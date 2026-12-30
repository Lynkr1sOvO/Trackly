package com.trackly.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BudgetMathTest {

    @Test
    fun levelsFollowUsageRatio() {
        assertEquals(BudgetLevel.NORMAL, BudgetProgress(budget = 100_000, spent = 79_000).level)
        assertEquals(BudgetLevel.WARNING, BudgetProgress(budget = 100_000, spent = 80_000).level)
        assertEquals(BudgetLevel.OVER, BudgetProgress(budget = 100_000, spent = 100_001).level)
        assertEquals(BudgetLevel.OVER, BudgetProgress(budget = 100_000, spent = 100_000).level)
    }

    @Test
    fun remainingAndPercent() {
        val progress = BudgetProgress(budget = 200_000, spent = 50_000)
        assertEquals(150_000L, progress.remaining)
        assertEquals(25, progress.percent)
        assertEquals(0.25f, progress.ratio, 0.0001f)
    }

    @Test
    fun dailyAllowanceSpreadsRemainingOverDaysLeftIncludingToday() {
        val month = YearMonth.of(2026, 12)
        // 12 月 6 日起还剩 26 天（含当天）
        assertEquals(10_000L, BudgetMath.dailyAllowance(260_000, month, LocalDate.of(2026, 12, 6)))
        assertEquals(0L, BudgetMath.dailyAllowance(-5_000, month, LocalDate.of(2026, 12, 6)))
        assertEquals(10_000L, BudgetMath.dailyAllowance(310_000, month, LocalDate.of(2026, 11, 20)))
        assertNull(BudgetMath.dailyAllowance(10_000, month, LocalDate.of(2027, 1, 2)))
    }

    @Test
    fun dailyAllowanceRoundsDownSoItNeverExceedsWhatIsLeft() {
        val month = YearMonth.of(2026, 12)
        // 300 元分到 26 天是 11.538…，取 11.53 而不是 11.54
        assertEquals(1_153L, BudgetMath.dailyAllowance(30_000, month, LocalDate.of(2026, 12, 6)))
    }

    @Test
    fun detectsThresholdCrossing() {
        assertEquals(BudgetLevel.WARNING, BudgetMath.crossedThreshold(100_000, before = 79_000, after = 81_000))
        assertEquals(BudgetLevel.OVER, BudgetMath.crossedThreshold(100_000, before = 81_000, after = 101_000))
        assertEquals(BudgetLevel.OVER, BudgetMath.crossedThreshold(100_000, before = 79_000, after = 101_000))
        assertNull(BudgetMath.crossedThreshold(100_000, before = 81_000, after = 82_000))
        assertNull(BudgetMath.crossedThreshold(100_000, before = 10_000, after = 20_000))
        assertNull(BudgetMath.crossedThreshold(0, before = 0, after = 20_000))
    }
}
