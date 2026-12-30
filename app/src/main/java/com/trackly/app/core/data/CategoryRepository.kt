package com.trackly.app.core.data

import com.trackly.app.core.database.dao.CategoryDao
import com.trackly.app.core.database.dao.TransactionDao
import com.trackly.app.core.database.entity.CategoryEntity
import com.trackly.app.core.model.CategoryType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

sealed interface DeleteResult {
    data object Deleted : DeleteResult

    /** 仍有记录引用，不能删除，只能归档。 */
    data class InUse(val recordCount: Int) : DeleteResult
}

sealed interface SaveCategoryResult {
    data class Saved(val id: Long) : SaveCategoryResult
    data object EmptyName : SaveCategoryResult
    data object DuplicateName : SaveCategoryResult
}

/** 分类编辑页里的一个子分类。[id] ≤ 0 表示还没保存的新子分类。 */
data class SubcategoryDraft(val id: Long, val name: String)

class CategoryRepository(
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao,
) {
    /** 某类型下未归档的顶层分类（记账页的分类网格）。 */
    fun observeActive(type: CategoryType): Flow<List<CategoryEntity>> = categoryDao.observeActive(type)

    /** 全部顶层分类，含已归档的。 */
    fun observeAll(): Flow<List<CategoryEntity>> = categoryDao.observeTopLevel()

    /** 全部子分类，按父分类 id 分组，组内按排序。 */
    fun observeSubcategories(): Flow<Map<Long, List<CategoryEntity>>> =
        categoryDao.observeSubcategories().map { all -> all.groupBy { requireNotNull(it.parentId) } }

    suspend fun get(id: Long): CategoryEntity? = categoryDao.getById(id)

    suspend fun subcategoriesOf(parentId: Long): List<CategoryEntity> = categoryDao.getSubcategories(parentId)

    /** 子分类 id → 用到它的记录数。 */
    suspend fun subcategoryUsage(parentId: Long): Map<Long, Int> =
        transactionDao.subcategoryUsage(parentId).associate { it.subcategoryId to it.count }

    /** 保存顶层分类。 */
    suspend fun save(category: CategoryEntity): SaveCategoryResult {
        val name = category.name.trim()
        if (name.isEmpty()) return SaveCategoryResult.EmptyName
        if (categoryDao.countByName(category.type, name, excludeId = category.id) > 0) {
            return SaveCategoryResult.DuplicateName
        }
        return if (category.id == 0L) {
            val sortOrder = categoryDao.nextSortOrder(category.type)
            SaveCategoryResult.Saved(categoryDao.insert(category.copy(name = name, sortOrder = sortOrder)))
        } else {
            categoryDao.update(category.copy(name = name))
            categoryDao.syncSubcategoryStyle(category.id, category.iconKey, category.colorKey)
            SaveCategoryResult.Saved(category.id)
        }
    }

    /** 在 [parentId] 下新增一个子分类，排在最后。 */
    suspend fun addSubcategory(parentId: Long, name: String): SaveCategoryResult {
        val parent = categoryDao.getById(parentId) ?: return SaveCategoryResult.EmptyName
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return SaveCategoryResult.EmptyName
        if (categoryDao.countSubcategoryByName(parentId, trimmed, excludeId = 0) > 0) {
            return SaveCategoryResult.DuplicateName
        }
        val id = categoryDao.insert(
            parent.childNamed(trimmed, sortOrder = categoryDao.nextSubcategorySortOrder(parentId)),
        )
        return SaveCategoryResult.Saved(id)
    }

    /**
     * 把 [parentId] 的子分类整体替换成 [drafts]（按列表顺序排序）：
     * 列表里没有的删除（用到它的记录不再标注子分类），改了名的更新，新的插入。
     * 空名称和重名的条目会被忽略。
     */
    suspend fun saveSubcategories(parentId: Long, drafts: List<SubcategoryDraft>) {
        val parent = categoryDao.getById(parentId) ?: return
        val existing = categoryDao.getSubcategories(parentId).associateBy { it.id }
        val wanted = drafts
            .map { it.copy(name = it.name.trim()) }
            .filter { it.name.isNotEmpty() }
            .distinctBy { it.name.lowercase() }
        val keptIds = wanted.mapNotNull { draft -> draft.id.takeIf { it in existing } }.toSet()
        val updated = mutableListOf<CategoryEntity>()
        val added = mutableListOf<CategoryEntity>()
        wanted.forEachIndexed { index, draft ->
            val current = existing[draft.id]
            if (current != null) {
                val next = current.copy(
                    name = draft.name,
                    sortOrder = index,
                    type = parent.type,
                    iconKey = parent.iconKey,
                    colorKey = parent.colorKey,
                )
                if (next != current) updated += next
            } else {
                added += parent.childNamed(draft.name, sortOrder = index)
            }
        }
        categoryDao.applySubcategoryChanges(
            removedIds = existing.keys.filterNot { it in keptIds },
            updated = updated,
            added = added,
        )
    }

    suspend fun setArchived(id: Long, archived: Boolean) {
        val category = categoryDao.getById(id) ?: return
        categoryDao.update(category.copy(isArchived = archived))
    }

    /** 删除没有记录的顶层分类，连同它的子分类。 */
    suspend fun deleteIfUnused(id: Long): DeleteResult {
        val count = transactionDao.countForCategory(id)
        if (count > 0) return DeleteResult.InUse(count)
        categoryDao.deleteWithSubcategories(id)
        return DeleteResult.Deleted
    }

    suspend fun recordCount(id: Long): Int = transactionDao.countForCategory(id)

    private fun CategoryEntity.childNamed(name: String, sortOrder: Int) = CategoryEntity(
        name = name,
        type = type,
        iconKey = iconKey,
        colorKey = colorKey,
        sortOrder = sortOrder,
        parentId = id,
    )
}
