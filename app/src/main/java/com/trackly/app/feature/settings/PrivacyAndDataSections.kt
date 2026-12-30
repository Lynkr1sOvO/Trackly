package com.trackly.app.feature.settings

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackly.app.R
import com.trackly.app.core.designsystem.component.SectionHeader
import com.trackly.app.core.designsystem.component.rememberDateFormatter
import com.trackly.app.core.designsystem.theme.TracklyMotion
import com.trackly.app.core.model.AppSettings
import com.trackly.app.core.model.LockTimeout
import com.trackly.app.feature.lock.LocalAuthenticator
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** “我的”页中的隐私与数据两组设置。 */
@Composable
fun PrivacyAndDataSections(settings: AppSettings, viewModel: SettingsViewModel) {
    val authenticator = LocalAuthenticator.current
    var showTimeoutDialog by rememberSaveable { mutableStateOf(false) }
    val pendingRestore by viewModel.pendingRestore.collectAsStateWithLifecycle()
    val enableTitle = stringResource(R.string.lock_enable_title)

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let(viewModel::exportBackup)
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(viewModel::readBackup)
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        it?.let(viewModel::exportCsv)
    }

    Column {
        SectionHeader(stringResource(R.string.settings_section_privacy))
        SettingsGroup {
            SettingsSwitchItem(
                icon = Icons.Rounded.Lock,
                title = stringResource(R.string.settings_app_lock),
                subtitle = stringResource(R.string.settings_app_lock_desc),
                checked = settings.appLockEnabled,
                onCheckedChange = { enable ->
                    // 开启和关闭都需要先验证身份
                    if (authenticator == null || !authenticator.isAvailable()) {
                        viewModel.reportLockUnavailable()
                    } else {
                        authenticator.authenticate(enableTitle, null) { viewModel.setAppLock(enable) }
                    }
                },
            )
            AnimatedVisibility(
                visible = settings.appLockEnabled,
                enter = fadeIn() + expandVertically(TracklyMotion.size),
                exit = fadeOut() + shrinkVertically(TracklyMotion.size),
            ) {
                Column {
                    SettingsDivider()
                    SettingsItem(
                        icon = Icons.Rounded.Timer,
                        title = stringResource(R.string.settings_lock_timeout),
                        value = stringResource(settings.lockTimeout.labelRes()),
                        onClick = { showTimeoutDialog = true },
                    )
                }
            }
            SettingsDivider()
            SettingsSwitchItem(
                icon = Icons.Rounded.VisibilityOff,
                title = stringResource(R.string.settings_hide_recents),
                subtitle = stringResource(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        R.string.settings_hide_recents_desc
                    } else {
                        R.string.settings_hide_recents_desc_legacy
                    },
                ),
                checked = settings.hideInRecents,
                onCheckedChange = viewModel::setHideInRecents,
            )
        }

        SectionHeader(stringResource(R.string.settings_section_data))
        SettingsGroup {
            SettingsItem(
                icon = Icons.Rounded.Backup,
                title = stringResource(R.string.settings_export_backup),
                subtitle = stringResource(R.string.settings_export_backup_desc),
                onClick = {
                    viewModel.beforeExternalPicker()
                    exportLauncher.launch("trackly-backup-${fileStamp()}.json")
                },
            )
            SettingsDivider()
            SettingsItem(
                icon = Icons.Rounded.Restore,
                title = stringResource(R.string.settings_restore_backup),
                subtitle = stringResource(R.string.settings_restore_backup_desc),
                onClick = {
                    viewModel.beforeExternalPicker()
                    restoreLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                },
            )
            SettingsDivider()
            SettingsItem(
                icon = Icons.Rounded.TableChart,
                title = stringResource(R.string.settings_export_csv),
                subtitle = stringResource(R.string.settings_export_csv_desc),
                onClick = {
                    viewModel.beforeExternalPicker()
                    csvLauncher.launch("trackly-records-${fileStamp()}.csv")
                },
            )
        }
    }

    if (showTimeoutDialog) {
        ChoiceDialog(
            title = stringResource(R.string.settings_lock_timeout),
            options = LockTimeout.entries,
            selected = settings.lockTimeout,
            label = { stringResource(it.labelRes()) },
            onDismiss = { showTimeoutDialog = false },
            onSelect = {
                viewModel.setLockTimeout(it)
                showTimeoutDialog = false
            },
        )
    }

    pendingRestore?.let { backup ->
        val formatter = rememberDateFormatter(R.string.pattern_date_time)
        val exportedAt = Instant.ofEpochMilli(backup.exportedAt).atZone(ZoneId.systemDefault()).format(formatter)
        AlertDialog(
            onDismissRequest = viewModel::cancelRestore,
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.restore_confirm_body,
                        exportedAt,
                        backup.accounts.size,
                        backup.categories.size,
                        backup.transactions.size,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmRestore) {
                    Text(stringResource(R.string.restore_action), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelRestore) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

private fun fileStamp(): String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))

fun LockTimeout.labelRes(): Int = when (this) {
    LockTimeout.IMMEDIATE -> R.string.lock_immediate
    LockTimeout.ONE_MINUTE -> R.string.lock_1min
    LockTimeout.FIVE_MINUTES -> R.string.lock_5min
}
