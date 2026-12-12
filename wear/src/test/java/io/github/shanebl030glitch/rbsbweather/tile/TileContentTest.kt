// What the Weather Tile shows (0.1.8-dev): every state, the exact age boundaries, units and clock
// formats, missing values, the hour strip, warnings (including expiry with no new sync), midnight,
// a place in another time zone, and New Zealand's daylight-saving change days. Plain JVM tests.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.tile

import io.github.shanebl030glitch.rbsbweather.data.WeatherView
import io.github.shanebl030glitch.rbsbweather.sync.ClockFormat
import io.github.shanebl030glitch.rbsbweather.sync.MinWarningLevel
import io.github.shanebl030glitch.rbsbweather.sync.SyncSettings
import io.github.shanebl030glitch.rbsbweather.sync.TemperatureUnit
import io.github.shanebl030glitch.rbsbweather.sync.WarningLevel
import io.github.shanebl030glitch.rbsbweather.tile.TileScenarios.HOUR
import io.github.shanebl030glitch.rbsbweather.tile.TileScenarios.MIN
import io.github.shanebl030glitch.rbsbweather.tile.TileScenarios.snapshot
import io.github.shanebl030glitch.rbsbweather.tile.TileScenarios.warning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

class TileContentTest {
    private val nz = ZoneId.of("Pacific/Auckland")
    private fun at(s: String, zone: ZoneId = nz) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private val st = SyncSettings(sentAt = 0L)
    private val now = at("2026-12-12T19:42")

    // ---------------------------------------------------------------- states

    @Test fun noWeatherYet() {
        val f = TileContent.frame(null, null, now)
        assertEquals(TileState.NO_DATA, f.state)
        assertEquals("RBSB-Weather", f.place)
        assertEquals(listOf("No weather yet", "Open RBSB-Weather", "on your phone"), f.lines)
        val tl = TileContent.timeline(null, null, now)
        assertEquals(1, tl.size); assertNull(tl[0].startMs); assertNull(tl[0].endMs)
    }

    @Test fun upToDate() {
        val s = snapshot(now, ageMs = 10 * MIN, currentCode = 2, codes = listOf(2, 3, 61, 61))
        val f = TileContent.frame(s, st, now)
        assertEquals(TileState.CURRENT, f.state)
        assertEquals("Auckland", f.place)
        assertEquals("18°", f.temperature)
        assertEquals("Partly cloudy", f.condition)
        assertEquals("H 21°  L 13°", f.highLow)
        assertNull(f.note)
        assertEquals("Updated 19:32", f.updated)
        assertFalse(f.updatedOld)
        assertEquals(listOf("20:00", "21:00", "22:00", "23:00"), f.hours.map { it.label })
        assertNull(f.warning)
    }

    @Test fun ageBoundariesAreExact() {
        val s = snapshot(now, ageMs = 10 * MIN)
        val fetched = s.fetchedAt
        assertEquals(TileState.CURRENT, TileContent.frame(s, st, fetched + 3 * HOUR - 1).state)
        val older = TileContent.frame(s, st, fetched + 3 * HOUR)
        assertEquals(TileState.OLDER, older.state)
        assertTrue(older.updatedOld)
        assertEquals("Forecast for 22:00", older.note)           // 22:32 is in the 22:00 forecast hour
        assertEquals(TileState.OLDER, TileContent.frame(s, st, fetched + 12 * HOUR - 1).state)
        val veryOld = TileContent.frame(s, st, fetched + 12 * HOUR)
        assertEquals(TileState.VERY_OLD, veryOld.state)
        assertEquals("Updated Sat 19:32", veryOld.updated)        // now on Sunday: the day is named
        val end = WeatherView.forecastEnd(s)
        assertEquals(TileState.VERY_OLD, TileContent.frame(s, st, end - 1).state)
        val expired = TileContent.frame(s, st, end)
        assertEquals(TileState.EXPIRED, expired.state)
        assertEquals(listOf("Weather out of date", "Last update 12 Dec 19:32", "Open the phone app"), expired.lines)
        assertEquals("", expired.temperature)                     // no temperature once out of date
    }

    @Test fun olderDataShowsTheForecastForThisHour() {
        val s = snapshot(now, ageMs = 4 * HOUR, codes = listOf(3, 61, 61, 3), temps = { i -> 10.0 + i })
        val f = TileContent.frame(s, st, now)
        assertEquals(TileState.OLDER, f.state)
        assertEquals("Forecast for 19:00", f.note)
        // the forecast hour 19:00 is the 4th hour from the 15:00 fetch hour: code 3, 14°
        assertEquals("Overcast", f.condition)
        assertEquals("14°", f.temperature)
        assertEquals("Updated 15:42", f.updated)
    }

    // ---------------------------------------------------------------- units, clock, missing values

