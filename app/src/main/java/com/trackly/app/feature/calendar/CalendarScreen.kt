package com.trackly.app.feature.calendar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackly.app.R
import com.trackly.app.core.designsystem.component.AnimatedAmount
import com.trackly.app.core.designsystem.component.TracklyCard
import com.trackly.app.core.designsystem.component.rememberToday
import com.trackly.app.core.designsystem.theme.AmountTextStyles
import com.trackly.app.core.designsystem.theme.TracklyMotion
import com.trackly.app.core.util.CalendarPages
import com.trackly.app.core.util.MoneyFormatter
import com.trackly.app.core.util.PeriodSummary
import com.trackly.app.feature.home.AddRecordFab
import com.trackly.app.feature.home.DayHeader
import com.trackly.app.feature.home.MonthHeader
import com.trackly.app.feature.home.MonthPickerDialog
import com.trackly.app.feature.home.RecordRow
import com.trackly.app.feature.home.SwipeToDelete
import com.trackly.app.feature.home.rememberAddRecordFabState
import com.trackly.app.feature.home.rememberDeleteWithUndo
import com.trackly.app.feature.home.rememberSwipeRevealGroup
import com.trackly.app.navigation.bottomBarInset
import kotlinx.coroutines.flow.filterNotNull
import org.koin.compose.viewmodel.koinViewModel
import java.time.LocalDate
import java.time.YearMonth

/** 共享元素 key：日历里的一条记录与编辑页之间的容器变换。首页也可能列着同一条记录，所以和首页的 key 分开。 */
fun calendarRecordSharedKey(id: Long) = "calendar-record-$id"

