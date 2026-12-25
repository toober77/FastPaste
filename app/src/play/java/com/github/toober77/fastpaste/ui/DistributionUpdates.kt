package com.github.toober77.fastpaste.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.github.toober77.fastpaste.R

/**
 * Google Play distribution: no self-update. Stub entry points matching src/github, so the shared
 * main screen has no update check, no red dot, no 「檢查更新」 menu item and no update dialogs.
 */
internal const val SELF_UPDATE_ENABLED = false

class DistributionUpdateState

@Composable
fun rememberDistributionUpdateState(): DistributionUpdateState = DistributionUpdateState()

@Composable
fun DistributionUpdateEffect() {
    // No-op: never contacts the network.
}

@Composable
fun DistributionMoreIcon() {
    Icon(
        Icons.Outlined.MoreVert,
        contentDescription = stringResource(R.string.more_options)
    )
}

@Composable
fun DistributionUpdateMenuItem(state: DistributionUpdateState, closeMenu: () -> Unit) {
    // No-op: no menu item.
}

@Composable
fun DistributionUpdateDialogs(state: DistributionUpdateState) {
    // No-op: no dialogs.
}
