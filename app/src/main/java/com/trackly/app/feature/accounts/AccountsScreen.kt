package com.trackly.app.feature.accounts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackly.app.R
import com.trackly.app.core.database.model.AccountWithBalance
import com.trackly.app.core.designsystem.component.AnimatedAmount
import com.trackly.app.core.designsystem.component.EmptyState
import com.trackly.app.core.designsystem.component.TintedIcon
import com.trackly.app.core.designsystem.component.TracklyCard
import com.trackly.app.core.designsystem.component.TracklyIcons
import com.trackly.app.core.designsystem.theme.AmountTextStyles
import com.trackly.app.core.designsystem.theme.TracklyMotion
import com.trackly.app.core.designsystem.theme.paletteColor
import com.trackly.app.core.model.AccountType
import com.trackly.app.core.util.MoneyFormatter
import com.trackly.app.navigation.bottomBarInset
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun AccountsScreen(
    onAddAccount: () -> Unit,
    onOpenAccount: (Long) -> Unit,
    onTransfer: () -> Unit,
    viewModel: AccountsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showArchived by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomBarInset() + 24.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 24.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.tab_accounts),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onTransfer) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = stringResource(R.string.accounts_transfer))
                }
                IconButton(onClick = onAddAccount) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.accounts_add))
                }
            }
        }
        item(key = "netWorth") { NetWorthCard(state.netWorth) }

        if (!state.loading && state.active.isEmpty()) {
            item(key = "empty") {
                EmptyState(icon = Icons.Outlined.AccountBalanceWallet, title = stringResource(R.string.accounts_empty))
            }
        }
        if (state.active.isNotEmpty()) {
            item(key = "active") {
                AccountGroup(state.active, onOpenAccount, dimmed = false)
            }
        }
        if (state.archived.isNotEmpty()) {
            item(key = "archivedHeader") {
                val rotation by animateFloatAsState(if (showArchived) 180f else 0f, TracklyMotion.spatial(), label = "chevron")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showArchived = !showArchived }
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.accounts_archived_header, state.archived.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.graphicsLayer { rotationZ = rotation },
                    )
                }
            }
            item(key = "archived") {
                AnimatedVisibility(
                    visible = showArchived,
                    enter = fadeIn() + expandVertically(TracklyMotion.size),
                    exit = fadeOut() + shrinkVertically(TracklyMotion.size),
                ) {
                    AccountGroup(state.archived, onOpenAccount, dimmed = true)
                }
            }
        }
    }
}

@Composable
private fun NetWorthCard(netWorth: NetWorth) {
    TracklyCard(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth(),
    ) {
        Text(
            stringResource(R.string.accounts_net_worth),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        AnimatedAmount(value = netWorth.total, format = { MoneyFormatter.format(it) }, style = AmountTextStyles.Hero)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column {
                Text(
                    stringResource(R.string.accounts_assets),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AnimatedAmount(value = netWorth.assets, format = { MoneyFormatter.format(it) }, style = AmountTextStyles.Medium)
            }
            Column {
                Text(
                    stringResource(R.string.accounts_liabilities),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AnimatedAmount(value = netWorth.liabilities, format = { MoneyFormatter.format(it) }, style = AmountTextStyles.Medium)
            }
        }
    }
}

@Composable
private fun AccountGroup(accounts: List<AccountWithBalance>, onOpen: (Long) -> Unit, dimmed: Boolean) {
    TracklyCard(
        contentPadding = PaddingValues(vertical = 4.dp),
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .alpha(if (dimmed) 0.6f else 1f),
    ) {
        accounts.forEachIndexed { index, item ->
            AccountRow(item, onClick = { onOpen(item.account.id) })
            if (index != accounts.lastIndex) {
                HorizontalDivider(modifier = Modifier.padding(start = 70.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun AccountRow(item: AccountWithBalance, onClick: () -> Unit) {
    val account = item.account
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintedIcon(TracklyIcons.account(account.type), paletteColor(account.colorKey))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(account.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // 名称就是类型名时（如“现金”）不再重复显示类型
            val typeLabel = stringResource(accountTypeLabel(account.type))
            if (typeLabel != account.name) {
                Text(
                    typeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = MoneyFormatter.format(item.balance),
            style = AmountTextStyles.Body,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

fun accountTypeLabel(type: AccountType): Int = when (type) {
    AccountType.CASH -> R.string.account_type_cash
    AccountType.DEBIT_CARD -> R.string.account_type_debit
    AccountType.CREDIT_CARD -> R.string.account_type_credit
    AccountType.ALIPAY -> R.string.account_type_alipay
    AccountType.WECHAT -> R.string.account_type_wechat
    AccountType.OTHER -> R.string.account_type_other
}
