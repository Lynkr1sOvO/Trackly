package com.trackly.app.core.designsystem.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * 动效规范：一律用弹簧曲线。弹簧没有固定时长，动画中途被打断也能顺滑衔接。
 * - spatial：位移、尺寸、角度，带一点点回弹，显得轻盈；
 * - effects：透明度、颜色，没有回弹，干净利落。
 */
object TracklyMotion {
    fun <T> spatial(): SpringSpec<T> = spring(dampingRatio = 0.85f, stiffness = 380f)

    fun <T> spatialFast(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 900f)

    fun <T> spatialSlow(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessLow)

    fun <T> effects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 1400f)

    fun <T> effectsSlow(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 380f)

    val offset: FiniteAnimationSpec<IntOffset> =
        spring(dampingRatio = 0.9f, stiffness = 420f, visibilityThreshold = IntOffset.VisibilityThreshold)

    val size: FiniteAnimationSpec<IntSize> =
        spring(dampingRatio = 0.9f, stiffness = 420f, visibilityThreshold = IntSize.VisibilityThreshold)
}
