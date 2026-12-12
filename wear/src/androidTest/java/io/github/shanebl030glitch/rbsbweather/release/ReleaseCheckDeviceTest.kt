// Release-configuration check on the emulator (1.0.0-rc1, production release plan section 3): runs
// inside the app's own process, so it sees the build's real settings and its private files, which a
// non-debuggable release build otherwise hides. Used by scripts/emulator/release-check.sh, after the
// app has run the sky, been scrolled and opened its About page. (Android restarts the app's process for
// an instrumentation, so the About page's "Sky:" line is checked on the live screen by the script, and
// this test checks what lasts: the build's settings and the files the app wrote.) Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.release

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.shanebl030glitch.rbsbweather.sky.SkyStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ReleaseCheckDeviceTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * A BuildConfig value as the INSTALLED app has it, read at run time. (Reading BuildConfig.X here
     * directly would give the value this test was compiled with, not the app's.) Null if absent.
     */
    private fun flag(name: String): Boolean? = try {
        Class.forName("io.github.shanebl030glitch.rbsbweather.BuildConfig").getField(name).getBoolean(null)
    } catch (e: Exception) { null }

    /** Lists the app's private files (for the report) and, in a production-package build, checks every diagnostic is off. */
    @Test fun diagnosticsOffInRelease() {
        val files = ctx.filesDir.walkTopDown().filter { it.isFile }.map { it.relativeTo(ctx.filesDir).path }.sorted().toList()
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        val flags = listOf("DEBUG", "DIAG_LOGS", "INPUT_LOGS", "TILE_LOGS", "TEST_SAMPLES").associateWith { flag(it) }
        Log.i(TAG, "RELEASECHECK package=${ctx.packageName} version=${info.versionName} code=${info.longVersionCode} " +
            flags.entries.joinToString(" ") { "${it.key}=${it.value}" } + " " +
            "files=${files.joinToString(",")}")
        if (ctx.packageName.endsWith(".dev")) return            // development builds keep their diagnostics
        assertEquals("io.github.shanebl030glitch.rbsbweather", ctx.packageName)
        for ((name, value) in flags) assertEquals("$name in the installed app", false, value)
        assertFalse("no sky timing file", File(ctx.filesDir, SkyStats.FILE).exists())
        assertFalse("no older sky timing file", File(ctx.filesDir, SkyStats.FILE + ".old").exists())
        assertFalse("no sample weather in the APK", (ctx.assets.list("samples") ?: emptyArray()).isNotEmpty())
    }

    companion object { const val TAG = "RBSBReleaseCheck" }
}
