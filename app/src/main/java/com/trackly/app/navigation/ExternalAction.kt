package com.trackly.app.navigation

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat

/** 从 App 外面进来的动作：桌面快捷方式、点通知、分享截图。交给导航层处理后清空。 */
sealed interface ExternalAction {
    /** 桌面快捷方式“记一笔”。 */
    data object AddRecord : ExternalAction

    /** 点“识别到一笔付款”的通知：打开预填好的记账页。 */
    data class OpenCapture(val captureId: Long) : ExternalAction

    /** 从截图预览或相册把图片分享给 Trackly：识别后打开记账页。 */
    data class RecognizeImage(val uri: Uri) : ExternalAction

    /** 点“刚在微信转了一笔账”的提醒：打开填好时间和微信账户的记账页，金额自己填。 */
    data class RecordTransfer(val occurredAt: Long) : ExternalAction

    companion object {
        /** 桌面快捷方式的 action（与 res/xml/shortcuts.xml 一致）。 */
        const val ACTION_ADD_RECORD = "com.trackly.app.action.ADD_RECORD"
        const val ACTION_OPEN_CAPTURE = "com.trackly.app.action.OPEN_CAPTURE"
        const val EXTRA_CAPTURE_ID = "com.trackly.app.extra.CAPTURE_ID"
        const val ACTION_RECORD_TRANSFER = "com.trackly.app.action.RECORD_TRANSFER"
        const val EXTRA_OCCURRED_AT = "com.trackly.app.extra.OCCURRED_AT"

        fun from(intent: Intent?): ExternalAction? = when (intent?.action) {
            ACTION_ADD_RECORD -> AddRecord
            ACTION_OPEN_CAPTURE -> intent.getLongExtra(EXTRA_CAPTURE_ID, 0L).takeIf { it != 0L }?.let(::OpenCapture)
            ACTION_RECORD_TRANSFER -> intent.getLongExtra(EXTRA_OCCURRED_AT, 0L).takeIf { it != 0L }?.let(::RecordTransfer)
            Intent.ACTION_SEND -> intent.takeIf { it.type?.startsWith("image/") == true }
                ?.let { IntentCompat.getParcelableExtra(it, Intent.EXTRA_STREAM, Uri::class.java) }
                ?.let(::RecognizeImage)
            else -> null
        }
    }
}
