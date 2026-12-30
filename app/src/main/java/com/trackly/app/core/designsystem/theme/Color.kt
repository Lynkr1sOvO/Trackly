package com.trackly.app.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.trackly.app.core.model.ColorConvention

/*
 * 配色原则：中性的近白/近黑底色 + 唯一的靛蓝品牌色。
 * 红与绿只留给收支，避免与品牌色混淆。
 */

internal val LightColorScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF4F5BD5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE2E5FF),
    onPrimaryContainer = Color(0xFF1A2172),
    inversePrimary = Color(0xFFB4BBFF),
    secondary = Color(0xFF5E6178),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6E7F2),
    onSecondaryContainer = Color(0xFF1B1D2E),
    tertiary = Color(0xFF7B5BD0),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEEE6FF),
    onTertiaryContainer = Color(0xFF2B1466),
    background = Color(0xFFF6F6F9),
    onBackground = Color(0xFF16161D),
    surface = Color(0xFFF6F6F9),
    onSurface = Color(0xFF16161D),
    surfaceVariant = Color(0xFFE9E9F0),
    onSurfaceVariant = Color(0xFF6B6C7B),
    surfaceTint = Color(0xFF4F5BD5),
    inverseSurface = Color(0xFF2B2B33),
    inverseOnSurface = Color(0xFFF2F2F7),
    error = Color(0xFFD93B3B),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFE1DE),
    onErrorContainer = Color(0xFF5C0A07),
    outline = Color(0xFFC6C7D2),
    outlineVariant = Color(0xFFE3E3EA),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFDCDCE4),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBFBFD),
    surfaceContainer = Color(0xFFF0F0F5),
    surfaceContainerHigh = Color(0xFFEAEAF1),
    surfaceContainerHighest = Color(0xFFE4E4EC),
)

internal val DarkColorScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFAAB2FF),
    onPrimary = Color(0xFF1B2280),
    primaryContainer = Color(0xFF323CA6),
    onPrimaryContainer = Color(0xFFE2E5FF),
    inversePrimary = Color(0xFF4F5BD5),
    secondary = Color(0xFFC5C6DA),
    onSecondary = Color(0xFF2E3042),
    secondaryContainer = Color(0xFF34364A),
    onSecondaryContainer = Color(0xFFE2E3F2),
    tertiary = Color(0xFFCBB8FF),
    onTertiary = Color(0xFF3A1F86),
    tertiaryContainer = Color(0xFF4F3B9E),
    onTertiaryContainer = Color(0xFFEEE6FF),
    background = Color(0xFF0E0E13),
    onBackground = Color(0xFFECECF2),
    surface = Color(0xFF0E0E13),
    onSurface = Color(0xFFECECF2),
    surfaceVariant = Color(0xFF26262E),
    onSurfaceVariant = Color(0xFFA2A3B3),
    surfaceTint = Color(0xFFAAB2FF),
    inverseSurface = Color(0xFFECECF2),
    inverseOnSurface = Color(0xFF2B2B33),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF5C0A07),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFFFE1DE),
    outline = Color(0xFF4A4B57),
    outlineVariant = Color(0xFF2B2B34),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF34343C),
    surfaceDim = Color(0xFF0E0E13),
    surfaceContainerLowest = Color(0xFF09090D),
    surfaceContainerLow = Color(0xFF131318),
    surfaceContainer = Color(0xFF18181E),
    surfaceContainerHigh = Color(0xFF212128),
    surfaceContainerHighest = Color(0xFF2A2A32),
)

/** Material 配色之外的语义色。 */
@Immutable
data class TracklyColors(
    val isDark: Boolean,
    /** 卡片底色：浅色时为纯白，深色时比背景略亮。 */
    val card: Color,
    val income: Color,
    val expense: Color,
    /** 预算接近上限（≥80%）。 */
    val warning: Color,
    /** 预算超支。 */
    val danger: Color,
    /** 进度条与图表的空轨道。 */
    val track: Color,
    val keypadKey: Color,
)

internal fun tracklyColors(dark: Boolean, scheme: ColorScheme, convention: ColorConvention): TracklyColors {
    val red = if (dark) Color(0xFFFF6B6F) else Color(0xFFE5484D)
    val green = if (dark) Color(0xFF3FD08E) else Color(0xFF1E9E5A)
    val (income, expense) = when (convention) {
        ColorConvention.RED_INCOME -> red to green
        ColorConvention.GREEN_INCOME -> green to red
    }
    return TracklyColors(
        isDark = dark,
        card = if (dark) scheme.surfaceContainer else scheme.surfaceContainerLowest,
        income = income,
        expense = expense,
        warning = if (dark) Color(0xFFFFC23D) else Color(0xFFE29A00),
        danger = scheme.error,
        track = if (dark) scheme.surfaceContainerHighest else scheme.surfaceContainerHigh,
        keypadKey = if (dark) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest,
    )
}

/** 分类与账户可选的颜色。数据库只保存 [key]，深浅色各有一套色值。 */
enum class CategoryPalette(val key: String, val light: Color, val dark: Color) {
    Coral("coral", Color(0xFFF26B5B), Color(0xFFFF8B7E)),
    Orange("orange", Color(0xFFF08A24), Color(0xFFFFA54F)),
    Amber("amber", Color(0xFFE0A100), Color(0xFFFFC94A)),
    Lime("lime", Color(0xFF7AB317), Color(0xFFA6DD4A)),
    Green("green", Color(0xFF27A567), Color(0xFF55D594)),
    Teal("teal", Color(0xFF12A2A0), Color(0xFF4FD3D0)),
    Sky("sky", Color(0xFF2C8DE6), Color(0xFF6BB5FF)),
    Indigo("indigo", Color(0xFF5562E8), Color(0xFF8E98FF)),
    Violet("violet", Color(0xFF8A5CF5), Color(0xFFB596FF)),
    Pink("pink", Color(0xFFE04F8E), Color(0xFFFF86BA)),
    Brown("brown", Color(0xFF9E7150), Color(0xFFCBA07F)),
    Slate("slate", Color(0xFF64748B), Color(0xFF9AA8BD)),
    ;

    companion object {
        fun fromKey(key: String?): CategoryPalette = entries.firstOrNull { it.key == key } ?: Slate
    }
}
