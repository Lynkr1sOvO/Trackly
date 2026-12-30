package com.trackly.app.feature.accounts

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackly.app.R
import com.trackly.app.core.designsystem.component.SectionHeader
import com.trackly.app.core.designsystem.component.TintedIcon
import com.trackly.app.core.designsystem.component.TracklyCard
import com.trackly.app.core.designsystem.component.TracklyIcons
import com.trackly.app.core.designsystem.component.TracklyTopBar
import com.trackly.app.core.designsystem.theme.CategoryPalette
import com.trackly.app.core.designsystem.theme.TracklyMotion
import com.trackly.app.core.designsystem.theme.TracklyTheme
import com.trackly.app.core.designsystem.theme.paletteColor
import com.trackly.app.core.model.AccountType
import com.trackly.app.core.util.MoneyFormatter
import com.trackly.app.feature.editor.ConfirmDeleteDialog
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun AccountEditorScreen(
    onClose: () -> Unit,
    viewModel: AccountEditorViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { if (it == AccountEditorEvent.Close) onClose() }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TracklyTopBar(
                title = stringResource(if (state.isEdit) R.string.account_edit else R.string.account_new),
                onBack = onClose,
                actions = {
                    TextButton(onClick = viewModel::save, enabled = !state.loading) {
                        Text(stringResource(R.string.action_save))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding(),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                TintedIcon(TracklyIcons.account(state.type), paletteColor(state.colorKey), size = 72.dp)
            }
            OutlinedTextField(
                value = state.name,
                onValueChange = viewModel::setName,
                label = { Text(stringResource(R.string.account_name)) },
                placeholder = { Text(stringResource(R.string.account_name_hint)) },
                singleLine = true,
                isError = state.nameError,
                supportingText = if (state.nameError) {
                    { Text(stringResource(R.string.account_error_name)) }
                } else {
                    null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            )

            SectionHeader(stringResource(R.string.account_type))
            FlowRow(
                modifier = Modifier.padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AccountType.entries.forEach { type ->
                    TypeChip(type = type, selected = type == state.type, onClick = { viewModel.setType(type) })
                }
            }

            Spacer(Modifier.height(16.dp))
            val isCredit = state.type == AccountType.CREDIT_CARD
            OutlinedTextField(
                value = state.balanceText,
                onValueChange = viewModel::setBalance,
                label = {
                    Text(stringResource(if (isCredit) R.string.account_current_debt else R.string.account_initial_balance))
                },
                prefix = { Text(MoneyFormatter.SYMBOL) },
                placeholder = { Text("0") },
                singleLine = true,
                isError = state.balanceError,
                supportingText = if (state.balanceError) {
                    { Text(stringResource(R.string.account_error_balance)) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            )

            SectionHeader(stringResource(R.string.category_color))
            TracklyCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CategoryPalette.entries.forEach { palette ->
                        val selected = palette.key == state.colorKey
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (TracklyTheme.colors.isDark) palette.dark else palette.light)
                                .clickable { viewModel.setColor(palette.key) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            TracklyCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.account_include_net_worth), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.account_include_net_worth_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = state.includeInNetWorth, onCheckedChange = viewModel::setIncludeInNetWorth)
                }
            }

            if (state.isEdit) {
                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(onClick = viewModel::toggleArchived, modifier = Modifier.weight(1f)) {
                        Text(stringResource(if (state.isArchived) R.string.action_unarchive else R.string.action_archive))
                    }
                    TextButton(onClick = { showDeleteDialog = true }, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (showDeleteDialog) {
        if (state.recordCount > 0) {
            ConfirmDeleteDialog(
                title = stringResource(R.string.account_delete_title),
                body = pluralStringResource(R.plurals.account_delete_blocked, state.recordCount, state.recordCount),
                confirmLabel = stringResource(R.string.action_archive),
                onDismiss = { showDeleteDialog = false },
                onConfirm = {
                    showDeleteDialog = false
                    if (!state.isArchived) viewModel.toggleArchived() else onClose()
                },
            )
        } else {
            ConfirmDeleteDialog(
                title = stringResource(R.string.account_delete_title),
                body = stringResource(R.string.account_delete_body),
                onDismiss = { showDeleteDialog = false },
                onConfirm = {
                    showDeleteDialog = false
                    viewModel.delete()
                },
            )
        }
    }
}

@Composable
private fun TypeChip(type: AccountType, selected: Boolean, onClick: () -> Unit) {
    val container by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else TracklyTheme.colors.card,
        TracklyMotion.effects(),
        label = "chipContainer",
    )
    val content by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        TracklyMotion.effects(),
        label = "chipContent",
    )
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(TracklyIcons.account(type), contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(accountTypeLabel(type)), style = MaterialTheme.typography.labelLarge, color = content)
    }
}
