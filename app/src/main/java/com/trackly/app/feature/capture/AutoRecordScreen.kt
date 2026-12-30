package com.trackly.app.feature.capture

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackly.app.R
import com.trackly.app.core.capture.CaptureSource
import com.trackly.app.core.capture.PageKind
import com.trackly.app.core.designsystem.component.SectionHeader
import com.trackly.app.core.designsystem.component.TracklyCard
import com.trackly.app.core.designsystem.component.TracklyTopBar
import com.trackly.app.core.util.MoneyFormatter
import com.trackly.app.feature.editor.ConfirmDeleteDialog
import com.trackly.app.feature.home.appLabel
import com.trackly.app.feature.settings.SettingsDivider
import com.trackly.app.feature.settings.SettingsGroup
import com.trackly.app.feature.settings.SettingsItem
import com.trackly.app.feature.settings.SettingsSwitchItem
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 我的 → 记账 → 自动记账。各种开关都在系统设置里，这里只显示状态、提供直达入口，并把注意事项写清楚。
 */
@Composable
fun AutoRecordScreen(
    onBack: () -> Unit,
    onRecognizeImage: (Uri) -> Unit,
    viewModel: AutoRecordViewModel = koinViewModel(),
    notifier: CaptureNotifier = koinInject(),
) {
    val context = LocalContext.current
    val learned by viewModel.learnedMerchants.collectAsStateWithLifecycle()
    val readTransfers by viewModel.readTransferResult.collectAsStateWithLifecycle()
    val diagnosing by viewModel.diagnosticsEnabled.collectAsStateWithLifecycle()
    val entries by viewModel.diagnosticsEntries.collectAsStateWithLifecycle()
    val events by viewModel.diagnosticsEvents.collectAsStateWithLifecycle()
    var service by remember { mutableStateOf(serviceState(context)) }
    var notificationsOn by remember { mutableStateOf(notifier.canNotify()) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    // 从系统设置回来时刷新状态
    LifecycleResumeEffect(Unit) {
        service = serviceState(context)
        notificationsOn = notifier.canNotify()
        onPauseOrDispose { }
    }

    val requestNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsOn = granted
        if (!granted) {
            viewModel.beforeLeavingApp()
            context.openNotificationSettings()
        }
    }
    val pickScreenshot = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onRecognizeImage(uri)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TracklyTopBar(title = stringResource(R.string.auto_record_title), onBack = onBack) },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .navigationBarsPadding(),
        ) {
            item(key = "intro") {
                Hint(stringResource(R.string.auto_record_intro), Modifier.padding(top = 4.dp))
            }

            item(key = "realtime") {
                SectionHeader(stringResource(R.string.auto_record_section_realtime))
                SettingsGroup {
                    SettingsItem(
                        icon = Icons.Rounded.AccessibilityNew,
                        title = stringResource(R.string.auto_record_accessibility),
                        subtitle = stringResource(R.string.auto_record_accessibility_desc),
                        value = stringResource(
                            when (service) {
                                ServiceState.OFF -> R.string.auto_record_off
                                ServiceState.RUNNING -> R.string.auto_record_running
                                ServiceState.STOPPED -> R.string.auto_record_stopped
                            },
                        ),
                        onClick = {
                            viewModel.beforeLeavingApp()
                            context.openAccessibilitySettings()
                        },
                    )
                    // 无障碍服务从 Android 11 起才能截屏
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        SettingsDivider()
                        SettingsSwitchItem(
                            icon = Icons.Rounded.SwapHoriz,
                            title = stringResource(R.string.auto_record_transfer),
                            subtitle = stringResource(R.string.auto_record_transfer_desc),
                            checked = readTransfers,
                            onCheckedChange = viewModel::setReadTransferResult,
                        )
                    }
                    SettingsDivider()
                    SettingsItem(
                        icon = Icons.Rounded.NotificationsActive,
                        title = stringResource(R.string.auto_record_notifications),
                        subtitle = stringResource(R.string.auto_record_notifications_desc),
                        value = stringResource(if (notificationsOn) R.string.auto_record_on else R.string.auto_record_off),
                        onClick = {
                            if (!notificationsOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.beforeLeavingApp()
                                context.openNotificationSettings()
                            }
                        },
                    )
                    SettingsDivider()
                    SettingsItem(
                        icon = Icons.Rounded.BatteryChargingFull,
                        title = stringResource(R.string.auto_record_background),
                        subtitle = stringResource(R.string.auto_record_background_desc),
                        onClick = {
                            viewModel.beforeLeavingApp()
                            context.openAppDetails()
                        },
                    )
                }
                if (service == ServiceState.STOPPED) {
                    // 开关开着、服务却没在运行：多半是进程被系统杀掉后没被重新连上
                    Hint(stringResource(R.string.auto_record_stopped_hint), color = MaterialTheme.colorScheme.error)
                }
                Hint(stringResource(R.string.auto_record_restricted_hint))
            }

            item(key = "screenshot") {
                SectionHeader(stringResource(R.string.auto_record_section_screenshot))
                SettingsGroup {
                    SettingsItem(
                        icon = Icons.Rounded.DocumentScanner,
                        title = stringResource(R.string.auto_record_try_screenshot),
                        subtitle = stringResource(R.string.auto_record_screenshot_desc),
                        onClick = {
                            viewModel.beforeLeavingApp()
                            pickScreenshot.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    )
                }
            }

            item(key = "learned") {
                SectionHeader(stringResource(R.string.auto_record_section_learned))
                SettingsGroup {
                    SettingsItem(
                        icon = Icons.Rounded.Storefront,
                        title = stringResource(R.string.auto_record_learned),
                        subtitle = stringResource(R.string.auto_record_learned_desc),
                        value = pluralStringResource(R.plurals.auto_record_learned_count, learned, learned),
                        onClick = if (learned > 0) ({ confirmClear = true }) else null,
                    )
                }
            }

            item(key = "diagnostics") {
                SectionHeader(stringResource(R.string.auto_record_section_diagnostics))
                SettingsGroup {
                    SettingsSwitchItem(
                        icon = Icons.Rounded.BugReport,
                        title = stringResource(R.string.auto_record_diagnostics),
                        subtitle = stringResource(R.string.auto_record_diagnostics_desc),
                        checked = diagnosing,
                        onCheckedChange = viewModel::setDiagnostics,
                    )
                }
            }
            if (diagnosing) {
                if (entries.isEmpty() && events.isEmpty()) {
                    item(key = "diagnostics-empty") { Hint(stringResource(R.string.auto_record_diagnostics_empty)) }
                }
                if (events.isNotEmpty()) {
                    item(key = "diagnostics-events") { DiagnosticsEvents(events) }
                }
                items(entries, key = { it.id }) { entry -> DiagnosticsEntry(entry) }
            }

            item(key = "privacy") {
                Hint(stringResource(R.string.auto_record_privacy), Modifier.padding(top = 16.dp))
            }
        }
    }

    if (confirmClear) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.auto_record_clear_title),
            body = stringResource(R.string.auto_record_clear_body),
            confirmLabel = stringResource(R.string.auto_record_clear),
            onDismiss = { confirmClear = false },
            onConfirm = {
                confirmClear = false
                viewModel.clearLearned()
            },
        )
    }
}

