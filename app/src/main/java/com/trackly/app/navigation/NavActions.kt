package com.trackly.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * 只在当前页面处于 RESUMED 时才执行的动作。页面切换动画期间的连点（例如双击返回、
 * 快速连按 + 号）会被丢弃，避免重复入栈或多次出栈。
 */
@Composable
fun resumedOnly(action: () -> Unit): () -> Unit {
    val lifecycleOwner = LocalLifecycleOwner.current
    return remember(lifecycleOwner, action) {
        {
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) action()
        }
    }
}

@Composable
fun <T> resumedOnly1(action: (T) -> Unit): (T) -> Unit {
    val lifecycleOwner = LocalLifecycleOwner.current
    return remember(lifecycleOwner, action) {
        { value: T ->
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) action(value)
        }
    }
}
