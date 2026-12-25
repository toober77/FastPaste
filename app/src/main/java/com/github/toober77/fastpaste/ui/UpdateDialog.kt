package com.github.toober77.fastpaste.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.toober77.fastpaste.CheckStatus
import com.github.toober77.fastpaste.DownloadState
import com.github.toober77.fastpaste.InstallState
import com.github.toober77.fastpaste.R
import com.github.toober77.fastpaste.UpdateLogic
import com.github.toober77.fastpaste.UpdateViewModel
import java.util.Locale

/** Small red dot used as a subtle "new version" hint. */
@Composable
fun UpdateDot(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(8.dp)
            .background(MaterialTheme.colorScheme.error, CircleShape)
    )
}

/** Trailing hint inside the ⋮ menu next to 「檢查更新」. */
@Composable
fun UpdateMenuHint(latestDisplay: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (latestDisplay != null) {
            Text(
                stringResource(R.string.update_menu_new, latestDisplay),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
        Badge(containerColor = MaterialTheme.colorScheme.error)
    }
}

private fun mb(n: Long) = String.format(Locale.US, "%.1f", n / 1048576.0)

/**
 * Update dialogs. Only composed when the user opened 「檢查更新」 (or while a user-started
 * download / install step is in progress).
 */
@Composable
fun UpdateDialogs(
    showUpdateDialog: Boolean,
    onDismissUpdateDialog: () -> Unit,
    vm: UpdateViewModel = viewModel(),
) {
    val context = LocalContext.current
    val check by vm.check.collectAsStateWithLifecycle()
    val download by vm.download.collectAsStateWithLifecycle()
    val install by vm.install.collectAsStateWithLifecycle()

    // Back from the "install unknown apps" settings screen: continue if it is now allowed.
    LifecycleResumeEffect(vm) {
        vm.onResume()
        onPauseOrDispose { }
    }

    val dl = download
    if (dl is DownloadState.Running) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text(stringResource(R.string.update_downloading, "v" + UpdateLogic.stripV(dl.tag))) },
            text = {
                Column {
                    if (dl.total > 0) {
                        val frac = (dl.read.toFloat() / dl.total).coerceIn(0f, 1f)
                        LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.update_progress_known, mb(dl.read), mb(dl.total), (frac * 100).toInt()),
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.update_progress_unknown, mb(dl.read)), style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.cancelDownload() }) { Text(stringResource(R.string.cancel)) }
            }
        )
        return
    }
    if (dl == DownloadState.Failed) {
        AlertDialog(
            onDismissRequest = { vm.dismissDownloadError() },
            title = { Text(stringResource(R.string.update_download_failed_title)) },
            text = { Text(stringResource(R.string.update_download_failed)) },
            confirmButton = {
                TextButton(onClick = { vm.dismissDownloadError(); vm.startDownload() }) {
                    Text(stringResource(R.string.update_retry))
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissDownloadError() }) { Text(stringResource(R.string.close)) }
            }
        )
        return
    }
    when (val ins = install) {
        is InstallState.NeedsPermission -> {
            AlertDialog(
                onDismissRequest = { vm.cancelPermissionGuide() },
                title = { Text(stringResource(R.string.update_perm_title)) },
                text = { Text(stringResource(R.string.update_perm_msg)) },
                confirmButton = {
                    TextButton(onClick = {
                        try {
                            context.startActivity(vm.unknownSourcesSettingsIntent())
                        } catch (_: ActivityNotFoundException) {
                            try {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } catch (_: ActivityNotFoundException) {
                            }
                        }
                    }) { Text(stringResource(R.string.update_perm_open)) }
                },
                dismissButton = {
                    TextButton(onClick = { vm.cancelPermissionGuide() }) { Text(stringResource(R.string.cancel)) }
                }
            )
            return
        }
        InstallState.Failed -> {
            AlertDialog(
                onDismissRequest = { vm.dismissInstallError() },
                text = { Text(stringResource(R.string.update_install_failed)) },
                confirmButton = {
                    TextButton(onClick = { vm.dismissInstallError() }) { Text(stringResource(R.string.close)) }
                }
            )
            return
        }
        InstallState.None -> Unit
    }

    if (!showUpdateDialog) return

    val release = check.release
    val newer = release != null && UpdateLogic.isNewer(release.tag, vm.currentVersion)
    AlertDialog(
        onDismissRequest = onDismissUpdateDialog,
        title = { Text(stringResource(R.string.update_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.update_current, "v" + UpdateLogic.stripV(vm.currentVersion)))
                if (release != null) {
                    Text(stringResource(R.string.update_latest, release.display))
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (check.status == CheckStatus.CHECKING) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    }
                    val statusText = when (check.status) {
                        CheckStatus.CHECKING -> stringResource(R.string.update_checking)
                        CheckStatus.UP_TO_DATE -> stringResource(R.string.update_up_to_date)
                        CheckStatus.UPDATE_AVAILABLE -> stringResource(R.string.update_available, release?.display ?: "")
                        CheckStatus.FAILED -> stringResource(R.string.update_failed)
                        CheckStatus.IDLE -> if (release == null) stringResource(R.string.update_not_checked) else null
                    }
                    if (statusText != null) {
                        Text(
                            statusText,
                            color = when (check.status) {
                                CheckStatus.FAILED -> MaterialTheme.colorScheme.error
                                CheckStatus.UPDATE_AVAILABLE -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                if (newer && release != null && release.notes.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.update_notes), style = MaterialTheme.typography.labelLarge)
                    Text(
                        release.notes,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                if (newer && release?.apkUrl == null) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.update_no_apk), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            if (newer && release?.apkUrl != null) {
                TextButton(onClick = {
                    onDismissUpdateDialog()
                    vm.startDownload()
                }) { Text(stringResource(R.string.update_download_install)) }
            } else {
                TextButton(onClick = onDismissUpdateDialog) { Text(stringResource(R.string.close)) }
            }
        },
        dismissButton = {
            Row {
                if (newer && release?.apkUrl != null) {
                    TextButton(onClick = onDismissUpdateDialog) { Text(stringResource(R.string.close)) }
                }
                TextButton(
                    onClick = { vm.manualCheck() },
                    enabled = check.status != CheckStatus.CHECKING
                ) { Text(stringResource(R.string.update_check)) }
            }
        }
    )
}
