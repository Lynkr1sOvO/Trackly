package com.trackly.app.feature.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackly.app.R
import com.trackly.app.core.database.entity.AccountEntity
import com.trackly.app.core.database.entity.CategoryEntity
import com.trackly.app.core.designsystem.component.NumberKeypad
import com.trackly.app.core.designsystem.component.SegmentedControl
import com.trackly.app.core.designsystem.component.TintedIcon
import com.trackly.app.core.designsystem.component.TracklyIcons
import com.trackly.app.core.designsystem.component.rememberDateFormatter
import com.trackly.app.core.designsystem.motion.sharedContainer
import com.trackly.app.core.designsystem.theme.AmountTextStyles
import com.trackly.app.core.designsystem.theme.TracklyMotion
import com.trackly.app.core.designsystem.theme.TracklyTheme
import com.trackly.app.core.designsystem.theme.paletteColor
import com.trackly.app.core.model.TransactionType
import com.trackly.app.core.util.MoneyFormatter
import com.trackly.app.core.util.toLocalDateTime
import com.trackly.app.feature.categories.SubcategoryNameDialog
import kotlinx.coroutines.delay
import org.koin.compose.viewmodel.koinViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private enum class AccountSlot { MAIN, FROM, TO }

@Composable
fun EditorScreen(
    onClose: () -> Unit,
    onManageCategories: () -> Unit,
    viewModel: EditorViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showNoteDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showAddSubcategory by rememberSaveable { mutableStateOf(false) }
    val pickScreenshot = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.recognizeScreenshot(uri)
    }
    var accountSlot by rememberSaveable { mutableStateOf<AccountSlot?>(null) }
    // 收起子分类行的动画期间（例如切到转账）继续显示原来的子分类，而不是先变空再收起
    val lastCategoryId = remember { arrayOfNulls<Long>(1) }
    state.categoryId?.let { lastCategoryId[0] = it }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                EditorEvent.Close -> onClose()
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .sharedContainer(viewModel.sharedKey, RoundedCornerShape(28.dp)),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            EditorTopBar(
                type = state.type,
                isEdit = state.isEdit,
                onTypeChange = viewModel::selectType,
                onClose = onClose,
                onDelete = { showDeleteConfirm = true },
                onScan = {
                    viewModel.beforeExternalPicker()
                    pickScreenshot.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
            AmountDisplay(state = state, modifier = Modifier.padding(horizontal = 24.dp))
            Box(Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = state.type == TransactionType.TRANSFER,
                    transitionSpec = {
                        (fadeIn(TracklyMotion.effectsSlow()) + scaleIn(TracklyMotion.spatial(), initialScale = 0.96f)) togetherWith
                            fadeOut(TracklyMotion.effects())
                    },
                    label = "editorBody",
                ) { isTransfer ->
                    if (isTransfer) {
                        TransferPanel(
                            from = state.account,
                            to = state.toAccount,
                            onPickFrom = { accountSlot = AccountSlot.FROM },
                            onPickTo = { accountSlot = AccountSlot.TO },
                            onSwap = viewModel::swapAccounts,
                        )
                    } else {
                        CategoryGrid(
                            categories = state.categories,
                            selectedId = state.categoryId,
                            onSelect = viewModel::selectCategory,
                            onManage = onManageCategories,
                        )
                    }
                }
            }
            AnimatedVisibility(
                visible = state.type != TransactionType.TRANSFER && state.categoryId != null,
                enter = fadeIn(TracklyMotion.effects()) + expandVertically(TracklyMotion.size),
                exit = fadeOut(TracklyMotion.effects()) + shrinkVertically(TracklyMotion.size),
            ) {
                val shownCategoryId = state.categoryId ?: lastCategoryId[0]
                SubcategoryRow(
                    categoryId = shownCategoryId,
                    subcategories = state.subcategories,
                    selectedId = state.subcategoryId,
                    color = state.categories.firstOrNull { it.id == shownCategoryId }?.let { paletteColor(it.colorKey) }
                        ?: MaterialTheme.colorScheme.primary,
                    onSelect = viewModel::selectSubcategory,
                    onAdd = { showAddSubcategory = true },
                )
            }
            MetaRow(
                state = state,
                onDate = { showDatePicker = true },
                onAccount = { accountSlot = AccountSlot.MAIN },
                onNote = { showNoteDialog = true },
            )
            NumberKeypad(
                onKey = viewModel::onKey,
                onAgain = viewModel::onAgain,
                onDone = viewModel::onDone,
                showEquals = state.expression.hasOperator,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
            )
        }
    }

    if (showDatePicker) {
        RecordDatePicker(
            initial = state.date,
            onDismiss = { showDatePicker = false },
            onPick = {
                viewModel.setDate(it)
                showDatePicker = false
            },
        )
    }
    if (showNoteDialog) {
        NoteDialog(
            initial = state.note,
            onDismiss = { showNoteDialog = false },
            onConfirm = {
                viewModel.setNote(it)
                showNoteDialog = false
            },
        )
    }
    accountSlot?.let { slot ->
        AccountPickerSheet(
            accounts = state.accounts,
            selectedId = if (slot == AccountSlot.TO) state.toAccountId else state.accountId,
            onDismiss = { accountSlot = null },
            onPick = { id ->
                if (slot == AccountSlot.TO) viewModel.selectToAccount(id) else viewModel.selectAccount(id)
                accountSlot = null
            },
        )
    }
    if (showAddSubcategory) {
        SubcategoryNameDialog(
            title = stringResource(R.string.subcategory_new_title),
            existingNames = state.currentSubcategories.map { it.name },
            onDismiss = { showAddSubcategory = false },
            onConfirm = { name ->
                viewModel.addSubcategory(name)
                showAddSubcategory = false
            },
        )
    }
    if (showDeleteConfirm) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.editor_delete_title),
            body = stringResource(R.string.editor_delete_body),
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                showDeleteConfirm = false
                viewModel.delete()
            },
        )
    }
}

