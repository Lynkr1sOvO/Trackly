package com.trackly.app.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.trackly.app.core.model.ColorConvention

private val LocalTracklyColors = staticCompositionLocalOf {
    tracklyColors(dark = false, scheme = LightColorScheme, convention = ColorConvention.RED_INCOME)
}

object TracklyTheme {
    val colors: TracklyColors
        @Composable
        @ReadOnlyComposable
        get() = LocalTracklyColors.current
}

@Composable
fun TracklyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    colorConvention: ColorConvention = ColorConvention.RED_INCOME,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val colors = remember(darkTheme, scheme, colorConvention) {
        tracklyColors(darkTheme, scheme, colorConvention)
    }
    CompositionLocalProvider(LocalTracklyColors provides colors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = TracklyTypography,
            shapes = TracklyShapes,
            content = content,
        )
    }
}

/** 解析分类/账户颜色键，自动适配深浅色。 */
@Composable
@ReadOnlyComposable
fun paletteColor(key: String?): Color {
    val palette = CategoryPalette.fromKey(key)
    return if (TracklyTheme.colors.isDark) palette.dark else palette.light
}
