package com.trackly.app.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Savings
import com.trackly.app.R
import com.trackly.app.core.designsystem.motion.LocalNavAnimatedVisibilityScope
import com.trackly.app.core.designsystem.theme.TracklyMotion
import com.trackly.app.core.model.TransactionType
import com.trackly.app.feature.accounts.AccountDetailScreen
import com.trackly.app.feature.accounts.AccountEditorScreen
import com.trackly.app.feature.accounts.AccountsScreen
import com.trackly.app.feature.budget.BudgetScreen
import com.trackly.app.feature.calendar.CalendarScreen
import com.trackly.app.feature.calendar.calendarRecordSharedKey
import com.trackly.app.feature.capture.AutoRecordScreen
import com.trackly.app.feature.categories.CategoriesScreen
import com.trackly.app.feature.categories.CategoryEditorScreen
import com.trackly.app.feature.editor.EditorScreen
import com.trackly.app.feature.home.HomeScreen
import com.trackly.app.feature.settings.SettingsDivider
import com.trackly.app.feature.settings.SettingsItem
import com.trackly.app.feature.settings.SettingsScreen
import com.trackly.app.feature.stats.CategoryRecordsScreen
import com.trackly.app.feature.stats.StatsScreen
import java.time.LocalDate

private typealias EnterSpec = AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition?
private typealias ExitSpec = AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition?

@Composable
fun TracklyNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier,
        enterTransition = { enterFor() },
        exitTransition = { exitFor() },
        popEnterTransition = { popEnterFor() },
        popExitTransition = { popExitFor() },
        // 侧滑返回手势进行中用的动画；不设置的话 Navigation 默认把当前页缩小到 70% 再消失
        predictivePopEnterTransition = { predictivePopEnterFor() },
        predictivePopExitTransition = { predictivePopExitFor() },
    ) {
        screen<HomeRoute> {
            HomeScreen(
                onAddRecord = resumedOnly { navController.navigate(EditorRoute()) },
                onOpenRecord = resumedOnly1 { id: Long -> navController.navigate(EditorRoute(transactionId = id)) },
                onOpenBudget = resumedOnly { navController.navigate(BudgetRoute) },
                onOpenCapture = resumedOnly1 { id: Long -> navController.navigate(EditorRoute(captureId = id)) },
            )
        }
        screen<CalendarRoute> {
            CalendarScreen(
                onAddRecord = resumedOnly1 { date: LocalDate -> navController.navigate(EditorRoute(date = date.toString())) },
                onOpenRecord = resumedOnly1 { id: Long ->
                    navController.navigate(EditorRoute(transactionId = id, sharedKey = calendarRecordSharedKey(id)))
                },
            )
        }
        screen<StatsRoute> {
            val open = resumedOnly1 { route: CategoryRecordsRoute -> navController.navigate(route) }
            StatsScreen(
                onOpenCategory = { categoryId, start, end, title ->
                    open(CategoryRecordsRoute(categoryId, start, end, title))
                },
            )
        }
        screen<AccountsRoute> {
            AccountsScreen(
                onAddAccount = resumedOnly { navController.navigate(AccountEditorRoute()) },
                onOpenAccount = resumedOnly1 { id: Long -> navController.navigate(AccountDetailRoute(id)) },
                onTransfer = resumedOnly { navController.navigate(EditorRoute(type = TransactionType.TRANSFER.name)) },
            )
        }
        screen<SettingsRoute> {
            SettingsScreen(
                onOpenCategories = resumedOnly { navController.navigate(CategoriesRoute) },
                bookkeepingItems = {
                    SettingsDivider()
                    SettingsItem(
                        icon = Icons.Rounded.Savings,
                        title = stringResource(R.string.settings_budget),
                        onClick = resumedOnly { navController.navigate(BudgetRoute) },
                    )
                    SettingsDivider()
                    SettingsItem(
                        icon = Icons.Rounded.AutoAwesome,
                        title = stringResource(R.string.auto_record_title),
                        onClick = resumedOnly { navController.navigate(AutoRecordRoute) },
                    )
                },
            )
        }
        screen<AccountDetailRoute> {
            AccountDetailScreen(
                onBack = resumedOnly { navController.popBackStack() },
                onEdit = resumedOnly1 { id: Long -> navController.navigate(AccountEditorRoute(id)) },
                onAddRecord = resumedOnly1 { id: Long -> navController.navigate(EditorRoute(accountId = id)) },
                onTransfer = resumedOnly1 { id: Long ->
                    navController.navigate(EditorRoute(type = TransactionType.TRANSFER.name, accountId = id))
                },
                onOpenRecord = resumedOnly1 { id: Long -> navController.navigate(EditorRoute(transactionId = id)) },
            )
        }
        screen<AccountEditorRoute> {
            AccountEditorScreen(onClose = resumedOnly { navController.popBackStack() })
        }
        screen<CategoryRecordsRoute> {
            CategoryRecordsScreen(
                onBack = resumedOnly { navController.popBackStack() },
                onOpenRecord = resumedOnly1 { id: Long -> navController.navigate(EditorRoute(transactionId = id)) },
            )
        }
        screen<BudgetRoute> {
            BudgetScreen(onBack = resumedOnly { navController.popBackStack() })
        }
        screen<AutoRecordRoute> {
            AutoRecordScreen(
                onBack = resumedOnly { navController.popBackStack() },
                onRecognizeImage = { uri -> navController.navigate(EditorRoute(imageUri = uri.toString())) },
            )
        }

        // 记账页由共享元素负责“展开”，导航层只做淡入淡出，避免两种运动叠加
        screen<EditorRoute>(
            enterTransition = { fadeIn(tween(240)) },
            exitTransition = { fadeOut(tween(180)) },
            popEnterTransition = { fadeIn(tween(240)) },
            popExitTransition = { fadeOut(tween(200)) },
        ) {
            EditorScreen(
                onClose = resumedOnly { navController.popBackStack() },
                onManageCategories = resumedOnly { navController.navigate(CategoriesRoute) },
            )
        }
        screen<CategoriesRoute> {
            CategoriesScreen(
                onBack = resumedOnly { navController.popBackStack() },
                onAdd = resumedOnly1 { type -> navController.navigate(CategoryEditorRoute(type = type.name)) },
                onEdit = resumedOnly1 { id: Long -> navController.navigate(CategoryEditorRoute(categoryId = id)) },
            )
        }
        screen<CategoryEditorRoute> {
            CategoryEditorScreen(onClose = resumedOnly { navController.popBackStack() })
        }
    }
}

