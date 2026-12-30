package com.trackly.app.feature.stats

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackly.app.core.designsystem.component.AnimatedAmount
import com.trackly.app.core.designsystem.component.TracklyTopBar
import com.trackly.app.core.designsystem.theme.AmountTextStyles
import com.trackly.app.core.util.MoneyFormatter
import com.trackly.app.feature.home.DayHeader
import com.trackly.app.feature.home.RecordRow
import org.koin.compose.viewmodel.koinViewModel

/** 统计页钻取：某个分类在一段时间内的全部记录。 */
@Composable
fun CategoryRecordsScreen(
    onBack: () -> Unit,
    onOpenRecord: (Long) -> Unit,
    viewModel: CategoryRecordsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TracklyTopBar(title = viewModel.route.title, onBack = onBack) },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            // 列表从透明顶栏下方开始：滚动的内容不会穿过顶栏，吸顶的日期标题也停在顶栏下面
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .navigationBarsPadding(),
        ) {
            item(key = "total") {
                AnimatedAmount(
                    value = state.total,
                    format = { MoneyFormatter.format(it) },
                    style = AmountTextStyles.Large,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
            state.groups.forEach { group ->
                stickyHeader(key = "day-${group.date}", contentType = "day") {
                    DayHeader(group)
                }
                items(group.items, key = { it.id }, contentType = { "record" }) { record ->
                    RecordRow(
                        record = record,
                        onClick = { onOpenRecord(record.id) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            if (!state.loading && state.groups.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "—",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }
    }
}
