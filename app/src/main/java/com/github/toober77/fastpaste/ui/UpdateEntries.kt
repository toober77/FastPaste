package com.github.toober77.fastpaste.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Badge
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.github.toober77.appupdater.ReleaseNotes
import com.github.toober77.appupdater.Updater
import com.github.toober77.fastpaste.R

/**
 * Update entry points backed by the shared AppUpdater library.
 * The main screen code is identical for both flavors; whether the update check UI is shown is
 * decided by the flavor resource [R.bool.show_update_check] (github: true, play: false).
 * The library never pops a dialog by itself; dialogs only appear after the user taps an entry.
 */

/** Update state for the main screen: cached result first, then a quiet check (at most once a day). */
class UpdateEntryState {
    var hasUpdate by mutableStateOf(false)
        internal set
    var latestVersion by mutableStateOf<String?>(null)
        internal set
}

@Composable
fun rememberUpdateEntryState(): UpdateEntryState {
    val context = LocalContext.current
    val enabled = booleanResource(R.bool.show_update_check)
    val state = remember { UpdateEntryState() }
    if (enabled) {
        val updater = remember { Updater.get(context) }
        fun refresh() {
            state.hasUpdate = updater.hasUpdate()
            state.latestVersion = updater.cachedUpdateInfo()?.latestVersion
        }
        // Silent check: main screen only (never from the Quick Settings dialog or widget),
        // at most once per 24h, failures ignored, never shows a popup.
        LaunchedEffect(updater) {
            refresh()
            updater.checkQuietly {
                refresh()
            }
        }
        // After returning from the update dialog, follow the latest cached result.
        LifecycleResumeEffect(updater) {
            refresh()
            onPauseOrDispose { }
        }
    }
    return state
}

/** The ⋮ icon, with a small red dot when a newer version is known (github flavor only). */
@Composable
fun UpdateMoreIcon(state: UpdateEntryState) {
    val showDot = booleanResource(R.bool.show_update_check) && state.hasUpdate
    Box {
        Icon(
            Icons.Outlined.MoreVert,
            contentDescription = stringResource(
                if (showDot) R.string.more_options_update else R.string.more_options
            )
        )
        if (showDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(8.dp)
                    .background(MaterialTheme.colorScheme.error, CircleShape)
            )
        }
    }
}

/** 「檢查更新」 item in the ⋮ menu (github flavor only). Opens the AppUpdater default dialog. */
@Composable
fun UpdateCheckMenuItem(state: UpdateEntryState, closeMenu: () -> Unit) {
    if (!booleanResource(R.bool.show_update_check)) return
    val context = LocalContext.current
    DropdownMenuItem(
        text = { Text(stringResource(R.string.update_check)) },
        leadingIcon = { Icon(Icons.Outlined.SystemUpdate, contentDescription = null) },
        trailingIcon = {
            if (state.hasUpdate) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.latestVersion?.let {
                        Text(
                            stringResource(R.string.update_menu_new, it),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Badge(containerColor = MaterialTheme.colorScheme.error)
                }
            }
        },
        onClick = {
            closeMenu()
            context.findActivity()?.let { Updater.get(it).showDialog(it) }
        }
    )
}

/** 「查看更新說明」 item in the ⋮ menu (both flavors). Shows the bundled release notes. */
@Composable
fun ReleaseNotesMenuItem(closeMenu: () -> Unit) {
    val context = LocalContext.current
    DropdownMenuItem(
        text = { Text(stringResource(R.string.view_release_notes)) },
        leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
        onClick = {
            closeMenu()
            context.findActivity()?.let { ReleaseNotes.show(it, R.string.release_notes) }
        }
    )
}

/** Compose's LocalContext may be a ContextWrapper; walk up to the hosting Activity. */
internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
