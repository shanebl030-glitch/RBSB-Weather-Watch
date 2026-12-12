// RBSB-Weather for Galaxy Watch. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AboutInfoTest {
    @Test
    fun creditIsSpelledExactly() {
        // The capital R in BlackbuRn is deliberate.
        assertEquals("Created By Shane BlackbuRn", AboutInfo.CREDIT)
    }

    @Test
    fun aboutScreenShowsTitleVersionAndCredit() {
        val lines = AboutInfo.lines("0.1.0-dev")
        assertEquals("RBSB-Weather Watch", lines[0])
        assertEquals("Version 0.1.0-dev", lines[1])
        assertTrue(lines.contains("Created By Shane BlackbuRn"))
    }

    @Test
    fun aboutCreditsNasaForTheMoonImagery() {
        // Approved Stage 2 decision 5: the Moon textures come from NASA's CGI Moon Kit.
        assertTrue(AboutInfo.lines("0.1.0-dev").contains(AboutInfo.MOON_CREDIT))
        assertTrue(AboutInfo.MOON_CREDIT.contains("NASA"))
    }

    @Test
    fun buildIsTheReleaseCandidateVersion() {
        // Watch version codes use their own range (1_000_000 + major*10_000 + minor*100 + patch);
        // release candidates sit just below their release: 1.0.0-rcN = 1_009_900 + N (plan section 5).
        assertEquals(1_009_901, BuildConfig.VERSION_CODE)
        assertTrue(BuildConfig.VERSION_NAME.startsWith("1.0.0-rc1"))
        assertTrue("above every development build", BuildConfig.VERSION_CODE > 1_000_108)
        assertTrue("below 1.0.0", BuildConfig.VERSION_CODE < 1_010_000)
    }

    @Test
    fun developerDiagnosticsAreOnInThisTestBuild() {
        // The unit tests run on the debug build, which keeps every diagnostic (1.0.0-rc1, plan section 3).
        // That release has them all off is checked on the release APK itself in CI (dexdump).
        assertTrue(BuildConfig.DIAG_LOGS)
        assertTrue(BuildConfig.INPUT_LOGS)
        assertTrue(BuildConfig.TILE_LOGS)
    }
}
