package com.github.toober77.fastpaste

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Latest GitHub release, as cached locally. */
data class ReleaseInfo(
    val tag: String,
    val apkUrl: String?,
    val apkSize: Long = -1L,
    val notes: String = "",
    val pageUrl: String? = null,
) {
    /** Display version, always with a leading "v" (e.g. v1.2). */
    val display: String get() = "v" + UpdateLogic.stripV(tag)
}

@Serializable
internal data class GithubReleaseDto(
    @SerialName("tag_name") val tagName: String? = null,
    @SerialName("html_url") val htmlUrl: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GithubAssetDto> = emptyList(),
)

@Serializable
internal data class GithubAssetDto(
    val name: String? = null,
    @SerialName("browser_download_url") val browserDownloadUrl: String? = null,
    val size: Long = -1L,
)

/** Pure update-check logic (no Android dependencies) so it can be unit tested on the JVM. */
object UpdateLogic {
    const val DAY_MS = 24L * 60 * 60 * 1000
    const val MAX_NOTES_CHARS = 1500

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun stripV(s: String): String = s.trim().let {
        if (it.startsWith("v") || it.startsWith("V")) it.substring(1).trim() else it
    }

    /**
     * Splits "v1.2", "1.2.3", "1.2.3-beta" into numeric parts. Returns null if it isn't a
     * dotted numeric version.
     */
    fun parseVersion(s: String?): List<Long>? {
        if (s == null) return null
        val core = stripV(s).substringBefore('-').substringBefore('+').trim()
        if (core.isEmpty()) return null
        val parts = core.split('.')
        if (parts.size > 4) return null
        return parts.map { p ->
            if (p.isEmpty() || p.length > 9 || !p.all { it in '0'..'9' }) return null
            p.toLong()
        }
    }

    /**
     * Numeric comparison; missing parts count as 0, so 1.2 == 1.2.0 and 1.10 > 1.2.
     * If either side can't be parsed the result is 0 (never claims "newer" by accident).
     */
    fun compareVersions(a: String?, b: String?): Int {
        val pa = parseVersion(a) ?: return 0
        val pb = parseVersion(b) ?: return 0
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0L }
            val y = pb.getOrElse(i) { 0L }
            if (x != y) return if (x > y) 1 else -1
        }
        return 0
    }

    fun isNewer(latest: String?, current: String?): Boolean =
        parseVersion(latest) != null && parseVersion(current) != null && compareVersions(latest, current) > 0

    /**
     * 24h throttle for the silent check. Never checked (or clock moved backwards) -> check.
     */
    fun shouldAutoCheck(lastCheckMs: Long, nowMs: Long, intervalMs: Long = DAY_MS): Boolean {
        if (lastCheckMs <= 0L) return true
        if (nowMs < lastCheckMs) return true
        return nowMs - lastCheckMs >= intervalMs
    }

    /**
     * Parses the GitHub "releases/latest" JSON. Returns null for malformed JSON, a missing or
     * non-numeric tag, or drafts/prereleases. A release without an .apk asset is still returned
     * (apkUrl == null) so the version can be shown.
     *
     * APK selection: assets whose file name ends with ".apk" (case-insensitive) and whose URL is
     * https; if several, prefer one whose name starts with "FastPaste".
     */
    fun parseRelease(text: String?): ReleaseInfo? {
        if (text.isNullOrBlank()) return null
        val dto = try {
            json.decodeFromString(GithubReleaseDto.serializer(), text)
        } catch (_: Exception) {
            return null
        }
        if (dto.draft || dto.prerelease) return null
        val tag = dto.tagName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (parseVersion(tag) == null) return null
        val apks = dto.assets.filter { a ->
            val url = a.browserDownloadUrl ?: return@filter false
            if (!url.startsWith("https://")) return@filter false
            val name = a.name ?: url.substringAfterLast('/').substringBefore('?')
            name.endsWith(".apk", ignoreCase = true)
        }
        val apk = apks.firstOrNull { (it.name ?: it.browserDownloadUrl!!.substringAfterLast('/')).startsWith("FastPaste", ignoreCase = true) }
            ?: apks.firstOrNull()
        return ReleaseInfo(
            tag = tag,
            apkUrl = apk?.browserDownloadUrl,
            apkSize = apk?.size ?: -1L,
            notes = dto.body.orEmpty().trim().take(MAX_NOTES_CHARS),
            pageUrl = dto.htmlUrl?.takeIf { it.startsWith("https://") },
        )
    }
}

/** Result of the last (manual or silent) check, as shown in the update dialog. */
enum class CheckStatus { IDLE, CHECKING, UP_TO_DATE, UPDATE_AVAILABLE, FAILED }

data class UpdateCheckState(
    val status: CheckStatus = CheckStatus.IDLE,
    val release: ReleaseInfo? = null,
)

sealed interface UpdateCheckEvent {
    data object Started : UpdateCheckEvent
    data class Succeeded(val release: ReleaseInfo) : UpdateCheckEvent
    data object Failed : UpdateCheckEvent
    /** Silent check skipped because of the 24h throttle, or silent failure: keep what we had. */
    data object Unchanged : UpdateCheckEvent
}

/** State transitions of the update checker. */
object UpdateStateMachine {
    fun reduce(state: UpdateCheckState, event: UpdateCheckEvent, currentVersion: String): UpdateCheckState =
        when (event) {
            UpdateCheckEvent.Started -> state.copy(status = CheckStatus.CHECKING)
            is UpdateCheckEvent.Succeeded -> UpdateCheckState(
                status = if (UpdateLogic.isNewer(event.release.tag, currentVersion)) CheckStatus.UPDATE_AVAILABLE
                else CheckStatus.UP_TO_DATE,
                release = event.release,
            )
            UpdateCheckEvent.Failed -> state.copy(status = CheckStatus.FAILED)
            UpdateCheckEvent.Unchanged -> state
        }

    /** Initial dialog state from the cached release (no network). */
    fun fromCache(cached: ReleaseInfo?, currentVersion: String): UpdateCheckState = when {
        cached == null -> UpdateCheckState(CheckStatus.IDLE, null)
        UpdateLogic.isNewer(cached.tag, currentVersion) -> UpdateCheckState(CheckStatus.UPDATE_AVAILABLE, cached)
        else -> UpdateCheckState(CheckStatus.IDLE, cached)
    }
}
