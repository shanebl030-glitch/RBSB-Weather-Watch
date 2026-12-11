// 0.1.7-dev Stage A: a turning sequence is one scroll session (the list starts and stops scrolling
// once, not on every notch), single notches far apart still get a session each, a finger takes over
// at once and the bezel keeps working afterwards, a notch during a fling stops the fling and is
// scrolled in full, and an end of the list ends the session at once. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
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
class RotarySessionTest {
    @get:Rule val rule = createComposeRule()

    private val notches = Channel<RotaryNotch>(Channel.UNLIMITED)

    /** A notch made now (the test's clock), as the bezel's own event time. */
    private fun notch(px: Float) = notches.trySend(RotaryNotch(px, rule.mainClock.currentTime))
    private val sessions = mutableListOf<RotarySessionStats>()
    private var scrollStarts = 0
    private lateinit var list: LazyListState

    private fun setList(startAt: Int = 0) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            list = rememberLazyListState(initialFirstVisibleItemIndex = startAt)
            LaunchedEffect(Unit) { runRotarySessions(list, notches, onSession = { sessions += it }) }
            LaunchedEffect(Unit) { snapshotFlow { list.isScrollInProgress }.collect { if (it) scrollStarts++ } }
            LazyColumn(Modifier.fillMaxSize().testTag("list"), state = list) {
                items(200) { Box(Modifier.fillMaxWidth().height(40.dp)) }
            }
        }
        advance(100)
    }

    /** Frames of 16 ms with Android's main thread kept up, as in LifecycleTimersTest. */
    private fun advance(ms: Long) {
        var left = ms
        while (left > 0) {
            val step = minOf(16L, left)
            rule.mainClock.advanceTimeBy(step)
            shadowOf(android.os.Looper.getMainLooper()).idle()
            left -= step
        }
    }

    private fun offset() = list.firstVisibleItemIndex * 1000f + list.firstVisibleItemScrollOffset

    @Test fun aTurningSequenceIsOneScrollSession() {
        setList()
        repeat(6) { notch(136f); advance(262) }            // Shane's median gap
        advance(ROTARY_SESSION_HOLD_MS + 600)
        assertEquals("one session for the sequence", 1, sessions.size)
        assertEquals("the list started scrolling once", 1, scrollStarts)
        assertEquals(6, sessions[0].notches)
        assertEquals("every notch in full", 816f, sessions[0].moved, 1f)
        assertTrue("held open at the end, then closed", sessions[0].heldMs >= 0)
        assertTrue("closed afterwards", !list.isScrollInProgress)
    }

    @Test fun singleNotchesFarApartGetASessionEach() {
        setList()
        repeat(3) { notch(136f); advance(1100) }
        assertEquals(3, sessions.size)
        assertEquals(3, scrollStarts)
        assertEquals(408f, sessions.sumOf { it.moved.toDouble() }.toFloat(), 1f)
    }

    @Test fun aFingerTakesOverAndTheBezelStillWorksAfterwards() {
        setList(startAt = 20)
        notch(136f); advance(300)                          // settled, session held open
        assertTrue("still in the session", list.isScrollInProgress)
        rule.onNodeWithTag("list").performTouchInput { swipeUp() }
        advance(1500)
        assertEquals(1, sessions.size)
        assertTrue("the finger took over", sessions[0].takenOver)
        val before = offset()
        notch(-136f); advance(1000)
        assertEquals("the bezel works again after touch", 2, sessions.size)
        assertEquals(-136f, sessions[1].moved, 1f)
        assertTrue(offset() < before)
    }

    @Test fun aNotchDuringAFlingStopsTheFlingAndScrollsInFull() {
        setList(startAt = 20)
        rule.onNodeWithTag("list").performTouchInput { swipeUp(durationMillis = 60) }   // a quick flick
        advance(48)
        assertTrue("flinging", list.isScrollInProgress)
        notch(136f)
        advance(1200)
        assertEquals(1, sessions.size)
        assertEquals("the notch isn't lost to the fling", 136f, sessions[0].moved, 1f)
        assertTrue(!sessions[0].takenOver)
    }

    @Test fun anEndOfTheListEndsTheSessionAtOnce() {
        setList()
        notch(-136f)
        advance(200)
        assertEquals("ended without waiting for the hold", 1, sessions.size)
        assertTrue(sessions[0].boundary)
        assertEquals(-136f, sessions[0].dropped, 1f)
        assertTrue(!list.isScrollInProgress)
    }
}
