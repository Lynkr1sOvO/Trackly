package com.trackly.app.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackly.app.R
import com.trackly.app.core.designsystem.component.AnimatedAmount
import com.trackly.app.core.designsystem.component.EmptyState
import com.trackly.app.core.designsystem.component.TintedIcon
import com.trackly.app.core.designsystem.component.TracklyCard
import com.trackly.app.core.designsystem.component.TracklyIcons
import com.trackly.app.core.designsystem.component.TracklyTopBar
import com.trackly.app.core.designsystem.motion.sharedContainer
import com.trackly.app.core.designsystem.theme.AmountTextStyles
import com.trackly.app.core.designsystem.theme.paletteColor
import com.trackly.app.core.model.AccountType
import com.trackly.app.core.util.MoneyFormatter
import com.trackly.app.feature.home.DayHeader
import com.trackly.app.feature.home.NEW_RECORD_SHARED_KEY
import com.trackly.app.feature.home.RecordRow
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun AccountDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onAddRecord: (Long) -> Unit,
    onTransfer: (Long) -> Unit,
    onOpenRecord: (Long) -> Unit,
    viewModel: AccountDetailViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accountId = viewModel.accountId
    val item = state.account

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TracklyTopBar(
                title = item?.account?.name.orEmpty(),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { onEdit(accountId) }) {
                        Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.action_edit))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            // 列表从透明顶栏下方开始：滚动的内容不会穿过顶栏，吸顶的日期标题也停在顶栏下面
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .navigationBarsPadding(),
        ) {
            item(key = "header") {
                TracklyCard(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .fillMaxWidth(),
                ) {
                    if (item != null) {
                        val account = item.account
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TintedIcon(TracklyIcons.account(account.type), paletteColor(account.colorKey), size = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                stringResource(accountTypeLabel(account.type)) +
                                    if (account.isArchived) " · " + stringResource(R.string.account_archived_badge) else "",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(
                                if (account.type == AccountType.CREDIT_CARD && item.balance < 0) {
                                    R.string.account_debt
                                } else {
                                    R.string.account_balance
                                },
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        AnimatedAmount(
                            value = item.balance,
                            format = { MoneyFormatter.format(it) },
                            style = AmountTextStyles.Hero,
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = { onTransfer(accountId) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.accounts_transfer))
                            }
                            Button(
                                onClick = { onAddRecord(accountId) },
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .sharedContainer(NEW_RECORD_SHARED_KEY, RoundedCornerShape(20.dp)),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.add_record))
                            }
                        }
                    }
                }
            }
            if (!state.loading && state.groups.isEmpty()) {
                item(key = "empty") {
                    EmptyState(icon = Icons.AutoMirrored.Rounded.ReceiptLong, title = stringResource(R.string.account_no_records))
                }
            }
            state.groups.forEach { group ->
                stickyHeader(key = "day-${group.date}", contentType = "day") {
                    DayHeader(group, showTotals = false)
                }
                items(group.items, key = { it.id }, contentType = { "record" }) { record ->
                    RecordRow(
                        record = record,
                        onClick = { onOpenRecord(record.id) },
                        perspectiveAccountId = accountId,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}
