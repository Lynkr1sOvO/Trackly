package com.trackly.app.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.trackly.app.BuildConfig
import com.trackly.app.MainViewModel
import com.trackly.app.core.data.AccountRepository
import com.trackly.app.core.data.AppMessenger
import com.trackly.app.core.data.BudgetAlerts
import com.trackly.app.core.data.BudgetRepository
import com.trackly.app.core.data.CaptureRepository
import com.trackly.app.core.data.CategoryRepository
import com.trackly.app.core.data.SettingsRepository
import com.trackly.app.core.data.TransactionRepository
import com.trackly.app.core.database.TracklyDatabase
import com.trackly.app.feature.accounts.AccountDetailViewModel
import com.trackly.app.feature.accounts.AccountEditorViewModel
import com.trackly.app.feature.accounts.AccountsViewModel
import com.trackly.app.feature.backup.BackupManager
import com.trackly.app.feature.backup.CsvExporter
import com.trackly.app.feature.budget.BudgetViewModel
import com.trackly.app.feature.calendar.CalendarViewModel
import com.trackly.app.feature.capture.AutoRecordViewModel
import com.trackly.app.feature.capture.BitmapReader
import com.trackly.app.feature.capture.CaptureDiagnostics
import com.trackly.app.feature.capture.CaptureNotifier
import com.trackly.app.feature.capture.MlKitScreenshotReader
import com.trackly.app.feature.capture.ScreenshotReader
import com.trackly.app.feature.categories.CategoriesViewModel
import com.trackly.app.feature.categories.CategoryEditorViewModel
import com.trackly.app.feature.editor.EditorViewModel
import com.trackly.app.feature.editor.SaveObserver
import com.trackly.app.feature.home.HomeViewModel
import com.trackly.app.feature.lock.AppLockManager
import com.trackly.app.feature.settings.SettingsViewModel
import com.trackly.app.feature.stats.CategoryRecordsViewModel
import com.trackly.app.feature.stats.StatsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.binds
import org.koin.dsl.module

val appModule = module {
    single<DataStore<Preferences>> {
        PreferenceDataStoreFactory.create(
            produceFile = { androidContext().preferencesDataStoreFile("settings") },
        )
    }
    singleOf(::SettingsRepository)

    single { TracklyDatabase.build(androidContext()) }
    single { get<TracklyDatabase>().accountDao() }
    single { get<TracklyDatabase>().categoryDao() }
    single { get<TracklyDatabase>().transactionDao() }
    single { get<TracklyDatabase>().budgetDao() }
    single { get<TracklyDatabase>().captureDao() }
    single { get<TracklyDatabase>().ruleDao() }

    single { TransactionRepository(get()) }
    single { AccountRepository(get(), get()) }
    singleOf(::CategoryRepository)
    singleOf(::BudgetRepository)
    singleOf(::AppMessenger)
    single<SaveObserver> { BudgetAlerts(get(), get(), get(), get()) }
    single { CaptureNotifier(androidContext()) }
    single { CaptureDiagnostics() }
    single {
        CaptureRepository(
            get(), get(), get(), get(), get(), get(), androidContext().resources,
            onHandled = { id -> get<CaptureNotifier>().cancel(id) },
        )
    }
    single { MlKitScreenshotReader(androidContext()) } binds arrayOf(ScreenshotReader::class, BitmapReader::class)

    // 应用锁跟随整个进程的生命周期，使用独立的应用级协程作用域
    single {
        AppLockManager(
            settings = get<SettingsRepository>().settings,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        )
    }
    single { BackupManager(androidContext(), get(), BuildConfig.VERSION_NAME) }
    single { CsvExporter(androidContext(), get()) }

    viewModelOf(::MainViewModel)
    viewModelOf(::HomeViewModel)
    viewModelOf(::CalendarViewModel)
    viewModelOf(::EditorViewModel)
    viewModelOf(::CategoriesViewModel)
    viewModelOf(::CategoryEditorViewModel)
    viewModelOf(::SettingsViewModel)
    viewModelOf(::AccountsViewModel)
    viewModelOf(::AccountDetailViewModel)
    viewModelOf(::AccountEditorViewModel)
    viewModelOf(::StatsViewModel)
    viewModelOf(::CategoryRecordsViewModel)
    viewModelOf(::BudgetViewModel)
    viewModelOf(::AutoRecordViewModel)
}
