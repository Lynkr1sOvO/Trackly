package com.trackly.app.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.trackly.app.R
import com.trackly.app.core.designsystem.motion.LocalTabSwitch
import com.trackly.app.core.designsystem.motion.sharedContainer
import com.trackly.app.navigation.LocalSnackbarHeight
import com.trackly.app.navigation.bottomBarInset

/** 共享元素 key：+ 按钮展开成记账页。明细和日历的按钮在同一位置，用同一个 key，切换页签时原地不动。 */
const val NEW_RECORD_SHARED_KEY = "editor-new"

/** 向下滚动列表时收起 + 按钮，向上滚动时再出现。作为 nestedScroll 的连接加在列表外层。 */
@Stable
class AddRecordFabState : NestedScrollConnection {
    var visible: Boolean by mutableStateOf(true)

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // 只看列表真正滚动了多少：内容不满一屏、滚不动时按钮不收起
        if (consumed.y < -4f) visible = false else if (consumed.y > 4f) visible = true
        return Offset.Zero
    }
}

@Composable
fun rememberAddRecordFabState(): AddRecordFabState = remember { AddRecordFabState() }

/**
 * 右下角的 + 按钮。Snackbar 出现时向上让开，不被它挡住。
 * 读取 Snackbar 高度放在这个独立的函数里，提示出现和消失时只重组按钮本身。
 */
@Composable
fun BoxScope.AddRecordFab(visible: Boolean, onClick: () -> Unit) {
    val snackbarHeight = LocalSnackbarHeight.current.intValue
    // Snackbar 卡片外有 12dp 边距，卡片底边与按钮底边齐平；上移“整体高度 - 12dp”后两者相隔 12dp
    val overlap = with(LocalDensity.current) { 12.dp.roundToPx() }
    val lift by animateIntAsState(
        targetValue = if (snackbarHeight > 0) (snackbarHeight - overlap).coerceAtLeast(0) else 0,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "fabLift",
    )
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 20.dp, bottom = bottomBarInset() + 20.dp)
            .offset { IntOffset(0, -lift) },
        enter = scaleIn(spring(dampingRatio = 0.6f, stiffness = 600f)) + fadeIn(),
        exit = scaleOut(spring(stiffness = 900f)) + fadeOut(),
    ) {
        AddRecordButton(onClick = onClick)
    }
}

@Composable
private fun AddRecordButton(onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(20.dp)
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            onClick()
        },
        shape = shape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shadowElevation = 6.dp,
        modifier = Modifier
            .sharedContainer(NEW_RECORD_SHARED_KEY, shape, inPlace = LocalTabSwitch.current.value)
            .size(60.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add_record), modifier = Modifier.size(28.dp))
        }
    }
}
