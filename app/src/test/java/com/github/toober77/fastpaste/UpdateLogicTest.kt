package com.github.toober77.fastpaste

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateLogicTest {

    // ---------------- version comparison ----------------

    @Test fun compare_ignoresLeadingV() {
        assertEquals(0, UpdateLogic.compareVersions("v1.2", "1.2"))
        assertEquals(0, UpdateLogic.compareVersions("V1.2", "v1.2"))
        assertFalse(UpdateLogic.isNewer("v1.1", "1.1"))
        assertTrue(UpdateLogic.isNewer("v1.2", "1.1"))
    }

    @Test fun compare_isNumericNotLexical() {
        assertTrue(UpdateLogic.compareVersions("1.10", "1.2") > 0)
        assertTrue(UpdateLogic.compareVersions("1.9", "1.10") < 0)
        assertTrue(UpdateLogic.compareVersions("2.0", "1.99") > 0)
    }

    @Test fun compare_twoAndThreePartVersions() {
        assertEquals(0, UpdateLogic.compareVersions("1.2", "1.2.0"))
        assertEquals(0, UpdateLogic.compareVersions("v1.2.0", "1.2"))
        assertTrue(UpdateLogic.compareVersions("1.2.1", "1.2") > 0)
        assertTrue(UpdateLogic.compareVersions("1.2", "1.2.1") < 0)
        assertTrue(UpdateLogic.isNewer("1.2.1", "1.2.0"))
    }

    @Test fun compare_invalidVersionsNeverNewer() {
        assertEquals(0, UpdateLogic.compareVersions("latest", "1.0"))
        assertEquals(0, UpdateLogic.compareVersions("1.0", null))
        assertFalse(UpdateLogic.isNewer("abc", "1.0"))
        assertFalse(UpdateLogic.isNewer("2.0", "unknown"))
        assertNull(UpdateLogic.parseVersion("1..2"))
        assertNull(UpdateLogic.parseVersion("1.a"))
        assertNull(UpdateLogic.parseVersion(""))
        assertNull(UpdateLogic.parseVersion("v"))
    }

    @Test fun parse_handlesSuffixAndSpaces() {
        assertEquals(listOf(1L, 2L, 3L), UpdateLogic.parseVersion(" v1.2.3-beta "))
        assertEquals("1.2", UpdateLogic.stripV("V1.2"))
    }

    @Test fun isNewer_sameOrOlderIsFalse() {
        assertFalse(UpdateLogic.isNewer("1.2", "1.2"))
        assertFalse(UpdateLogic.isNewer("1.1", "1.2"))
    }

    // ---------------- 24h throttle ----------------

    private val day = UpdateLogic.DAY_MS

    @Test fun throttle_neverChecked() {
        assertTrue(UpdateLogic.shouldAutoCheck(0L, 1_000L))
        assertTrue(UpdateLogic.shouldAutoCheck(-5L, 1_000L))
    }

    @Test fun throttle_within24hSkips() {
        val last = 1_000_000_000L
        assertFalse(UpdateLogic.shouldAutoCheck(last, last + 1))
        assertFalse(UpdateLogic.shouldAutoCheck(last, last + day - 1))
    }

    @Test fun throttle_after24hChecks() {
        val last = 1_000_000_000L
        assertTrue(UpdateLogic.shouldAutoCheck(last, last + day))
        assertTrue(UpdateLogic.shouldAutoCheck(last, last + 3 * day))
    }

    @Test fun throttle_clockWentBackwardsChecks() {
        assertTrue(UpdateLogic.shouldAutoCheck(5_000_000L, 1_000L))
    }

    // ---------------- GitHub JSON parsing ----------------

    private fun releaseJson(
        tag: String = "v1.3",
        assets: String = """[{"name":"FastPaste-v1.3.apk","browser_download_url":"https://github.com/toober77/FastPaste/releases/download/v1.3/FastPaste-v1.3.apk","size":3827108,"content_type":"application/vnd.android.package-archive"}]""",
        extra: String = "",
    ) = """{"url":"https://api.github.com/repos/toober77/FastPaste/releases/1","html_url":"https://github.com/toober77/FastPaste/releases/tag/$tag","tag_name":"$tag","name":"FastPaste $tag","draft":false,"prerelease":false,"body":"- 新功能\n- 修正","assets":$assets$extra}"""

    @Test fun parse_realRelease() {
        val r = UpdateLogic.parseRelease(releaseJson())
        assertNotNull(r)
        r!!
        assertEquals("v1.3", r.tag)
        assertEquals("v1.3", r.display)
        assertEquals("https://github.com/toober77/FastPaste/releases/download/v1.3/FastPaste-v1.3.apk", r.apkUrl)
        assertEquals(3827108L, r.apkSize)
        assertEquals("- 新功能\n- 修正", r.notes)
        assertEquals("https://github.com/toober77/FastPaste/releases/tag/v1.3", r.pageUrl)
    }

    @Test fun parse_picksApkAmongOtherAssets() {
        val assets = """[
          {"name":"mapping.txt","browser_download_url":"https://example.com/mapping.txt"},
          {"name":"notes.apk.txt","browser_download_url":"https://example.com/notes.apk.txt"},
          {"name":"FastPaste-v1.3.APK","browser_download_url":"https://example.com/FastPaste-v1.3.APK","size":10}
        ]"""
        val r = UpdateLogic.parseRelease(releaseJson(assets = assets))!!
        assertEquals("https://example.com/FastPaste-v1.3.APK", r.apkUrl)
    }

    @Test fun parse_prefersFastPasteApk() {
        val assets = """[
          {"name":"other.apk","browser_download_url":"https://example.com/other.apk"},
          {"name":"FastPaste-v1.3.apk","browser_download_url":"https://example.com/FastPaste-v1.3.apk"}
        ]"""
        assertEquals("https://example.com/FastPaste-v1.3.apk", UpdateLogic.parseRelease(releaseJson(assets = assets))!!.apkUrl)
    }

    @Test fun parse_missingApkAsset() {
        val r = UpdateLogic.parseRelease(releaseJson(assets = """[{"name":"source.zip","browser_download_url":"https://example.com/source.zip"}]"""))
        assertNotNull(r)
        assertNull(r!!.apkUrl)
        val empty = UpdateLogic.parseRelease(releaseJson(assets = "[]"))
        assertNotNull(empty)
        assertNull(empty!!.apkUrl)
    }

    @Test fun parse_rejectsInsecureApkUrl() {
        val assets = """[{"name":"FastPaste-v1.3.apk","browser_download_url":"http://example.com/FastPaste-v1.3.apk"}]"""
        assertNull(UpdateLogic.parseRelease(releaseJson(assets = assets))!!.apkUrl)
    }

    @Test fun parse_malformedJson() {
        assertNull(UpdateLogic.parseRelease(null))
        assertNull(UpdateLogic.parseRelease(""))
        assertNull(UpdateLogic.parseRelease("{not json"))
        assertNull(UpdateLogic.parseRelease("[]"))
        assertNull(UpdateLogic.parseRelease(""""just a string""""))
        assertNull(UpdateLogic.parseRelease("""{"message":"Not Found"}"""))
        assertNull(UpdateLogic.parseRelease("""{"message":"API rate limit exceeded"}"""))
        assertNull(UpdateLogic.parseRelease("""{"tag_name":"nightly","assets":[]}"""))
    }

    @Test fun parse_ignoresDraftAndPrerelease() {
        assertNull(UpdateLogic.parseRelease(releaseJson().replace(""""draft":false""", """"draft":true""")))
        assertNull(UpdateLogic.parseRelease(releaseJson().replace(""""prerelease":false""", """"prerelease":true""")))
    }

    @Test fun parse_nullBodyAndMissingFields() {
        val r = UpdateLogic.parseRelease("""{"tag_name":"1.4","body":null}""")
        assertNotNull(r)
        assertEquals("", r!!.notes)
        assertNull(r.apkUrl)
        assertEquals("v1.4", r.display)
    }

    // ---------------- state transitions ----------------

    private val cur = "1.2"
    private fun rel(tag: String) = ReleaseInfo(tag, "https://example.com/a.apk")

    @Test fun state_fromCache() {
        assertEquals(CheckStatus.IDLE, UpdateStateMachine.fromCache(null, cur).status)
        assertEquals(CheckStatus.UPDATE_AVAILABLE, UpdateStateMachine.fromCache(rel("v1.3"), cur).status)
        assertEquals(CheckStatus.IDLE, UpdateStateMachine.fromCache(rel("v1.2"), cur).status)
        assertEquals(CheckStatus.IDLE, UpdateStateMachine.fromCache(rel("v1.1"), cur).status)
    }

    @Test fun state_manualCheckNewer() {
        var s = UpdateStateMachine.fromCache(null, cur)
        s = UpdateStateMachine.reduce(s, UpdateCheckEvent.Started, cur)
        assertEquals(CheckStatus.CHECKING, s.status)
        s = UpdateStateMachine.reduce(s, UpdateCheckEvent.Succeeded(rel("v1.3")), cur)
        assertEquals(CheckStatus.UPDATE_AVAILABLE, s.status)
        assertEquals("v1.3", s.release?.tag)
    }

    @Test fun state_manualCheckUpToDate() {
        var s = UpdateStateMachine.reduce(UpdateCheckState(), UpdateCheckEvent.Started, cur)
        s = UpdateStateMachine.reduce(s, UpdateCheckEvent.Succeeded(rel("v1.2")), cur)
        assertEquals(CheckStatus.UP_TO_DATE, s.status)
    }

    @Test fun state_manualCheckFailureKeepsCachedRelease() {
        var s = UpdateStateMachine.fromCache(rel("v1.3"), cur)
        s = UpdateStateMachine.reduce(s, UpdateCheckEvent.Started, cur)
        assertEquals(CheckStatus.CHECKING, s.status)
        assertEquals("v1.3", s.release?.tag)
        s = UpdateStateMachine.reduce(s, UpdateCheckEvent.Failed, cur)
        assertEquals(CheckStatus.FAILED, s.status)
        assertEquals("v1.3", s.release?.tag)
        // Retry succeeds
        s = UpdateStateMachine.reduce(s, UpdateCheckEvent.Started, cur)
        s = UpdateStateMachine.reduce(s, UpdateCheckEvent.Succeeded(rel("v1.3")), cur)
        assertEquals(CheckStatus.UPDATE_AVAILABLE, s.status)
    }

    @Test fun state_unchangedKeepsState() {
        val s = UpdateCheckState(CheckStatus.FAILED, rel("v1.1"))
        assertEquals(s, UpdateStateMachine.reduce(s, UpdateCheckEvent.Unchanged, cur))
    }
}
