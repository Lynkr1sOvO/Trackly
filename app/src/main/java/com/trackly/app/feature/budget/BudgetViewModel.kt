package com.trackly.app.feature.budget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackly.app.core.data.BudgetRepository
import com.trackly.app.core.data.CategoryRepository
import com.trackly.app.core.data.TransactionRepository
import com.trackly.app.core.database.entity.CategoryEntity
import com.trackly.app.core.model.CategoryType
import com.trackly.app.core.model.TransactionType
import com.trackly.app.core.util.BudgetMath
import com.trackly.app.core.util.BudgetProgress
import com.trackly.app.core.util.DateRanges
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class CategoryBudgetItem(val category: CategoryEntity, val progress: BudgetProgress)

data class BudgetUiState(
    val loading: Boolean = true,
    val month: YearMonth = YearMonth.now(),
    /** 为 null 表示没有设置总预算。 */
    val total: BudgetProgress? = null,
    val monthSpent: Long = 0,
    val dailyAllowance: Long? = null,
    val daysLeft: Int = 0,
    val categoryBudgets: List<CategoryBudgetItem> = emptyList(),
    /** 还没有设置预算的支出分类，用于“添加分类预算”。 */
    val availableCategories: List<CategoryEntity> = emptyList(),
)

class BudgetViewModel(
    private val budgetRepository: BudgetRepository,
    transactionRepository: TransactionRepository,
    categoryRepository: CategoryRepository,
) : ViewModel() {

    private val month = YearMonth.now()

    val uiState: StateFlow<BudgetUiState> = combine(
        budgetRepository.observeAll(),
        transactionRepository.observeCategoryTotals(TransactionType.EXPENSE, DateRanges.month(month)),
        categoryRepository.observeAll().map { all -> all.filter { it.type == CategoryType.EXPENSE } },
    ) { budgets, totals, categories ->
        val spentByCategory = totals.associate { it.categoryId to it.total }
        val monthSpent = totals.sumOf { it.total }
        val totalBudget = budgets.firstOrNull { it.categoryId == null }
        val today = LocalDate.now()
        val categoryItems = budgets.mapNotNull { budget ->
            val category = categories.firstOrNull { it.id == budget.categoryId } ?: return@mapNotNull null
            CategoryBudgetItem(category, BudgetProgress(budget.amount, spentByCategory[category.id] ?: 0L))
        }.sortedByDescending { it.progress.ratio }
        val budgeted = budgets.mapNotNull { it.categoryId }.toSet()
        BudgetUiState(
            loading = false,
            month = month,
            total = totalBudget?.let { BudgetProgress(it.amount, monthSpent) },
            monthSpent = monthSpent,
            dailyAllowance = totalBudget?.let { BudgetMath.dailyAllowance(it.amount - monthSpent, month, today) },
            daysLeft = (ChronoUnit.DAYS.between(today, month.atEndOfMonth()) + 1).toInt().coerceAtLeast(0),
            categoryBudgets = categoryItems,
            availableCategories = categories.filter { !it.isArchived && it.id !in budgeted },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetUiState())

    fun setTotal(amount: Long) {
        viewModelScope.launch { budgetRepository.setTotal(amount) }
    }

    fun removeTotal() {
        viewModelScope.launch { budgetRepository.removeTotal() }
    }

    fun setCategoryBudget(categoryId: Long, amount: Long) {
        viewModelScope.launch { budgetRepository.setForCategory(categoryId, amount) }
    }

    fun removeCategoryBudget(categoryId: Long) {
        viewModelScope.launch { budgetRepository.removeForCategory(categoryId) }
    }
}
