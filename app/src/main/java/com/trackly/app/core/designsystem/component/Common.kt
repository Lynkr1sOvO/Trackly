package com.trackly.app.core.designsystem.component

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.trackly.app.R
import com.trackly.app.core.designsystem.theme.CardShape
import com.trackly.app.core.designsystem.theme.TracklyMotion
import com.trackly.app.core.designsystem.theme.TracklyTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 统一的卡片容器：大圆角、无阴影，浅色模式纯白、深色模式略亮于背景。 */
@Composable
fun TracklyCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val color = TracklyTheme.colors.card
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = CardShape, color = color) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(modifier = modifier, shape = CardShape, color = color) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    }
}

/** 二级页面的顶栏：透明背景、标题居中。 */
@Composable
fun TracklyTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    CenterAlignedTopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = MaterialTheme.colorScheme.background,
        ),
        modifier = modifier,
    )
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (body != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 小节标题，例如设置页的“外观”。 */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
    )
}

/**
 * “‹ 2026年12月 ›”周期切换。[periodKey] 是可比较的序号（如 年*12+月），
 * 用来决定标题向左还是向右滑。
 */
@Composable
fun PeriodSwitcher(
    title: String,
    periodKey: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    onTitleClick: (() -> Unit)? = null,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious) {
            Icon(Icons.Rounded.ChevronLeft, contentDescription = stringResource(R.string.prev_period))
        }
        // 标题最后测量：跨月、跨年的周标题较长时缩小字号，不会把右边的箭头挤出去
        PeriodTitle(title, periodKey, Modifier.weight(1f, fill = false)) { text ->
            if (onTitleClick != null) {
                TextButton(onClick = onTitleClick) { OneLineTitle(text, MaterialTheme.typography.titleMedium) }
            } else {
                OneLineTitle(text, MaterialTheme.typography.titleMedium, Modifier.padding(horizontal = 12.dp))
            }
        }
        IconButton(onClick = onNext) {
            Icon(Icons.Rounded.ChevronRight, contentDescription = stringResource(R.string.next_period))
        }
    }
}

/** 换周期时左右滑动的标题。[periodKey] 是可比较的序号（如 年*12+月）：往后翻从右边滑入，往前翻从左边滑入。 */
@Composable
fun PeriodTitle(
    title: String,
    periodKey: Int,
    modifier: Modifier = Modifier,
    content: @Composable (String) -> Unit,
) = AnimatedContent(
    targetState = periodKey to title,
    transitionSpec = {
        val forward = targetState.first > initialState.first
        val offset = TracklyMotion.offset
        (
            slideInHorizontally(offset) { w -> if (forward) w / 2 else -w / 2 } +
                fadeIn(spring(stiffness = 900f))
            ) togetherWith (
            slideOutHorizontally(offset) { w -> if (forward) -w / 2 else w / 2 } +
                fadeOut(spring(stiffness = 1400f))
            )
    },
    label = "periodTitle",
    modifier = modifier,
) { (_, text) -> content(text) }

/** 只占一行的标题：放不下时缩小字号，不换行。 */
@Composable
fun OneLineTitle(text: String, style: TextStyle, modifier: Modifier = Modifier) = BasicText(
    text,
    style = style.copy(color = MaterialTheme.colorScheme.onSurface),
    maxLines = 1,
    autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = style.fontSize),
    modifier = modifier,
)

/** 按当前语言记住一个日期格式器，模式来自字符串资源。 */
@Composable
fun rememberDateFormatter(@StringRes patternRes: Int): DateTimeFormatter {
    val pattern = stringResource(patternRes)
    val locale = currentLocale()
    return remember(pattern, locale) { DateTimeFormatter.ofPattern(pattern, locale) }
}

/** 今天的日期。每次回到前台都重新取：应用一直留在后台，隔天打开也不会还是昨天。 */
@Composable
fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose {}
    }
    return today
}

/** 当前界面语言；从 Configuration 读取，语言切换时会触发重组。 */
@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0] ?: Locale.ROOT

@Composable
fun isChineseLocale(): Boolean = currentLocale().language == Locale.CHINESE.language

/** 设置项/列表项之间的细分隔线距左侧的留白。 */
val ListInset = 72.dp

val ItemSpacing = Arrangement.spacedBy(12.dp)