/** 注册一个目的地，并把它的动画作用域提供给共享元素过渡使用。 */
inline fun <reified T : Any> NavGraphBuilder.screen(
    noinline enterTransition: EnterSpec? = null,
    noinline exitTransition: ExitSpec? = null,
    noinline popEnterTransition: EnterSpec? = enterTransition,
    noinline popExitTransition: ExitSpec? = exitTransition,
    noinline content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable<T>(
        enterTransition = enterTransition,
        exitTransition = exitTransition,
        popEnterTransition = popEnterTransition,
        popExitTransition = popExitTransition,
    ) { entry ->
        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
            content(entry)
        }
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(): Boolean =
    initialState.destination.topLevelDestination() != null &&
        targetState.destination.topLevelDestination() != null

// 标签页之间：淡入淡出 + 极轻微的缩放（fade through）
// 进入详情页：沿水平轴轻推（shared axis）
private fun AnimatedContentTransitionScope<NavBackStackEntry>.enterFor(): EnterTransition =
    if (isTabSwitch()) {
        fadeIn(tween(durationMillis = 220, delayMillis = 70)) +
            scaleIn(initialScale = 0.98f, animationSpec = tween(durationMillis = 220, delayMillis = 70))
    } else {
        slideInHorizontally(TracklyMotion.offset) { it / 5 } + fadeIn(tween(220))
    }

private fun AnimatedContentTransitionScope<NavBackStackEntry>.exitFor(): ExitTransition =
    if (isTabSwitch()) {
        fadeOut(tween(90))
    } else {
        slideOutHorizontally(TracklyMotion.offset) { -it / 10 } + fadeOut(tween(160))
    }

private fun AnimatedContentTransitionScope<NavBackStackEntry>.popEnterFor(): EnterTransition =
    if (isTabSwitch()) {
        fadeIn(tween(220, delayMillis = 70))
    } else {
        slideInHorizontally(TracklyMotion.offset) { -it / 10 } + fadeIn(tween(220))
    }

private fun AnimatedContentTransitionScope<NavBackStackEntry>.popExitFor(): ExitTransition =
    if (isTabSwitch()) {
        fadeOut(tween(90))
    } else {
        slideOutHorizontally(TracklyMotion.offset) { it / 5 } + fadeOut(tween(160))
    }

// 侧滑返回：动画进度由手指位置决定，所以用线性曲线，让页面严格跟手。
// 当前页随手指向右滑出，上一页从左侧轻轻滑入；松手后播完剩下的部分，取消则滑回原位。
private fun <T> gestureTween() = tween<T>(durationMillis = 320, easing = LinearEasing)

private fun AnimatedContentTransitionScope<NavBackStackEntry>.predictivePopEnterFor(): EnterTransition = when {
    // 记账页收回到 + 按钮或明细条目时由共享元素负责动画，下面的页面保持不动
    initialState.destination.hasRoute(EditorRoute::class) -> EnterTransition.None
    // 从分类管理回到记账页：与记账页自己的返回动效一致
    targetState.destination.hasRoute(EditorRoute::class) -> fadeIn(tween(240))
    isTabSwitch() -> fadeIn(gestureTween())
    else -> slideInHorizontally(gestureTween()) { -it / 4 }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.predictivePopExitFor(): ExitTransition = when {
    initialState.destination.hasRoute(EditorRoute::class) -> fadeOut(tween(200))
    isTabSwitch() -> fadeOut(gestureTween())
    else -> slideOutHorizontally(gestureTween()) { it }
}
