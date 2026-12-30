package com.trackly.app.feature.lock

import android.os.SystemClock
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.trackly.app.core.model.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 应用锁状态机。
 * - 冷启动：开启了应用锁就先锁住；
 * - 进程退到后台（所有页面不可见）后再回来，离开时间超过设定的锁定时机就锁住；
 * - 正在验证身份（系统的指纹/锁屏密码界面可能让本应用短暂进入后台）以及
 *   本应用主动打开的文件选择器，不会触发重新上锁。
 *
 * [locked] 为 null 表示设置还没读出来（启动画面期间）。
 */
class AppLockManager(
    settings: Flow<AppSettings>,
    scope: CoroutineScope,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) : DefaultLifecycleObserver {

    private val _locked = MutableStateFlow<Boolean?>(null)
    val locked: StateFlow<Boolean?> = _locked.asStateFlow()

    private var current: AppSettings? = null
    private var backgroundedAt: Long? = null
    private var authenticating = false
    private var suppressNext = false

    init {
        scope.launch {
            settings.collect { latest ->
                val first = current == null
                current = latest
                when {
                    first -> _locked.value = latest.appLockEnabled
                    !latest.appLockEnabled -> _locked.value = false
                }
            }
        }
    }

    override fun onStop(owner: LifecycleOwner) = onBackground()

    override fun onStart(owner: LifecycleOwner) = onForeground()

    fun onBackground() {
        if (authenticating) return
        backgroundedAt = clock()
    }

    fun onForeground() {
        val since = backgroundedAt ?: return
        backgroundedAt = null
        if (suppressNext) {
            suppressNext = false
            return
        }
        val settings = current ?: return
        if (settings.appLockEnabled && clock() - since >= settings.lockTimeout.millis) {
            _locked.value = true
        }
    }

    /** 即将打开本应用自己发起的外部页面（如系统文件选择器），回来时不要上锁。 */
    fun suppressNextLock() {
        suppressNext = true
    }

    fun beginAuthentication() {
        authenticating = true
    }

    fun endAuthentication() {
        authenticating = false
        backgroundedAt = null
    }

    fun unlock() {
        _locked.value = false
    }
}
