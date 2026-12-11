// The bezel's scrolling work for one list (0.1.7-dev Stage A), apart from the modifier so it can be
// tested on its own. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.withFrameNanos
import io.github.shanebl030glitch.rbsbweather.BuildConfig
import io.github.shanebl030glitch.rbsbweather.Perf
import io.github.shanebl030glitch.rbsbweather.sky.RotaryNotch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull

/**
 * How long a bezel scroll session stays open after the list has settled, waiting for the next notch
 * (0.1.7-dev Stage A). Shane's watch, 12 Dec 2026: steady turning left 120–400 ms between notches
 * (median 262 ms), fast turning under 120 ms, so 400 ms keeps a turning sequence in one session.
 * Single notches further apart than this still get a session each.
 */
const val ROTARY_SESSION_HOLD_MS = 400L

/** Numbers each bezel session in the trace. */
private var sessionCount = 0

/** One frame of a glide (Stage D): time since the previous frame, distance moved, what's left. */
private fun frameLog(dtMs: Double, used: Float, g: RotaryGlide) {
    try {
        android.util.Log.i("RBSBInput", "ROTARY frame dt=${"%.1f".format(dtMs)} moved=${"%.1f".format(used)} rem=${"%.0f".format(g.remaining)}" +
            " v=${"%.2f".format(g.velocity)} tau=${"%.0f".format(g.tauMs)}")
    } catch (e: Throwable) { }
}

/** What a bezel session did (for its log line and the tests). */
class RotarySessionStats {
    var notches = 0; var asked = 0f; var moved = 0f; var dropped = 0f
    var frames = 0; var movingMs = 0L; var spanMs = 0L; var heldMs = 0L
    var firstMoveMs = -1L; var afterLastMs = 0L
    var boundary = false; var takenOver = false
}

/**
 * Takes bezel notches (pixels, positive = down, and when the bezel made them) from [notches] and scrolls [state] with them, for as
 * long as the calling coroutine runs. Each session:
 *  - opens on a notch and scrolls with UserInput priority (as a finger does);
 *  - glides every frame (RotaryGlide), taking in new notches as they come;
 *  - once the list has settled, waits up to [holdMs] for the next notch inside the same session, so
 *    a turning sequence starts and ends the scroll once (the screens pause the sky and the icons while
 *    a list scrolls, and starting or ending that is costly on the watch);
 *  - ends when no notch comes in time, when a finger takes over (the rest is dropped: the finger
 *    decides), or at an end of the list (the rest is dropped and reported as a boundary).
 * [onSession] receives each finished session (tests; debug builds also log it).
 */
internal suspend fun runRotarySessions(
    state: ScrollableState,
    notches: ReceiveChannel<RotaryNotch>,
    holdMs: Long = ROTARY_SESSION_HOLD_MS,
    onSession: (RotarySessionStats) -> Unit = {},
) {
    while (true) {
        val first = notches.receive()                                // wait for a turn
        val glide = RotaryGlide()
        val st = RotarySessionStats()
        glide.add(first.px, first.eventMs); st.notches = 1; st.asked = first.px
        val t0 = System.nanoTime()
        var lastEvent = t0; var lastFrame = 0L; var motionEnd = t0
        var segStart = t0; var moving = 0L; var inMotion = true          // time actually moving (not waiting)
        val cookie = ++sessionCount
        Perf.asyncBegin("Rotary.glide", cookie)
        try {
            state.scroll(MutatePriority.UserInput) {
                while (true) {
                    while (!glide.done) {
                        while (true) {
                            val more = notches.tryReceive().getOrNull() ?: break
                            glide.add(more.px, more.eventMs); st.notches++; st.asked += more.px; lastEvent = System.nanoTime()
                        }
                        withFrameNanos { now ->
                            val dt = if (lastFrame == 0L) RotaryGlide.FIRST_FRAME_MS else (now - lastFrame) / 1e6
                            lastFrame = now
                            val step = glide.step(dt)
                            Perf.begin("Rotary.step")
                            val used = scrollBy(step)
                            Perf.end()
                            if (st.firstMoveMs < 0 && used != 0f) st.firstMoveMs = (System.nanoTime() - t0) / 1_000_000
                            st.moved += used; st.frames++
                            if (glide.applied(step, used)) st.boundary = true
                            Perf.counter("rotary.remainingPx", glide.remaining.toLong())
                            // Stage D: every frame of the glide, so the size of each step and the time
                            // between frames can be measured on the watch (debug and perfcheck builds)
                            if (BuildConfig.INPUT_LOGS) frameLog(dt, used, glide)
                        }
                    }
                    motionEnd = System.nanoTime(); moving += motionEnd - segStart; inMotion = false
                    if (st.boundary) break                               // an end of the list: nothing left to wait for
                    // Stage A: settled; the next notch, if it comes soon, carries on in this session
                    val next = withTimeoutOrNull(holdMs) { notches.receive() } ?: break
                    glide.add(next.px, next.eventMs); st.notches++; st.asked += next.px; lastEvent = System.nanoTime()
                    lastFrame = 0L                                       // no frames while waiting: start afresh
                    segStart = System.nanoTime(); inMotion = true
                }
            }
        } catch (e: CancellationException) {
            if (!currentCoroutineContext().isActive) throw e             // the screen itself is going away
            st.takenOver = true                                          // a finger took over the list
            if (inMotion) { motionEnd = System.nanoTime(); moving += motionEnd - segStart }
        }
        val tEnd = System.nanoTime()
        Perf.asyncEnd("Rotary.glide", cookie)
        Perf.counter("rotary.remainingPx", 0)
        st.dropped = glide.dropped + if (st.takenOver) glide.remaining else 0f
        st.movingMs = moving / 1_000_000
        st.spanMs = (motionEnd - t0) / 1_000_000
        st.heldMs = (tEnd - motionEnd) / 1_000_000
        st.afterLastMs = (motionEnd - lastEvent) / 1_000_000
        onSession(st)
        if (BuildConfig.INPUT_LOGS) {
            try {
                // ms: the time the list was moving (as 0.1.6's glide time; the waits between notches
                // inside a session are left out), span: from the first notch to the end of the
                // movement, held: the wait for a next notch after it (Stage A); tau and gap: the
                // smoothing and the turning speed at the end (Stage C).
                android.util.Log.i("RBSBInput", "ROTARY scrolled asked=${st.asked} moved=${st.moved} frames=${st.frames} ms=${st.movingMs}" +
                    " events=${st.notches} firstMs=${st.firstMoveMs} afterLastMs=${st.afterLastMs} span=${st.spanMs} held=${st.heldMs}" +
                    " tau=${"%.0f".format(glide.tauMs)} gap=${glide.gapMs?.let { "%.0f".format(it) } ?: "-"}" +
                    if (st.takenOver) " takenOver=touch dropped=${st.dropped}" else "")
                if (st.boundary) android.util.Log.i("RBSBInput", "ROTARY boundary dropped=${glide.dropped} (the list was at its ${if (glide.dropped > 0) "bottom" else "top"})")
            } catch (e: Throwable) { }
        }
    }
}
