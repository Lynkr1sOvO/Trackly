package com.trackly.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.trackly.app.core.designsystem.theme.TracklyTheme
import com.trackly.app.core.model.ThemeMode
import com.trackly.app.feature.lock.AppLockManager
import com.trackly.app.feature.lock.BiometricAuthenticator
import com.trackly.app.feature.lock.LocalAuthenticator
import com.trackly.app.feature.lock.LockScreen
import com.trackly.app.navigation.ExternalAction
import com.trackly.app.navigation.TracklyAppRoot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

/** 单 Activity。继承 FragmentActivity 是为了使用 BiometricPrompt（应用锁）。 */
class MainActivity : FragmentActivity() {

    private val viewModel: MainViewModel by viewModel()
    private val lockManager: AppLockManager by inject()

    /** 桌面快捷方式、通知、分享等外部入口带来的动作，交给导航层处理后清空。 */
    private val pendingAction = MutableStateFlow<ExternalAction?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingAction.value = ExternalAction.from(intent)
    }

    /** 这一版装上的时间。每次更新都会变，版本号没变也一样。 */
    private var installedAt = 0L

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(KEY_INSTALLED_AT, installedAt)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        installedAt = packageManager.getPackageInfo(packageName, 0).lastUpdateTime
        // 更新以后，系统会带回旧版保存的页面状态。新版的页面可能已经变了，硬恢复会崩溃，
        // 还会连带停掉自动记账服务，所以只恢复这一版自己保存的，否则从首页开始
        super.onCreate(savedInstanceState?.takeIf { it.getLong(KEY_INSTALLED_AT) == installedAt })
        if (savedInstanceState == null) pendingAction.value = ExternalAction.from(intent)
        // BiometricPrompt 必须在 onCreate 中创建
        val authenticator = BiometricAuthenticator(this, lockManager)

        var uiState: MainUiState by mutableStateOf(MainUiState.Loading)
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { uiState = it }
            }
        }
        // 设置读取完成前保持启动画面，避免主题闪烁
        splashScreen.setKeepOnScreenCondition { uiState is MainUiState.Loading }

        enableEdgeToEdge()
        setContent {
            val state = uiState
            if (state is MainUiState.Ready) {
                val settings = state.settings
                val darkTheme = when (settings.themeMode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
                // 状态栏/导航栏图标颜色跟随应用内主题，而不只是系统主题
                DisposableEffect(darkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.auto(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        ) { darkTheme },
                        navigationBarStyle = SystemBarStyle.auto(LightScrim, DarkScrim) { darkTheme },
                    )
                    onDispose {}
                }
                LaunchedEffect(settings.hideInRecents) { applyRecentsPrivacy(settings.hideInRecents) }

                TracklyTheme(
                    darkTheme = darkTheme,
                    dynamicColor = settings.dynamicColor,
                    colorConvention = settings.colorConvention,
                ) {
                    CompositionLocalProvider(LocalAuthenticator provides authenticator) {
                        Box(Modifier.fillMaxSize()) {
                            // 锁定时账本内容不参与无障碍朗读
                            Box(if (state.locked) Modifier.clearAndSetSemantics {} else Modifier) {
                                val action by pendingAction.collectAsState()
                                TracklyAppRoot(
                                    pendingAction = action,
                                    onActionHandled = { pendingAction.value = null },
                                )
                            }
                            // 上锁瞬间立即遮住（不做淡入，避免露出内容）；解锁时淡出并轻微放大
                            AnimatedVisibility(
                                visible = state.locked,
                                enter = EnterTransition.None,
                                exit = fadeOut(tween(260)) + scaleOut(tween(260), targetScale = 1.04f),
                            ) {
                                LockScreen(
                                    onUnlock = {
                                        authenticator.authenticate(
                                            getString(R.string.lock_prompt_title),
                                            getString(R.string.lock_prompt_subtitle),
                                        ) { lockManager.unlock() }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    /** 最近任务里隐藏内容：Android 13+ 只隐藏缩略图；更早的系统只能用 FLAG_SECURE（同时禁止截屏）。 */
    private fun applyRecentsPrivacy(hide: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(!hide)
        } else if (hide) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

private const val KEY_INSTALLED_AT = "installedAt"
private val LightScrim = android.graphics.Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
private val DarkScrim = android.graphics.Color.argb(0x80, 0x1B, 0x1B, 0x1B)
