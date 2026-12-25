package com.github.toober77.fastpaste

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Running(val tag: String, val read: Long, val total: Long) : DownloadState
    data object Failed : DownloadState
}

/** Install step after a successful download. */
sealed interface InstallState {
    data object None : InstallState
    /** APK downloaded but "install unknown apps" is not allowed for FastPaste yet. */
    data class NeedsPermission(val apkPath: String) : InstallState
    data object Failed : InstallState
}

/**
 * Drives the update UI of the main screen. Never shows anything by itself: the dialog is only
 * opened by the user tapping 「檢查更新」.
 */
class UpdateViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Application get() = getApplication()

    val currentVersion: String = UpdateChecker.currentVersion(app)

    private val _hasUpdate = MutableStateFlow(false)
    /** True when the cached latest release is newer than this build (drives the red dot). */
    val hasUpdate: StateFlow<Boolean> = _hasUpdate.asStateFlow()

    private val _check = MutableStateFlow(UpdateStateMachine.fromCache(UpdateChecker.cached(app), currentVersion))
    val check: StateFlow<UpdateCheckState> = _check.asStateFlow()

    private val _download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val download: StateFlow<DownloadState> = _download.asStateFlow()

    private val _install = MutableStateFlow<InstallState>(InstallState.None)
    val install: StateFlow<InstallState> = _install.asStateFlow()

    private var downloadJob: Job? = null
    private var downloadHandle: UpdateChecker.DownloadHandle? = null
    private var autoStarted = false

    init {
        refreshBadge()
        // Came back from the unknown-sources settings after the process was recreated.
        UpdateChecker.pendingApk(app)?.let { _install.value = InstallState.NeedsPermission(it.absolutePath) }
    }

    private fun refreshBadge() {
        _hasUpdate.value = UpdateLogic.isNewer(UpdateChecker.cached(ctx)?.tag, currentVersion)
    }

    /** Called when the main screen opens. Silent, throttled to once per 24h, never shows UI. */
    fun autoCheck() {
        if (autoStarted) return
        autoStarted = true
        viewModelScope.launch(Dispatchers.IO) {
            UpdateChecker.autoCheck(ctx)
            withContext(Dispatchers.Main) {
                refreshBadge()
                if (_check.value.status != CheckStatus.CHECKING) {
                    _check.value = UpdateStateMachine.fromCache(UpdateChecker.cached(ctx), currentVersion)
                }
            }
        }
    }

    /** Dialog opened by the user: show cached info. */
    fun onDialogOpened() {
        if (_check.value.status != CheckStatus.CHECKING) {
            val cached = UpdateChecker.cached(ctx)
            val cur = _check.value
            // Keep an explicit manual result (e.g. FAILED) only if it is still relevant.
            if (cur.status == CheckStatus.IDLE || cur.release != cached) {
                _check.value = UpdateStateMachine.fromCache(cached, currentVersion)
            }
        }
    }

    /** Manual 「檢查更新」: bypasses the 24h throttle and reports the outcome. */
    fun manualCheck() {
        if (_check.value.status == CheckStatus.CHECKING) return
        _check.value = UpdateStateMachine.reduce(_check.value, UpdateCheckEvent.Started, currentVersion)
        viewModelScope.launch(Dispatchers.IO) {
            val event = try {
                UpdateCheckEvent.Succeeded(UpdateChecker.manualCheck(ctx))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                UpdateCheckEvent.Failed
            }
            withContext(Dispatchers.Main) {
                _check.value = UpdateStateMachine.reduce(_check.value, event, currentVersion)
                refreshBadge()
            }
        }
    }

    fun startDownload() {
        val r = _check.value.release ?: UpdateChecker.cached(ctx) ?: return
        val url = r.apkUrl ?: return
        if (downloadJob?.isActive == true) return
        _install.value = InstallState.None
        // Reuse an already downloaded copy of the same version.
        UpdateChecker.downloadedApk(ctx, r.tag)?.let { installOrAsk(it); return }
        val handle = UpdateChecker.DownloadHandle()
        downloadHandle = handle
        _download.value = DownloadState.Running(r.tag, 0, r.apkSize)
        downloadJob = viewModelScope.launch(Dispatchers.IO) {
            var lastUi = 0L
            try {
                val f = UpdateChecker.downloadApk(ctx, url, r.tag, handle) { read, total ->
                    val now = System.currentTimeMillis()
                    if (now - lastUi >= 100 || (total > 0 && read >= total)) {
                        lastUi = now
                        _download.value = DownloadState.Running(r.tag, read, if (total > 0) total else r.apkSize)
                    }
                }
                withContext(Dispatchers.Main) {
                    _download.value = DownloadState.Idle
                    installOrAsk(f)
                }
            } catch (e: CancellationException) {
                _download.value = DownloadState.Idle
                throw e
            } catch (_: DownloadCancelledException) {
                _download.value = DownloadState.Idle
            } catch (_: Exception) {
                _download.value = if (handle.cancelled) DownloadState.Idle else DownloadState.Failed
            }
        }
    }

    fun cancelDownload() {
        downloadHandle?.cancel()
        downloadJob?.cancel()
        _download.value = DownloadState.Idle
    }

    fun dismissDownloadError() {
        if (_download.value == DownloadState.Failed) _download.value = DownloadState.Idle
    }

    private fun canInstall(): Boolean = try {
        ctx.packageManager.canRequestPackageInstalls()
    } catch (_: Exception) {
        false
    }

    private fun installOrAsk(f: File) {
        if (!f.isFile) return
        if (canInstall()) {
            UpdateChecker.setPendingApk(ctx, null)
            _install.value = InstallState.None
            launchInstaller(f)
        } else {
            UpdateChecker.setPendingApk(ctx, f)
            _install.value = InstallState.NeedsPermission(f.absolutePath)
        }
    }

    /** User tapped 「前往設定」 in the unknown-sources guide. */
    fun unknownSourcesSettingsIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun cancelPermissionGuide() {
        UpdateChecker.setPendingApk(ctx, null)
        _install.value = InstallState.None
    }

    fun dismissInstallError() {
        if (_install.value == InstallState.Failed) _install.value = InstallState.None
    }

    /** Main screen resumed (e.g. back from settings): continue the install if now allowed. */
    fun onResume() {
        val pending = UpdateChecker.pendingApk(ctx)
        if (pending == null) {
            if (_install.value is InstallState.NeedsPermission) _install.value = InstallState.None
            return
        }
        if (canInstall()) {
            UpdateChecker.setPendingApk(ctx, null)
            _install.value = InstallState.None
            launchInstaller(pending)
        } else {
            _install.value = InstallState.NeedsPermission(pending.absolutePath)
        }
    }

    private fun launchInstaller(f: File) {
        try {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
        } catch (_: Exception) {
            _install.value = InstallState.Failed
        }
    }
}
