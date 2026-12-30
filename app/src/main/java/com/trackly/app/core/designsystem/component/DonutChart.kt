package com.trackly.app.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trackly.app.core.designsystem.theme.TracklyTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.sqrt

data class DonutSlice(val key: Long, val value: Long, val color: Color)

/**
 * 环形图：
 * - 第一次出现时从 12 点方向顺时针扫入；
 * - 数据变化（切换月份、支出/收入）时，每个扇区从旧比例平滑过渡到新比例，新增扇区从 0 长出，消失的扇区收缩到 0；
 * - 点选扇区时该扇区加粗（弹性），再点一次或点中心取消。
 * 所有动画都在绘制阶段读取，不触发重组。
 */
@Composable
fun DonutChart(
    slices: List<DonutSlice>,
    selectedKey: Long?,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    thickness: Dp = 22.dp,
    trackColor: Color = TracklyTheme.colors.track,
    center: @Composable BoxScope.() -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    val intro = remember { Animatable(0f) }
    val fractions = remember { mutableStateMapOf<Long, Animatable<Float, AnimationVector1D>>() }
    val emphasis = remember { mutableStateMapOf<Long, Animatable<Float, AnimationVector1D>>() }
    val colors = remember { mutableStateMapOf<Long, Color>() }
    val order = remember { mutableStateListOf<Long>() }

    LaunchedEffect(Unit) {
        intro.animateTo(1f, spring(dampingRatio = 1f, stiffness = 120f))
    }

    LaunchedEffect(slices) {
        val total = slices.sumOf { it.value }.coerceAtLeast(1L).toFloat()
        slices.forEach { slice ->
            colors[slice.key] = slice.color
            if (slice.key !in fractions) fractions[slice.key] = Animatable(0f)
            if (slice.key !in emphasis) emphasis[slice.key] = Animatable(0f)
        }
        // 绘制顺序：新数据的顺序在前，正在消失的扇区跟在后面
        val disappearing = order.filter { key -> slices.none { it.key == key } }
        order.clear()
        order.addAll(slices.map { it.key } + disappearing)
        coroutineScope {
            fractions.forEach { (key, animatable) ->
                val target = slices.firstOrNull { it.key == key }?.let { it.value / total } ?: 0f
                launch { animatable.animateTo(target, spring(dampingRatio = 0.9f, stiffness = 260f)) }
            }
        }
        // 动画结束后清理已消失的扇区
        disappearing.forEach { key ->
            fractions.remove(key)
            emphasis.remove(key)
            colors.remove(key)
            order.remove(key)
        }
    }

    LaunchedEffect(selectedKey, slices) {
        coroutineScope {
            emphasis.forEach { (key, animatable) ->
                launch {
                    animatable.animateTo(
                        if (key == selectedKey) 1f else 0f,
                        spring(dampingRatio = 0.55f, stiffness = 500f),
                    )
                }
            }
        }
    }

    Box(modifier = modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(slices, selectedKey) {
                    detectTapGestures { offset ->
                        val centerPoint = Offset(size.width / 2f, size.height / 2f)
                        val dx = offset.x - centerPoint.x
                        val dy = offset.y - centerPoint.y
                        val distance = sqrt(dx * dx + dy * dy)
                        val outer = min(size.width, size.height) / 2f
                        val inner = outer - thickness.toPx() * 2.2f
                        if (distance < inner || distance > outer || slices.isEmpty()) {
                            onSelect(null)
                            return@detectTapGestures
                        }
                        var angle = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + 90f
                        if (angle < 0f) angle += 360f
                        val total = slices.sumOf { it.value }.coerceAtLeast(1L).toFloat()
                        var start = 0f
                        val hit = slices.firstOrNull { slice ->
                            val sweep = slice.value / total * 360f
                            val inside = angle >= start && angle < start + sweep
                            start += sweep
                            inside
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(if (hit?.key == selectedKey) null else hit?.key)
                    }
                },
        ) {
            val stroke = thickness.toPx()
            val maxGrow = stroke * 0.35f
            val diameter = min(size.width, size.height) - stroke - maxGrow * 2
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke),
            )

            val visibleSweep = 360f * intro.value
            val activeCount = order.count { (fractions[it]?.value ?: 0f) > 0.001f }
            val gap = if (activeCount > 1) 2f else 0f
            var start = 0f
            for (key in order) {
                val fraction = fractions[key]?.value ?: continue
                val sweep = fraction * 360f
                val drawn = min(sweep, (visibleSweep - start).coerceAtLeast(0f))
                if (drawn > gap) {
                    val grow = (emphasis[key]?.value ?: 0f) * maxGrow
                    drawArc(
                        color = colors[key] ?: trackColor,
                        startAngle = -90f + start + gap / 2f,
                        sweepAngle = drawn - gap,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke + grow * 2),
                    )
                }
                start += sweep
            }
        }
        center()
    }
}
