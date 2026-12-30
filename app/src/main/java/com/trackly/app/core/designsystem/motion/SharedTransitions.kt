package com.trackly.app.core.designsystem.motion

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** 整个应用共用的 SharedTransitionLayout 作用域，用于跨页面的共享元素过渡。 */
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** 当前导航目的地的动画作用域（NavHost 中每个 composable 都会提供）。 */
val LocalNavAnimatedVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

private object NoClip : SharedTransitionScope.OverlayClip {
    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path? = null
}

/** 最近一次跳转是不是在两个页签之间。 */
val LocalTabSwitch = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(false) }

/**
 * 容器变换：同一个 [key] 的两个元素会在页面切换时平滑地从一个的边界变形到另一个。
 * 例如 + 按钮展开成记账页、明细条目展开成编辑页。
 *
 * @param inPlace 两页在同一位置有同样的元素时传 true：新的当场顶替旧的，不淡入淡出，也不裁掉阴影，看着就像没动过
 */
@Composable
fun Modifier.sharedContainer(
    key: Any,
    shape: Shape = RoundedCornerShape(24.dp),
    inPlace: Boolean = false,
): Modifier {
    val sharedScope = LocalSharedTransitionScope.current ?: return this
    val visibilityScope = LocalNavAnimatedVisibilityScope.current ?: return this
    return with(sharedScope) {
        this@sharedContainer.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = visibilityScope,
            enter = if (inPlace) EnterTransition.None else fadeIn(spring(stiffness = 600f)),
            exit = fadeOut(if (inPlace) snap() else spring(stiffness = 900f)),
            boundsTransform = { _, _ -> spring(dampingRatio = 0.86f, stiffness = 420f) },
            clipInOverlayDuringTransition = if (inPlace) NoClip else OverlayClip(shape),
        )
    }
}
