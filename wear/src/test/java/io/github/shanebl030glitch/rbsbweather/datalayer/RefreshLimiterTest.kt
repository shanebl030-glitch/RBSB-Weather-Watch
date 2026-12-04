// The refresh request limit (decision D4) over a simulated hour of app opens and closes, with the
// last request kept on disk across restarts. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.datalayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class RefreshLimiterTest {
    private fun file() = File(Files.createTempDirectory("rbsb-refresh").toFile().apply { deleteOnExit() }, "weather/last-refresh-request")

    @Test fun anHourOfOpensAndClosesSendsAtMostOneEveryTenMinutes() {
        val f = file()
        val t0 = 1_795_867_530_000L
        val sent = mutableListOf<Long>()
        // the app opened every minute for an hour, a fresh limiter each time (as after a restart);
        // the data is two hours old throughout (the phone never answered)
        for (m in 0..60) {
            val now = t0 + m * 60_000L
            val lim = RefreshLimiter(f)
            if (lim.due(dataAgeMs = 2 * 3_600_000L + m * 60_000L, nowMs = now)) { lim.sent(now); sent += now }
        }
        assertEquals(listOf(0, 10, 20, 30, 40, 50, 60), sent.map { ((it - t0) / 60_000).toInt() })
    }

    @Test fun freshDataIsNeverRequestedAndNoDataAlwaysIsFirstTime() {
        val lim = RefreshLimiter(file())
        assertNull(lim.lastRequest())
        assertFalse(lim.due(dataAgeMs = 10 * 60_000L, nowMs = 1_000_000_000_000L))     // 10 min old
        assertTrue(lim.due(dataAgeMs = null, nowMs = 1_000_000_000_000L))             // nothing yet
        assertTrue(lim.due(dataAgeMs = 46 * 60_000L, nowMs = 1_000_000_000_000L))     // over 45 min
    }

    @Test fun aDamagedFileOrAClockMovedBackDoesNotBlockRequests() {
        val f = file(); f.parentFile!!.mkdirs()
        f.writeText("not a number")
        assertTrue(RefreshLimiter(f).due(null, 1_000_000_000_000L))
        val lim = RefreshLimiter(f)
        lim.sent(2_000_000_000_000L)                                            // a request "in the future"
        assertTrue(lim.due(null, 1_000_000_000_000L))
    }
}
