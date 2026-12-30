package com.trackly.app.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.trackly.app.core.capture.PaymentApp
import com.trackly.app.core.data.AppMessenger
import com.trackly.app.core.designsystem.motion.LocalSharedTransitionScope
import com.trackly.app.core.designsystem.motion.LocalTabSwitch
import com.trackly.app.core.designsystem.theme.TracklyMotion
import org.koin.compose.koinInject

/** 全局 Snackbar（显示在底栏上方）。 */
val LocalSnackbarHostState = staticCompositionLocalOf<SnackbarHostState> {
    error("SnackbarHostState not provided")
}

/** 全局 Snackbar 当前占用的高度（像素，没有提示时为 0），首页的 + 按钮据此上移让位。 */
val LocalSnackbarHeight = staticCompositionLocalOf<IntState> { mutableIntStateOf(0) }

@Composable
fun TracklyAppRoot(
    pendingAction: ExternalAction? = null,
    onActionHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    LaunchedEffect(pendingAction) {
        val route = when (pendingAction) {
            ExternalAction.AddRecord -> EditorRoute()
            is ExternalAction.OpenCapture -> EditorRoute(captureId = pendingAction.captureId)
            is ExternalAction.RecognizeImage -> EditorRoute(imageUri = pendingAction.uri.toString())
            is ExternalAction.RecordTransfer ->
                EditorRoute(occurredAt = pendingAction.occurredAt, wallet = PaymentApp.WECHAT.name)
            null -> return@LaunchedEffect
        }
        navController.navigate(route) { launchSingleTop = true }
        onActionHandled()
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentTab = backStackEntry?.destination.topLevelDestination()
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarHeight = remember { mutableIntStateOf(0) }

    // 页面关闭后才产生的提示（例如保存后触发的预算提醒）统一在这里显示
    val messenger = koinInject<AppMessenger>()
    val resources = LocalResources.current
    LaunchedEffect(messenger) {
        messenger.messages.collect { message ->
            snackbarHostState.showSnackbar(resources.getString(message.text, *message.args.toTypedArray()))
        }
    }

    // 用 Surface 而不是带背景的 Box：Surface 会提供与背景匹配的内容色（LocalContentColor），
    // 否则未指定颜色的文字和图标在深色模式下会退回默认的黑色
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        SharedTransitionLayout(Modifier.fillMaxSize()) {
            CompositionLocalProvider(
                LocalSharedTransitionScope provides this,
                LocalTabSwitch provides rememberTabSwitch(navController),
                LocalSnackbarHostState provides snackbarHostState,
                LocalSnackbarHeight provides snackbarHeight,
            ) {
                Box(Modifier.fillMaxSize()) {
                    TracklyNavHost(navController = navController, modifier = Modifier.fillMaxSize())

                    // 内容滚到状态栏下方时，用与背景同色的底托住状态栏图标
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .windowInsetsTopHeight(WindowInsets.statusBars)
                            .background(MaterialTheme.colorScheme.background),
                    )

                    AnimatedVisibility(
                        visible = currentTab != null,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        enter = slideInVertically(TracklyMotion.offset) { it } + fadeIn(),
                        exit = slideOutVertically(TracklyMotion.offset) { it } + fadeOut(),
                    ) {
                        TracklyBottomBar(
                            current = currentTab,
                            onSelect = { navController.navigateToTab(it) },
                        )
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = if (currentTab != null) BottomBarHeight + 8.dp else 16.dp)
                            .onSizeChanged { snackbarHeight.intValue = it.height },
                    )
                }
            }
        }
    }
}
