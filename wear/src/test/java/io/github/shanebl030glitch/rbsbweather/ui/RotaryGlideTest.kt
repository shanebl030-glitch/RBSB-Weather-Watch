// 0.1.7-dev Stage C: the bezel glide follows like a critically damped spring. Every notch is scrolled
// in full whatever the frame times; it never overshoots; a notch eases in and is answered on the next
// frame; a turning sequence is one continuous movement; the smoothing follows the turning speed from
// the bezel's own event times; turning back takes effect on the next frame; late frames catch up in
// time; ends of the list are reported. Shane's own 48 notches (watch capture, 12 Dec 2026) are
// replayed as a fixed case. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class RotaryGlideTest {
    /** Runs frames of [dtMs] (an endless list takes every step) until done; returns the steps. */
    private fun runToEnd(g: RotaryGlide, dtMs: (Int) -> Double): List<Float> {
        val steps = ArrayList<Float>(); var i = 0
        while (!g.done && i < 10_000) { val s = g.step(dtMs(i++)); g.applied(s, s); steps += s }
        return steps
    }

    /** Replays notches (time ms, ±1) frame by frame; returns (frame end time, movement) per frame. */
    private fun replay(notches: List<Pair<Long, Int>>, frameMs: Double, tailMs: Long = 1500): Pair<RotaryGlide, List<Pair<Double, Float>>> {
        val g = RotaryGlide(); var t = 0.0; var i = 0
        val out = ArrayList<Pair<Double, Float>>()
        val end = notches.last().first + tailMs
        while (t < end) {
            t += frameMs
            while (i < notches.size && notches[i].first <= t) { g.add(136f * notches[i].second, notches[i].first); i++ }
            if (g.done) { out += t to 0f; continue }
            val s = g.step(frameMs); g.applied(s, s); out += t to s
        }
        return g to out
    }

    @Test fun aNotchEasesInAndIsAnsweredOnTheNextFrame() {
        val steps = runToEnd(RotaryGlide().apply { add(136f, 0) }) { 1000.0 / 60 }
        assertTrue("moves on the first frame (${steps[0]})", steps[0] > 5f)
        assertTrue("but eases in: the first frame isn't the biggest (${steps.take(3)})", steps[0] < steps[1])
        assertTrue("no frame moves more than 30 px at 60 fps (${steps.maxOrNull()})", steps.max() <= 30f)
        assertTrue("half the notch within 3 frames", steps.take(3).sum() >= 68f)
        assertEquals("all of it", 136f, steps.sum(), 0.01f)
        assertTrue("settled within about 200 ms (${steps.size} frames)", steps.size * 16.7 <= 220)
        val at30 = runToEnd(RotaryGlide().apply { add(136f, 0) }) { 1000.0 / 30 }
        assertTrue("at 30 fps no frame moves more than 50 px (${at30.maxOrNull()})", at30.max() <= 50f)
    }

    @Test fun everyNotchIsScrolledInFullWhateverTheFrameTimes() {
        val rnd = Random(7)
        repeat(200) { run ->
            val g = RotaryGlide()
            var clicks = 0f; var moved = 0f; var t = 0L
            repeat(30) {
                val c = if (rnd.nextInt(4) == 0) -136f else 136f
                t += listOf(30L, 80L, 170L, 262L, 400L, 1100L)[rnd.nextInt(6)]
                g.add(c, t); clicks += c
                repeat(rnd.nextInt(0, 4)) {                      // 0 to 3 frames between clicks
                    val s = g.step(listOf(8.3, 16.7, 33.3, 120.0, 400.0)[rnd.nextInt(5)])
                    g.applied(s, s); moved += s
                }
            }
            runToEnd(g) { 16.7 }.forEach { moved += it }
            assertEquals("run $run: moved = clicks", clicks, moved, 0.5f)
            assertEquals(0f, g.dropped, 0f)
        }
    }

    @Test fun neverOvershootsTurningOneWay() {
        val rnd = Random(11)
        repeat(100) {
            val g = RotaryGlide(); var target = 0f; var pos = 0f; var t = 0L
            repeat(20) {
                t += listOf(30L, 60L, 120L, 262L, 350L, 700L)[rnd.nextInt(6)]
                g.add(136f, t); target += 136f
                repeat(rnd.nextInt(1, 12)) {
                    val s = g.step(listOf(16.7, 33.3, 50.0)[rnd.nextInt(3)]); g.applied(s, s); pos += s
                    assertTrue("never past the target ($pos > $target)", pos <= target + 0.01f)
                    assertTrue("never backwards", s >= -0.01f)
                }
            }
        }
    }

    @Test fun steadyTurningIsOneContinuousMovement() {
        // Shane's steady turning: about 262 ms between notches, 12 notches, at 60 fps
        val notches = (0 until 12).map { it * 262L to 1 }
        val (_, frames) = replay(notches, 1000.0 / 60)
        val during = frames.filter { it.first > 262 && it.first <= 11 * 262 }
        val still = during.count { abs(it.second) < 1f }
        assertTrue("the list keeps moving between notches ($still of ${during.size} frames still)", still <= during.size * 0.02)
        // 0.1.6's glide stopped between such notches
        var rem = 0f; var stopped0 = 0; var t = 0.0; var i = 0
        while (t < 11 * 262) {
            t += 1000.0 / 60
            while (i < notches.size && notches[i].first <= t) { rem += 136f; i++ }
            val s = if (abs(rem) < 2f) rem else rem * ROTARY_CHASE
            rem -= s
            if (t > 262 && abs(s) < 1f) stopped0++
        }
        assertTrue("for comparison, 0.1.6 stood still in $stopped0 frames", stopped0 > still)
    }

    @Test fun theSmoothingFollowsTheTurningSpeed() {
        val g = RotaryGlide()
        g.add(136f, 0)
        assertEquals("a first notch: quickest", RotaryGlide.ROTARY_TAU_MIN_MS, g.tauMs, 0.0)
        g.add(136f, 200); g.add(136f, 400)
        assertEquals("200 ms apart: a quarter of the gap", 50.0, g.tauMs, 0.01)
        g.add(136f, 460); g.add(136f, 520)
        assertTrue("faster turning: quicker again (${g.tauMs})", g.tauMs < 40.0)
        g.add(136f, 2000)
        assertEquals("after a pause: a single notch", RotaryGlide.ROTARY_TAU_MIN_MS, g.tauMs, 0.0)
        val h = RotaryGlide()
        h.add(136f, 0); h.add(136f, 300); h.add(136f, 600)
        assertEquals("slow steady turning: the most smoothing", RotaryGlide.ROTARY_TAU_MAX_MS, h.tauMs, 0.0)
        val u = RotaryGlide()
        u.add(136f, 0); u.add(136f, 100); u.add(136f, 100); u.add(136f, 102)
        assertTrue("clumped arrivals don't matter: the event times decide", u.tauMs >= RotaryGlide.ROTARY_TAU_MIN_MS)
    }

    @Test fun turningBackTakesEffectOnTheNextFrame() {
        val g = RotaryGlide(); var t = 0L
        repeat(4) { g.add(136f, t); t += 80; repeat(5) { val s = g.step(16.7); g.applied(s, s) } }
        assertTrue("moving down", g.velocity > 0)
        g.add(-136f * 5, t)
        assertEquals("stopped at once", 0.0, g.velocity, 0.0)
        assertEquals("and the gap starts afresh", null, g.gapMs)
        assertTrue("the next step goes up", g.step(16.7) < 0)
    }

    @Test fun lateFramesDontStretchTheGlideInTime() {
        fun time(dt: (Int) -> Double): Double { var t = 0.0; var i = 0; val g = RotaryGlide().apply { add(136f, 0) }
            while (!g.done && i < 10_000) { val d = dt(i++); t += d; val s = g.step(d); g.applied(s, s) }; return t }
        val at60 = time { 1000.0 / 60 }
        val at30 = time { 1000.0 / 30 }
        val janky = time { i -> if (i % 3 == 1) 120.0 else 1000.0 / 60 }
        assertTrue("60 Hz: about 180 ms ($at60)", at60 in 120.0..240.0)
        assertTrue("30 Hz takes about as long in time ($at30 vs $at60)", at30 <= at60 + 40)
        assertTrue("with 120 ms frames mixed in it's no slower ($janky)", janky <= at60 + 130)
    }

    @Test fun aVeryLateFrameCatchesUp() {
        val g = RotaryGlide(); g.add(136f, 0)
        val s = g.step(300.0)
        assertTrue("after 300 ms nearly all of it ($s)", s > 134f)
    }

    @Test fun anEndOfTheListIsReportedNotHidden() {
        val g = RotaryGlide(); g.add(136f, 0)
        val s = g.step(16.7)
        assertTrue("an end: took nothing", g.applied(s, 0f))
        assertTrue(g.done)
        assertEquals(136f, g.dropped, 0.01f)
        assertEquals(0.0, g.velocity, 0.0)
        val h = RotaryGlide(); h.add(-136f, 0)
        repeat(2) { val u = h.step(16.7); h.applied(u, u) }
        val v = h.step(16.7)
        assertTrue(h.applied(v, v * 0.2f))                    // the top reached mid-step
        assertTrue("dropped going up is negative", h.dropped < 0)
    }

    /** Shane's 48 notches from his Watch6 Classic (12 Dec 2026, bezel's own times, ms; +1 = down). */
    private val shane = listOf(0L to 1, 866L to 1, 2015L to 1, 3948L to 1, 5216L to 1, 6495L to 1, 7795L to 1, 9185L to 1,
        10202L to 1, 10343L to 1, 10656L to 1, 10907L to 1, 11089L to 1, 11361L to 1, 11683L to 1, 11864L to 1, 12126L to 1,
        12388L to 1, 12660L to 1, 12922L to 1, 13184L to 1, 13315L to 1, 16317L to -1, 17435L to -1, 18292L to -1, 19541L to -1,
        20518L to -1, 21605L to -1, 22853L to -1, 22934L to -1, 22964L to -1, 23025L to -1, 23085L to -1, 23145L to -1,
        23407L to -1, 24767L to -1, 24837L to -1, 24938L to -1, 25099L to -1, 25240L to -1, 27395L to -1, 28341L to -1,
        29287L to -1, 31353L to 1, 31594L to 1, 31766L to 1, 31937L to 1, 32108L to 1)

    @Test fun shanesOwnTurningReplayed() {
        assertEquals(48, shane.size)
        for ((fps, maxPx, maxStill) in listOf(Triple(60.0, 61f, 0.07), Triple(30.0, 104f, 0.05))) {
            val (g, frames) = replay(shane, 1000.0 / fps)
            assertEquals("$fps fps: ends exactly where the notches took it", 136f * shane.sumOf { it.second }, frames.sumOf { it.second.toDouble() }.toFloat(), 0.5f)
            assertEquals(0f, g.dropped, 0f)
            val biggest = frames.maxOf { abs(it.second) }
            assertTrue("$fps fps: biggest frame $biggest px", biggest <= maxPx)
            var still = 0; var inside = 0
            for ((a, b) in shane.zipWithNext()) if (b.first - a.first <= 400 && a.second == b.second) {
                val seg = frames.filter { it.first > a.first && it.first <= b.first }
                inside += seg.size; still += seg.count { abs(it.second) < 1f }
            }
            assertTrue("$fps fps: still in $still of $inside frames inside steady turning", still <= inside * maxStill)
        }
    }
}
