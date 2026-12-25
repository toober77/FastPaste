package com.github.toober77.fastpaste

import com.github.toober77.fastpaste.ui.SELF_UPDATE_ENABLED
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Google Play flavor must not ship any self-update code. */
class PlayDistributionTest {

    @Test fun selfUpdateIsDisabled() {
        assertFalse(SELF_UPDATE_ENABLED)
    }

    @Test fun updateClassesAreAbsent() {
        for (name in listOf(
            "com.github.toober77.fastpaste.UpdateChecker",
            "com.github.toober77.fastpaste.UpdateLogic",
            "com.github.toober77.fastpaste.UpdateViewModel",
            "com.github.toober77.fastpaste.ui.UpdateDialogsKt",
        )) {
            val present = try {
                Class.forName(name)
                true
            } catch (_: ClassNotFoundException) {
                false
            }
            assertFalse("$name should not be in the play flavor", present)
        }
    }

    @Test fun stubEntryPointsExistForMain() {
        // The stub entry points that src/main calls must exist in the play flavor.
        assertTrue(
            Class.forName("com.github.toober77.fastpaste.ui.DistributionUpdatesKt").declaredMethods
                .any { it.name == "DistributionUpdateEffect" }
        )
    }
}
