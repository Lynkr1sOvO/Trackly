package com.trackly.app.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackly.app.R
import com.trackly.app.core.designsystem.theme.TracklyTheme

sealed interface KeypadKey {
    data class Digit(val char: Char) : KeypadKey
    data object Dot : KeypadKey
    data object Plus : KeypadKey
    data object Minus : KeypadKey
    data object Backspace : KeypadKey
    data object Clear : KeypadKey
}

/**
 * 记账键盘：
 * ```
 * 1 2 3 ⌫
 * 4 5 6 +
 * 7 8 9 −
 * . 0 再记 完成(=)
 * ```
 * 有算式时“完成”变成“=”，先算出结果。长按退格清空。
 */
@Composable
fun NumberKeypad(
    onKey: (KeypadKey) -> Unit,
    onAgain: () -> Unit,
    onDone: () -> Unit,
    showEquals: Boolean,
    modifier: Modifier = Modifier,
) {
    val keyColor = TracklyTheme.colors.keypadKey
    val gap = 8.dp
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            DigitKey('1', onKey, keyColor)
            DigitKey('2', onKey, keyColor)
            DigitKey('3', onKey, keyColor)
            KeyButton(
                onClick = { onKey(KeypadKey.Backspace) },
                onLongClick = { onKey(KeypadKey.Clear) },
                containerColor = keyColor,
                description = stringResource(R.string.keypad_backspace),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = null, modifier = Modifier.size(22.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            DigitKey('4', onKey, keyColor)
            DigitKey('5', onKey, keyColor)
            DigitKey('6', onKey, keyColor)
            KeyButton(onClick = { onKey(KeypadKey.Plus) }, containerColor = keyColor, description = "+") {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(22.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            DigitKey('7', onKey, keyColor)
            DigitKey('8', onKey, keyColor)
            DigitKey('9', onKey, keyColor)
            KeyButton(onClick = { onKey(KeypadKey.Minus) }, containerColor = keyColor, description = "−") {
                Icon(Icons.Rounded.Remove, contentDescription = null, modifier = Modifier.size(22.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            KeyButton(onClick = { onKey(KeypadKey.Dot) }, containerColor = keyColor, description = ".") {
                KeyLabel(".")
            }
            DigitKey('0', onKey, keyColor)
            KeyButton(onClick = onAgain, containerColor = keyColor) {
                Text(
                    text = stringResource(R.string.editor_again),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            KeyButton(
                onClick = onDone,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                haptic = HapticFeedbackType.Confirm,
            ) {
                AnimatedContent(
                    targetState = showEquals,
                    transitionSpec = {
                        (scaleIn(spring(stiffness = 700f), initialScale = 0.6f) + fadeIn()) togetherWith
                            (scaleOut(spring(stiffness = 900f), targetScale = 0.6f) + fadeOut())
                    },
                    label = "doneKey",
                ) { equals ->
                    if (equals) {
                        KeyLabel("=")
                    } else {
                        Text(
                            text = stringResource(R.string.action_done),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.DigitKey(digit: Char, onKey: (KeypadKey) -> Unit, color: Color) {
    KeyButton(onClick = { onKey(KeypadKey.Digit(digit)) }, containerColor = color, description = digit.toString()) {
        KeyLabel(digit.toString())
    }
}

@Composable
private fun KeyLabel(text: String) {
    Text(
        text = text,
        fontSize = 24.sp,
        fontWeight = FontWeight.Medium,
        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
    )
}

@Composable
private fun RowScope.KeyButton(
    onClick: () -> Unit,
    containerColor: Color,
    modifier: Modifier = Modifier,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    onLongClick: (() -> Unit)? = null,
    description: String? = null,
    haptic: HapticFeedbackType = HapticFeedbackType.KeyboardTap,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 900f),
        label = "keyScale",
    )
    val hapticFeedback = LocalHapticFeedback.current
    Box(
        modifier = modifier
            .weight(1f)
            .height(54.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .background(containerColor)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onLongClick = onLongClick?.let { longClick ->
                    {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        longClick()
                    }
                },
                onClick = {
                    hapticFeedback.performHapticFeedback(haptic)
                    onClick()
                },
            )
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}
