package com.trackly.app.feature.home

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trackly.app.R
import com.trackly.app.core.capture.PaymentApp
import com.trackly.app.core.data.DescribedCapture
import com.trackly.app.core.designsystem.component.TintedIcon
import com.trackly.app.core.designsystem.component.TracklyCard
import com.trackly.app.core.designsystem.component.TracklyIcons
import com.trackly.app.core.designsystem.component.rememberDateFormatter
import com.trackly.app.core.designsystem.component.rememberToday
import com.trackly.app.core.designsystem.motion.sharedContainer
import com.trackly.app.core.designsystem.theme.AmountTextStyles
import com.trackly.app.core.designsystem.theme.TracklyMotion
import com.trackly.app.core.designsystem.theme.TracklyTheme
import com.trackly.app.core.designsystem.theme.paletteColor
import com.trackly.app.core.model.AccountType
import com.trackly.app.core.model.TransactionType
import com.trackly.app.core.util.MoneyFormatter
import com.trackly.app.core.util.toLocalDateTime
import java.time.format.DateTimeFormatter

/** 收起时最多显示几笔。 */
private const val COLLAPSED_COUNT = 3

/**
 * 首页的“待确认”：自动记账识别到、还没入账的付款。点一笔用共享元素展开成预填好的记账页；
 * 右边的叉是“忽略”。
 */
@Composable
fun PendingCapturesCard(
    pending: List<DescribedCapture>,
    onOpen: (Long) -> Unit,
    onIgnore: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val shown = if (expanded) pending else pending.take(COLLAPSED_COUNT)
    TracklyCard(
        contentPadding = PaddingValues(top = 14.dp, bottom = 6.dp),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(TracklyMotion.size),
    ) {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.pending_title), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.width(6.dp))
            Text(
                pluralStringResource(R.plurals.pending_count, pending.size, pending.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.size(4.dp))
        shown.forEach { item ->
            PendingRow(item = item, onOpen = onOpen, onIgnore = onIgnore)
        }
        if (pending.size > COLLAPSED_COUNT) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.padding(start = 8.dp)) {
                Text(
                    if (expanded) {
                        stringResource(R.string.pending_less)
                    } else {
                        val hidden = pending.size - COLLAPSED_COUNT
                        pluralStringResource(R.plurals.pending_more, hidden, hidden)
                    },
                )
            }
        }
    }
}

@Composable
private fun PendingRow(item: DescribedCapture, onOpen: (Long) -> Unit, onIgnore: (Long) -> Unit) {
    val capture = item.capture
    val colors = TracklyTheme.colors
    val appName = stringResource(appLabel(capture.app))
    val categoryLabel = item.category?.let { category ->
        listOfNotNull(category.name, item.subcategory?.name).joinToString(" · ")
    } ?: stringResource(R.string.pending_choose_category)
    val subtitle = listOfNotNull(categoryLabel, item.account?.name ?: appName, timeLabel(capture.occurredAt))
        .joinToString(" · ")
    val isIncome = capture.type == TransactionType.INCOME

    Row(
        modifier = Modifier
            .sharedContainer(captureSharedKey(capture.id), RectangleShape)
            .fillMaxWidth()
            .background(colors.card)
            .clickable { onOpen(capture.id) }
            .padding(start = 20.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val category = item.category
        if (category != null) {
            TintedIcon(TracklyIcons.category(category.iconKey), paletteColor(category.colorKey), size = 36.dp)
        } else {
            TintedIcon(appIcon(capture.app), MaterialTheme.colorScheme.onSurfaceVariant, size = 36.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                capture.merchant.ifBlank { appName },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            MoneyFormatter.format(if (isIncome) capture.amount else -capture.amount, signed = true, withSymbol = false),
            style = AmountTextStyles.Body,
            color = if (isIncome) colors.income else colors.expense,
            maxLines = 1,
        )
        IconButton(onClick = { onIgnore(capture.id) }) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = stringResource(R.string.pending_ignore),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** 今天的只写时刻，其他日子带上日期。 */
@Composable
private fun timeLabel(occurredAt: Long): String {
    val time = occurredAt.toLocalDateTime()
    val clock = time.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))
    return if (time.toLocalDate() == rememberToday()) clock else time.format(rememberDateFormatter(R.string.pattern_month_day)) + " " + clock
}

fun appLabel(app: PaymentApp): Int = when (app) {
    PaymentApp.WECHAT -> R.string.capture_app_wechat
    PaymentApp.ALIPAY -> R.string.capture_app_alipay
    PaymentApp.OTHER -> R.string.capture_app_other
}

private fun appIcon(app: PaymentApp): ImageVector = when (app) {
    PaymentApp.WECHAT -> TracklyIcons.account(AccountType.WECHAT)
    PaymentApp.ALIPAY -> TracklyIcons.account(AccountType.ALIPAY)
    PaymentApp.OTHER -> Icons.AutoMirrored.Rounded.ReceiptLong
}
