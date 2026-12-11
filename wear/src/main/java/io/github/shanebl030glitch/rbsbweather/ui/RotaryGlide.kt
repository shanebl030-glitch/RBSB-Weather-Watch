// The bezel glide's arithmetic (Watch 0.1.7-dev Stage C), on its own so it can be tested.
//
// 0.1.6 moved a fixed share of the distance still to go every frame: fastest in the very first frame
// after a notch, then slowing to a stop. On Shane's watch that read as a jump per notch, and in steady
// turning the list kept stopping between notches and being kicked again. Since 0.1.7 the list follows
// the target like a critically damped spring (no bounce, no overshoot), with a position and a speed:
//  - a notch eases in (the speed builds over a couple of frames) and eases out to a stop;
//  - notches that follow each other move the target on while the list keeps its speed, so a turning
//    sequence is one continuous movement, never stopped and restarted;
//  - the time constant follows the turning speed, measured from the bezel's own event times (not from
//    when the app received them; a busy app gets them in clumps): 28 ms for a first or single notch,
//    so it answers on the next frame, and a quarter of the gap between notches (up to 55 ms) while
//    turning steadily, so slow steady turning flows instead of stepping;
//  - turning back stops the list and sends it the other way at once;
//  - the spring is solved exactly for the real time between frames: late frames catch up in time.
// Unchanged from 0.1.6: every notch's distance (136 px on the Watch6 Classic) is scrolled in full and
// the list ends exactly where it did, unless it reaches its top or bottom (then the rest is dropped
// and reported as a boundary).
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign

class RotaryGlide(
    private val minTauMs: Double = ROTARY_TAU_MIN_MS,
    private val maxTauMs: Double = ROTARY_TAU_MAX_MS,
) {
    /** Pixels still to scroll to the target (positive = down). */
    var remaining = 0f
        private set
    /** The list's speed, px per ms (positive = down). */
    var velocity = 0.0
        private set
    /** Pixels asked for by notches since the glide started. */
    var asked = 0f
        private set
    /** Pixels dropped at the top or bottom of the list. */
    var dropped = 0f
        private set
    /** The time constant in use (ms): how quickly the list follows. */
    var tauMs = minTauMs
        private set
    /** The smoothed gap between the last notches turning the same way (ms), or null after a pause. */
    var gapMs: Double? = null
        private set

    private var lastEventMs = -1L
    private var lastSign = 0
    private var nextVelocity = 0.0

    val done: Boolean get() = abs(remaining) < 0.5f && abs(velocity) < DONE_SPEED

    /** A notch of [px], made by the bezel at [eventMs] (its own clock, ms; -1 if unknown). */
    fun add(px: Float, eventMs: Long = -1L) {
        val s = sign(px).toInt()
        val gap = if (eventMs >= 0 && lastEventMs >= 0 && s == lastSign) (eventMs - lastEventMs).toDouble() else null
        gapMs = when {
            gap == null || gap < 0 || gap > STEADY_GAP_MS -> null                 // first, single, or turned back
            else -> gapMs?.let { GAP_SMOOTHING * gap + (1 - GAP_SMOOTHING) * it } ?: gap
        }
        if (lastSign != 0 && s != lastSign && velocity * s < 0) velocity = 0.0   // turned back: at once
        if (s != 0) lastSign = s
        if (eventMs >= 0) lastEventMs = eventMs
        tauMs = gapMs?.let { (it / 4).coerceIn(minTauMs, maxTauMs) } ?: minTauMs
        remaining += px; asked += px
    }

    /** The distance to scroll in a frame [dtMs] after the previous one. */
    fun step(dtMs: Double): Float {
        val dt = dtMs.coerceIn(0.0, MAX_DT_MS)
        val w = 1.0 / tauMs
        val e = -remaining.toDouble()                       // position minus target
        val c = velocity + w * e
        val ex = exp(-w * dt)
        val e2 = (e + c * dt) * ex
        val v2 = (c - w * (e + c * dt)) * ex
        if (abs(e2) < SNAP_PX && abs(v2) < SNAP_SPEED) {    // the last bit at once, and stop
            nextVelocity = 0.0
            return remaining
        }
        nextVelocity = v2
        return (e2 - e).toFloat()
    }

    /**
     * The list took [used] of [step]. Returns true when it was at its top or bottom (it took less than
     * half): the rest is dropped and counted in [dropped].
     */
    fun applied(step: Float, used: Float): Boolean {
        if (abs(step) >= 0.5f && abs(used) < abs(step) * 0.5f) {
            dropped += remaining - used
            remaining = 0f; velocity = 0.0
            return true
        }
        remaining -= used
        velocity = nextVelocity
        if (abs(remaining) < 0.01f && abs(velocity) < SNAP_SPEED) { remaining = 0f; velocity = 0.0 }
        return false
    }

    companion object {
        /** A first or single notch: answers on the next frame (Shane, 12 Dec 2026: "responsive"). */
        const val ROTARY_TAU_MIN_MS = 28.0
        /** The most smoothing, for slow steady turning (gaps of 220 ms and more). */
        const val ROTARY_TAU_MAX_MS = 55.0
        /** Notches further apart than this are single notches (Shane's steady turning: 120–400 ms). */
        const val STEADY_GAP_MS = 400.0
        /** How much the newest gap counts in the smoothed gap. */
        const val GAP_SMOOTHING = 0.5
        /** The time assumed for the first frame of a glide (one 60 Hz frame). */
        const val FIRST_FRAME_MS = 1000.0 / 60.0
        /** Below this distance (px) and speed (px/ms) the rest is scrolled at once. */
        const val SNAP_PX = 2.0
        const val SNAP_SPEED = 0.06
        /** Settled: less than half a pixel to go and slower than 20 px a second. */
        const val DONE_SPEED = 0.02
        /** A frame later than this counts as this (the glide is complete by then anyway). */
        const val MAX_DT_MS = 500.0
    }
}