/** 日历页签：点一天看当天的记录，点 + 补记那天的账。 */
@Composable
fun CalendarScreen(
    onAddRecord: (LocalDate) -> Unit,
    onOpenRecord: (Long) -> Unit,
    viewModel: CalendarViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    var showMonthPicker by rememberSaveable { mutableStateOf(false) }
    val deleteRecord = rememberDeleteWithUndo(viewModel::delete, viewModel::restore)
    val today = rememberToday()

    val pagerState = rememberPagerState(CalendarPages.pageOf(viewModel.initialMonth)) { CalendarPages.count }
    // 点箭头、选月份、点“今天”后正要滑去的月份；停稳了或者手指在拖时为空
    var heading by remember { mutableStateOf<YearMonth?>(null) }
    val month = heading ?: CalendarPages.monthAt(pagerState.currentPage)

    // 标题和当天的记录马上换成目标月份的，月历随后滑到位。还在滑时又点一下，从目标月份接着数，不会漏
    fun goTo(target: YearMonth) {
        val reachable = CalendarPages.monthAt(CalendarPages.pageOf(target))
        heading = reachable
        viewModel.settleOn(reachable)
    }
    LaunchedEffect(heading) {
        val goal = heading ?: return@LaunchedEffect
        try {
            pagerState.animateScrollToPage(CalendarPages.pageOf(goal), animationSpec = TracklyMotion.spatial())
        } finally {
            if (heading == goal) heading = null
        }
    }
    LaunchedEffect(month) { viewModel.showMonth(month) }
    LaunchedEffect(today) { if (viewModel.followToday(today)) goTo(YearMonth.from(today)) }
    // 手指翻页要等停稳才换日期：拖到一半又滑回来的，原来选的那天不变
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage.takeUnless { pagerState.isScrollInProgress || heading != null } }
            .filterNotNull()
            .collect { viewModel.settleOn(CalendarPages.monthAt(it)) }
    }

    val listState = rememberLazyListState()
    val swipeGroup = rememberSwipeRevealGroup()
    val fab = rememberAddRecordFabState()
    LaunchedEffect(listState, swipeGroup) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling -> if (scrolling) swipeGroup.closeAll() }
    }
    // 换到记录少的一天后列表可能不够滚动，收起的 + 按钮就没机会再出现
    LaunchedEffect(selected) {
        fab.visible = true
        swipeGroup.closeAll()
    }

    Box(
        Modifier
            .fillMaxSize()
            .nestedScroll(fab),
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = bottomBarInset() + 96.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            item(key = "header", contentType = "header") {
                MonthHeader(
                    month = month,
                    onPrevious = { goTo(month.minusMonths(1)) },
                    onNext = { goTo(month.plusMonths(1)) },
                    onPickMonth = { showMonthPicker = true },
                ) {
                    TodayAction(visible = selected != today || month != YearMonth.from(today)) {
                        viewModel.select(today)
                        goTo(YearMonth.from(today))
                    }
                }
            }
            item(key = "calendar", contentType = "calendar") {
                TracklyCard(
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    // 读出数据之前先占住位置；读出来后重新开始计，不让数字从 0 滚上来
                    key(state.loaded) {
                        MonthTotals(
                            state.summary,
                            Modifier
                                .padding(start = 12.dp, end = 12.dp, bottom = 14.dp)
                                .alpha(if (state.loaded) 1f else 0f),
                        )
                    }
                    MonthCalendar(
                        pagerState = pagerState,
                        month = month,
                        firstDayOfWeek = state.firstDayOfWeek,
                        totals = state.totals,
                        selected = selected,
                        today = today,
                        onSelect = viewModel::select,
                    )
                }
            }
            val day = state.day ?: return@LazyColumn
            stickyHeader(key = "day", contentType = "day") { DayHeader(day, today = today) }
            items(day.items, key = { it.id }, contentType = { "record" }) { record ->
                SwipeToDelete(
                    key = record.id,
                    group = swipeGroup,
                    onDelete = { deleteRecord(record.id) },
                    modifier = Modifier.animateDayItem(this),
                ) { rowModifier ->
                    RecordRow(
                        record = record,
                        onClick = { onOpenRecord(record.id) },
                        modifier = rowModifier,
                        sharedKey = calendarRecordSharedKey(record.id),
                    )
                }
            }
            if (day.items.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    Text(
                        stringResource(R.string.calendar_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp)
                            .animateDayItem(this),
                    )
                }
            }
        }

        AddRecordFab(visible = fab.visible, onClick = { onAddRecord(selected) })
    }

    if (showMonthPicker) {
        MonthPickerDialog(
            initial = month,
            onDismiss = { showMonthPicker = false },
            onPick = { target ->
                showMonthPicker = false
                goTo(target)
            },
        )
    }
}

/** 换日期时整组记录都会换掉：旧的很快退场，新的慢一点淡入，两组文字不会叠在一起看不清。 */
private fun Modifier.animateDayItem(scope: LazyItemScope): Modifier = with(scope) {
    this@animateDayItem.animateItem(
        fadeInSpec = TracklyMotion.effectsSlow(),
        placementSpec = TracklyMotion.offset,
        fadeOutSpec = spring(stiffness = 4_000f),
    )
}

/** 标题栏里的“今天”。已经在看今天时不显示。 */
@Composable
private fun TodayAction(visible: Boolean, onClick: () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(TracklyMotion.effects()) + scaleIn(TracklyMotion.spatialFast(), initialScale = 0.8f),
        exit = fadeOut(TracklyMotion.effects()) + scaleOut(TracklyMotion.spatialFast(), targetScale = 0.8f),
    ) {
        TextButton(onClick = onClick) { Text(stringResource(R.string.today)) }
    }
}

/** 这个月的支出和收入，一行小字；放不下时收入换到下一行。 */
@Composable
private fun MonthTotals(summary: PeriodSummary, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        MonthFigure(stringResource(R.string.summary_expense), summary.expense)
        MonthFigure(stringResource(R.string.summary_income), summary.income)
    }
}

@Composable
private fun MonthFigure(label: String, value: Long) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AnimatedAmount(value = value, format = { MoneyFormatter.format(it) }, style = AmountTextStyles.Body)
    }
}