@Composable
private fun EditorTopBar(
    type: TransactionType,
    isEdit: Boolean,
    onTypeChange: (TransactionType) -> Unit,
    onClose: () -> Unit,
    onDelete: () -> Unit,
    onScan: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            SegmentedControl(
                options = TransactionType.entries,
                selected = type,
                onSelect = onTypeChange,
                label = { option ->
                    stringResource(
                        when (option) {
                            TransactionType.EXPENSE -> R.string.type_expense
                            TransactionType.INCOME -> R.string.type_income
                            TransactionType.TRANSFER -> R.string.type_transfer
                        },
                    )
                },
                modifier = Modifier.width(228.dp),
            )
        }
        if (isEdit) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.action_delete))
            }
        } else {
            // 新记一笔时可以从付款截图识别
            IconButton(onClick = onScan) {
                Icon(Icons.Rounded.DocumentScanner, contentDescription = stringResource(R.string.editor_scan_screenshot))
            }
        }
    }
}

@Composable
private fun AmountDisplay(state: EditorUiState, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val shake = remember { Animatable(0f) }
    LaunchedEffect(state.errorTick) {
        if (state.errorTick > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.Reject)
            shake.snapTo(0f)
            shake.animateTo(0f, spring(dampingRatio = 0.25f, stiffness = 1500f), initialVelocity = 1800f)
        }
    }
    var showSaved by remember { mutableStateOf(false) }
    LaunchedEffect(state.savedTick) {
        if (state.savedTick > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            showSaved = true
            delay(1_200)
            showSaved = false
        }
    }

    val expression = state.expression
    val amountColor by animateColorAsState(
        targetValue = when {
            expression.isEmpty -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            state.type == TransactionType.INCOME -> TracklyTheme.colors.income
            state.type == TransactionType.EXPENSE -> TracklyTheme.colors.expense
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = TracklyMotion.effects(),
        label = "amountColor",
    )

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
            AnimatedVisibility(visible = showSaved, enter = fadeIn() + scaleIn(initialScale = 0.8f), exit = fadeOut()) {
                SavedPill()
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = MoneyFormatter.SYMBOL,
                style = AmountTextStyles.Large,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp, end = 6.dp),
            )
            // 不加 weight：Row 先量非权重子项，金额拿到剩余全部宽度，过长时自动缩小字号
            BasicText(
                text = if (expression.isEmpty) "0" else expression.displayText,
                style = AmountTextStyles.Hero.copy(color = amountColor, textAlign = TextAlign.End),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 22.sp, maxFontSize = 44.sp),
                modifier = Modifier.graphicsLayer { translationX = shake.value },
            )
        }
        AnimatedVisibility(
            visible = expression.hasOperator,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            val result = expression.evaluate() ?: 0L
            Text(
                text = "= " + MoneyFormatter.format(result),
                style = AmountTextStyles.Body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // 金额下面的一行状态：识别中、出错、可能重复，同一时间只显示最要紧的一条
        val duplicate = state.duplicate
        val status: Pair<String, Color> = when {
            state.recognizing -> stringResource(R.string.editor_recognizing) to MaterialTheme.colorScheme.onSurfaceVariant
            state.error != null -> stringResource(state.error.message) to MaterialTheme.colorScheme.error
            duplicate != null -> stringResource(
                R.string.editor_duplicate_hint,
                duplicateTime(duplicate.occurredAt, state.date),
                MoneyFormatter.format(duplicate.amount),
            ) to TracklyTheme.colors.warning
            else -> "" to Color.Unspecified
        }
        AnimatedContent(
            targetState = status,
            transitionSpec = { fadeIn(TracklyMotion.effects()) togetherWith fadeOut(TracklyMotion.effects()) },
            label = "editorStatus",
        ) { (text, color) ->
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.height(18.dp),
            )
        }
    }
}