private enum class ServiceState { OFF, RUNNING, STOPPED }

private fun serviceState(context: Context): ServiceState = when {
    !PaymentAccessibilityService.isEnabled(context) -> ServiceState.OFF
    PaymentAccessibilityService.isRunning(context) -> ServiceState.RUNNING
    else -> ServiceState.STOPPED
}

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = modifier.padding(horizontal = 24.dp, vertical = 8.dp),
    )
}

/** 一次读到的页面：来自哪个 App、认出了什么，以及读到的每一行文字。 */
@Composable
private fun DiagnosticsEntry(entry: CaptureDiagnostics.Entry) {
    val parsed = entry.parsed
    val result = if (entry.error != null) {
        stringResource(R.string.auto_record_diagnostics_failed)
    } else if (parsed == null) {
        stringResource(R.string.auto_record_diagnostics_none)
    } else {
        val kind = stringResource(
            when (parsed.kind) {
                PageKind.PAYMENT_SUCCESS -> R.string.page_kind_success
                PageKind.BILL_DETAIL -> R.string.page_kind_detail
                PageKind.REFUND -> R.string.page_kind_refund
                PageKind.RECEIPT -> R.string.page_kind_receipt
            },
        )
        listOf(kind, MoneyFormatter.format(parsed.amount), parsed.merchant, parsed.method)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
    }
    TracklyCard(
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val origin = if (entry.source == CaptureSource.SCREENSHOT) {
                stringResource(R.string.auto_record_diagnostics_screenshot)
            } else {
                stringResource(appLabel(entry.app))
            }
            val duration = entry.durationMs?.let { " · $it ms" }.orEmpty()
            Text("$origin · $result$duration · ${diagnosticsTime(entry.at)}", style = MaterialTheme.typography.labelLarge)
            entry.outcome?.let { outcome ->
                Text(
                    stringResource(outcomeLabel(outcome)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            val mono = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace)
            entry.detail?.let { detail ->
                Text(detail, style = mono, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                entry.error ?: entry.lines.joinToString("\n"),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (entry.hiddenLines.isNotEmpty()) {
                Text(
                    entry.hiddenLines.joinToString("\n") { "(h) $it" },
                    style = mono,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            entry.windows?.let { windows ->
                Text("windows\n$windows", style = mono, color = MaterialTheme.colorScheme.outline)
            }
            entry.structure?.let { structure ->
                Text("tree\n$structure", style = mono, color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

/** 最近收到的页面事件：只有时间、事件类型和类名，新的在上面。 */
@Composable
private fun DiagnosticsEvents(events: List<CaptureDiagnostics.PageEvent>) {
    val state = stringResource(R.string.auto_record_diagnostics_event_state)
    val content = stringResource(R.string.auto_record_diagnostics_event_content)
    TracklyCard(
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.auto_record_diagnostics_events), style = MaterialTheme.typography.labelLarge)
            Text(
                events.joinToString("\n") { event ->
                    val kind = when (event.type) {
                        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> state
                        AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> content
                        else -> AccessibilityEvent.eventTypeToString(event.type).removePrefix("TYPE_")
                    }
                    val count = if (event.count > 1) " ×${event.count}" else ""
                    val source = event.source?.let { " [$it]" }.orEmpty()
                    "${diagnosticsTime(event.at)} w${event.windowId} $kind ${event.className}$count$source"
                },
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val diagnosticsTimeFormat = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")

private fun diagnosticsTime(at: Long): String =
    diagnosticsTimeFormat.format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))

private fun outcomeLabel(outcome: CaptureDiagnostics.Outcome): Int = when (outcome) {
    CaptureDiagnostics.Outcome.TOO_OLD -> R.string.auto_record_diagnostics_too_old
    CaptureDiagnostics.Outcome.REPEATED -> R.string.auto_record_diagnostics_repeated
    CaptureDiagnostics.Outcome.EXISTING -> R.string.auto_record_diagnostics_existing
    CaptureDiagnostics.Outcome.NOTIFIED -> R.string.auto_record_diagnostics_notified
    CaptureDiagnostics.Outcome.NO_PERMISSION -> R.string.auto_record_diagnostics_no_permission
}

/** 尽量直接打开系统里 Trackly 这一项的无障碍设置；不支持的系统退回到无障碍列表。 */
private fun Context.openAccessibilitySettings() {
    val component = ComponentName(this, PaymentAccessibilityService::class.java).flattenToString()
    val details = Intent(ACTION_ACCESSIBILITY_DETAILS_SETTINGS).putExtra(Intent.EXTRA_COMPONENT_NAME, component)
    if (!tryStart(details)) tryStart(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
}

private fun Context.openNotificationSettings() {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    if (!tryStart(intent)) openAppDetails()
}

private fun Context.openAppDetails() {
    tryStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
}

private fun Context.tryStart(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

/** Settings.ACTION_ACCESSIBILITY_DETAILS_SETTINGS（Android 12 加入）。用字符串避免低版本上的接口检查。 */
private const val ACTION_ACCESSIBILITY_DETAILS_SETTINGS = "android.settings.ACCESSIBILITY_DETAILS_SETTINGS"
