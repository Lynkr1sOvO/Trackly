package com.trackly.app.feature.categories

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import com.trackly.app.feature.editor.ConfirmDeleteDialog
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun CategoryEditorScreen(
    onClose: () -> Unit,
    viewModel: CategoryEditorViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var addingSubcategory by rememberSaveable { mutableStateOf(false) }
    var editingSubcategoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var confirmRemoveSubcategoryId by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { if (it == CategoryEditorEvent.Close) onClose() }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TracklyTopBar(
                title = stringResource(if (state.isEdit) R.string.category_edit else R.string.category_new),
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TintedIcon(
                    icon = TracklyIcons.category(state.iconKey),
                    color = paletteColor(state.colorKey),
                    size = 72.dp,
                )
            }
            OutlinedTextField(
                value = state.name,
                onValueChange = viewModel::setName,
                label = { Text(stringResource(R.string.category_name)) },
                placeholder = { Text(stringResource(R.string.category_name_hint)) },
                singleLine = true,
                isError = state.nameError != null,
                supportingText = state.nameError?.let { { Text(stringResource(it)) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            )

            SectionHeader(stringResource(R.string.category_subcategories))
            TracklyCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.subcategories.forEach { draft ->
                        SubcategoryPill(text = draft.name, onClick = { editingSubcategoryId = draft.id })
                    }
                    SubcategoryPill(
                        text = stringResource(R.string.subcategory_add),
                        onClick = { addingSubcategory = true },
                        isAdd = true,
                    )
                }
            }
            Text(
                text = stringResource(R.string.category_subcategories_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )

            SectionHeader(stringResource(R.string.category_color))
            TracklyCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CategoryPalette.entries.forEach { palette ->
                        ColorDot(
                            color = if (TracklyTheme.colors.isDark) palette.dark else palette.light,
                            selected = palette.key == state.colorKey,
                            onClick = { viewModel.setColor(palette.key) },
                        )
                    }
                }
            }

            SectionHeader(stringResource(R.string.category_icon))
            TracklyCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val color = paletteColor(state.colorKey)
                    TracklyIcons.categoryIcons.forEach { (key, icon) ->
                        val selected = key == state.iconKey
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable { viewModel.setIcon(key) },
                            contentAlignment = Alignment.Center,
                        ) {
                            TintedIcon(
                                icon = icon,
                                color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
                                size = 44.dp,
                                filled = selected,
                            )
                        }
                    }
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

    val subcategoryNames = state.subcategories.map { it.name }
    if (addingSubcategory) {
        SubcategoryNameDialog(
            title = stringResource(R.string.subcategory_new_title),
            existingNames = subcategoryNames,
            onDismiss = { addingSubcategory = false },
            onConfirm = { name ->
                viewModel.addSubcategory(name)
                addingSubcategory = false
            },
        )
    }
    state.subcategories.firstOrNull { it.id == editingSubcategoryId }?.let { draft ->
        SubcategoryNameDialog(
            title = stringResource(R.string.subcategory_edit_title),
            initial = draft.name,
            existingNames = state.subcategories.filter { it.id != draft.id }.map { it.name },
            onDismiss = { editingSubcategoryId = null },
            onConfirm = { name ->
                viewModel.renameSubcategory(draft.id, name)
                editingSubcategoryId = null
            },
            onDelete = {
                editingSubcategoryId = null
                // 有记录用到它时先说明后果；没用过的直接移除
                if ((state.subcategoryUsage[draft.id] ?: 0) > 0) {
                    confirmRemoveSubcategoryId = draft.id
                } else {
                    viewModel.removeSubcategory(draft.id)
                }
            },
        )
    }
    state.subcategories.firstOrNull { it.id == confirmRemoveSubcategoryId }?.let { draft ->
        val count = state.subcategoryUsage[draft.id] ?: 0
        ConfirmDeleteDialog(
            title = stringResource(R.string.subcategory_delete_title),
            body = pluralStringResource(R.plurals.subcategory_delete_in_use, count, count, draft.name, state.name.trim()),
            onDismiss = { confirmRemoveSubcategoryId = null },
            onConfirm = {
                viewModel.removeSubcategory(draft.id)
                confirmRemoveSubcategoryId = null
            },
        )
    }

    if (showDeleteDialog) {
        if (state.recordCount > 0) {
            ConfirmDeleteDialog(
                title = stringResource(R.string.category_delete_title),
                body = pluralStringResource(R.plurals.category_delete_blocked, state.recordCount, state.recordCount),
                confirmLabel = stringResource(R.string.action_archive),
                onDismiss = { showDeleteDialog = false },
                onConfirm = {
                    showDeleteDialog = false
                    if (!state.isArchived) viewModel.toggleArchived() else onClose()
                },
            )
        } else {
            ConfirmDeleteDialog(
                title = stringResource(R.string.category_delete_title),
                body = stringResource(R.string.category_delete_body),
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
private fun SubcategoryPill(text: String, onClick: () -> Unit, isAdd: Boolean = false) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isAdd) Color.Transparent else TracklyTheme.colors.track,
        border = if (isAdd) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    ) {
        Row(
            modifier = Modifier
                .height(34.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isAdd) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                color = if (isAdd) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ColorDot(color: Color, selected: Boolean, onClick: () -> Unit) {
    val ringWidth by animateDpAsState(if (selected) 3.dp else 0.dp, TracklyMotion.spatial(), label = "ring")
    val ringColor by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
        TracklyMotion.effects(),
        label = "ringColor",
    )
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .border(ringWidth, ringColor, CircleShape)
            .padding(5.dp)
            .background(color, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}
