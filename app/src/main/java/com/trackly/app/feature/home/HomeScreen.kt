package com.trackly.app.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackly.app.R
import com.trackly.app.core.designsystem.component.AnimatedAmount
import com.trackly.app.core.designsystem.component.EmptyState
import com.trackly.app.core.designsystem.component.TracklyCard
import com.trackly.app.core.designsystem.component.rememberDateFormatter
import com.trackly.app.core.designsystem.component.rememberToday
import com.trackly.app.core.designsystem.theme.AmountTextStyles
import com.trackly.app.core.designsystem.theme.TracklyMotion
import com.trackly.app.core.designsystem.theme.TracklyTheme
import com.trackly.app.core.util.BudgetProgress
import com.trackly.app.core.util.DayGroup
import com.trackly.app.core.util.MoneyFormatter
import com.trackly.app.core.util.PeriodSummary
import com.trackly.app.feature.budget.BudgetBar
import com.trackly.app.navigation.LocalSnackbarHostState
import com.trackly.app.navigation.bottomBarInset
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import java.time.LocalDate

@Composable
fun HomeScreen(
    onAddRecord: () -> Unit,
    onOpenRecord: (Long) -> Unit,
    onOpenBudget: () -> Unit,
    onOpenCapture: (Long) -> Unit,
    viewModel: HomeViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()
    val ignoredMessage = stringResource(R.string.pending_ignored)
    val undoLabel = stringResource(R.string.action_undo)
    var showMonthPicker by rememberSaveable { mutableStateOf(false) }

    val today = rememberToday()
    LaunchedEffect(today) { viewModel.followToday(today) }
    val deleteRecord = rememberDeleteWithUndo(viewModel::delete, viewModel::restore)
    val fab = rememberAddRecordFabState()

    // 左滑露出删除按钮的条目；列表一滚动就收起
    val listState = rememberLazyListState()
    val swipeGroup = rememberSwipeRevealGroup()
    LaunchedEffect(listState, swipeGroup) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling -> if (scrolling) swipeGroup.closeAll() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .nestedScroll(fab),
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = bottomBarInset() + 96.dp),
            // 列表从状态栏下方开始，吸顶的日期标题停在状态栏下面而不是钻到图标底下
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            item(key = "header", contentType = "header") {
                MonthHeader(
                    month = state.month,
                    onPrevious = viewModel::showPreviousMonth,
                    onNext = viewModel::showNextMonth,
                    onPickMonth = { showMonthPicker = true },
                )
            }
            item(key = "summary", contentType = "summary") {
                SummaryCard(
                    summary = state.summary,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    footer = { BudgetFooter(budget = state.budget, onClick = onOpenBudget) },
                )
            }
            if (state.pending.isNotEmpty()) {
                item(key = "pending", contentType = "pending") {
                    PendingCapturesCard(
                        pending = state.pending,
                        onOpen = onOpenCapture,
                        onIgnore = { id ->
                            viewModel.ignoreCapture(id)
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result = snackbarHostState.showSnackbar(
                                    message = ignoredMessage,
                                    actionLabel = undoLabel,
                                    duration = SnackbarDuration.Short,
                                )
                                if (result == SnackbarResult.ActionPerformed) viewModel.restoreCapture(id)
                            }
                        },
                        modifier = Modifier
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp)
                            .animateItem(),
                    )
                }
            }
            if (!state.loading && state.groups.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    EmptyState(
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        title = stringResource(R.string.home_empty_title),
                        body = stringResource(R.string.home_empty_body),
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            state.groups.forEach { group ->
                stickyHeader(key = "day-${group.date}", contentType = "day") {
                    DayHeader(group, today = today)
                }
                items(group.items, key = { it.id }, contentType = { "record" }) { record ->
                    SwipeToDelete(
                        key = record.id,
                        group = swipeGroup,
                        onDelete = { deleteRecord(record.id) },
                        modifier = Modifier.animateItem(),
                    ) { rowModifier ->
                        RecordRow(record = record, onClick = { onOpenRecord(record.id) }, modifier = rowModifier)
                    }
                }
            }
        }

        AddRecordFab(visible = fab.visible, onClick = onAddRecord)
    }

    if (showMonthPicker) {
        MonthPickerDialog(
            initial = state.month,
            onDismiss = { showMonthPicker = false },
            onPick = {
                viewModel.showMonth(it)
                showMonthPicker = false
            },
        )
    }
}

@Composable
private fun SummaryCard(
    summary: PeriodSummary,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit = {},
) {
    TracklyCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.summary_expense),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        AnimatedAmount(
            value = summary.expense,
            format = { MoneyFormatter.format(it) },
            style = AmountTextStyles.Hero,
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            SummaryFigure(
                label = stringResource(R.string.summary_income),
                value = summary.income,
                format = { MoneyFormatter.format(it) },
            )
            SummaryFigure(
                label = stringResource(R.string.summary_balance),
                value = summary.balance,
                format = { MoneyFormatter.format(it) },
            )
        }
        footer()
    }
}

@Composable
private fun SummaryFigure(label: String, value: Long, format: (Long) -> String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        AnimatedAmount(value = value, format = format, style = AmountTextStyles.Medium)
    }
}

/** 汇总卡片底部的预算进度；没有设置预算时不显示。 */
@Composable
private fun BudgetFooter(budget: BudgetProgress?, onClick: () -> Unit) {
    AnimatedVisibility(
        visible = budget != null,
        enter = fadeIn() + expandVertically(TracklyMotion.size),
        exit = fadeOut() + shrinkVertically(TracklyMotion.size),
    ) {
        val progress = budget ?: return@AnimatedVisibility
        Column(
            modifier = Modifier
                .padding(top = 16.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick),
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.budget_card_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                val remaining = progress.remaining
                Text(
                    text = if (remaining >= 0) {
                        stringResource(R.string.budget_card_left, MoneyFormatter.format(remaining))
                    } else {
                        stringResource(R.string.budget_card_over, MoneyFormatter.format(-remaining))
                    },
                    style = AmountTextStyles.Small,
                    color = if (remaining >= 0) MaterialTheme.colorScheme.onSurface else TracklyTheme.colors.danger,
                )
            }
            Spacer(Modifier.height(8.dp))
            BudgetBar(progress = progress, height = 6.dp)
        }
    }
}

/** 按天分组的吸顶标题。[showTotals] 为 false 时只显示日期（账户详情页用）。 */
@Composable
fun DayHeader(group: DayGroup, showTotals: Boolean = true, today: LocalDate = LocalDate.now()) {
    val dateFormatter = rememberDateFormatter(R.string.pattern_month_day)
    val weekdayFormatter = rememberDateFormatter(R.string.pattern_weekday)
    val relative = when (group.date) {
        today -> stringResource(R.string.today)
        today.minusDays(1) -> stringResource(R.string.yesterday)
        else -> group.date.format(weekdayFormatter)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(group.date.format(dateFormatter), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.width(8.dp))
        Text(relative, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val parts = if (!showTotals) emptyList() else buildList {
            if (group.expense > 0) {
                add(stringResource(R.string.home_day_expense, MoneyFormatter.format(group.expense, withSymbol = false)))
            }
            if (group.income > 0) {
                add(stringResource(R.string.home_day_income, MoneyFormatter.format(group.income, withSymbol = false)))
            }
        }
        if (parts.isNotEmpty()) {
            Text(
                text = parts.joinToString("   "),
                style = AmountTextStyles.Small,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            )
        }
    }
}
