package com.trackly.app.feature.home

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trackly.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 删除按钮的宽度，也是条目左滑后停住的位置。 */
private val ActionWidth = 80.dp

/** 越过停留位置后继续拖动的阻尼：手指走 1，条目只走 0.3，松手弹回。 */
private const val OVERSCROLL_RESISTANCE = 0.3f

/**
 * 一个列表里的所有可左滑条目。同一时刻最多一条露出删除按钮：
 * 拖动另一条、滚动列表、点任意一条都会先把它收起。
 */
@Stable
class SwipeRevealGroup {
    /** 当前展开（露出删除按钮）或正在被拖动的条目。 */
    var openKey: Any? by mutableStateOf(null)
        internal set

    fun closeAll() {
        openKey = null
    }
}

@Composable
fun rememberSwipeRevealGroup(): SwipeRevealGroup = remember { SwipeRevealGroup() }

/**
 * 左滑露出删除按钮，点按钮才删除。滑得再远也只会停在按钮处，不会误删；删除后由调用方显示可撤销的提示。
 *
 * 状态用 remember 而不是 rememberSaveable：LazyColumn 会按条目 key 保存可保存的状态，
 * 撤销后同一 id 的记录回到列表时会带回“已展开”的旧状态。
 *
 * @param content 条目内容。传入的 Modifier 带有无障碍“删除”操作，要加在条目可点击的那一层上，
 *   读屏用户不用滑动也能删除。
 */
@Composable
fun SwipeToDelete(
    key: Any,
    group: SwipeRevealGroup,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val actionWidth = with(density) { ActionWidth.toPx() }
    val velocityThreshold = with(density) { 400.dp.toPx() }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()
    val state = remember(actionWidth) { SwipeRevealState(actionWidth, scope) }
    val deleteLabel = stringResource(R.string.action_delete)

    val isOpen = group.openKey == key
    val anyOpen = group.openKey != null
    // 只有露出来时才组合删除按钮：收起时什么都不画，共享元素过渡时边缘也不会透出红色
    val revealed by remember(state) { derivedStateOf { state.offset < -0.5f } }

    // 别的条目被拖开、列表滚动或点了任意条目：收起。正在删除的条目保持原样淡出，不往回滑
    LaunchedEffect(isOpen) {
        if (!isOpen && !state.deleting && state.target != 0f) state.settle(0f)
    }

    val delete = {
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        state.deleting = true
        group.closeAll()
        onDelete()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .draggable(
                state = rememberDraggableState { delta ->
                    val crossed = state.drag(delta)
                    if (crossed) haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                },
                orientation = Orientation.Horizontal,
                reverseDirection = isRtl,
                onDragStarted = {
                    state.startDrag()
                    group.openKey = key
                },
                onDragStopped = { velocity ->
                    val open = when {
                        velocity <= -velocityThreshold -> true
                        velocity >= velocityThreshold -> false
                        else -> state.offset <= -actionWidth / 2
                    }
                    state.settle(if (open) -actionWidth else 0f, velocity)
                    if (!open && group.openKey == key) group.closeAll()
                },
            ),
    ) {
        if (revealed) {
            DeleteAction(offset = { state.offset }, actionWidth = actionWidth, label = deleteLabel, onClick = delete)
        }
        Box(Modifier.offset { IntOffset(state.offset.roundToInt(), 0) }) {
            content(
                Modifier.semantics {
                    customActions = listOf(CustomAccessibilityAction(deleteLabel) { delete(); true })
                },
            )
            if (anyOpen) {
                // 有条目展开时，点任意条目只是把它收起，不会顺手打开记录
                Box(
                    Modifier
                        .matchParentSize()
                        .pointerInput(group) { detectTapGestures { group.closeAll() } },
                )
            }
        }
    }
}

@Composable
private fun BoxScope.DeleteAction(offset: () -> Float, actionWidth: Float, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .matchParentSize()
            // 只占露出来的那一截：宽度随手指变化，在布局阶段读取偏移量，拖动时不触发重组
            .layout { measurable, constraints ->
                val width = (-offset()).roundToInt().coerceIn(0, constraints.maxWidth)
                val placeable = measurable.measure(Constraints.fixed(width, constraints.maxHeight))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.placeRelative(constraints.maxWidth - width, 0)
                }
            }
            .clipToBounds()
            .background(MaterialTheme.colorScheme.errorContainer)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.DeleteOutline,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier
                .requiredSize(24.dp)
                .graphicsLayer {
                    // 随着露出逐渐浮现，完全展开时到原始大小
                    val progress = (-offset() / actionWidth).coerceIn(0f, 1f)
                    alpha = progress
                    scaleX = 0.6f + 0.4f * progress
                    scaleY = scaleX
                },
        )
    }
}

/** 条目的水平偏移（像素，向左为负）。拖动时跟手，松手后用弹簧落到 0 或 -[actionWidth]。 */
@Stable
private class SwipeRevealState(private val actionWidth: Float, private val scope: CoroutineScope) {
    var offset by mutableFloatStateOf(0f)
        private set

    /** 最近一次松手后要落到的位置。 */
    var target = 0f
        private set

    /** 已点了删除：条目原地淡出，不再收回。 */
    var deleting = false

    /** 手指的原始位移；越过按钮宽度后显示位置按阻尼折算。 */
    private var raw = 0f
    private var animation: Job? = null

    fun startDrag() {
        animation?.cancel()
        raw = if (offset >= -actionWidth) offset else -actionWidth + (offset + actionWidth) / OVERSCROLL_RESISTANCE
    }

    /** @return 这一下是否刚好越过“松手就会停住”的位置（向左），用来给一下轻微震动 */
    fun drag(delta: Float): Boolean {
        val before = offset
        raw = (raw + delta).coerceAtMost(0f)
        offset = if (raw >= -actionWidth) raw else -actionWidth + (raw + actionWidth) * OVERSCROLL_RESISTANCE
        val threshold = -actionWidth / 2
        return before > threshold && offset <= threshold
    }

    fun settle(to: Float, velocity: Float = 0f) {
        target = to
        animation?.cancel()
        animation = scope.launch {
            animate(
                initialValue = offset,
                targetValue = to,
                initialVelocity = velocity,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
            ) { value, _ -> offset = value }
        }
    }
}
