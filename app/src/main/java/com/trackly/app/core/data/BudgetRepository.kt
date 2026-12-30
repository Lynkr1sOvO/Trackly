package com.trackly.app.core.data

import com.trackly.app.R
import com.trackly.app.core.database.dao.BudgetDao
import com.trackly.app.core.database.entity.BudgetEntity
import com.trackly.app.core.model.TransactionType
import com.trackly.app.core.util.BudgetLevel
import com.trackly.app.core.util.BudgetMath
import com.trackly.app.core.util.BudgetProgress
import com.trackly.app.core.util.DateRanges
import com.trackly.app.core.util.MoneyFormatter
import com.trackly.app.core.util.toLocalDate
import com.trackly.app.feature.editor.SaveObserver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.YearMonth

class BudgetRepository(private val budgetDao: BudgetDao) {
    fun observeAll(): Flow<List<BudgetEntity>> = budgetDao.observeAll()

    /** 月度总预算（分），未设置时为 null。 */
    fun observeTotal(): Flow<Long?> = budgetDao.observeAll().map { all -> all.firstOrNull { it.categoryId == null }?.amount }

    suspend fun getTotal(): BudgetEntity? = budgetDao.getTotal()

    suspend fun getForCategory(categoryId: Long): BudgetEntity? = budgetDao.getForCategory(categoryId)

    suspend fun setTotal(amount: Long) {
        require(amount > 0) { "budget must be positive" }
        budgetDao.replaceTotal(amount)
    }

    suspend fun removeTotal() = budgetDao.deleteTotal()

    suspend fun setForCategory(categoryId: Long, amount: Long) {
        require(amount > 0) { "budget must be positive" }
        budgetDao.replaceForCategory(categoryId, amount)
    }

    suspend fun removeForCategory(categoryId: Long) = budgetDao.deleteForCategory(categoryId)
}

/**
 * 保存支出前后各取一次本月已花金额；如果这一笔让预算从“正常”跨到“接近上限”或“超支”，
 * 就发一条全局提示。只提示最严重的一条，避免连弹两条。
 */
class BudgetAlerts(
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val messenger: AppMessenger,
) : SaveObserver {

    override suspend fun beforeSave(input: TransactionInput): (suspend () -> Unit)? {
        if (input.type != TransactionType.EXPENSE) return null
        val range = DateRanges.month(YearMonth.from(input.occurredAt.toLocalDate()))
        val total = budgetRepository.getTotal()
        val categoryBudget = input.categoryId?.let { budgetRepository.getForCategory(it) }
        if (total == null && categoryBudget == null) return null

        val totalBefore = total?.let { transactionRepository.sumExpense(range) }
        val categoryBefore = categoryBudget?.categoryId?.let { transactionRepository.sumExpenseForCategory(it, range) }

        return report@{
            val messages = mutableListOf<Pair<BudgetLevel, UiMessage>>()
            if (total != null && totalBefore != null) {
                val after = transactionRepository.sumExpense(range)
                BudgetMath.crossedThreshold(total.amount, totalBefore, after)?.let { level ->
                    messages += level to message(level, total.amount, after, categoryName = null)
                }
            }
            val categoryId = categoryBudget?.categoryId
            if (categoryBudget != null && categoryId != null && categoryBefore != null) {
                val after = transactionRepository.sumExpenseForCategory(categoryId, range)
                BudgetMath.crossedThreshold(categoryBudget.amount, categoryBefore, after)?.let { level ->
                    val name = categoryRepository.get(categoryId)?.name.orEmpty()
                    messages += level to message(level, categoryBudget.amount, after, categoryName = name)
                }
            }
            messages.maxByOrNull { it.first.ordinal }?.let { messenger.post(it.second) }
        }
    }

    private fun message(level: BudgetLevel, budget: Long, spent: Long, categoryName: String?): UiMessage {
        val progress = BudgetProgress(budget, spent)
        val over = spent - budget
        return if (level == BudgetLevel.OVER && over > 0) {
            if (categoryName == null) {
                UiMessage(R.string.alert_budget_total_over, listOf(MoneyFormatter.format(over)))
            } else {
                UiMessage(R.string.alert_budget_category_over, listOf(categoryName, MoneyFormatter.format(over)))
            }
        } else {
            if (categoryName == null) {
                UiMessage(R.string.alert_budget_total_warning, listOf(progress.percent))
            } else {
                UiMessage(R.string.alert_budget_category_warning, listOf(categoryName, progress.percent))
            }
        }
    }
}
