package com.trackly.app.feature.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackly.app.BuildConfig
import com.trackly.app.R
import com.trackly.app.core.designsystem.component.SectionHeader
import com.trackly.app.core.designsystem.component.TracklyCard
import com.trackly.app.core.model.ColorConvention
import com.trackly.app.core.model.ThemeMode
import com.trackly.app.navigation.bottomBarInset
import org.koin.compose.viewmodel.koinViewModel
import java.time.DayOfWeek

private enum class SettingsDialog { THEME, CONVENTION, WEEK_START }

/** 每周起始日只提供这两种。 */
private val WeekStartOptions = listOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY)

/**
 * “我的”页。[extraSections] 留给预算、隐私与数据等功能接入。
 */
@Composable
fun SettingsScreen(
    onOpenCategories: () -> Unit,
    modifier: Modifier = Modifier,
    bookkeepingItems: @Composable () -> Unit = {},
    extraSections: @Composable () -> Unit = {},
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<SettingsDialog?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomBarInset() + 24.dp),
    ) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 12.dp),
            )
        }
        item(key = "brand") { BrandCard() }

        item(key = "appearance") {
            SectionHeader(stringResource(R.string.settings_section_appearance))
            SettingsGroup {
                SettingsItem(
                    icon = Icons.Rounded.Contrast,
                    title = stringResource(R.string.settings_theme),
                    value = stringResource(settings.themeMode.labelRes()),
                    onClick = { dialog = SettingsDialog.THEME },
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SettingsDivider()
                    SettingsSwitchItem(
                        icon = Icons.Rounded.Palette,
                        title = stringResource(R.string.settings_dynamic_color),
                        subtitle = stringResource(R.string.settings_dynamic_color_desc),
                        checked = settings.dynamicColor,
                        onCheckedChange = viewModel::setDynamicColor,
                    )
                }
                SettingsDivider()
                SettingsItem(
                    icon = Icons.Rounded.SwapVert,
                    title = stringResource(R.string.settings_color_convention),
                    subtitle = stringResource(settings.colorConvention.labelRes()),
                    onClick = { dialog = SettingsDialog.CONVENTION },
                )
            }
        }

        item(key = "bookkeeping") {
            SectionHeader(stringResource(R.string.settings_section_bookkeeping))
            SettingsGroup {
                SettingsItem(
                    icon = Icons.Rounded.Category,
                    title = stringResource(R.string.settings_categories),
                    onClick = onOpenCategories,
                )
                bookkeepingItems()
                SettingsDivider()
                SettingsItem(
                    icon = Icons.Rounded.CalendarViewWeek,
                    title = stringResource(R.string.settings_week_start),
                    value = stringResource(settings.firstDayOfWeek.weekStartLabelRes()),
                    onClick = { dialog = SettingsDialog.WEEK_START },
                )
            }
        }

        item(key = "privacyAndData") { PrivacyAndDataSections(settings, viewModel) }
        item(key = "extra") { extraSections() }

        item(key = "about") {
            SectionHeader(stringResource(R.string.settings_section_about))
            SettingsGroup {
                SettingsItem(
                    icon = Icons.Rounded.Info,
                    title = stringResource(R.string.settings_version),
                    value = BuildConfig.VERSION_NAME,
                )
            }
        }
    }

    when (dialog) {
        SettingsDialog.THEME -> ChoiceDialog(
            title = stringResource(R.string.settings_theme),
            options = ThemeMode.entries,
            selected = settings.themeMode,
            label = { stringResource(it.labelRes()) },
            onDismiss = { dialog = null },
            onSelect = {
                viewModel.setThemeMode(it)
                dialog = null
            },
        )
        SettingsDialog.CONVENTION -> ChoiceDialog(
            title = stringResource(R.string.settings_color_convention),
            options = ColorConvention.entries,
            selected = settings.colorConvention,
            label = { stringResource(it.labelRes()) },
            onDismiss = { dialog = null },
            onSelect = {
                viewModel.setColorConvention(it)
                dialog = null
            },
        )
        SettingsDialog.WEEK_START -> ChoiceDialog(
            title = stringResource(R.string.settings_week_start),
            options = WeekStartOptions,
            selected = settings.firstDayOfWeek,
            label = { stringResource(it.weekStartLabelRes()) },
            onDismiss = { dialog = null },
            onSelect = {
                viewModel.setFirstDayOfWeek(it)
                dialog = null
            },
        )
        null -> Unit
    }
}

@Composable
private fun BrandCard() {
    TracklyCard(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(78.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.settings_privacy_statement),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(0.dp))
    }
}

fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

private fun DayOfWeek.weekStartLabelRes(): Int =
    if (this == DayOfWeek.SUNDAY) R.string.week_start_sunday else R.string.week_start_monday

fun ColorConvention.labelRes(): Int = when (this) {
    ColorConvention.RED_INCOME -> R.string.convention_red_income
    ColorConvention.GREEN_INCOME -> R.string.convention_green_income
}
