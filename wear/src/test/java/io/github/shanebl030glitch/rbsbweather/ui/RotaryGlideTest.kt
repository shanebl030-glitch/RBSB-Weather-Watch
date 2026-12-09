// 0.1.6-dev Stage 2e: the bezel glide moves every click's full distance, feels the same as 0.1.5 on
// a smooth 60 Hz watch, keeps up in time when frames come late, turns back at once, and reports
// what an end of the list stopped separately. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class RotaryGlideTest {
    /** Runs frames of [dtMs] (an endless list takes every step) until done; returns the time taken. */
    private fun runToEnd(g: RotaryGlide, dtMs: (Int) -> Double): Double {
        var t = 0.0; var i = 0
        while (!g.done && i < 10_000) { val dt = dtMs(i++); t += dt; val s = g.step(dt); g.applied(s, s) }
        return t
    }

    @Test fun sameShareAsBeforeAtSixtyFramesASecond() {
        val g = RotaryGlide(); g.add(136f)
        val s = g.step(1000.0 / 60)
        assertEquals("0.1.5 moved 34 % per frame", 0.34f, s / 136f, 0.005f)
    }

    @Test fun everyClickIsScrolledInFullWhateverTheFrameTimes() {
        val rnd = Random(7)
        repeat(200) { run ->
            val g = RotaryGlide()
            var clicks = 0f; var moved = 0f
            repeat(30) {
                val c = if (rnd.nextBoolean()) 136f else -136f
                g.add(c); clicks += c
                repeat(rnd.nextInt(0, 4)) {                      // 0 to 3 frames between clicks
                    val s = g.step(listOf(8.3, 16.7, 33.3, 120.0, 400.0)[rnd.nextInt(5)])
                    g.applied(s, s); moved += s
                }
            }
            while (!g.done) { val s = g.step(16.7); g.applied(s, s); moved += s }
            assertEquals("run $run: moved = clicks", clicks, moved, 0.5f)
            assertEquals(0f, g.dropped, 0f)
        }
    }

    @Test fun lateFramesDontStretchTheGlideInTime() {
        val at60 = runToEnd(RotaryGlide().apply { add(136f) }) { 1000.0 / 60 }
        val at30 = runToEnd(RotaryGlide().apply { add(136f) }) { 1000.0 / 30 }
        val janky = runToEnd(RotaryGlide().apply { add(136f) }) { i -> if (i % 3 == 1) 120.0 else 1000.0 / 60 }
        assertTrue("60 Hz: about 200 ms ($at60)", at60 in 150.0..240.0)
        assertTrue("30 Hz takes about as long in time ($at30 vs $at60), not twice as long", at30 <= at60 + 40)
        assertTrue("with 120 ms frames mixed in it's no slower ($janky)", janky <= at60 + 130)
        // 0.1.5 counted frames: at 30 Hz the same glide took twice as long in time
        var old = 136f; var frames = 0
        while (abs(old) >= 0.5f) { old -= if (abs(old) < 2f) old else old * ROTARY_CHASE; frames++ }
        assertTrue("for comparison, 0.1.5 at 30 Hz: ${frames * 33.3} ms", frames * 33.3 > at30 * 1.5)
    }

    @Test fun turningBackTakesEffectOnTheNextFrame() {
        val g = RotaryGlide(); g.add(136f)
        repeat(2) { val s = g.step(16.7); g.applied(s, s) }
        assertTrue(g.remaining > 0)
        g.add(-272f)
        assertTrue("the next step goes up", g.step(16.7) < 0)
    }

    @Test fun anEndOfTheListIsReportedNotHidden() {
        val g = RotaryGlide(); g.add(136f)
        val s = g.step(16.7)
        assertTrue("an end: took nothing", g.applied(s, 0f))
        assertTrue(g.done)
        assertEquals(136f, g.dropped, 0.01f)
        val h = RotaryGlide(); h.add(-136f)
        val u = h.step(16.7); h.applied(u, u)
        val v = h.step(16.7)
        assertTrue(h.applied(v, v * 0.2f))                    // the top reached mid-step
        assertTrue("dropped going up is negative", h.dropped < 0)
    }

    @Test fun aVeryLateFrameCatchesUp() {
        val g = RotaryGlide(); g.add(136f)
        val s = g.step(300.0)
        assertTrue("after 300 ms nearly all of it ($s)", s > 135f)
    }
}
