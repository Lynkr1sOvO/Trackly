package com.trackly.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackly.app.core.data.BudgetRepository
import com.trackly.app.core.data.CaptureRepository
import com.trackly.app.core.data.DescribedCapture
import com.trackly.app.core.data.TransactionRepository
import com.trackly.app.core.database.entity.TransactionEntity
import com.trackly.app.core.util.Aggregations
import com.trackly.app.core.util.BudgetProgress
import com.trackly.app.core.util.DateRanges
import com.trackly.app.core.util.DayGroup
import com.trackly.app.core.util.PeriodSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class HomeUiState(
    val month: YearMonth = YearMonth.now(),
    val summary: PeriodSummary = PeriodSummary(),
    val groups: List<DayGroup> = emptyList(),
    /** 设置了月度总预算时为该月的进度。 */
    val budget: BudgetProgress? = null,
    val loading: Boolean = true,
    /** 自动记账识别到、还没确认的付款，最新的在前。 */
    val pending: List<DescribedCapture> = emptyList(),
)

class HomeViewModel(
    private val transactionRepository: TransactionRepository,
    budgetRepository: BudgetRepository,
    private val captureRepository: CaptureRepository,
) : ViewModel() {

    private val month = MutableStateFlow(YearMonth.now())

    /** 上次看到的“今天”。 */
    private var today = LocalDate.now()

    init {
        viewModelScope.launch { captureRepository.purgeOld() }
    }

    private val monthState = month
        .flatMapLatest { selected ->
            combine(
                transactionRepository.observeDetails(DateRanges.month(selected)),
                budgetRepository.observeTotal(),
            ) { details, totalBudget ->
                val summary = Aggregations.summarize(details)
                HomeUiState(
                    month = selected,
                    summary = summary,
                    groups = Aggregations.groupByDay(details),
                    budget = totalBudget?.let { BudgetProgress(it, summary.expense) },
                    loading = false,
                )
            }
        }

    val uiState: StateFlow<HomeUiState> = combine(monthState, captureRepository.observePending()) { state, pending ->
        state.copy(pending = pending)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun showPreviousMonth() = month.update { it.minusMonths(1) }

    fun showNextMonth() = month.update { it.plusMonths(1) }

    /** 应用一直留在后台、跨月后再打开：原来看的是当时的本月，就翻到新的本月；特意翻到的月份不变。 */
    fun followToday(now: LocalDate) {
        if (month.value == YearMonth.from(today)) month.value = YearMonth.from(now)
        today = now
    }

    fun showMonth(target: YearMonth) {
        month.value = target
    }

    /** 删除并返回被删的记录，用于 Snackbar 的“撤销”。 */
    suspend fun delete(id: Long): TransactionEntity? = transactionRepository.delete(id)

    fun restore(entity: TransactionEntity) {
        viewModelScope.launch { transactionRepository.restore(entity) }
    }

    fun ignoreCapture(id: Long) {
        viewModelScope.launch { captureRepository.ignore(id) }
    }

    fun restoreCapture(id: Long) {
        viewModelScope.launch { captureRepository.restore(id) }
    }
}
