package com.github.toober77.fastpaste

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Google Play flavor must not ship the GitHub self-update implementation. */
class PlayDistributionTest {

    @Test fun oldAppUpdateClassesAreAbsent() {
        for (name in listOf(
            "com.github.toober77.fastpaste.UpdateChecker",
            "com.github.toober77.fastpaste.UpdateLogic",
            "com.github.toober77.fastpaste.UpdateViewModel",
            "com.github.toober77.fastpaste.ui.UpdateDialogsKt",
        )) {
            assertFalse("$name should not be in the play flavor", present(name))
        }
    }

    @Test fun githubUpdaterIsAbsentAndPlayUpdaterIsPresent() {
        assertFalse(present("com.github.toober77.appupdater.github.GithubUpdaterInitProvider"))
        assertFalse(present("com.github.toober77.appupdater.github.AppUpdaterFileProvider"))
        assertTrue(present("com.github.toober77.appupdater.play.PlayUpdaterInitProvider"))
        assertTrue(present("com.github.toober77.appupdater.Updater"))
    }

    private fun present(name: String): Boolean = try {
        Class.forName(name, false, javaClass.classLoader)
        true
    } catch (_: ClassNotFoundException) {
        false
    }
}
