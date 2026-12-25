package com.github.toober77.fastpaste

import android.content.Context
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class DownloadCancelledException : IOException("cancelled")

/**
 * Non-intrusive GitHub Releases update check.
 * Silent checks run at most once per 24h and fail quietly; nothing here ever shows UI.
 */
object UpdateChecker {
    const val LATEST_URL = "https://api.github.com/repos/toober77/FastPaste/releases/latest"
    private const val PREFS = "update_check"
    private const val KEY_LAST_AUTO = "last_auto_check_ms"
    private const val KEY_TAG = "cached_tag"
    private const val KEY_APK_URL = "cached_apk_url"
    private const val KEY_APK_SIZE = "cached_apk_size"
    private const val KEY_NOTES = "cached_notes"
    private const val KEY_PAGE = "cached_page"
    private const val KEY_PENDING_APK = "pending_install_apk"
    private const val TIMEOUT_MS = 9_000
    private const val MAX_JSON_CHARS = 512 * 1024

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun userAgent(ctx: Context) = "FastPaste/" + currentVersion(ctx)

    fun currentVersion(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
    } catch (_: Exception) {
        "?"
    }

    // ---------------- cache ----------------

    fun lastAutoCheckMs(ctx: Context): Long = prefs(ctx).getLong(KEY_LAST_AUTO, 0L)

    fun cached(ctx: Context): ReleaseInfo? {
        val p = prefs(ctx)
        val tag = p.getString(KEY_TAG, null) ?: return null
        return ReleaseInfo(
            tag = tag,
            apkUrl = p.getString(KEY_APK_URL, null),
            apkSize = p.getLong(KEY_APK_SIZE, -1L),
            notes = p.getString(KEY_NOTES, "").orEmpty(),
            pageUrl = p.getString(KEY_PAGE, null),
        )
    }

    private fun cache(ctx: Context, r: ReleaseInfo) {
        prefs(ctx).edit()
            .putString(KEY_TAG, r.tag)
            .putString(KEY_APK_URL, r.apkUrl)
            .putLong(KEY_APK_SIZE, r.apkSize)
            .putString(KEY_NOTES, r.notes)
            .putString(KEY_PAGE, r.pageUrl)
            .apply()
    }

    fun hasUpdate(ctx: Context): Boolean = UpdateLogic.isNewer(cached(ctx)?.tag, currentVersion(ctx))

    // ---------------- pending install (waiting for "unknown sources" permission) ----------------

    fun pendingApk(ctx: Context): File? =
        prefs(ctx).getString(KEY_PENDING_APK, null)?.let { File(it) }?.takeIf { it.isFile }

    fun setPendingApk(ctx: Context, f: File?) {
        prefs(ctx).edit().apply {
            if (f == null) remove(KEY_PENDING_APK) else putString(KEY_PENDING_APK, f.absolutePath)
        }.apply()
    }

    // ---------------- network ----------------

