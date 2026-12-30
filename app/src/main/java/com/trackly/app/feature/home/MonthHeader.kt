package com.trackly.app.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trackly.app.R
import com.trackly.app.core.designsystem.component.OneLineTitle
import com.trackly.app.core.designsystem.component.PeriodTitle
import com.trackly.app.core.designsystem.component.rememberDateFormatter
import java.time.YearMonth

/** 明细和日历共用的标题栏：点月份打开选择器，右边两个箭头翻月。[action] 放在箭头左边。 */
@Composable
fun MonthHeader(
    month: YearMonth,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPickMonth: () -> Unit,
    action: @Composable () -> Unit = {},
) {
    val formatter = rememberDateFormatter(R.string.pattern_year_month)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 标题最后测量：屏幕窄、字体大时缩小字号，不会把右边的按钮挤出去
        Box(Modifier.weight(1f)) {
            TextButton(onClick = onPickMonth) {
                PeriodTitle(
                    title = month.format(formatter),
                    periodKey = month.year * 12 + month.monthValue,
                    modifier = Modifier.weight(1f, fill = false),
                ) { text -> OneLineTitle(text, MaterialTheme.typography.titleLarge) }
                Icon(
                    Icons.Rounded.ExpandMore,
                    contentDescription = stringResource(R.string.month_picker_title),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        action()
        IconButton(onClick = onPrevious) {
            Icon(Icons.Rounded.ChevronLeft, contentDescription = stringResource(R.string.prev_period))
        }
        IconButton(onClick = onNext) {
            Icon(Icons.Rounded.ChevronRight, contentDescription = stringResource(R.string.next_period))
        }
    }
}
