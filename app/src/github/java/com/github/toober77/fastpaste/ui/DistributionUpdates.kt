package com.github.toober77.fastpaste.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.toober77.fastpaste.R
import com.github.toober77.fastpaste.UpdateLogic
import com.github.toober77.fastpaste.UpdateViewModel

/**
 * GitHub distribution: GitHub Releases update check (same behaviour as v1.2).
 * src/main only talks to these entry points; src/play provides no-op versions with the same names.
 */

/** Whether the user-opened 「檢查更新」 dialog is showing (survives rotation / process death). */
class DistributionUpdateState(val dialogOpen: MutableState<Boolean>)

@Composable
fun rememberDistributionUpdateState(): DistributionUpdateState =
    DistributionUpdateState(rememberSaveable { mutableStateOf(false) })

/** Silent update check: main screen only (never from the Quick Settings dialog or widget),
 *  at most once per 24h, failures ignored, never shows a popup. */
@Composable
fun DistributionUpdateEffect() {
    val updateViewModel: UpdateViewModel = viewModel()
    LaunchedEffect(updateViewModel) { updateViewModel.autoCheck() }
}

/** The ⋮ icon, with a small red dot when a newer release is known. */
@Composable
fun DistributionMoreIcon() {
    val updateViewModel: UpdateViewModel = viewModel()
    val hasUpdate by updateViewModel.hasUpdate.collectAsStateWithLifecycle()
    Box {
        Icon(
            Icons.Outlined.MoreVert,
            contentDescription = stringResource(
                if (hasUpdate) R.string.more_options_update else R.string.more_options
            )
        )
        if (hasUpdate) {
            UpdateDot(Modifier.align(Alignment.TopEnd))
        }
    }
}

/** 「檢查更新」 item at the end of the ⋮ menu. [closeMenu] closes the menu before opening the dialog. */
@Composable
fun DistributionUpdateMenuItem(state: DistributionUpdateState, closeMenu: () -> Unit) {
    val updateViewModel: UpdateViewModel = viewModel()
    val hasUpdate by updateViewModel.hasUpdate.collectAsStateWithLifecycle()
    val updateCheck by updateViewModel.check.collectAsStateWithLifecycle()
    DropdownMenuItem(
        text = { Text(stringResource(R.string.update_check)) },
        leadingIcon = { Icon(Icons.Outlined.SystemUpdate, contentDescription = null) },
        trailingIcon = {
            if (hasUpdate) {
                val latest = updateCheck.release?.tag?.let { "v" + UpdateLogic.stripV(it) }
                UpdateMenuHint(latest)
            }
        },
        onClick = {
            closeMenu()
            updateViewModel.onDialogOpened()
            state.dialogOpen.value = true
        }
    )
}

/** Hosts the update / download / install-permission dialogs. Nothing appears unless the user
 *  tapped 「檢查更新」 or started a download. */
@Composable
fun DistributionUpdateDialogs(state: DistributionUpdateState) {
    val updateViewModel: UpdateViewModel = viewModel()
    UpdateDialogs(
        showUpdateDialog = state.dialogOpen.value,
        onDismissUpdateDialog = { state.dialogOpen.value = false },
        vm = updateViewModel
    )
}
