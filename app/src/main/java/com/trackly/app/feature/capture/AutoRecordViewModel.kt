package com.trackly.app.feature.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackly.app.core.data.CaptureRepository
import com.trackly.app.core.data.SettingsRepository
import com.trackly.app.feature.lock.AppLockManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AutoRecordViewModel(
    private val captures: CaptureRepository,
    private val diagnostics: CaptureDiagnostics,
    private val lockManager: AppLockManager,
    private val settings: SettingsRepository,
) : ViewModel() {

    /** 记住了多少个商户的分类。 */
    val learnedMerchants: StateFlow<Int> = captures.observeLearnedMerchantCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** 微信转完账后是否截结果页来识别。 */
    val readTransferResult: StateFlow<Boolean> = settings.settings.map { it.readTransferResult }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setReadTransferResult(enabled: Boolean) {
        viewModelScope.launch { settings.setReadTransferResult(enabled) }
    }

    val diagnosticsEnabled: StateFlow<Boolean> = diagnostics.enabled
    val diagnosticsEntries: StateFlow<List<CaptureDiagnostics.Entry>> = diagnostics.entries
    val diagnosticsEvents: StateFlow<List<CaptureDiagnostics.PageEvent>> = diagnostics.events

    fun setDiagnostics(enabled: Boolean) = diagnostics.setEnabled(enabled)

    fun clearLearned() {
        viewModelScope.launch { captures.clearLearnedRules() }
    }

    /** 去系统设置或照片选择器之前调用：回来时不触发应用锁。 */
    fun beforeLeavingApp() = lockManager.suppressNextLock()
}
