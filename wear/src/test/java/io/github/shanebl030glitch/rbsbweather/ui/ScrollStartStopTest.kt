// 0.1.7-dev Stage B: a screen that tells its icon clock "run while the list is still" through a
// function is not recomposed itself when its list starts or stops scrolling (by bezel or finger),
// while the clock still pauses during the scroll and carries on afterwards, exactly as the Boolean
// form does. For comparison, the 0.1.6 pattern (the screen reading the scroll state) recomposes on
// every start and stop. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import io.github.shanebl030glitch.rbsbweather.scene.rememberIconClock
import io.github.shanebl030glitch.rbsbweather.sky.RotaryNotch
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w227dp-h227dp-round-watch")
class ScrollStartStopTest {
    @get:Rule val rule = createComposeRule()

    private val notches = Channel<RotaryNotch>(Channel.UNLIMITED)
    private var screenCompositions = 0
    private lateinit var list: LazyListState
    private lateinit var clock: State<Float>

    private fun advance(ms: Long) {
        var left = ms
        while (left > 0) {
            val step = minOf(16L, left)
            rule.mainClock.advanceTimeBy(step)
            shadowOf(android.os.Looper.getMainLooper()).idle()
            left -= step
        }
    }

    private fun notch(px: Float) = notches.trySend(RotaryNotch(px, rule.mainClock.currentTime))

    @Composable
    private fun Screen(readHere: Boolean) {
        list = rememberLazyListState(initialFirstVisibleItemIndex = 20)
        SideEffect { screenCompositions++ }
        clock = if (readHere) rememberIconClock(running = !list.isScrollInProgress)     // the 0.1.6 pattern
                else rememberIconClock(running = { !list.isScrollInProgress })            // 0.1.7 Stage B
        LaunchedEffect(Unit) { runRotarySessions(list, notches) }
        LazyColumn(Modifier.fillMaxSize().testTag("list"), state = list) {
            items(200) { Box(Modifier.fillMaxWidth().height(40.dp)) }
        }
    }

    private fun scrollFourTimes() {
        repeat(3) { notch(136f); advance(1100) }                     // three single notches, a session each
        rule.onNodeWithTag("list").performTouchInput { swipeUp() }   // and a swipe
        advance(2000)
    }

    @Test fun startingAndStoppingAScrollDoesntRecomposeTheScreen() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Screen(readHere = false) }
        advance(500)
        val before = screenCompositions
        scrollFourTimes()
        assertEquals("no recomposition of the screen for 4 scrolls", before, screenCompositions)
    }

    @Test fun forComparisonReadingItInTheScreenRecomposesOnEveryStartAndStop() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Screen(readHere = true) }
        advance(500)
        val before = screenCompositions
        scrollFourTimes()
        assertTrue("0.1.6 pattern: at least 2 per scroll (${screenCompositions - before})", screenCompositions - before >= 8)
    }

    @Test fun theClockStillPausesWhileScrollingAndCarriesOn() {
        rule.mainClock.autoAdvance = false
        rule.setContent { Screen(readHere = false) }
        advance(2000)
        val atRest = rule.runOnIdle { clock.value }
        assertTrue("runs at rest ($atRest)", atRest > 1.4f)
        repeat(5) { notch(136f); advance(150) }                      // a turning sequence: one session
        val during = rule.runOnIdle { clock.value }
        assertTrue("paused while the list moves ($atRest -> $during)", during - atRest < 0.2f)
        advance(ROTARY_SESSION_HOLD_MS + 2000)
        val after = rule.runOnIdle { clock.value }
        assertTrue("carries on from where it was ($during -> $after)", after - during > 1.0f)
    }
}
