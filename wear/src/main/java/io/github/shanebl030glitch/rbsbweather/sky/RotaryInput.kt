// Rotary input (bezel or crown). Compose's onRotaryScrollEvent only receives events when a list
// holds input focus; the activity also passes on any rotary event no view used
// (MainActivity.onGenericMotionEvent), so turning the bezel always works.
// 0.1.6-dev Stage 2e: those fallback events now go to exactly one list, the one opened last that is
// still on screen. Before, every open list took turns at one shared queue, so with the first screen
// still alive under a detail screen a click could go to the list you couldn't see (Stage 0).
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.sky

import io.github.shanebl030glitch.rbsbweather.BuildConfig
import kotlinx.coroutines.channels.Channel

/**
 * One bezel notch: its distance in pixels (positive = clockwise / down) and when the bezel made it,
 * on Android's uptime clock in ms (0.1.7-dev Stage C: the glide measures the turning speed from these
 * times, not from when the app received the notch; a busy app receives them in clumps).
 */
data class RotaryNotch(val px: Float, val eventMs: Long)

object RotaryInput {
    private val targets = ArrayList<Channel<RotaryNotch>>()
    /** Clicks that arrived while no list was ready (opening, closing): given to the next list. */
    private val waiting = ArrayDeque<RotaryNotch>()

    /** A rotary event from the activity's fallback, in pixels (positive = clockwise / down). */
    fun send(pixels: Float, eventMs: Long = -1L) {
        // 1.0.0-rc1: the per-notch log line only in debug and perfcheck builds (INPUT_LOGS); the bezel
        // code path itself is unchanged.
        if (BuildConfig.INPUT_LOGS) try { android.util.Log.i("RBSBInput", "ROTARY activity $pixels px") } catch (e: Throwable) { }
        val n = RotaryNotch(pixels, eventMs)
        synchronized(this) {
            val t = targets.lastOrNull()
            if (t != null) t.trySend(n) else if (waiting.size < MAX_WAITING) waiting.addLast(n)
        }
    }

    /**
     * [to] receives the fallback events from now on, until the returned function is called (when its
     * list leaves the screen); then the list opened before it receives them again.
     */
    fun register(to: Channel<RotaryNotch>): () -> Unit {
        synchronized(this) {
            targets.add(to)
            while (waiting.isNotEmpty()) to.trySend(waiting.removeFirst())
        }
        return { synchronized(this) { targets.remove(to) } }
    }

    /** How many lists are registered now (for the tests). */
    val registered: Int get() = synchronized(this) { targets.size }

    /** A rotary event seen by the list itself (Compose focus path); logged for the emulator test (INPUT_LOGS builds only). */
    fun seen(pixels: Float) {
        if (BuildConfig.INPUT_LOGS) try { android.util.Log.i("RBSBInput", "ROTARY compose $pixels px") } catch (e: Throwable) { }
    }

    /** Pixels of rotation that move one sample. */
    const val STEP_PIXELS = 60f

    private const val MAX_WAITING = 64
}
