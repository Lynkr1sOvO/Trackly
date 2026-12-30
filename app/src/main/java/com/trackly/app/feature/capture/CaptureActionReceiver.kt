package com.trackly.app.feature.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.trackly.app.core.data.CaptureRepository
import com.trackly.app.navigation.ExternalAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** 通知上的“记下”：不打开 App，按推荐的账户和分类直接入账。 */
class CaptureActionReceiver : BroadcastReceiver(), KoinComponent {
    private val captures: CaptureRepository by inject()
    private val notifier: CaptureNotifier by inject()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RECORD) return
        val captureId = intent.getLongExtra(ExternalAction.EXTRA_CAPTURE_ID, 0L).takeIf { it != 0L } ?: return
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (captures.recordWithSuggestion(captureId) != null) {
                    captures.get(captureId)?.let { notifier.notifyRecorded(captures.describe(it)) }
                } else {
                    // 已经在 App 里处理过了，或者推荐不完整：收起通知，待确认列表里还能找到
                    notifier.cancel(captureId)
                }
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        const val ACTION_RECORD = "com.trackly.app.action.RECORD_CAPTURE"
    }
}
