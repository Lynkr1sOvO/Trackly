package com.trackly.app.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import com.trackly.app.R
import kotlin.reflect.KClass

enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME(
        HomeRoute,
        HomeRoute::class,
        R.string.tab_home,
        Icons.AutoMirrored.Rounded.ReceiptLong,
        Icons.AutoMirrored.Outlined.ReceiptLong,
    ),
    CALENDAR(
        CalendarRoute,
        CalendarRoute::class,
        R.string.tab_calendar,
        Icons.Rounded.CalendarMonth,
        Icons.Outlined.CalendarMonth,
    ),
    STATS(StatsRoute, StatsRoute::class, R.string.tab_stats, Icons.Rounded.PieChart, Icons.Outlined.PieChart),
    ACCOUNTS(
        AccountsRoute,
        AccountsRoute::class,
        R.string.tab_accounts,
        Icons.Rounded.AccountBalanceWallet,
        Icons.Outlined.AccountBalanceWallet,
    ),
    ME(SettingsRoute, SettingsRoute::class, R.string.tab_me, Icons.Rounded.Person, Icons.Outlined.Person),
}

fun NavDestination?.topLevelDestination(): TopLevelDestination? =
    this?.let { destination -> TopLevelDestination.entries.firstOrNull { destination.hasRoute(it.routeClass) } }

/** 最近一次跳转是不是在两个页签之间。跳转的同时就更新，新旧两页在同一帧里读到的是一样的值。 */
@Composable
fun rememberTabSwitch(navController: NavHostController): State<Boolean> {
    val tabSwitch = remember(navController) { mutableStateOf(false) }
    DisposableEffect(navController) {
        var fromTab = false
        val listener = NavController.OnDestinationChangedListener { _, destination, _ ->
            val toTab = destination.topLevelDestination() != null
            tabSwitch.value = fromTab && toTab
            fromTab = toTab
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose { navController.removeOnDestinationChangedListener(listener) }
    }
    return tabSwitch
}

fun NavHostController.navigateToTab(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
