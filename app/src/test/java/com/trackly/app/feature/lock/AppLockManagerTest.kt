package com.trackly.app.feature.lock

import com.trackly.app.core.model.AppSettings
import com.trackly.app.core.model.LockTimeout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AppLockManagerTest {
    private var now = 0L
    private val settings = MutableStateFlow(AppSettings(appLockEnabled = true, lockTimeout = LockTimeout.ONE_MINUTE))

    private fun kotlinx.coroutines.test.TestScope.manager() =
        AppLockManager(settings, backgroundScope, clock = { now }).also {
            testScheduler.advanceUntilIdle()
        }

    @Test
    fun coldStartIsLockedOnlyWhenEnabled() = runTest(UnconfinedTestDispatcher()) {
        assertEquals(true, manager().locked.value)
        settings.value = AppSettings(appLockEnabled = false)
        assertEquals(false, AppLockManager(settings, backgroundScope) { now }.locked.value)
    }

    @Test
    fun relocksOnlyAfterTimeoutInBackground() = runTest(UnconfinedTestDispatcher()) {
        val lock = manager()
        lock.unlock()

        lock.onBackground()
        now += 30_000
        lock.onForeground()
        assertEquals("离开 30 秒不应上锁", false, lock.locked.value)

        lock.onBackground()
        now += 60_000
        lock.onForeground()
        assertEquals("离开满 1 分钟应上锁", true, lock.locked.value)
    }

    @Test
    fun authenticationAndOwnPickersDoNotRelock() = runTest(UnconfinedTestDispatcher()) {
        settings.value = AppSettings(appLockEnabled = true, lockTimeout = LockTimeout.IMMEDIATE)
        val lock = manager()
        lock.unlock()

        // 系统的锁屏密码界面会让应用短暂进入后台
        lock.beginAuthentication()
        lock.onBackground()
        lock.endAuthentication()
        lock.onForeground()
        assertEquals(false, lock.locked.value)

        // 本应用打开的文件选择器
        lock.suppressNextLock()
        lock.onBackground()
        now += 120_000
        lock.onForeground()
        assertEquals(false, lock.locked.value)

        // 之后的普通离开仍会上锁
        lock.onBackground()
        lock.onForeground()
        assertEquals(true, lock.locked.value)
    }

    @Test
    fun turningLockOffUnlocksImmediately() = runTest(UnconfinedTestDispatcher()) {
        val lock = manager()
        assertEquals(true, lock.locked.value)
        settings.value = AppSettings(appLockEnabled = false)
        assertEquals(false, lock.locked.value)
    }
}