    @Test fun fahrenheitAndTwelveHourClock() {
        val s = snapshot(now)
        val f = TileContent.frame(s, st.copy(temperatureUnit = TemperatureUnit.F, clock = ClockFormat.H12), now)
        assertEquals("64°", f.temperature)                        // 18 °C
        assertEquals("H 70°  L 55°", f.highLow)
        assertEquals(listOf("8 pm", "9 pm", "10 pm", "11 pm"), f.hours.map { it.label })
        assertEquals("Updated 7:32 pm", f.updated)
    }

    @Test fun missingValuesAreNeverGuessed() {
        val s = snapshot(now, currentTemp = null, high = null, low = null, place = "  ")
        val f = TileContent.frame(s, st, now)
        assertEquals("--°", f.temperature)
        assertNull(f.highLow)
        assertEquals("RBSB-Weather", f.place)
        val noDays = snapshot(now, days = 0)
        assertNull(TileContent.frame(noDays, st, now).highLow)
        val fewHours = snapshot(now, ageMs = 10 * MIN, hours = 3)            // 19:00, 20:00, 21:00
        assertEquals(listOf("20:00", "21:00"), TileContent.frame(fewHours, st, now).hours.map { it.label })
        assertEquals(3, TileContent.frame(s, st, now, hourCount = 3).hours.size)
    }

    // ---------------------------------------------------------------- the hour strip

    @Test fun hourStripStartsAtTheNextWholeHour() {
        val s = snapshot(now)
        assertEquals("20:00", TileContent.frame(s, st, at("2026-12-12T19:59")).hours.first().label)
        assertEquals("21:00", TileContent.frame(s, st, at("2026-12-12T20:00")).hours.first().label)
    }

    @Test fun acrossMidnight() {
        val late = at("2026-12-12T23:30")
        val base = snapshot(late, ageMs = 20 * MIN)
        val s = base.copy(daily = base.daily.mapIndexed { i, d -> d.copy(tempMax = 21.0 + i, tempMin = 13.0 + i) })
        val f = TileContent.frame(s, st, late)
        assertEquals(listOf("00:00", "01:00", "02:00", "03:00"), f.hours.map { it.label })
        assertEquals("H 21°  L 13°", f.highLow)
        val midnight = at("2026-12-13T00:00")
        val tl = TileContent.timeline(s, st, late)
        val after = tl.first { it.startMs == midnight }.frame
        assertEquals("H 22°  L 14°", after.highLow)              // the new day's high and low at midnight
        assertEquals("Updated Sat 23:10", after.updated)          // the update is now "yesterday"
    }

