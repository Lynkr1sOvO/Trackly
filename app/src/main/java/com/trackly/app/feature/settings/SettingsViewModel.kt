package com.trackly.app.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackly.app.R
import com.trackly.app.core.data.AppMessenger
import com.trackly.app.core.data.SettingsRepository
import com.trackly.app.core.data.UiMessage
import com.trackly.app.core.model.AppSettings
import com.trackly.app.core.model.ColorConvention
import com.trackly.app.core.model.LockTimeout
import com.trackly.app.core.model.ThemeMode
import com.trackly.app.feature.backup.BackupFile
import com.trackly.app.feature.backup.BackupManager
import com.trackly.app.feature.backup.CsvExporter
import com.trackly.app.feature.backup.InvalidBackupException
import com.trackly.app.feature.lock.AppLockManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val backupManager: BackupManager,
    private val csvExporter: CsvExporter,
    private val lockManager: AppLockManager,
    private val messenger: AppMessenger,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    /** 已读取、等待用户确认的备份。 */
    private val _pendingRestore = MutableStateFlow<BackupFile?>(null)
    val pendingRestore: StateFlow<BackupFile?> = _pendingRestore.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDynamicColor(enabled) }
    }

    fun setColorConvention(convention: ColorConvention) {
        viewModelScope.launch { settingsRepository.setColorConvention(convention) }
    }

    fun setAppLock(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAppLockEnabled(enabled) }
    }

    fun setLockTimeout(timeout: LockTimeout) {
        viewModelScope.launch { settingsRepository.setLockTimeout(timeout) }
    }

    fun setFirstDayOfWeek(day: DayOfWeek) {
        viewModelScope.launch { settingsRepository.setFirstDayOfWeek(day) }
    }

    fun setHideInRecents(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setHideInRecents(enabled) }
    }

    fun reportLockUnavailable() = messenger.post(UiMessage(R.string.settings_lock_unavailable))

    /** 打开系统文件选择器前调用：从选择器回来时不触发应用锁。 */
    fun beforeExternalPicker() = lockManager.suppressNextLock()

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                backupManager.exportTo(uri)
                messenger.post(UiMessage(R.string.backup_done))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                messenger.post(UiMessage(R.string.backup_failed, listOf(e.message ?: e.javaClass.simpleName)))
            }
        }
    }

    fun exportCsv(uri: Uri) {
        viewModelScope.launch {
            try {
                csvExporter.exportTo(uri)
                messenger.post(UiMessage(R.string.csv_done))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                messenger.post(UiMessage(R.string.backup_failed, listOf(e.message ?: e.javaClass.simpleName)))
            }
        }
    }

    fun readBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                _pendingRestore.value = backupManager.readFrom(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidBackupException) {
                messenger.post(UiMessage(R.string.restore_invalid))
            } catch (e: Exception) {
                messenger.post(UiMessage(R.string.restore_failed, listOf(e.message ?: e.javaClass.simpleName)))
            }
        }
    }

    fun confirmRestore() {
        val backup = _pendingRestore.value ?: return
        _pendingRestore.value = null
        viewModelScope.launch {
            try {
                backupManager.restore(backup)
                messenger.post(UiMessage(R.string.restore_done))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                messenger.post(UiMessage(R.string.restore_failed, listOf(e.message ?: e.javaClass.simpleName)))
            }
        }
    }

    fun cancelRestore() {
        _pendingRestore.value = null
    }
}
