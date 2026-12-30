package com.trackly.app.feature.stats

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.trackly.app.core.data.SettingsRepository
import com.trackly.app.core.data.TransactionRepository
import com.trackly.app.core.database.model.CategoryTotal
import com.trackly.app.core.model.TransactionType
import com.trackly.app.core.util.Aggregations
import com.trackly.app.core.util.DateRanges
import com.trackly.app.core.util.DayGroup
import com.trackly.app.core.util.TimeRange
import com.trackly.app.core.util.startOfWeek
import com.trackly.app.navigation.CategoryRecordsRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

enum class StatsPeriod { WEEK, MONTH, YEAR }

/**
 * 统计页当前看的是哪一段时间。[anchor] 是这段时间里的某一天：
 * 周视图看它所在的那一周，月视图看它所在的月，年视图看它所在的年。
 */
data class StatsQuery(
    val period: StatsPeriod = StatsPeriod.MONTH,
    val anchor: LocalDate = LocalDate.now(),
    val type: TransactionType = TransactionType.EXPENSE,
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
) {
    val weekStart: LocalDate get() = anchor.startOfWeek(firstDayOfWeek)
    val month: YearMonth get() = YearMonth.from(anchor)
    val year: Int get() = anchor.year

    /** 这段时间的第一天和最后一天（含）。 */
    val firstDay: LocalDate
        get() = when (period) {
            StatsPeriod.WEEK -> weekStart
            StatsPeriod.MONTH -> month.atDay(1)
            StatsPeriod.YEAR -> LocalDate.of(year, 1, 1)
        }
    val lastDay: LocalDate
        get() = when (period) {
            StatsPeriod.WEEK -> weekStart.plusDays(6)
            StatsPeriod.MONTH -> month.atEndOfMonth()
            StatsPeriod.YEAR -> LocalDate.of(year, 12, 31)
        }

    val range: TimeRange
        get() = when (period) {
            StatsPeriod.WEEK -> DateRanges.week(weekStart)
            StatsPeriod.MONTH -> DateRanges.month(month)
            StatsPeriod.YEAR -> DateRanges.year(year)
        }

    /** 可比较的周期序号，用于决定切换动画方向。 */
    val periodKey: Int
        get() = when (period) {
            StatsPeriod.WEEK -> weekStart.toEpochDay().toInt()
            StatsPeriod.MONTH -> year * 12 + month.monthValue
            StatsPeriod.YEAR -> year
        }

    /** 前后翻一个周期。翻到别的月/年时停在它的第一天，翻回当前月/年时回到今天。 */
    fun shifted(step: Long, today: LocalDate): StatsQuery = copy(
        anchor = when (period) {
            StatsPeriod.WEEK -> anchor.plusWeeks(step)
            StatsPeriod.MONTH -> month.plusMonths(step).let { if (it == YearMonth.from(today)) today else it.atDay(1) }
            StatsPeriod.YEAR -> (year + step).toInt().let { if (it == today.year) today else LocalDate.of(it, 1, 1) }
        },
    )

    /** 日期从 [previous] 变成 [today]：原来看的是当时的本周、本月或今年，就跟到新的；特意翻到的别的时间不变。 */
    fun following(previous: LocalDate, today: LocalDate): StatsQuery =
        if (previous in firstDay..lastDay) copy(anchor = today) else this
}

data class StatsUiState(
    val query: StatsQuery = StatsQuery(),
    val loading: Boolean = true,
    val total: Long = 0,
    val count: Int = 0,
    val dailyAverage: Long = 0,
    val categories: List<CategoryTotal> = emptyList(),
    val buckets: List<Long> = emptyList(),
)

class StatsViewModel(
    private val transactionRepository: TransactionRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val selection = MutableStateFlow(StatsQuery())

    /** 上次看到的“今天”。 */
    private var today = LocalDate.now()

    val uiState: StateFlow<StatsUiState> = combine(
        selection,
        settingsRepository.settings.map { it.firstDayOfWeek }.distinctUntilChanged(),
    ) { current, firstDayOfWeek -> current.copy(firstDayOfWeek = firstDayOfWeek) }
        .distinctUntilChanged()
        .flatMapLatest { current ->
            val range = current.range
            combine(
                transactionRepository.observeCategoryTotals(current.type, range),
                transactionRepository.observeAmounts(current.type, range),
            ) { categories, amounts ->
                val total = categories.sumOf { it.total }
                val buckets = when (current.period) {
                    StatsPeriod.WEEK -> Aggregations.weekBuckets(amounts, current.weekStart)
                    StatsPeriod.MONTH -> Aggregations.dailyBuckets(amounts, current.month)
                    StatsPeriod.YEAR -> Aggregations.monthlyBuckets(amounts, current.year)
                }
                StatsUiState(
                    query = current,
                    loading = false,
                    total = total,
                    count = categories.sumOf { it.count },
                    dailyAverage = Aggregations.dailyAverage(total, current.firstDay, current.lastDay, LocalDate.now()),
                    categories = categories,
                    buckets = buckets.toList(),
                )
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    /** 应用一直留在后台、隔天再打开：正在看的本周、本月或今年跟着日期走。 */
    fun followToday(now: LocalDate) {
        selection.update { it.following(today, now) }
        today = now
    }

    fun setPeriod(period: StatsPeriod) = selection.update { it.copy(period = period) }

    fun setType(type: TransactionType) = selection.update { it.copy(type = type) }

    fun previous() = selection.update { it.shifted(-1, LocalDate.now()) }

    fun next() = selection.update { it.shifted(1, LocalDate.now()) }
}

data class CategoryRecordsUiState(
    val loading: Boolean = true,
    val total: Long = 0,
    val groups: List<DayGroup> = emptyList(),
)

class CategoryRecordsViewModel(
    savedStateHandle: SavedStateHandle,
    transactionRepository: TransactionRepository,
) : ViewModel() {
    val route: CategoryRecordsRoute = savedStateHandle.toRoute()

    val uiState: StateFlow<CategoryRecordsUiState> = transactionRepository
        .observeDetailsForCategory(route.categoryId, TimeRange(route.start, route.end))
        .map { records ->
            CategoryRecordsUiState(
                loading = false,
                total = records.sumOf { it.amount },
                groups = Aggregations.groupByDay(records),
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoryRecordsUiState())
}
