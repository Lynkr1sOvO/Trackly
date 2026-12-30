package com.trackly.app.feature.categories

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.trackly.app.R
import com.trackly.app.core.data.CategoryRepository
import com.trackly.app.core.data.DeleteResult
import com.trackly.app.core.data.SaveCategoryResult
import com.trackly.app.core.data.SubcategoryDraft
import com.trackly.app.core.database.entity.CategoryEntity
import com.trackly.app.core.designsystem.theme.CategoryPalette
import com.trackly.app.core.model.CategoryType
import com.trackly.app.navigation.CategoryEditorRoute
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CategoriesUiState(
    val type: CategoryType = CategoryType.EXPENSE,
    val active: List<CategoryEntity> = emptyList(),
    val archived: List<CategoryEntity> = emptyList(),
    /** 分类 id → 它的子分类名称。 */
    val subcategoryNames: Map<Long, List<String>> = emptyMap(),
)

class CategoriesViewModel(categoryRepository: CategoryRepository) : ViewModel() {
    private val type = MutableStateFlow(CategoryType.EXPENSE)

    val uiState: StateFlow<CategoriesUiState> = combine(
        type,
        categoryRepository.observeAll(),
        categoryRepository.observeSubcategories(),
    ) { selected, all, subcategories ->
        val ofType = all.filter { it.type == selected }
        CategoriesUiState(
            type = selected,
            active = ofType.filterNot { it.isArchived },
            archived = ofType.filter { it.isArchived },
            subcategoryNames = subcategories.mapValues { (_, list) -> list.map { it.name } },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoriesUiState())

    fun selectType(selected: CategoryType) {
        type.value = selected
    }
}

data class CategoryEditorUiState(
    val loading: Boolean = true,
    val isEdit: Boolean = false,
    val type: CategoryType = CategoryType.EXPENSE,
    val name: String = "",
    val iconKey: String = "other",
    val colorKey: String = CategoryPalette.Indigo.key,
    val isArchived: Boolean = false,
    val nameError: Int? = null,
    val recordCount: Int = 0,
    /** 编辑中的子分类，保存时一并写入。 */
    val subcategories: List<SubcategoryDraft> = emptyList(),
    /** 已有子分类 id → 用到它的记录数，删除前提示用。 */
    val subcategoryUsage: Map<Long, Int> = emptyMap(),
)

sealed interface CategoryEditorEvent {
    data object Close : CategoryEditorEvent
}

class CategoryEditorViewModel(
    savedStateHandle: SavedStateHandle,
    private val categoryRepository: CategoryRepository,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<CategoryEditorRoute>()
    private var original: CategoryEntity? = null

    /** 新加的子分类还没有 id，先用负数临时编号区分。 */
    private var nextDraftId = -1L

    private val _state = MutableStateFlow(CategoryEditorUiState(isEdit = route.categoryId != 0L))
    val uiState: StateFlow<CategoryEditorUiState> = _state.asStateFlow()

    private val _events = Channel<CategoryEditorEvent>(Channel.BUFFERED)
    val events: Flow<CategoryEditorEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            val category = if (route.categoryId != 0L) categoryRepository.get(route.categoryId) else null
            original = category
            val subcategories = category?.let { categoryRepository.subcategoriesOf(it.id) }.orEmpty()
            val usage = category?.let { categoryRepository.subcategoryUsage(it.id) }.orEmpty()
            _state.update {
                if (category != null) {
                    it.copy(
                        loading = false,
                        type = category.type,
                        name = category.name,
                        iconKey = category.iconKey,
                        colorKey = category.colorKey,
                        isArchived = category.isArchived,
                        recordCount = categoryRepository.recordCount(category.id),
                        subcategories = subcategories.map { sub -> SubcategoryDraft(sub.id, sub.name) },
                        subcategoryUsage = usage,
                    )
                } else {
                    it.copy(
                        loading = false,
                        isEdit = false,
                        type = CategoryType.entries.firstOrNull { type -> type.name == route.type } ?: CategoryType.EXPENSE,
                    )
                }
            }
        }
    }

    fun setName(name: String) {
        _state.update { it.copy(name = name.take(MAX_NAME_LENGTH), nameError = null) }
    }

    fun setIcon(key: String) {
        _state.update { it.copy(iconKey = key) }
    }

    fun setColor(key: String) {
        _state.update { it.copy(colorKey = key) }
    }

    fun addSubcategory(name: String) {
        _state.update { it.copy(subcategories = it.subcategories + SubcategoryDraft(nextDraftId--, name.trim())) }
    }

    fun renameSubcategory(id: Long, name: String) {
        _state.update { state ->
            state.copy(subcategories = state.subcategories.map { if (it.id == id) it.copy(name = name.trim()) else it })
        }
    }

    fun removeSubcategory(id: Long) {
        _state.update { state -> state.copy(subcategories = state.subcategories.filterNot { it.id == id }) }
    }

    fun save() {
        val state = _state.value
        viewModelScope.launch {
            val entity = (original ?: CategoryEntity(name = "", type = state.type, iconKey = "", colorKey = "")).copy(
                name = state.name,
                iconKey = state.iconKey,
                colorKey = state.colorKey,
            )
            when (val result = categoryRepository.save(entity)) {
                is SaveCategoryResult.Saved -> {
                    categoryRepository.saveSubcategories(result.id, state.subcategories)
                    _events.send(CategoryEditorEvent.Close)
                }
                SaveCategoryResult.EmptyName -> _state.update { it.copy(nameError = R.string.category_error_name) }
                SaveCategoryResult.DuplicateName -> _state.update { it.copy(nameError = R.string.category_error_duplicate) }
            }
        }
    }

    fun toggleArchived() {
        val id = original?.id ?: return
        viewModelScope.launch {
            categoryRepository.setArchived(id, !_state.value.isArchived)
            _events.send(CategoryEditorEvent.Close)
        }
    }

    fun delete() {
        val id = original?.id ?: return
        viewModelScope.launch {
            when (val result = categoryRepository.deleteIfUnused(id)) {
                DeleteResult.Deleted -> _events.send(CategoryEditorEvent.Close)
                is DeleteResult.InUse -> _state.update { it.copy(recordCount = result.recordCount) }
            }
        }
    }

    companion object {
        const val MAX_NAME_LENGTH = 12
    }
}