    @Test fun placeInAnotherTimeZoneUsesThePlacesTime() {
        val saved = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Auckland"))       // the watch
            val ny = ZoneId.of("America/New_York")
            val t = at("2026-12-12T08:15", ny)
            val s = snapshot(t, zone = "America/New_York", place = "New York")
            val f = TileContent.frame(s, st, t)
            assertEquals(listOf("09:00", "10:00", "11:00", "12:00"), f.hours.map { it.label })
            assertEquals("Updated 08:05", f.updated)
        } finally { TimeZone.setDefault(saved) }
    }

    @Test fun daylightSavingStarts() {
        // 27 Sep 2026: 02:00 NZST becomes 03:00 NZDT; there is no 02:00.
        val t = at("2026-09-27T00:30")
        val s = snapshot(t, ageMs = 5 * MIN)
        val labels = TileContent.frame(s, st, t).hours.map { it.label }
        assertEquals(listOf("01:00", "03:00", "04:00", "05:00"), labels)
        val tl = TileContent.timeline(s, st, t)
        val starts = tl.mapNotNull { it.startMs }
        assertEquals(starts.sorted(), starts); assertEquals(starts.distinct(), starts)
        // one real hour after 01:00 NZST comes 03:00 NZDT
        assertTrue(starts.contains(at("2026-09-27T01:00")))
        assertTrue(starts.contains(at("2026-09-27T03:00")))
        assertEquals(HOUR, at("2026-09-27T03:00") - at("2026-09-27T01:00"))
    }

    @Test fun daylightSavingEnds() {
        // 5 Apr 2026: 03:00 NZDT becomes 02:00 NZST; the hour 02:00 happens twice and is sent once.
        val t = at("2026-04-05T00:30")
        val s = snapshot(t, ageMs = 5 * MIN)
        val f = TileContent.frame(s, st, t)
        val labels = f.hours.map { it.label }
        assertEquals(labels.distinct(), labels)
        assertEquals("01:00", labels.first())
        val starts = TileContent.timeline(s, st, t).mapNotNull { it.startMs }
        assertEquals(starts.sorted(), starts); assertEquals(starts.distinct(), starts)
    }

    // ---------------------------------------------------------------- warnings (decision T4)

    @Test fun orangeWarningInForceReplacesTheHourStrip() {
        val w = warning(WarningLevel.ORANGE, "Heavy rain", now - HOUR, at("2026-12-12T23:00"))
        val f = TileContent.frame(snapshot(now, warnings = listOf(w)), st, now)
        assertEquals(TileWarning(WarningLevel.ORANGE, "ORANGE WARNING", "Heavy rain · until 23:00"), f.warning)
    }

    @Test fun onlyRedAndOrangeAreShown() {
        val y = warning(WarningLevel.YELLOW, "Strong wind", now - HOUR, now + HOUR)
        assertNull(TileContent.frame(snapshot(now, warnings = listOf(y)), st, now).warning)
        val r = warning(WarningLevel.RED, "Heavy rain", now - HOUR, now + 30 * HOUR)
        val o = warning(WarningLevel.ORANGE, "Strong wind", now - HOUR, now + HOUR)
        val f = TileContent.frame(snapshot(now, warnings = listOf(o, r, y)), st, now)
        assertEquals("RED WARNING +1", f.warning!!.heading)
        assertEquals("Heavy rain · until Mon 01:42", f.warning!!.detail)
    }

    @Test fun thePhonesMinimumLevelIsRespected() {
        val o = warning(WarningLevel.ORANGE, "Heavy rain", now - HOUR, now + HOUR)
        val f = TileContent.frame(snapshot(now, warnings = listOf(o)), st.copy(minWarningLevel = MinWarningLevel.RED), now)
        assertNull(f.warning)
    }

    @Test fun warningsStartAndExpireOnTimeWithoutAnotherSync() {
        val start = now + 40 * MIN; val end = now + 2 * HOUR + 10 * MIN
        val s = snapshot(now, warnings = listOf(warning(WarningLevel.ORANGE, "Heavy rain", start, end)))
        val tl = TileContent.timeline(s, st, now)
        assertNull(tl.first().frame.warning)                                    // not started yet
        val during = tl.first { it.startMs == start }
        assertEquals("ORANGE WARNING", during.frame.warning!!.heading)
        val after = tl.first { it.startMs == end }
        assertNull(after.frame.warning)                                         // gone at its end time
        assertEquals(4, after.frame.hours.size)                                 // the hour strip is back
    }

    // ---------------------------------------------------------------- the timeline

    @Test fun timelineIsContiguousAndMatchesEveryMoment() {
        val s = snapshot(now, ageMs = 2 * HOUR + 50 * MIN,
            warnings = listOf(warning(WarningLevel.RED, "Heavy rain", now + 3 * HOUR, now + 5 * HOUR)))
        val tl = TileContent.timeline(s, st, now)
        assertNull(tl.first().startMs); assertNull(tl.last().endMs)
        for (i in 1 until tl.size) {
            assertEquals(tl[i - 1].endMs, tl[i].startMs)
            assertNotEquals(tl[i - 1].frame, tl[i].frame)                      // identical neighbours are merged
            assertTrue(tl[i].startMs!! <= now + TileContent.HORIZON_MS)
        }
        // every frame is exactly what frame() gives at its start and just before its end
        for (e in tl) {
            val start = e.startMs ?: now
            assertEquals(e.frame, TileContent.frame(s, st, start))
            e.endMs?.let { assertEquals(e.frame, TileContent.frame(s, st, it - 1)) }
        }
        // the 3 h threshold (10 min from now) and each hour start are change points
        assertTrue(tl.any { it.startMs == s.fetchedAt + 3 * HOUR })
        assertTrue(tl.any { it.startMs == at("2026-12-12T20:00") })
    }

    @Test fun dayAndNightIconsFollowSunriseAndSunset() {
        val s = snapshot(now)                                                   // sunset 20:30
        assertTrue(TileContent.frame(s, st, at("2026-12-12T20:29")).isDay)
        assertFalse(TileContent.frame(s, st, at("2026-12-12T20:30")).isDay)
        assertTrue(TileContent.timeline(s, st, now).any { it.startMs == at("2026-12-12T20:30") })
    }

    @Test fun screenshotScenariosGiveTheirIntendedStates() {
        val want = mapOf("fresh_day" to TileState.CURRENT, "rain_night" to TileState.CURRENT, "clear_night" to TileState.CURRENT,
            "stale" to TileState.OLDER, "very_stale" to TileState.VERY_OLD, "long_names" to TileState.CURRENT,
            "warning" to TileState.CURRENT, "expired" to TileState.EXPIRED, "no_data" to TileState.NO_DATA)
        for ((name, s) in TileScenarios.screenshotSet(now)) assertEquals(name, want[name], TileContent.frame(s, st, now).state)
        val night = TileContent.frame(TileScenarios.screenshotSet(now).toMap()["rain_night"], st, now)
        assertFalse(night.isDay); assertTrue(night.hours.none { it.isDay })
        assertTrue(TileContent.frame(TileScenarios.screenshotSet(now).toMap()["warning"], st, now).warning != null)
    }
}
