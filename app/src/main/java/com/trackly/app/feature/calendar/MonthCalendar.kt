package com.trackly.app.feature.calendar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackly.app.R
import com.trackly.app.core.designsystem.component.currentLocale
import com.trackly.app.core.designsystem.component.isChineseLocale
import com.trackly.app.core.designsystem.component.rememberDateFormatter
import com.trackly.app.core.designsystem.theme.AmountTextStyles
import com.trackly.app.core.designsystem.theme.TracklyMotion
import com.trackly.app.core.designsystem.theme.TracklyTheme
import com.trackly.app.core.util.CalendarPages
import com.trackly.app.core.util.MoneyFormatter
import com.trackly.app.core.util.MonthGrid
import com.trackly.app.core.util.PeriodSummary
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import kotlin.math.roundToInt

private const val DAYS_IN_WEEK = 7
private val DayStyle = AmountTextStyles.Body
private val CellAmountStyle = AmountTextStyles.Small.copy(fontSize = 10.sp, lineHeight = 12.sp)

/** 一格放得下日期和两行金额，再加 12dp 留白。按文字的实际高度算，系统字体调大时跟着变高。 */
@Composable
private fun cellHeight(): Dp = with(LocalDensity.current) {
    DayStyle.lineHeight.toDp() + CellAmountStyle.lineHeight.toDp() * 2 + 12.dp
}

/**
 * 可以左右滑动翻月的月历。[month] 是正在看的月份：各月行数不同（4–6 行），它一变，高度就平滑过渡过去。
 */
@Composable
fun MonthCalendar(
    pagerState: PagerState,
    month: YearMonth,
    firstDayOfWeek: DayOfWeek,
    totals: Map<LocalDate, PeriodSummary>,
    selected: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cellHeight = cellHeight()
    // 每周起始日变了，格子整个重排，不算翻月：高度直接到位
    val rows = key(firstDayOfWeek) {
        animateFloatAsState(
            targetValue = MonthGrid(month, firstDayOfWeek).rows.toFloat(),
            animationSpec = TracklyMotion.spatial(),
            label = "calendarRows",
        )
    }
    Column(modifier) {
        WeekdayLabels(firstDayOfWeek)
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            pageSpacing = 16.dp,
            verticalAlignment = Alignment.Top,
            key = { it },
            modifier = Modifier
                .fillMaxWidth()
                // 只在布局阶段读行数，过渡时不重组
                .layout { measurable, constraints ->
                    val height = (rows.value * cellHeight.toPx()).roundToInt()
                    val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                    layout(placeable.width, height) { placeable.place(0, 0) }
                }
                .clipToBounds(),
        ) { page ->
            MonthPage(
                month = CalendarPages.monthAt(page),
                firstDayOfWeek = firstDayOfWeek,
                totals = totals,
                selected = selected,
                today = today,
                cellHeight = cellHeight,
                onSelect = onSelect,
                // 外框还没长到这个月的高度时，超出的行被裁掉，而不是压扁
                modifier = Modifier.wrapContentHeight(Alignment.Top, unbounded = true),
            )
        }
    }
}

