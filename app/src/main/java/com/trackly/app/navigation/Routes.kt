package com.trackly.app.navigation

import kotlinx.serialization.Serializable

// 底部五个标签页
@Serializable
data object HomeRoute

@Serializable
data object CalendarRoute

@Serializable
data object StatsRoute

@Serializable
data object AccountsRoute

@Serializable
data object SettingsRoute

/**
 * 记一笔 / 编辑。
 * @param transactionId 0 表示新建
 * @param type 预设类型（TransactionType 名称），例如从资产页发起转账
 * @param accountId 预设账户，0 表示用上次使用的账户
 * @param captureId 自动记账识别到的一笔：按它预填
 * @param imageUri 分享进来的截图：先识别再预填
 * @param occurredAt 新建时预设的时间，0 表示现在
 * @param wallet 新建时选这个付款 App 对应的账户（PaymentApp 名称）
 * @param date 新建时预设的日期（yyyy-MM-dd），时刻用保存时的
 * @param sharedKey 从哪个共享元素展开（日历里的条目）；不填时按记录或 + 按钮推断
 */
@Serializable
data class EditorRoute(
    val transactionId: Long = 0L,
    val type: String? = null,
    val accountId: Long = 0L,
    val captureId: Long = 0L,
    val imageUri: String? = null,
    val occurredAt: Long = 0L,
    val wallet: String? = null,
    val date: String? = null,
    val sharedKey: String? = null,
)

/** 我的 → 自动记账。 */
@Serializable
data object AutoRecordRoute

@Serializable
data object CategoriesRoute

/** @param type CategoryType 名称，新建时使用 */
@Serializable
data class CategoryEditorRoute(
    val categoryId: Long = 0L,
    val type: String = "EXPENSE",
)

@Serializable
data class AccountEditorRoute(val accountId: Long = 0L)

@Serializable
data class AccountDetailRoute(val accountId: Long)

/** 统计页钻取：某分类在一段时间内的明细。[title] 形如“餐饮 · 2026年12月”。 */
@Serializable
data class CategoryRecordsRoute(
    val categoryId: Long,
    val start: Long,
    val end: Long,
    val title: String,
)

@Serializable
data object BudgetRoute
