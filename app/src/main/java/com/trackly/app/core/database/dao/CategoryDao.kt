package com.trackly.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.trackly.app.core.database.entity.CategoryEntity
import com.trackly.app.core.model.CategoryType
import kotlinx.coroutines.flow.Flow

/**
 * 分类与子分类同在 categories 表：parentId 为空的是顶层分类，否则是它的子分类。
 * 除了明确写着“子分类”的方法，查询都只看顶层分类。
 */
@Dao
abstract class CategoryDao {
    @Insert
    abstract suspend fun insert(category: CategoryEntity): Long

    @Insert
    abstract suspend fun insertAll(categories: List<CategoryEntity>)

    @Update
    abstract suspend fun update(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    @Query("DELETE FROM categories WHERE parentId IS NOT NULL")
    protected abstract suspend fun deleteAllSubcategories()

    @Query("DELETE FROM categories WHERE parentId IS NULL")
    protected abstract suspend fun deleteAllTopLevel()

    /** 父分类的外键是 RESTRICT，而且立即检查：必须先删子分类，再删顶层分类。 */
    @Transaction
    open suspend fun deleteAll() {
        deleteAllSubcategories()
        deleteAllTopLevel()
    }

    @Query("SELECT * FROM categories WHERE id = :id")
    abstract suspend fun getById(id: Long): CategoryEntity?

    /** 全部分类（含子分类），父分类排在前面。用于备份。 */
    @Query("SELECT * FROM categories ORDER BY parentId IS NOT NULL, type, sortOrder, id")
    abstract suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE parentId IS NULL ORDER BY type, isArchived, sortOrder, id")
    abstract fun observeTopLevel(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE type = :type AND isArchived = 0 AND parentId IS NULL ORDER BY sortOrder, id")
    abstract fun observeActive(type: CategoryType): Flow<List<CategoryEntity>>

    /** 按图标找某类型下第一个未归档的顶层分类（自动记账按预置分类推荐时用）。 */
    @Query(
        "SELECT * FROM categories WHERE type = :type AND iconKey = :iconKey AND parentId IS NULL AND isArchived = 0 " +
            "ORDER BY sortOrder, id LIMIT 1",
    )
    abstract suspend fun findActiveByIcon(type: CategoryType, iconKey: String): CategoryEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM categories WHERE type = :type AND parentId IS NULL")
    abstract suspend fun nextSortOrder(type: CategoryType): Int

    @Query("SELECT COUNT(*) FROM categories WHERE type = :type AND parentId IS NULL AND name = :name AND id != :excludeId")
    abstract suspend fun countByName(type: CategoryType, name: String, excludeId: Long): Int

    // ---- 子分类 ----

    /** 全部子分类，按父分类和排序分组。 */
    @Query("SELECT * FROM categories WHERE parentId IS NOT NULL ORDER BY parentId, sortOrder, id")
    abstract fun observeSubcategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE parentId = :parentId ORDER BY sortOrder, id")
    abstract suspend fun getSubcategories(parentId: Long): List<CategoryEntity>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM categories WHERE parentId = :parentId")
    abstract suspend fun nextSubcategorySortOrder(parentId: Long): Int

    @Query("SELECT COUNT(*) FROM categories WHERE parentId = :parentId AND name = :name AND id != :excludeId")
    abstract suspend fun countSubcategoryByName(parentId: Long, name: String, excludeId: Long): Int

    /** 父分类改了图标或颜色时同步给子分类，保持数据一致（子分类本身不单独显示图标）。 */
    @Query("UPDATE categories SET iconKey = :iconKey, colorKey = :colorKey WHERE parentId = :parentId")
    abstract suspend fun syncSubcategoryStyle(parentId: Long, iconKey: String, colorKey: String)

    @Query("DELETE FROM categories WHERE parentId = :parentId")
    protected abstract suspend fun deleteSubcategoriesOf(parentId: Long)

    @Query("UPDATE transactions SET subcategoryId = NULL WHERE subcategoryId IN (:ids)")
    protected abstract suspend fun detachRecordsFrom(ids: List<Long>)

    @Query("DELETE FROM categories WHERE id IN (:ids)")
    protected abstract suspend fun deleteByIds(ids: List<Long>)

    /** 删除一个（已经没有记录引用的）顶层分类及其子分类。 */
    @Transaction
    open suspend fun deleteWithSubcategories(id: Long) {
        deleteSubcategoriesOf(id)
        deleteById(id)
    }

    /**
     * 一次性写入某个分类的子分类编辑结果：删掉的子分类先解除记录上的标注再删除，
     * 其余的按列表顺序更新或新增。
     */
    @Transaction
    open suspend fun applySubcategoryChanges(
        removedIds: List<Long>,
        updated: List<CategoryEntity>,
        added: List<CategoryEntity>,
    ) {
        if (removedIds.isNotEmpty()) {
            detachRecordsFrom(removedIds)
            deleteByIds(removedIds)
        }
        updated.forEach { update(it) }
        if (added.isNotEmpty()) insertAll(added)
    }
}
