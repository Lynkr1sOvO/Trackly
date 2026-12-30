package com.trackly.app.core.database

import android.content.ContentValues
import android.content.Context
import android.content.res.Resources
import android.database.sqlite.SQLiteDatabase
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.trackly.app.R
import com.trackly.app.core.model.AccountType
import com.trackly.app.core.model.CategoryType

/** 数据库首次创建时写入预置分类、子分类和账户（按当时的系统语言命名）。只会执行一次。 */
class SeedCallback(private val context: Context) : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        DefaultData.insertInto(db, context.resources, System.currentTimeMillis())
    }
}

internal object DefaultData {
    /** @param subcategories 默认子分类名称（string-array），0 表示没有 */
    data class SeedCategory(
        @StringRes val name: Int,
        val iconKey: String,
        val colorKey: String,
        @ArrayRes val subcategories: Int = 0,
    )
    data class SeedAccount(@StringRes val name: Int, val type: AccountType, val iconKey: String, val colorKey: String)

    val expenseCategories = listOf(
        SeedCategory(R.string.seed_cat_food, "restaurant", "orange", R.array.seed_sub_food),
        SeedCategory(R.string.seed_cat_transport, "bus", "sky", R.array.seed_sub_transport),
        SeedCategory(R.string.seed_cat_shopping, "shopping_bag", "pink", R.array.seed_sub_shopping),
        SeedCategory(R.string.seed_cat_daily, "basket", "teal", R.array.seed_sub_daily),
        SeedCategory(R.string.seed_cat_housing, "home", "indigo", R.array.seed_sub_housing),
        SeedCategory(R.string.seed_cat_telecom, "phone", "slate", R.array.seed_sub_telecom),
        SeedCategory(R.string.seed_cat_fun, "movie", "violet", R.array.seed_sub_fun),
        SeedCategory(R.string.seed_cat_health, "medical", "green", R.array.seed_sub_health),
        SeedCategory(R.string.seed_cat_learning, "school", "amber", R.array.seed_sub_learning),
        SeedCategory(R.string.seed_cat_gifts, "gift", "coral", R.array.seed_sub_gifts),
        SeedCategory(R.string.seed_cat_travel, "travel", "lime", R.array.seed_sub_travel),
        SeedCategory(R.string.seed_cat_other, "other", "brown"),
    )

    val incomeCategories = listOf(
        SeedCategory(R.string.seed_cat_salary, "salary", "green", R.array.seed_sub_salary),
        SeedCategory(R.string.seed_cat_bonus, "bonus", "amber", R.array.seed_sub_bonus),
        SeedCategory(R.string.seed_cat_investment, "investment", "indigo", R.array.seed_sub_investment),
        SeedCategory(R.string.seed_cat_red_packet, "red_packet", "coral"),
        SeedCategory(R.string.seed_cat_refund, "refund", "sky"),
        SeedCategory(R.string.seed_cat_income_other, "other", "slate", R.array.seed_sub_income_other),
    )

    val accounts = listOf(
        SeedAccount(R.string.seed_acc_cash, AccountType.CASH, "cash", "green"),
        SeedAccount(R.string.seed_acc_wechat, AccountType.WECHAT, "wechat", "green"),
        SeedAccount(R.string.seed_acc_alipay, AccountType.ALIPAY, "alipay", "sky"),
        SeedAccount(R.string.seed_acc_bank, AccountType.DEBIT_CARD, "card", "indigo"),
    )

    fun insertInto(db: SupportSQLiteDatabase, resources: Resources, now: Long) {
        fun insertCategories(list: List<SeedCategory>, type: CategoryType) {
            list.forEachIndexed { index, seed ->
                val id = db.insert(
                    "categories",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("name", resources.getString(seed.name))
                        put("type", type.name)
                        put("iconKey", seed.iconKey)
                        put("colorKey", seed.colorKey)
                        put("sortOrder", index)
                        put("isArchived", 0)
                    },
                )
                insertSubcategories(db, resources, seed, type, parentId = id, colorKey = seed.colorKey)
            }
        }
        insertCategories(expenseCategories, CategoryType.EXPENSE)
        insertCategories(incomeCategories, CategoryType.INCOME)
        accounts.forEachIndexed { index, seed ->
            db.insert(
                "accounts",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("name", resources.getString(seed.name))
                    put("type", seed.type.name)
                    put("initialBalance", 0L)
                    put("currency", "CNY")
                    put("iconKey", seed.iconKey)
                    put("colorKey", seed.colorKey)
                    put("includeInNetWorth", 1)
                    put("isArchived", 0)
                    put("sortOrder", index)
                    put("createdAt", now)
                },
            )
        }
    }

    /** 某个预置分类（按类型和图标认）的默认子分类名称，按当前语言；没有就为空。 */
    fun subcategoryNames(resources: Resources, type: CategoryType, iconKey: String): List<String> {
        val seeds = if (type == CategoryType.EXPENSE) expenseCategories else incomeCategories
        val array = seeds.firstOrNull { it.iconKey == iconKey }?.subcategories ?: 0
        return if (array == 0) emptyList() else resources.getStringArray(array).toList()
    }

    /**
     * 从没有子分类的旧版本升级时，给还在的预置分类补上默认子分类。按类型 + 图标认出预置分类
     * （用户改过名字也能认出来），同类里取最早创建的那个；已经有子分类的跳过。
     */
    fun insertSubcategoriesForExisting(db: SupportSQLiteDatabase, resources: Resources) {
        for ((type, seeds) in listOf(CategoryType.EXPENSE to expenseCategories, CategoryType.INCOME to incomeCategories)) {
            for (seed in seeds) {
                if (seed.subcategories == 0) continue
                val parent = db.query(
                    "SELECT id, colorKey FROM categories WHERE type = ? AND iconKey = ? AND parentId IS NULL ORDER BY id LIMIT 1",
                    arrayOf(type.name, seed.iconKey),
                ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) to cursor.getString(1) else null } ?: continue
                val (parentId, colorKey) = parent
                val existing = db.query("SELECT COUNT(*) FROM categories WHERE parentId = ?", arrayOf(parentId))
                    .use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
                if (existing == 0) insertSubcategories(db, resources, seed, type, parentId, colorKey)
            }
        }
    }

    private fun insertSubcategories(
        db: SupportSQLiteDatabase,
        resources: Resources,
        seed: SeedCategory,
        type: CategoryType,
        parentId: Long,
        colorKey: String,
    ) {
        if (seed.subcategories == 0) return
        resources.getStringArray(seed.subcategories).forEachIndexed { index, name ->
            db.insert(
                "categories",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("name", name)
                    put("type", type.name)
                    put("iconKey", seed.iconKey)
                    put("colorKey", colorKey)
                    put("sortOrder", index)
                    put("isArchived", 0)
                    put("parentId", parentId)
                },
            )
        }
    }
}
