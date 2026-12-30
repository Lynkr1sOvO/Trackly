package com.trackly.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trackly.app.R
import com.trackly.app.core.database.model.TransactionDetail
import com.trackly.app.core.designsystem.component.TintedIcon
import com.trackly.app.core.designsystem.component.TracklyIcons
import com.trackly.app.core.designsystem.motion.sharedContainer
import com.trackly.app.core.designsystem.theme.AmountTextStyles
import com.trackly.app.core.designsystem.theme.TracklyTheme
import com.trackly.app.core.designsystem.theme.paletteColor
import com.trackly.app.core.model.TransactionType
import com.trackly.app.core.util.MoneyFormatter

/** 共享元素 key：明细条目与编辑页之间的容器变换。 */
fun recordSharedKey(id: Long) = "record-$id"

/** 共享元素 key：首页“待确认”里的一笔与记账页之间的容器变换。 */
fun captureSharedKey(id: Long) = "capture-$id"

/**
 * 一条记录。[perspectiveAccountId] 不为空时（账户详情页），转账按该账户的视角显示正负。
 * [sharedKey] 是展开成编辑页的共享元素 key：两个能直接互相跳转的页面都列出同一条记录时要用不同的 key，
 * 否则页面切换时条目会从一个列表飞到另一个列表。
 */
@Composable
fun RecordRow(
    record: TransactionDetail,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    perspectiveAccountId: Long? = null,
    sharedKey: String = recordSharedKey(record.id),
) {
    val colors = TracklyTheme.colors
    val isTransfer = record.type == TransactionType.TRANSFER
    val title = if (isTransfer) stringResource(R.string.type_transfer) else record.categoryName.orEmpty()
    val subtitle = when {
        isTransfer -> listOfNotNull(
            "${record.accountName} → ${record.toAccountName.orEmpty()}",
            record.note.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        // 子分类、备注、账户依次排开，例如“午餐 · 和同事 · 现金”
        else -> listOfNotNull(
            record.subcategoryName,
            record.note.takeIf { it.isNotBlank() },
            record.accountName,
        ).joinToString(" · ")
    }
    val signedAmount: Long = when (record.type) {
        TransactionType.EXPENSE -> -record.amount
        TransactionType.INCOME -> record.amount
        TransactionType.TRANSFER -> when (perspectiveAccountId) {
            null -> 0L
            record.accountId -> -record.amount
            else -> record.amount
        }
    }
    val amountText = if (isTransfer && perspectiveAccountId == null) {
        MoneyFormatter.format(record.amount, withSymbol = false)
    } else {
        MoneyFormatter.format(signedAmount, signed = true, withSymbol = false)
    }
    // 收支颜色跟随设置里的“收支配色”；转账在明细里不算收支，用中性色
    val amountColor = when {
        isTransfer && perspectiveAccountId == null -> MaterialTheme.colorScheme.onSurfaceVariant
        signedAmount > 0 -> colors.income
        signedAmount < 0 -> colors.expense
        else -> MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = modifier
            // 用条目本身的直角形状：收回动画结束时与列表里的条目完全重合，不会先变成圆角卡片再跳回直角
            .sharedContainer(sharedKey, RectangleShape)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isTransfer) {
            TintedIcon(TracklyIcons.transfer, MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            TintedIcon(TracklyIcons.category(record.categoryIconKey), paletteColor(record.categoryColorKey))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(amountText, style = AmountTextStyles.Body, color = amountColor, maxLines = 1)
    }
}
