// 0.1.6-dev Stage 2b: the screen clock and the icon clock run only while the app is in front (and
// the icon clock only when asked to), and both carry on from where they were when the app comes
// back; a new request to the open app keeps or replaces the debug options as intended; the app is
// singleTop. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import io.github.shanebl030glitch.rbsbweather.MainActivity
import io.github.shanebl030glitch.rbsbweather.scene.rememberIconClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLog
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LifecycleTimersTest {
    @get:Rule val rule = createComposeRule()

    /**
     * Moves the test's frame clock and Android's main thread on together, a frame at a time: the
     * clocks run their loop on the main thread (repeatOnLifecycle), which the frame clock alone
     * doesn't drive in these tests.
     */
    private fun advance(ms: Long) {
        var left = ms
        while (left > 0) {
            val step = minOf(16L, left)
            rule.mainClock.advanceTimeBy(step)
            shadowOf(android.os.Looper.getMainLooper()).idle()
            left -= step
        }
    }

    private fun timerLog() = ShadowLog.getLogsForTag("RBSBInput").map { it.msg }.filter { it.startsWith("TIMER") }

    /** A lifecycle the test moves by hand (resumed = in front, created = in the background). */
    private class Owner : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    @Test fun screenClockTicksOnlyInFrontAndCatchesUpOnReturn() {
        val owner = Owner().apply { registry.currentState = Lifecycle.State.RESUMED }
        var fakeNow = 1_000L
        var reads = 0
        lateinit var clock: State<Long>
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                clock = rememberScreenClock(intervalMs = 15_000, now = { reads++; fakeNow })
            }
        }
        rule.mainClock.advanceTimeBy(100)
        fakeNow = 16_000
        rule.mainClock.advanceTimeBy(15_000)
        rule.runOnIdle { assertEquals(16_000L, clock.value) }

        // background: no more reads of the time, however long
        rule.runOnIdle { owner.registry.currentState = Lifecycle.State.CREATED }
        rule.mainClock.advanceTimeBy(100)
        val readsWhenStopped = reads
        fakeNow = 500_000
        rule.mainClock.advanceTimeBy(120_000)
        rule.runOnIdle {
            assertEquals("the clock must not run in the background", readsWhenStopped, reads)
            assertEquals(16_000L, clock.value)
        }

        // back in front: the time is right at once, not 15 s later
        rule.runOnIdle { owner.registry.currentState = Lifecycle.State.RESUMED }
        rule.mainClock.advanceTimeBy(100)
        rule.runOnIdle { assertEquals(500_000L, clock.value) }
    }

    @Test fun iconClockRunsOnlyWhenAskedAndInFrontAndCarriesOn() {
        val owner = Owner().apply { registry.currentState = Lifecycle.State.RESUMED }
        var running by mutableStateOf(false)
        lateinit var t: State<Float>
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) { t = rememberIconClock(running) }
        }
        advance(2_000)
        rule.runOnIdle { assertEquals("not asked to run: still", 0f, t.value) }

        rule.runOnIdle { running = true }
        advance(2_000)
        val afterRun = rule.runOnIdle { t.value }
        assertTrue("runs when asked and in front ($afterRun; ${timerLog()})", afterRun in 1.5f..2.2f)

        rule.runOnIdle { owner.registry.currentState = Lifecycle.State.CREATED }
        advance(100)
        val stopped = rule.runOnIdle { t.value }
        advance(5_000)
        rule.runOnIdle { assertEquals("still in the background", stopped, t.value) }

        rule.runOnIdle { owner.registry.currentState = Lifecycle.State.RESUMED }
        advance(1_000)
        val resumed = rule.runOnIdle { t.value }
        assertTrue("carries on from the same moment, no jump ($stopped -> $resumed; ${timerLog()})", resumed > stopped && resumed - stopped < 1.3f)
    }

    @Test fun plainReopeningKeepsDebugOptionsAndARequestWithOptionsReplacesThem() {
        val shown = DebugOptions(sample = "rain_day", route = "hours")
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        assertEquals(shown, DebugOptions.afterNewIntent(shown, launcher))
        assertEquals(shown, DebugOptions.afterNewIntent(shown, null))
        val withOptions = Intent(Intent.ACTION_MAIN).putExtra("sample", "snow_night")
        assertEquals("snow_night", DebugOptions.afterNewIntent(shown, withOptions).sample)
    }

    @Test fun mainScreenIsSingleTop() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val info = ctx.packageManager.getActivityInfo(ComponentName(ctx, MainActivity::class.java), 0)
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, info.launchMode)
    }
}
