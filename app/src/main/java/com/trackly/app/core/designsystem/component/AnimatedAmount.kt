package com.trackly.app.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset

/** 记住上一次的数值；不是 State，更新它不会触发重组。 */
private class LastValue(var value: Long)

/**
 * 逐位滚动的金额。数值变大时数字向上滚，变小时向下滚；每一位独立动画，
 * 只有变化的那几位会动。配合等宽数字字体，整体宽度不抖动。
 */
@Composable
fun AnimatedAmount(
    value: Long,
    format: (Long) -> String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
) {
    val text = format(value)
    val last = remember { LastValue(value) }
    val increasing = value >= last.value
    SideEffect { last.value = value }

    Row(modifier.clearAndSetSemantics { contentDescription = text }) {
        val chars = text.toList()
        chars.forEachIndexed { index, char ->
            // 以“距末尾的位置”作为 key：位数变化时，个位、小数位仍对应同一个动画槽
            key(chars.size - index) {
                AnimatedContent(
                    targetState = char,
                    transitionSpec = {
                        val offsetSpec = spring(
                            dampingRatio = 0.8f,
                            stiffness = 500f,
                            visibilityThreshold = IntOffset.VisibilityThreshold,
                        )
                        if (initialState.isDigit() && targetState.isDigit()) {
                            val enter = slideInVertically(offsetSpec) { h -> if (increasing) h else -h } +
                                fadeIn(spring(stiffness = 800f))
                            val exit = slideOutVertically(offsetSpec) { h -> if (increasing) -h else h } +
                                fadeOut(spring(stiffness = 1200f))
                            (enter togetherWith exit).using(SizeTransform(clip = true))
                        } else {
                            (fadeIn(spring(stiffness = 800f)) togetherWith fadeOut(spring(stiffness = 1200f)))
                                .using(SizeTransform(clip = true))
                        }
                    },
                    label = "amountDigit",
                ) { digit ->
                    Text(text = digit.toString(), style = style, color = color, maxLines = 1)
                }
            }
        }
    }
}
