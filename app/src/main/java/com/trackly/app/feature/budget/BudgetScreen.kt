package com.trackly.app.feature.budget

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackly.app.R
import com.trackly.app.core.database.entity.CategoryEntity
import com.trackly.app.core.designsystem.component.AnimatedAmount
import com.trackly.app.core.designsystem.component.SectionHeader
import com.trackly.app.core.designsystem.component.TintedIcon
import com.trackly.app.core.designsystem.component.TracklyCard
import com.trackly.app.core.designsystem.component.TracklyIcons
import com.trackly.app.core.designsystem.component.TracklyTopBar
import com.trackly.app.core.designsystem.theme.AmountTextStyles
import com.trackly.app.core.designsystem.theme.TracklyMotion
import com.trackly.app.core.designsystem.theme.TracklyTheme
import com.trackly.app.core.designsystem.theme.paletteColor
import com.trackly.app.core.util.AmountExpression
import com.trackly.app.core.util.BudgetLevel
import com.trackly.app.core.util.BudgetProgress
import com.trackly.app.core.util.MoneyFormatter
import org.koin.compose.viewmodel.koinViewModel
import java.math.BigDecimal

private sealed interface BudgetDialog {
    data object Total : BudgetDialog
    data object PickCategory : BudgetDialog
    data class Category(val category: CategoryEntity, val current: Long?) : BudgetDialog
}

