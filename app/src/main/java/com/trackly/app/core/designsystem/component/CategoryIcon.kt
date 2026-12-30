package com.trackly.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trackly.app.core.designsystem.theme.TracklyTheme

/** 圆形浅色底 + 同色图标。用于分类、账户、转账。 */
@Composable
fun TintedIcon(
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    filled: Boolean = false,
) {
    val background = if (filled) color else color.copy(alpha = if (TracklyTheme.colors.isDark) 0.22f else 0.14f)
    Box(
        modifier = modifier
            .size(size)
            .background(background, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (filled) Color.White else color,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}
