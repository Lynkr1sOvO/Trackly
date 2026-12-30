package com.trackly.app

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import com.trackly.app.di.appModule
import com.trackly.app.feature.lock.AppLockManager
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class TracklyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val koin = startKoin {
            androidContext(this@TracklyApp)
            modules(appModule)
        }.koin
        // 整个应用退到后台/回到前台时通知应用锁
        ProcessLifecycleOwner.get().lifecycle.addObserver(koin.get<AppLockManager>())
    }
}
