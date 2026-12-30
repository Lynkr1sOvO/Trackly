package com.trackly.app.core.model

import java.time.DayOfWeek

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** 收支配色：国内习惯“红收绿支”，国际习惯“绿收红支”。 */
enum class ColorConvention { RED_INCOME, GREEN_INCOME }

enum class LockTimeout(val millis: Long) {
    IMMEDIATE(0L),
    ONE_MINUTE(60_000L),
    FIVE_MINUTES(300_000L),
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val colorConvention: ColorConvention = ColorConvention.RED_INCOME,
    val appLockEnabled: Boolean = false,
    val lockTimeout: LockTimeout = LockTimeout.IMMEDIATE,
    val hideInRecents: Boolean = false,
    val lastAccountId: Long? = null,
    /** 按周统计时一周从哪天开始：周一（国内习惯）或周日。 */
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    /** 微信转完账后截一次结果页来识别（微信不让读转账页的文字）。 */
    val readTransferResult: Boolean = true,
)
