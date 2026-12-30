package com.trackly.app.feature.categories

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackly.app.R
import com.trackly.app.core.database.entity.CategoryEntity
import com.trackly.app.core.designsystem.component.SectionHeader
import com.trackly.app.core.designsystem.component.SegmentedControl
import com.trackly.app.core.designsystem.component.TintedIcon
import com.trackly.app.core.designsystem.component.TracklyCard
import com.trackly.app.core.designsystem.component.TracklyIcons
import com.trackly.app.core.designsystem.component.TracklyTopBar
import com.trackly.app.core.designsystem.theme.TracklyMotion
import com.trackly.app.core.designsystem.theme.paletteColor
import com.trackly.app.core.model.CategoryType
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun CategoriesScreen(
    onBack: () -> Unit,
    onAdd: (CategoryType) -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: CategoriesViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TracklyTopBar(
                title = stringResource(R.string.categories_title),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { onAdd(state.type) }) {
                        Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.category_new))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            // 列表从透明顶栏下方开始，滚动的内容不会穿过顶栏
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .navigationBarsPadding(),
        ) {
            item(key = "type") {
                SegmentedControl(
                    options = CategoryType.entries,
                    selected = state.type,
                    onSelect = viewModel::selectType,
                    label = { stringResource(if (it == CategoryType.EXPENSE) R.string.type_expense else R.string.type_income) },
                    modifier = Modifier
                        .padding(horizontal = 24.dp, vertical = 8.dp)
                        .fillMaxWidth(),
                )
            }
            item(key = "lists") {
                AnimatedContent(
                    targetState = state,
                    contentKey = { it.type },
                    transitionSpec = {
                        val forward = targetState.type.ordinal > initialState.type.ordinal
                        (slideInHorizontally(TracklyMotion.offset) { w -> if (forward) w / 6 else -w / 6 } + fadeIn()) togetherWith
                            (slideOutHorizontally(TracklyMotion.offset) { w -> if (forward) -w / 6 else w / 6 } + fadeOut())
                    },
                    label = "categoryLists",
                ) { current ->
                    Column {
                        CategoryGroup(current.active, current.subcategoryNames, onEdit, dimmed = false)
                        if (current.archived.isNotEmpty()) {
                            SectionHeader(stringResource(R.string.category_archived_section))
                            CategoryGroup(current.archived, current.subcategoryNames, onEdit, dimmed = true)
                            Text(
                                text = stringResource(R.string.category_archived_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryGroup(
    categories: List<CategoryEntity>,
    subcategoryNames: Map<Long, List<String>>,
    onEdit: (Long) -> Unit,
    dimmed: Boolean,
) {
    if (categories.isEmpty()) return
    TracklyCard(
        contentPadding = PaddingValues(vertical = 4.dp),
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth(),
    ) {
        categories.forEachIndexed { index, category ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEdit(category.id) }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .alpha(if (dimmed) 0.55f else 1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TintedIcon(TracklyIcons.category(category.iconKey), paletteColor(category.colorKey), size = 36.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(category.name, style = MaterialTheme.typography.bodyLarge)
                    // 子分类预览：一行放不下就省略
                    subcategoryNames[category.id]?.takeIf { it.isNotEmpty() }?.let { names ->
                        Text(
                            names.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (index != categories.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 66.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
        }
        Spacer(Modifier.height(0.dp))
    }
}