@Composable
fun BudgetScreen(
    onBack: () -> Unit,
    viewModel: BudgetViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<BudgetDialog?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TracklyTopBar(title = stringResource(R.string.budget_title), onBack = onBack) },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            // 列表从透明顶栏下方开始，滚动的内容不会穿过顶栏
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .navigationBarsPadding(),
        ) {
            item(key = "total") {
                TotalBudgetCard(state = state, onEdit = { dialog = BudgetDialog.Total })
            }
            item(key = "categoriesHeader") {
                SectionHeader(stringResource(R.string.budget_category_section))
            }
            item(key = "categories") {
                TracklyCard(
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth(),
                ) {
                    state.categoryBudgets.forEach { item ->
                        CategoryBudgetRow(
                            category = item.category,
                            progress = item.progress,
                            onClick = { dialog = BudgetDialog.Category(item.category, item.progress.budget) },
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = state.availableCategories.isNotEmpty()) { dialog = BudgetDialog.PickCategory }
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(16.dp))
                        Text(
                            text = stringResource(
                                if (state.availableCategories.isEmpty() && !state.loading) {
                                    R.string.budget_no_more_categories
                                } else {
                                    R.string.budget_add_category
                                },
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }

    when (val current = dialog) {
        BudgetDialog.Total -> AmountInputDialog(
            title = stringResource(R.string.budget_total),
            initial = state.total?.budget,
            onDismiss = { dialog = null },
            onConfirm = {
                viewModel.setTotal(it)
                dialog = null
            },
            onRemove = state.total?.let {
                {
                    viewModel.removeTotal()
                    dialog = null
                }
            },
        )
        BudgetDialog.PickCategory -> CategoryPickerDialog(
            categories = state.availableCategories,
            onDismiss = { dialog = null },
            onPick = { dialog = BudgetDialog.Category(it, null) },
        )
        is BudgetDialog.Category -> AmountInputDialog(
            title = current.category.name,
            initial = current.current,
            onDismiss = { dialog = null },
            onConfirm = {
                viewModel.setCategoryBudget(current.category.id, it)
                dialog = null
            },
            onRemove = current.current?.let {
                {
                    viewModel.removeCategoryBudget(current.category.id)
                    dialog = null
                }
            },
        )
        null -> Unit
    }
}

@Composable
private fun TotalBudgetCard(state: BudgetUiState, onEdit: () -> Unit) {
    val total = state.total
    TracklyCard(
        onClick = onEdit,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.budget_total),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = total?.let { MoneyFormatter.format(it.budget) } ?: stringResource(R.string.budget_not_set),
                style = AmountTextStyles.Body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (total == null) {
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.budget_empty_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onEdit) { Text(stringResource(R.string.budget_set_total)) }
            return@TracklyCard
        }
        Spacer(Modifier.height(8.dp))
        val remaining = total.remaining
        Text(
            stringResource(if (remaining >= 0) R.string.budget_label_left else R.string.budget_label_over),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AnimatedAmount(
            value = if (remaining >= 0) remaining else -remaining,
            format = { MoneyFormatter.format(it) },
            style = AmountTextStyles.Hero,
            color = if (remaining >= 0) MaterialTheme.colorScheme.onSurface else TracklyTheme.colors.danger,
        )
        Spacer(Modifier.height(12.dp))
        BudgetBar(progress = total, height = 10.dp)
        Spacer(Modifier.height(10.dp))
        Row {
            Text(
                stringResource(R.string.budget_spent, MoneyFormatter.format(total.spent)),
                style = AmountTextStyles.Small,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.budget_card_used, total.percent),
                style = AmountTextStyles.Small,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.dailyAllowance?.let { daily ->
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.budget_daily, MoneyFormatter.format(daily)) + " · " +
                    pluralStringResource(R.plurals.days_left, state.daysLeft, state.daysLeft),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CategoryBudgetRow(category: CategoryEntity, progress: BudgetProgress, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintedIcon(TracklyIcons.category(category.iconKey), paletteColor(category.colorKey), size = 36.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(category.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    MoneyFormatter.format(progress.spent, withSymbol = false) + " / " +
                        MoneyFormatter.format(progress.budget, withSymbol = false),
                    style = AmountTextStyles.Small,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            BudgetBar(progress = progress, height = 6.dp)
        }
    }
}

/** 预算进度条：正常用品牌色，≥80% 变成琥珀色，超支变红；宽度和颜色都带动画。 */
@Composable
fun BudgetBar(progress: BudgetProgress, height: Dp, modifier: Modifier = Modifier) {
    val colors = TracklyTheme.colors
    val target = when (progress.level) {
        BudgetLevel.NORMAL -> MaterialTheme.colorScheme.primary
        BudgetLevel.WARNING -> colors.warning
        BudgetLevel.OVER -> colors.danger
    }
    val color by animateColorAsState(target, TracklyMotion.effectsSlow(), label = "budgetColor")
    val fraction = remember { Animatable(0f) }
    LaunchedEffect(progress.ratio) {
        fraction.animateTo(progress.ratio.coerceIn(0f, 1f), spring(dampingRatio = 0.85f, stiffness = 200f))
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(colors.track)
            .drawWithContent {
                val width = size.width * fraction.value
                if (width > 0f) {
                    drawRoundRect(color = color, size = size.copy(width = width), cornerRadius = CornerRadius(size.height / 2f))
                }
            },
    )
}

/** 输入一个正的金额（元）。[onRemove] 不为空时显示“移除”。 */
@Composable
fun AmountInputDialog(
    title: String,
    initial: Long?,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    var text by rememberSaveable {
        mutableStateOf(initial?.let { BigDecimal.valueOf(it).movePointLeft(2).stripTrailingZeros().toPlainString() } ?: "")
    }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it.take(14)
                    error = false
                },
                label = { Text(stringResource(R.string.budget_amount)) },
                prefix = { Text(MoneyFormatter.SYMBOL) },
                singleLine = true,
                isError = error,
                supportingText = if (error) {
                    { Text(stringResource(R.string.budget_error_amount)) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val amount = MoneyFormatter.parse(text)
                    if (amount == null || amount <= 0 || amount > AmountExpression.MAX_AMOUNT) error = true else onConfirm(amount)
                },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            Row {
                if (onRemove != null) {
                    TextButton(onClick = onRemove) {
                        Text(stringResource(R.string.budget_remove), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

@Composable
private fun CategoryPickerDialog(
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onPick: (CategoryEntity) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.budget_pick_category)) },
        text = {
            LazyColumn {
                items(categories.size, key = { categories[it].id }) { index ->
                    val category = categories[index]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .clickable { onPick(category) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TintedIcon(TracklyIcons.category(category.iconKey), paletteColor(category.colorKey), size = 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(category.name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
