// The bezel glide's arithmetic (Watch 0.1.6-dev, Stage 2e), on its own so it can be tested.
// Every bezel click adds its distance (136 px on the Watch6 Classic) to what is still to go; each
// frame the list moves a share of that, decided by the time since the previous frame rather than
// by counting frames. Stage 0 found the old glide moved 34 % of the rest per frame, so when frames
// came late (the main thread busy building rows) the glide stretched out in time and fell behind
// the hand. With the share worked out from time, a 60 Hz frame still moves 34 % (the same feel when
// all is well), and a late frame moves as far as the time that passed: the list keeps up.
//  - Nothing is dropped: every click's distance is scrolled, unless the list reaches its top or
//    bottom (then the rest is dropped and reported as a boundary, separately from movement).
//  - Turning back takes effect on the next frame: the remaining distance changes sign.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import kotlin.math.abs
import kotlin.math.exp

class RotaryGlide(private val tauMs: Double = ROTARY_TAU_MS) {
    /** Pixels still to scroll (positive = down). */
    var remaining = 0f
        private set
    /** Pixels asked for by clicks since the glide started. */
    var asked = 0f
        private set
    /** Pixels dropped at the top or bottom of the list. */
    var dropped = 0f
        private set

    val done: Boolean get() = abs(remaining) < 0.5f

    fun add(px: Float) { remaining += px; asked += px }

    /** The distance to scroll in a frame [dtMs] after the previous one. */
    fun step(dtMs: Double): Float {
        if (abs(remaining) < SNAP_PX) return remaining                 // the last bit at once
        val share = 1.0 - exp(-dtMs.coerceIn(0.0, MAX_DT_MS) / tauMs)
        return (remaining * share).toFloat()
    }

    /**
     * The list took [used] of [step]. Returns true when it was at its top or bottom (it took less than
     * half): the rest is dropped and counted in [dropped].
     */
    fun applied(step: Float, used: Float): Boolean {
        if (abs(step) >= 0.5f && abs(used) < abs(step) * 0.5f) {
            dropped += remaining - used
            remaining = 0f
            return true
        }
        remaining -= used
        if (abs(remaining) < 0.01f) remaining = 0f
        return false
    }

    companion object {
        /**
         * The time constant: at 60 frames a second 1 - e^(-16.67/40.1) = 0.34 of the rest per frame,
         * exactly what 0.1.5 moved per frame (ROTARY_CHASE), so a smooth watch feels the same.
         */
        const val ROTARY_TAU_MS = 40.1
        /** The time assumed for the first frame of a glide (one 60 Hz frame). */
        const val FIRST_FRAME_MS = 1000.0 / 60.0
        /** Below this the rest is scrolled at once (as before). */
        const val SNAP_PX = 2f
        /** A frame later than this counts as this (the glide is complete by then anyway). */
        const val MAX_DT_MS = 500.0
    }
}