/** 同一天只写时刻，否则带上日期。 */
@Composable
private fun duplicateTime(occurredAt: Long, shownDate: LocalDate): String {
    val time = occurredAt.toLocalDateTime()
    val clock = time.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))
    return if (time.toLocalDate() == shownDate) clock else time.format(rememberDateFormatter(R.string.pattern_month_day)) + " " + clock
}

@Composable
private fun SavedPill() {
    Row(
        modifier = Modifier
            .padding(bottom = 10.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(R.string.editor_saved),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun CategoryGrid(
    categories: List<CategoryEntity>,
    selectedId: Long?,
    onSelect: (Long) -> Unit,
    onManage: () -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(5),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(categories, key = { it.id }) { category ->
            CategoryCell(
                name = category.name,
                icon = TracklyIcons.category(category.iconKey),
                color = paletteColor(category.colorKey),
                selected = category.id == selectedId,
                onClick = { onSelect(category.id) },
            )
        }
        item(key = "manage") {
            CategoryCell(
                name = stringResource(R.string.editor_manage_categories),
                icon = Icons.Rounded.Tune,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                selected = false,
                onClick = onManage,
            )
        }
    }
}

@Composable
private fun CategoryCell(
    name: String,
    icon: ImageVector,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 700f),
        label = "categoryScale",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = TracklyMotion.effects(),
        label = "categoryLabel",
    )
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TintedIcon(
            icon = icon,
            color = color,
            size = 46.dp,
            filled = selected,
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

/**
 * 选中分类后出现的一行子分类，可以横向滑动；最后是“添加”。切换分类时整行淡入淡出。
 */
@Composable
private fun SubcategoryRow(
    categoryId: Long?,
    subcategories: Map<Long, List<CategoryEntity>>,
    selectedId: Long?,
    color: Color,
    onSelect: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    AnimatedContent(
        targetState = categoryId,
        transitionSpec = { fadeIn(TracklyMotion.effects()) togetherWith fadeOut(TracklyMotion.effects()) },
        label = "subcategories",
    ) { id ->
        val items = id?.let { subcategories[it] }.orEmpty()
        // 编辑旧记录时，选中的子分类可能在后面，一打开就滚到它
        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = items.indexOfFirst { it.id == selectedId }.coerceAtLeast(0),
        )
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
        ) {
            items(items, key = { it.id }) { subcategory ->
                SubcategoryChip(
                    name = subcategory.name,
                    selected = subcategory.id == selectedId,
                    color = color,
                    onClick = { onSelect(subcategory.id) },
                )
            }
            item(key = "add") {
                AddSubcategoryChip(showLabel = items.isEmpty(), onClick = onAdd)
            }
        }
    }
}

