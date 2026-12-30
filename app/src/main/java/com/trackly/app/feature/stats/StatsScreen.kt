package com.trackly.app.feature.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackly.app.R
import com.trackly.app.core.database.model.CategoryTotal
import com.trackly.app.core.designsystem.component.BarChart
import com.trackly.app.core.designsystem.component.DonutChart
import com.trackly.app.core.designsystem.component.DonutSlice
import com.trackly.app.core.designsystem.component.PeriodSwitcher
import com.trackly.app.core.designsystem.component.SegmentedControl
import com.trackly.app.core.designsystem.component.TintedIcon
import com.trackly.app.core.designsystem.component.TracklyCard
import com.trackly.app.core.designsystem.component.TracklyIcons
import com.trackly.app.core.designsystem.component.currentLocale
import com.trackly.app.core.designsystem.component.rememberDateFormatter
import com.trackly.app.core.designsystem.component.rememberToday
import com.trackly.app.core.designsystem.theme.AmountTextStyles
import com.trackly.app.core.designsystem.theme.TracklyMotion
import com.trackly.app.core.designsystem.theme.TracklyTheme
import com.trackly.app.core.designsystem.theme.paletteColor
import com.trackly.app.core.model.TransactionType
import com.trackly.app.core.util.MoneyFormatter
import com.trackly.app.navigation.bottomBarInset
import org.koin.compose.viewmodel.koinViewModel
import java.time.LocalDate
import java.time.Month
import java.time.Year
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit

@Composable
fun StatsScreen(
    onOpenCategory: (categoryId: Long, start: Long, end: Long, title: String) -> Unit,
    viewModel: StatsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val query = state.query
    val today = rememberToday()
    LaunchedEffect(today) { viewModel.followToday(today) }
    var selectedCategory by rememberSaveable(query) { mutableStateOf<Long?>(null) }
    var selectedBar by rememberSaveable(query) { mutableStateOf<Int?>(null) }

    val monthFormatter = rememberDateFormatter(R.string.pattern_year_month)
    val yearFormatter = rememberDateFormatter(R.string.pattern_year)
    val monthDayFormatter = rememberDateFormatter(R.string.pattern_month_day)
    val fullDateFormatter = rememberDateFormatter(R.string.pattern_full_date)
    val dayFormatter = rememberDateFormatter(R.string.pattern_day)
    val periodTitle = when (query.period) {
        StatsPeriod.WEEK -> weekTitle(
            start = query.firstDay,
            end = query.lastDay,
            today = today,
            monthDay = monthDayFormatter,
            fullDate = fullDateFormatter,
            day = dayFormatter,
        )
        StatsPeriod.MONTH -> query.month.format(monthFormatter)
        StatsPeriod.YEAR -> Year.of(query.year).format(yearFormatter)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomBarInset() + 24.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 24.dp, end = 16.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.tab_stats),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f),
                )
                SegmentedControl(
                    options = StatsPeriod.entries,
                    selected = query.period,
                    onSelect = viewModel::setPeriod,
                    label = {
                        stringResource(
                            when (it) {
                                StatsPeriod.WEEK -> R.string.stats_week
                                StatsPeriod.MONTH -> R.string.stats_month
                                StatsPeriod.YEAR -> R.string.stats_year
                            },
                        )
                    },
                    modifier = Modifier.width(156.dp),
                    height = 32.dp,
                )
            }
        }
        item(key = "controls") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PeriodSwitcher(
                    title = periodTitle,
                    periodKey = query.periodKey,
                    onPrevious = viewModel::previous,
                    onNext = viewModel::next,
                    modifier = Modifier.weight(1f),
                )
                SegmentedControl(
                    options = listOf(TransactionType.EXPENSE, TransactionType.INCOME),
                    selected = query.type,
                    onSelect = viewModel::setType,
                    label = { stringResource(if (it == TransactionType.EXPENSE) R.string.type_expense else R.string.type_income) },
                    modifier = Modifier.width(128.dp),
                    height = 32.dp,
                )
            }
        }
        item(key = "donut") {
            DonutCard(
                state = state,
                selectedCategory = selectedCategory,
                onSelect = { selectedCategory = it },
            )
        }
        if (state.categories.isNotEmpty()) {
            item(key = "ranking") {
                RankingCard(
                    categories = state.categories,
                    total = state.total,
                    selectedCategory = selectedCategory,
                    onOpen = { category ->
                        val range = query.range
                        onOpenCategory(category.categoryId, range.start, range.endExclusive, "${category.name} · $periodTitle")
                    },
                )
            }
        }
        item(key = "trend") {
            TrendCard(
                state = state,
                today = today,
                selectedBar = selectedBar,
                onSelectBar = { selectedBar = it },
            )
        }
    }
}

