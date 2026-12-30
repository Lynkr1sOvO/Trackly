package com.trackly.app.feature.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackly.app.core.data.SettingsRepository
import com.trackly.app.core.data.TransactionRepository
import com.trackly.app.core.database.entity.TransactionEntity
import com.trackly.app.core.util.Aggregations
import com.trackly.app.core.util.DateRanges
import com.trackly.app.core.util.DayGroup
import com.trackly.app.core.util.PeriodSummary
import com.trackly.app.core.util.TimeRange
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
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

data class CalendarUiState(
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    /** 正在看的月份和前后各一个月里，有记录的日子的收支合计。相邻月份提前备好，翻页时格子里就有数。 */
    val totals: Map<LocalDate, PeriodSummary> = emptyMap(),
    /** 正在看的月份的合计。 */
    val summary: PeriodSummary = PeriodSummary(),
    /** 选中那天的记录；还没读出来时为空。 */
    val day: DayGroup? = null,
) {
    val loaded: Boolean get() = day != null
}

class CalendarViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val transactionRepository: TransactionRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    /** 选中的日期。+ 按钮补记的就是这一天。 */
    val selected: StateFlow<LocalDate> = savedStateHandle.getStateFlow(KEY_SELECTED, LocalDate.now())

    val initialMonth: YearMonth = YearMonth.from(selected.value)

    private val visibleMonth = MutableStateFlow(initialMonth)

    private val months = visibleMonth.flatMapLatest { month ->
        val range = TimeRange(
            start = DateRanges.month(month.minusMonths(1)).start,
            endExclusive = DateRanges.month(month.plusMonths(1)).endExclusive,
        )
        transactionRepository.observeDetails(range).map { details ->
            val current = DateRanges.month(month)
            Aggregations.dailyTotals(details) to Aggregations.summarize(details.filter { it.occurredAt in current })
        }
    }

    private val day = selected.flatMapLatest { date ->
        transactionRepository.observeDetails(DateRanges.day(date)).map { details ->
            val total = Aggregations.summarize(details)
            DayGroup(date, total.expense, total.income, details)
        }
    }

    val uiState: StateFlow<CalendarUiState> = combine(
        settingsRepository.settings.map { it.firstDayOfWeek }.distinctUntilChanged(),
        months,
        day,
    ) { firstDayOfWeek, (totals, summary), day -> CalendarUiState(firstDayOfWeek, totals, summary, day) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalendarUiState())

    fun select(date: LocalDate) {
        savedStateHandle[KEY_SELECTED] = date
    }

    /** 读出这个月（和前后各一个月）的数。 */
    fun showMonth(month: YearMonth) {
        visibleMonth.value = month
    }

    /** 选中的日期总在正在看的月份里：不在就换成那个月默认的一天。 */
    fun settleOn(month: YearMonth) {
        if (YearMonth.from(selected.value) != month) select(defaultDay(month))
    }

    /**
     * 页签会一直留着，隔天再打开时：原来停在当时的“今天”，就跟到新的今天，免得 + 记到昨天；特意选的日子不变。
     *
     * @return 是否换了日期
     */
    fun followToday(today: LocalDate): Boolean {
        val previous = savedStateHandle.get<LocalDate>(KEY_TODAY)
        savedStateHandle[KEY_TODAY] = today
        if (previous == null || previous == today || selected.value != previous) return false
        select(today)
        return true
    }

    /** 删除并返回被删的记录，用于“撤销”。 */
    suspend fun delete(id: Long): TransactionEntity? = transactionRepository.delete(id)

    fun restore(entity: TransactionEntity) {
        viewModelScope.launch { transactionRepository.restore(entity) }
    }

    /** 刚翻到一个月时选中哪天：本月选今天，其他月份选 1 号。 */
    private fun defaultDay(month: YearMonth): LocalDate {
        val today = LocalDate.now()
        return if (YearMonth.from(today) == month) today else month.atDay(1)
    }

    private companion object {
        const val KEY_SELECTED = "selected"
        const val KEY_TODAY = "today"
    }
}
