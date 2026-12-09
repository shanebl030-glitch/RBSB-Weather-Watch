// 0.1.6-dev Stage 2e: the activity's fallback rotary events go to the list opened last that is still
// on screen, never to a hidden one, and clicks that arrive between screens aren't lost.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.sky

import kotlinx.coroutines.channels.Channel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RotaryInputTest {
    @Test fun eventsGoToTheTopListOnlyAndBackWhenItCloses() {
        val home = Channel<Float>(Channel.UNLIMITED); val hours = Channel<Float>(Channel.UNLIMITED)
        val offHome = RotaryInput.register(home)
        RotaryInput.send(136f)
        assertEquals(136f, home.tryReceive().getOrNull())
        val offHours = RotaryInput.register(hours)
        RotaryInput.send(-136f)
        assertEquals("the open detail screen gets it", -136f, hours.tryReceive().getOrNull())
        assertNull("the hidden first screen doesn't", home.tryReceive().getOrNull())
        offHours()
        RotaryInput.send(136f)
        assertEquals("back on the first screen", 136f, home.tryReceive().getOrNull())
        offHome()
        assertEquals(0, RotaryInput.registered)
    }

    @Test fun clicksBetweenScreensWaitForTheNextList() {
        assertEquals(0, RotaryInput.registered)
        RotaryInput.send(136f); RotaryInput.send(136f)
        val next = Channel<Float>(Channel.UNLIMITED)
        val off = RotaryInput.register(next)
        assertEquals(136f, next.tryReceive().getOrNull()); assertEquals(136f, next.tryReceive().getOrNull())
        off()
    }
}