private val ChipHeight = 34.dp

@Composable
private fun SubcategoryChip(name: String, selected: Boolean, color: Color, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val isDark = TracklyTheme.colors.isDark
    val background by animateColorAsState(
        targetValue = if (selected) color.copy(alpha = if (isDark) 0.24f else 0.14f) else TracklyTheme.colors.keypadKey,
        animationSpec = TracklyMotion.effects(),
        label = "subcategoryBackground",
    )
    val border by animateColorAsState(
        targetValue = if (selected) color else Color.Transparent,
        animationSpec = TracklyMotion.effects(),
        label = "subcategoryBorder",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = TracklyMotion.effects(),
        label = "subcategoryText",
    )
    Surface(
        selected = selected,
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onClick()
        },
        shape = CircleShape,
        color = background,
        border = BorderStroke(1.dp, border),
    ) {
        Box(Modifier.height(ChipHeight).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(name, style = MaterialTheme.typography.labelLarge, color = textColor, maxLines = 1)
        }
    }
}

@Composable
private fun AddSubcategoryChip(showLabel: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.subcategory_add)
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .height(ChipHeight)
                .padding(horizontal = if (showLabel) 12.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = if (showLabel) null else label,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            if (showLabel) {
                Spacer(Modifier.width(4.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TransferPanel(
    from: AccountEntity?,
    to: AccountEntity?,
    onPickFrom: () -> Unit,
    onPickTo: () -> Unit,
    onSwap: () -> Unit,
) {
    var rotation by remember { mutableFloatStateOf(0f) }
    val animatedRotation by animateFloatAsState(rotation, TracklyMotion.spatial(), label = "swapRotation")
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        AccountSlotCard(label = stringResource(R.string.editor_from_account), account = from, onClick = onPickFrom)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            IconButton(
                onClick = {
                    rotation += 180f
                    onSwap()
                },
            ) {
                Icon(
                    Icons.Rounded.SwapVert,
                    contentDescription = stringResource(R.string.editor_swap_accounts),
                    modifier = Modifier.graphicsLayer { rotationZ = animatedRotation },
                )
            }
        }
        AccountSlotCard(label = stringResource(R.string.editor_to_account), account = to, onClick = onPickTo)
    }
}

@Composable
private fun AccountSlotCard(label: String, account: AccountEntity?, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = TracklyTheme.colors.card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (account != null) {
                TintedIcon(TracklyIcons.account(account.type), paletteColor(account.colorKey))
            } else {
                TintedIcon(TracklyIcons.transfer, MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = account?.name ?: stringResource(R.string.editor_choose_account),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (account != null) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun MetaRow(
    state: EditorUiState,
    onDate: () -> Unit,
    onAccount: () -> Unit,
    onNote: () -> Unit,
) {
    val dateFormatter = rememberDateFormatter(R.string.pattern_month_day)
    val fullFormatter = rememberDateFormatter(R.string.pattern_full_date)
    val today = LocalDate.now()
    val dateLabel = when (state.date) {
        today -> stringResource(R.string.today)
        today.minusDays(1) -> stringResource(R.string.yesterday)
        else -> if (state.date.year == today.year) state.date.format(dateFormatter) else state.date.format(fullFormatter)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MetaChip(icon = Icons.Rounded.CalendarToday, text = dateLabel, onClick = onDate)
        if (state.type != TransactionType.TRANSFER) {
            val account = state.account
            MetaChip(
                icon = account?.let { TracklyIcons.account(it.type) } ?: TracklyIcons.transfer,
                text = account?.name ?: stringResource(R.string.editor_choose_account),
                onClick = onAccount,
            )
        }
        MetaChip(
            icon = Icons.AutoMirrored.Rounded.Notes,
            text = state.note.ifBlank { stringResource(R.string.editor_note_hint) },
            onClick = onNote,
            emphasized = state.note.isNotBlank(),
        )
    }
}

@Composable
private fun MetaChip(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    emphasized: Boolean = true,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = TracklyTheme.colors.keypadKey,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (emphasized) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 180.dp),
            )
        }
    }
}