@Composable
private fun WeekdayLabels(firstDayOfWeek: DayOfWeek) {
    val locale = currentLocale()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            // 每个格子的读屏说明里已经带了星期
            .clearAndSetSemantics {},
    ) {
        repeat(DAYS_IN_WEEK) { index ->
            Text(
                text = firstDayOfWeek.plus(index.toLong()).getDisplayName(TextStyle.NARROW, locale),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MonthPage(
    month: YearMonth,
    firstDayOfWeek: DayOfWeek,
    totals: Map<LocalDate, PeriodSummary>,
    selected: LocalDate,
    today: LocalDate,
    cellHeight: Dp,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val grid = remember(month, firstDayOfWeek) { MonthGrid(month, firstDayOfWeek) }
    // 日期对象留着重复用：每次都新建的话，换选中的日期时没变的格子也会跟着全部重组
    val dates = remember(month) { List(month.lengthOfMonth()) { month.atDay(it + 1) } }
    val describe = rememberDayDescriber()
    val chinese = isChineseLocale()
    val selectedIndex = if (YearMonth.from(selected) == month) grid.indexOf(selected.dayOfMonth) else null
    Column(
        modifier
            .fillMaxWidth()
            .selectionIndicator(grid, selectedIndex, cellHeight)
            .selectableGroup(),
    ) {
        repeat(grid.rows) { row ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(cellHeight),
            ) {
                repeat(DAYS_IN_WEEK) { column ->
                    val day = grid.dayAt(row * DAYS_IN_WEEK + column)
                    if (day == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val date = dates[day - 1]
                        DayCell(
                            date = date,
                            total = totals[date],
                            selected = date == selected,
                            isToday = date == today,
                            isFuture = date > today,
                            chinese = chinese,
                            describe = describe,
                            onClick = { onSelect(date) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/** 选中的底色。在同一个月里换日期时，它从原来的格子滑到新的格子；翻到别的月份时直接出现。 */
@Composable
private fun Modifier.selectionIndicator(grid: MonthGrid, index: Int?, cellHeight: Dp): Modifier {
    fun cellOf(index: Int) = Offset((index % DAYS_IN_WEEK).toFloat(), (index / DAYS_IN_WEEK).toFloat())
    val color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    val cell = remember(grid) { Animatable(index?.let(::cellOf) ?: Offset.Zero, Offset.VectorConverter) }
    val shown = remember(grid) { Animatable(if (index != null) 1f else 0f) }
    LaunchedEffect(grid, index) {
        if (index == null) {
            shown.animateTo(0f, TracklyMotion.effects())
        } else if (shown.value == 0f) {
            cell.snapTo(cellOf(index))
            shown.animateTo(1f, TracklyMotion.spatialFast())
        } else {
            launch { shown.animateTo(1f, TracklyMotion.spatialFast()) }
            cell.animateTo(cellOf(index), TracklyMotion.spatial())
        }
    }
    return drawBehind {
        val progress = shown.value
        if (progress <= 0f) return@drawBehind
        val cellSize = Size(size.width / DAYS_IN_WEEK, cellHeight.toPx())
        val inset = 2.dp.toPx()
        // 出现时从 80% 放大到原尺寸
        val scale = 0.8f + 0.2f * progress
        val box = Size((cellSize.width - inset * 2) * scale, (cellSize.height - inset * 2) * scale)
        val center = Offset((cell.value.x + 0.5f) * cellSize.width, (cell.value.y + 0.5f) * cellSize.height)
        drawRoundRect(
            color = color.copy(alpha = color.alpha * progress.coerceIn(0f, 1f)),
            topLeft = Offset(center.x - box.width / 2, center.y - box.height / 2),
            size = box,
            cornerRadius = CornerRadius(14.dp.toPx()),
        )
    }
}

/** 一天：日期，下面是当天的支出和收入。只有转账的日子显示一个小点。 */
@Composable
private fun DayCell(
    date: LocalDate,
    total: PeriodSummary?,
    selected: Boolean,
    isToday: Boolean,
    isFuture: Boolean,
    chinese: Boolean,
    describe: (LocalDate, PeriodSummary?) -> String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val emphasized = selected || isToday
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp),
        modifier = modifier
            .fillMaxHeight()
            .padding(2.dp)
            // 滑过来的底色就是反馈，不再叠加按压水波
            .selectable(selected = selected, interactionSource = null, indication = null) {
                if (!selected) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            }
            .semantics { contentDescription = describe(date, total) }
            .padding(top = 5.dp),
    ) {
        Text(
            text = date.dayOfMonth.toString(),
            style = DayStyle,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
            color = when {
                emphasized -> scheme.primary
                isFuture -> scheme.onSurfaceVariant.copy(alpha = 0.6f)
                else -> scheme.onSurface
            },
            modifier = Modifier.clearAndSetSemantics {},
        )
        if (total != null) {
            if (total.expense > 0) CellAmount(MoneyFormatter.brief(-total.expense, chinese), TracklyTheme.colors.expense)
            if (total.income > 0) CellAmount(MoneyFormatter.brief(total.income, chinese), TracklyTheme.colors.income)
            if (total.expense == 0L && total.income == 0L) {
                Box(
                    Modifier
                        .padding(top = 5.dp)
                        .size(4.dp)
                        .background(scheme.onSurfaceVariant.copy(alpha = 0.6f), CircleShape),
                )
            }
        }
    }
}

@Composable
private fun CellAmount(text: String, color: Color) = Text(
    text = text,
    style = CellAmountStyle,
    color = color,
    maxLines = 1,
    softWrap = false,
    modifier = Modifier
        .clearAndSetSemantics {}
        // 不碰到选中底色的圆角
        .padding(horizontal = 3.dp)
        .fitAmount(),
)

/**
 * 比格子宽时整体缩小。不能截断：少一位数，看着就是另一个金额。
 * 高度固定为一行、按基线对齐：带“万”的会用到中文字体，行高本来更大，同一排的数字会高低不齐。
 */
private fun Modifier.fitAmount() = layout { measurable, constraints ->
    val text = measurable.measure(Constraints())
    val width = minOf(text.width, constraints.maxWidth)
    val height = CellAmountStyle.lineHeight.roundToPx()
    val baseline = text[FirstBaseline]
    layout(width, height) {
        val top = (height * 0.8f).roundToInt() - baseline
        if (width == text.width) {
            text.place(0, top)
        } else {
            text.placeWithLayer(0, top) {
                scaleX = width / text.width.toFloat()
                scaleY = scaleX
                transformOrigin = TransformOrigin(0f, baseline / text.height.toFloat())
            }
        }
    }
}

/** 一天的读屏说明，例如“12月9日 周三, 支出 38.50, 收入 100.00”。 */
@Composable
private fun rememberDayDescriber(): (LocalDate, PeriodSummary?) -> String {
    val dayFormatter = rememberDateFormatter(R.string.pattern_month_day)
    val weekdayFormatter = rememberDateFormatter(R.string.pattern_weekday)
    val resources = LocalResources.current
    return remember(dayFormatter, weekdayFormatter, resources) {
        { date, total ->
            listOfNotNull(
                "${date.format(dayFormatter)} ${date.format(weekdayFormatter)}",
                total?.expense?.takeIf { it > 0 }
                    ?.let { resources.getString(R.string.home_day_expense, MoneyFormatter.format(it, withSymbol = false)) },
                total?.income?.takeIf { it > 0 }
                    ?.let { resources.getString(R.string.home_day_income, MoneyFormatter.format(it, withSymbol = false)) },
            ).joinToString(", ")
        }
    }
}
