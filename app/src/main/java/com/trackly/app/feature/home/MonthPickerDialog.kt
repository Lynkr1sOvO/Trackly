package com.trackly.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trackly.app.R
import com.trackly.app.core.designsystem.component.currentLocale
import com.trackly.app.core.designsystem.component.rememberDateFormatter
import java.time.Month
import java.time.Year
import java.time.YearMonth
import java.time.format.TextStyle

@Composable
fun MonthPickerDialog(
    initial: YearMonth,
    onDismiss: () -> Unit,
    onPick: (YearMonth) -> Unit,
) {
    var year by remember { mutableIntStateOf(initial.year) }
    val locale = currentLocale()
    val yearFormatter = rememberDateFormatter(R.string.pattern_year)
    val current = YearMonth.now()

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { year-- }) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = stringResource(R.string.prev_period))
                }
                Text(
                    text = Year.of(year).format(yearFormatter),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { year++ }) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = stringResource(R.string.next_period))
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..12).chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { monthNumber ->
                            val candidate = YearMonth.of(year, monthNumber)
                            val selected = candidate == initial
                            val isCurrent = candidate == current
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        when {
                                            selected -> MaterialTheme.colorScheme.primary
                                            else -> Color.Transparent
                                        },
                                    )
                                    .clickable { onPick(candidate) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = Month.of(monthNumber).getDisplayName(TextStyle.SHORT, locale),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = when {
                                        selected -> MaterialTheme.colorScheme.onPrimary
                                        isCurrent -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}
