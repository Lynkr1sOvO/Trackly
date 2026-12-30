package com.trackly.app.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackly.app.core.designsystem.theme.TracklyTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * 柱状图（月视图按天、年视图按月）。柱子从左到右依次弹性升起；点选某根柱子显示数值气泡。
 * 柱高在绘制阶段读取动画值，滚动/动画时不重组。
 */
@Composable
fun BarChart(
    values: List<Long>,
    label: (Int) -> String?,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    valueLabel: (Long) -> String,
    barColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 168.dp,
    highlightIndex: Int? = null,
) {
    val haptic = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val trackColor = TracklyTheme.colors.track
    val bubbleColor = MaterialTheme.colorScheme.inverseSurface
    val bubbleText = MaterialTheme.colorScheme.inverseOnSurface
    val labelStyle = TextStyle(fontSize = 10.sp, color = labelColor, fontFeatureSettings = "tnum")
    val bubbleStyle = TextStyle(fontSize = 11.sp, color = bubbleText, fontFeatureSettings = "tnum")

    // 柱子数量变化（例如 30 天 → 31 天、月 → 年）时重建动画值
    val heights = remember(values.size) { List(values.size) { Animatable(0f) } }
    val maxValue = max(values.maxOrNull() ?: 0L, 1L)

    LaunchedEffect(values) {
        coroutineScope {
            heights.forEachIndexed { index, animatable ->
                val target = (values.getOrNull(index) ?: 0L).toFloat() / maxValue
                launch {
                    if (animatable.value == 0f && target > 0f) delay(index * 12L)
                    animatable.animateTo(target, spring(dampingRatio = 0.7f, stiffness = 260f))
                }
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(values, selectedIndex) {
                detectTapGestures { offset ->
                    if (values.isEmpty()) return@detectTapGestures
                    val slot = size.width / values.size.toFloat()
                    val index = (offset.x / slot).toInt().coerceIn(0, values.lastIndex)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onSelect(if (index == selectedIndex || values[index] == 0L) null else index)
                }
            },
    ) {
        if (values.isEmpty()) return@Canvas
        val labelHeight = 18.dp.toPx()
        val bubbleSpace = 26.dp.toPx()
        val chartTop = bubbleSpace
        val chartBottom = size.height - labelHeight
        val chartHeight = chartBottom - chartTop
        val slot = size.width / values.size
        val barWidth = (slot * 0.56f).coerceIn(3.dp.toPx(), 18.dp.toPx())
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

        // 顶部虚线：最大值参考线
        drawLine(
            color = gridColor,
            start = Offset(0f, chartTop),
            end = Offset(size.width, chartTop),
            strokeWidth = 1f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
        )
        drawLine(gridColor, Offset(0f, chartBottom), Offset(size.width, chartBottom), strokeWidth = 1f)

        heights.forEachIndexed { index, animatable ->
            val cx = slot * index + slot / 2f
            val fraction = animatable.value
            val barHeight = max(fraction * chartHeight, if (values.getOrNull(index) == 0L) 0f else 2.dp.toPx())
            val dimmed = selectedIndex != null && selectedIndex != index
            val color = when {
                values.getOrNull(index) == 0L -> trackColor
                dimmed -> barColor.copy(alpha = 0.3f)
                index == highlightIndex || selectedIndex == index -> barColor
                else -> barColor.copy(alpha = 0.75f)
            }
            if (barHeight > 0f) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(cx - barWidth / 2f, chartBottom - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = radius,
                )
            }
            label(index)?.let { text ->
                val measured = textMeasurer.measure(text, labelStyle)
                drawText(
                    measured,
                    topLeft = Offset(
                        (cx - measured.size.width / 2f).coerceIn(0f, size.width - measured.size.width),
                        chartBottom + 4.dp.toPx(),
                    ),
                )
            }
        }

        // 选中柱子的数值气泡
        val selected = selectedIndex
        if (selected != null && selected in values.indices) {
            val cx = slot * selected + slot / 2f
            val barTop = chartBottom - (heights.getOrNull(selected)?.value ?: 0f) * chartHeight
            val measured = textMeasurer.measure(valueLabel(values[selected]), bubbleStyle)
            val padH = 8.dp.toPx()
            val padV = 4.dp.toPx()
            val bubbleWidth = measured.size.width + padH * 2
            val bubbleHeight = measured.size.height + padV * 2
            val left = (cx - bubbleWidth / 2f).coerceIn(0f, size.width - bubbleWidth)
            val top = (barTop - bubbleHeight - 6.dp.toPx()).coerceAtLeast(0f)
            drawRoundRect(
                color = bubbleColor,
                topLeft = Offset(left, top),
                size = Size(bubbleWidth, bubbleHeight),
                cornerRadius = CornerRadius(bubbleHeight / 2f, bubbleHeight / 2f),
            )
            drawText(measured, topLeft = Offset(left + padH, top + padV))
        }
    }
}
