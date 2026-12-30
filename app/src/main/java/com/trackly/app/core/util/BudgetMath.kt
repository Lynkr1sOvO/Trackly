package com.trackly.app.core.util

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class BudgetLevel { NORMAL, WARNING, OVER }

data class BudgetProgress(val budget: Long, val spent: Long) {
    val remaining: Long get() = budget - spent
    val ratio: Float get() = if (budget <= 0) 0f else spent.toFloat() / budget.toFloat()
    val percent: Int get() = if (budget <= 0) 0 else (spent * 100 / budget).toInt()
    val level: BudgetLevel get() = BudgetMath.levelOf(budget, spent)
}

object BudgetMath {
    /** 用到这个比例（%）开始提醒。 */
    const val WARNING_PERCENT = 80

    fun levelOf(budget: Long, spent: Long): BudgetLevel = when {
        budget <= 0 -> BudgetLevel.NORMAL
        spent >= budget -> BudgetLevel.OVER
        spent * 100 >= budget * WARNING_PERCENT -> BudgetLevel.WARNING
        else -> BudgetLevel.NORMAL
    }

    /**
     * 本月剩余天数里每天还能花多少（含今天）。月份已过去返回 null；还没开始的月份按整月平均。
     * 向下取整到分，保证“日均可用 × 剩余天数”不会超过剩余预算。
     */
    fun dailyAllowance(remaining: Long, month: YearMonth, today: LocalDate): Long? {
        val first = month.atDay(1)
        val last = month.atEndOfMonth()
        val daysLeft = when {
            today.isAfter(last) -> return null
            today.isBefore(first) -> month.lengthOfMonth().toLong()
            else -> ChronoUnit.DAYS.between(today, last) + 1
        }
        return if (remaining <= 0) 0 else remaining / daysLeft
    }

    /** 这次支出让预算从较低等级跨到了更高等级时返回新的等级，否则返回 null。 */
    fun crossedThreshold(budget: Long, before: Long, after: Long): BudgetLevel? {
        if (budget <= 0) return null
        val previous = levelOf(budget, before)
        val current = levelOf(budget, after)
        return if (current.ordinal > previous.ordinal) current else null
    }
}
