package com.trackly.app.core.data

import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** 一条要在全局 Snackbar 里显示的消息；文案由界面层按当前语言解析。 */
data class UiMessage(@StringRes val text: Int, val args: List<Any> = emptyList())

/** 页面关闭后仍需提示用户的消息（例如保存后触发的预算提醒）走这里。 */
class AppMessenger {
    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 8)
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    fun post(message: UiMessage) {
        _messages.tryEmit(message)
    }
}