@Composable
private fun DonutCard(state: StatsUiState, selectedCategory: Long?, onSelect: (Long?) -> Unit) {
    val slices = state.categories.map { DonutSlice(it.categoryId, it.total, paletteColor(it.colorKey)) }
    val selected = state.categories.firstOrNull { it.categoryId == selectedCategory }
    val isExpense = state.query.type == TransactionType.EXPENSE
    TracklyCard(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth(),
    ) {
        DonutChart(
            slices = slices,
            selectedKey = selectedCategory,
            onSelect = onSelect,
            modifier = Modifier
                .padding(horizontal = 36.dp, vertical = 4.dp)
                .fillMaxWidth(),
        ) {
            AnimatedContent(
                targetState = selected,
                transitionSpec = {
                    (fadeIn(TracklyMotion.effects()) + scaleIn(TracklyMotion.spatial(), initialScale = 0.92f)) togetherWith
                        (fadeOut(TracklyMotion.effects()) + scaleOut(TracklyMotion.spatial(), targetScale = 0.92f))
                },
                contentKey = { it?.categoryId },
                label = "donutCenter",
            ) { category ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    when {
                        category != null -> {
                            Text(category.name, style = MaterialTheme.typography.labelLarge, color = paletteColor(category.colorKey))
                            Text(MoneyFormatter.format(category.total), style = AmountTextStyles.Large)
                            Text(
                                "${percentOf(category.total, state.total)}%",
                                style = AmountTextStyles.Small,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        state.total == 0L && !state.loading -> {
                            Text(
                                stringResource(if (isExpense) R.string.stats_empty_expense else R.string.stats_empty_income),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 32.dp),
                            )
                        }
                        else -> {
                            Text(
                                stringResource(if (isExpense) R.string.stats_total_expense else R.string.stats_total_income),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(MoneyFormatter.format(state.total), style = AmountTextStyles.Large)
                            Text(
                                pluralStringResource(R.plurals.records_count, state.count, state.count) + " · " +
                                    stringResource(R.string.stats_daily_average, MoneyFormatter.format(state.dailyAverage)),
                                style = AmountTextStyles.Small,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RankingCard(
    categories: List<CategoryTotal>,
    total: Long,
    selectedCategory: Long?,
    onOpen: (CategoryTotal) -> Unit,
) {
    val maxTotal = categories.maxOf { it.total }.coerceAtLeast(1L)
    TracklyCard(
        contentPadding = PaddingValues(top = 16.dp, bottom = 8.dp),
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth(),
    ) {
        Text(
            stringResource(R.string.stats_ranking),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        categories.forEach { category ->
            val highlighted = category.categoryId == selectedCategory
            val background by animateColorAsState(
                if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else Color.Transparent,
                TracklyMotion.effects(),
                label = "rankHighlight",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(category) }
                    .background(background)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TintedIcon(TracklyIcons.category(category.iconKey), paletteColor(category.colorKey), size = 36.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 名称 + 百分比占满左侧，金额贴右；只有这一层用 weight，避免两个 weight 平分空间
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                category.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${percentOf(category.total, total)}%",
                                style = AmountTextStyles.Small,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(MoneyFormatter.format(category.total, withSymbol = false), style = AmountTextStyles.Body)
                    }
                    Spacer(Modifier.height(6.dp))
                    GrowingBar(
                        fraction = category.total.toFloat() / maxTotal,
                        color = paletteColor(category.colorKey),
                    )
                }
            }
        }
    }
}

/** 从 0 弹性生长到目标比例的细进度条。 */
@Composable
private fun GrowingBar(fraction: Float, color: Color) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(fraction) {
        progress.animateTo(fraction.coerceIn(0f, 1f), spring(dampingRatio = 0.8f, stiffness = 220f))
    }
    val track = TracklyTheme.colors.track
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(track)
            .drawWithContent {
                val width = size.width * progress.value
                if (width > 0f) {
                    drawRoundRect(
                        color = color,
                        size = size.copy(width = width),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
                    )
                }
            },
    ) {
        Box(Modifier.fillMaxHeight())
    }
}

@Composable
private fun TrendCard(state: StatsUiState, today: LocalDate, selectedBar: Int?, onSelectBar: (Int?) -> Unit) {
    val query = state.query
    val locale = currentLocale()
    val lastIndex = state.buckets.lastIndex
    // 今天所在的那根柱子
    val highlight = if (today in query.firstDay..query.lastDay) {
        when (query.period) {
            StatsPeriod.WEEK -> ChronoUnit.DAYS.between(query.firstDay, today).toInt()
            StatsPeriod.MONTH -> today.dayOfMonth - 1
            StatsPeriod.YEAR -> today.monthValue - 1
        }
    } else {
        null
    }
    TracklyCard(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth(),
    ) {
        Text(
            stringResource(if (query.period == StatsPeriod.YEAR) R.string.stats_trend_monthly else R.string.stats_trend_daily),
            style = MaterialTheme.typography.titleSmall,
        )
        Spacer(Modifier.height(12.dp))
        BarChart(
            values = state.buckets,
            label = { index ->
                when (query.period) {
                    StatsPeriod.WEEK -> query.firstDayOfWeek.plus(index.toLong()).getDisplayName(TextStyle.SHORT, locale)
                    StatsPeriod.MONTH -> {
                        val day = index + 1
                        if (day == 1 || day % 5 == 0 && day < lastIndex || index == lastIndex) day.toString() else null
                    }
                    StatsPeriod.YEAR ->
                        Month.of(index + 1).getDisplayName(TextStyle.NARROW_STANDALONE, locale).takeIf { locale.language != "zh" }
                            ?: (index + 1).toString()
                }
            },
            selectedIndex = selectedBar,
            onSelect = onSelectBar,
            valueLabel = { MoneyFormatter.format(it) },
            barColor = MaterialTheme.colorScheme.primary,
            highlightIndex = highlight,
        )
    }
}

/**
 * 周标题：今年的周省略年份，同一个月的周省略结束日期的月份，例如“12月7日 – 13日”“11月30日 – 12月6日”；
 * 往年的周带上年份，例如“2025年12月29日 – 2026年1月4日”。
 */
internal fun weekTitle(
    start: LocalDate,
    end: LocalDate,
    today: LocalDate,
    monthDay: DateTimeFormatter,
    fullDate: DateTimeFormatter,
    day: DateTimeFormatter,
): String {
    val thisYear = start.year == today.year && end.year == today.year
    val startText = if (thisYear) start.format(monthDay) else start.format(fullDate)
    val endText = when {
        end.year != start.year -> end.format(fullDate)
        thisYear && end.month == start.month -> end.format(day)
        else -> end.format(monthDay)
    }
    return "$startText – $endText"
}

private fun percentOf(part: Long, total: Long): Int =
    if (total <= 0) 0 else ((part * 1000 / total + 5) / 10).toInt()