    /** Fetches the latest release; throws on network / HTTP / parse errors. */
    fun fetchLatest(ctx: Context): ReleaseInfo {
        val c = URL(LATEST_URL).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = TIMEOUT_MS
            c.readTimeout = TIMEOUT_MS
            c.instanceFollowRedirects = true
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", userAgent(ctx))
            val code = c.responseCode
            if (code != 200) throw IOException("HTTP $code")
            val text = c.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val sb = StringBuilder()
                val buf = CharArray(8192)
                while (true) {
                    val n = reader.read(buf)
                    if (n < 0) break
                    sb.append(buf, 0, n)
                    if (sb.length > MAX_JSON_CHARS) throw IOException("response too large")
                }
                sb.toString()
            }
            return UpdateLogic.parseRelease(text) ?: throw IOException("bad release json")
        } finally {
            c.disconnect()
        }
    }

    private val lock = Any()

    /**
     * Silent background check (call on a background thread from the main screen only).
     * Throttled to once per 24h; the attempt time is recorded even on failure so an offline
     * device doesn't retry on every launch. Failures are swallowed.
     * Returns the cached release afterwards (possibly unchanged).
     */
    fun autoCheck(ctx: Context, now: Long = System.currentTimeMillis()): ReleaseInfo? {
        synchronized(lock) {
            if (!UpdateLogic.shouldAutoCheck(lastAutoCheckMs(ctx), now)) return cached(ctx)
            prefs(ctx).edit().putLong(KEY_LAST_AUTO, now).apply()
            try {
                cache(ctx, fetchLatest(ctx))
            } catch (_: Exception) {
                // silent
            } catch (_: OutOfMemoryError) {
                // silent
            }
            return cached(ctx)
        }
    }

    /** Manual check: ignores the throttle and lets the caller report errors. */
    fun manualCheck(ctx: Context): ReleaseInfo {
        val r = fetchLatest(ctx)
        synchronized(lock) {
            cache(ctx, r)
            prefs(ctx).edit().putLong(KEY_LAST_AUTO, System.currentTimeMillis()).apply()
        }
        return r
    }

    // ---------------- APK download ----------------

    fun updatesDir(ctx: Context) = File(ctx.cacheDir, "updates").apply { mkdirs() }

    fun apkFileName(tag: String) = "FastPaste-v" + UpdateLogic.stripV(tag).replace(Regex("[^A-Za-z0-9._-]"), "_") + ".apk"

    fun downloadedApk(ctx: Context, tag: String): File? =
        File(updatesDir(ctx), apkFileName(tag)).takeIf { it.isFile && it.length() > 0 }

    /** Lets the UI abort a blocking download by disconnecting the connection. */
    class DownloadHandle {
        @Volatile var cancelled = false
            private set
        @Volatile private var conn: HttpURLConnection? = null

        fun cancel() {
            cancelled = true
            try { conn?.disconnect() } catch (_: Exception) {}
        }

        internal fun attach(c: HttpURLConnection?) {
            conn = c
            if (cancelled) try { c?.disconnect() } catch (_: Exception) {}
        }

        internal fun checkCancelled() {
            if (cancelled) throw DownloadCancelledException()
        }
    }

    /**
     * Downloads the APK into cacheDir/updates/. Old files are removed first; data is written to a
     * .part file and renamed on success. [onProgress] receives (bytesRead, total or -1).
     */
    fun downloadApk(
        ctx: Context,
        url: String,
        tag: String,
        handle: DownloadHandle,
        onProgress: (Long, Long) -> Unit,
    ): File {
        if (!url.startsWith("https://")) throw IOException("insecure url")
        val dir = updatesDir(ctx)
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, apkFileName(tag))
        val part = File(dir, target.name + ".part")
        try {
            var u = url
            var hops = 0
            var c: HttpURLConnection
            while (true) {
                handle.checkCancelled()
                c = URL(u).openConnection() as HttpURLConnection
                handle.attach(c)
                c.connectTimeout = 15_000
                c.readTimeout = 30_000
                c.instanceFollowRedirects = false
                c.setRequestProperty("User-Agent", userAgent(ctx))
                val code = c.responseCode
                if (code in 300..399 && hops < 5) {
                    val loc = c.getHeaderField("Location") ?: throw IOException("redirect without location")
                    c.disconnect()
                    val next = URL(URL(u), loc)
                    if (next.protocol != "https") throw IOException("insecure redirect")
                    u = next.toString()
                    hops++
                    continue
                }
                if (code != 200) throw IOException("HTTP $code")
                break
            }
            val total = c.contentLengthLong
            var read = 0L
            onProgress(0, total)
            c.inputStream.use { inp ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        handle.checkCancelled()
                        val n = inp.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        read += n
                        onProgress(read, total)
                    }
                }
            }
            handle.checkCancelled()
            if (total > 0 && read != total) throw IOException("incomplete download")
            if (read <= 0) throw IOException("empty download")
            if (!part.renameTo(target)) throw IOException("rename failed")
            return target
        } catch (e: Throwable) {
            part.delete()
            if (handle.cancelled) throw DownloadCancelledException()
            throw e
        } finally {
            handle.attach(null)
        }
    }
}
