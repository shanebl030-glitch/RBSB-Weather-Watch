// 0.1.6-dev Stage 2c: the first screen's content, now built off the main thread, is the same as
// before at every tick of the screen clock, changes at the same moments, keeps unchanged parts as
// the same objects, and an older background build never replaces a newer one.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import androidx.compose.runtime.mutableStateOf
import io.github.shanebl030glitch.rbsbweather.AboutInfo
import io.github.shanebl030glitch.rbsbweather.data.Freshness
import io.github.shanebl030glitch.rbsbweather.data.Units
import io.github.shanebl030glitch.rbsbweather.scene.conditionsFromSnapshot
import io.github.shanebl030glitch.rbsbweather.sky.SampleData
import io.github.shanebl030glitch.rbsbweather.sync.Snapshot
import io.github.shanebl030glitch.rbsbweather.sync.SyncSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId

class HomeModelTest {
    private val samples = File(System.getProperty("rbsb.samples") ?: "../sync/samples", "snapshot/valid").let { d ->
        SampleData.decode(d.listFiles { f -> f.name.endsWith(".json") }!!.associate { it.name.removeSuffix(".json") to it.readText() })
    }.associateBy { it.name }
    private val st = Units.DEFAULT_SETTINGS
    private val akl = ZoneId.of("Pacific/Auckland")

    private fun inputs(s: Snapshot, now: Long, st: SyncSettings = this.st, phone: PhoneStatus = PhoneStatus.CONNECTED) =
        HomeInputs(s, st, now, "0.1.6-dev", phone, null, akl, wallMs = now)

    /**
     * The way 0.1.5 worked these out inside the screen (copied from its HomeScreen and WeatherApp):
     * each part recomputed at the first tick of a new half-minute or minute, the title and About
     * lines at every tick.
     */
    private class OldWay(val s: Snapshot, val st: SyncSettings, val zone: ZoneId) {
        var lk = -1L; var mk = -1L; var ck: Pair<Long, Boolean>? = null
        lateinit var lines: SkyLines; lateinit var cond: io.github.shanebl030glitch.rbsbweather.scene.Conditions
        lateinit var hours: List<HourRow>; lateinit var days: List<DayRow>; lateinit var details: List<Detail>
        lateinit var wind: WindInfo; lateinit var warnings: List<WarningCard>; var note: String? = null; var moon: MoonInfo? = null
        lateinit var title: String; lateinit var about: List<String>
        fun at(now: Long, phone: PhoneStatus) {
            if (now / 30_000 != lk) { lk = now / 30_000; lines = SkyLinesBuilder.build(s, st, now, zone) }
            val fh = lines.freshness == Freshness.STALE || lines.freshness == Freshness.VERY_STALE
            if (ck != (now / 60_000 to fh)) { ck = now / 60_000 to fh; cond = conditionsFromSnapshot(s, now, forecastHour = fh) }
            if (now / 60_000 != mk) {
                mk = now / 60_000
                hours = Rows.hours(s, st, now); days = Rows.days(s, st, now); details = Rows.nowDetails(s, st, now)
                wind = Rows.wind(s, st, now); warnings = Rows.warnings(s, st, now, zone); note = Rows.warningsNote(s, st, now, zone)
                moon = MoonInfoBuilder.build(s, now, st.clock, zone)
            }
            title = Rows.nowTitle(s, st, now)
            about = AboutInfo.lines("0.1.6-dev", HomeModel.statusLines(s, st, now, phone, null, zone))
        }
    }

    @Test fun sameContentAsBeforeAtEveryTickForSixHours() {
        for (name in listOf("clear-day", "rain-night", "warnings-active").filter { it in samples } + samples.keys.take(3)) {
            val s = samples.getValue(name).snapshot
            val old = OldWay(s, st, akl)
            var model: HomeModel? = null
            var t = s.fetchedAt + 7_000
            val end = s.fetchedAt + 6 * 3_600_000L
            var ticks = 0
            while (t < end) {
                val phone = if ((t / 600_000) % 2 == 0L) PhoneStatus.CONNECTED else PhoneStatus.NOT_CONNECTED
                old.at(t, phone)
                model = HomeModel.build(inputs(s, t, phone = phone), model)
                val m = model
                val at = "$name at +${(t - s.fetchedAt) / 1000}s"
                assertEquals("lines $at", old.lines, m.lines); assertEquals("cond $at", old.cond, m.cond)
                assertEquals("hours $at", old.hours, m.hours); assertEquals("days $at", old.days, m.days)
                assertEquals("details $at", old.details, m.details); assertEquals("wind $at", old.wind, m.wind)
                assertEquals("warnings $at", old.warnings, m.warnings); assertEquals("note $at", old.note, m.warningsNote)
                assertEquals("moon $at", old.moon, m.moon); assertEquals("title $at", old.title, m.nowTitle)
                assertEquals("about $at", old.about, m.about); assertEquals(0L, m.skyOffsetMs)
                t += 15_000; ticks++
            }
            assertTrue(ticks > 1000)
        }
    }

    @Test fun unchangedPartsStayTheSameObjectsAndAnUnchangedModelIsKept() {
        val s = samples.getValue("clear-day").snapshot
        val t0 = s.fetchedAt / 60_000 * 60_000 + 60_000 + 1_000          // early in a minute
        val a = HomeModel.build(inputs(s, t0), null)
        val b = HomeModel.build(inputs(s, t0 + 15_000), a)                  // same half-minute
        assertSame("nothing changed: the same model, so the screen isn't redrawn", a, b)
        val c = HomeModel.build(inputs(s, t0 + 60_000), b)                  // next minute
        assertSame("rows equal to before stay the same objects", a.days, c.days)
        assertSame(a.hours, c.hours)
        val other = st.copy(animations = !st.animations)
        val d = HomeModel.build(inputs(s, t0 + 60_000, st = other), c)      // new settings: rebuilt
        assertEquals(other, d.built.settings)
        assertNotSame(c, d)
    }

    @Test fun skyClockOffsetIsZeroForLiveDataAndTheSamplesOwnMomentOtherwise() {
        val s = samples.getValue("clear-day").snapshot
        val live = HomeModel.build(HomeInputs(s, st, 1_000_000_000_000, "v", PhoneStatus.UNKNOWN, null, akl, wallMs = 1_000_000_000_004), null)
        assertEquals(0L, live.skyOffsetMs)
        val sample = HomeModel.build(HomeInputs(s, st, 1_000_000_000_000, "v", PhoneStatus.UNKNOWN, "x", akl, wallMs = 1_000_003_600_000), null)
        assertEquals(-3_600_000L, sample.skyOffsetMs)
    }

    @Test fun anOlderBuildNeverReplacesANewerOne() = runBlocking {
        val target = mutableStateOf("built-1")
        val keys = flow { emit(1); emit(2); delay(20); emit(3) }       // 1 is the first (built at once)
        val shown = rebuilds(keys, { a, b -> a == b }, Dispatchers.Default, target) { k, _ ->
            if (k == 2) Thread.sleep(300)                                // slow: 3 arrives meanwhile
            "built-$k"
        }.toList()
        assertEquals(listOf("built-3"), shown)
        assertEquals("built-3", target.value)
    }

    @Test fun noRebuildWhenNothingThatMattersChanged() = runBlocking {
        val target = mutableStateOf("first")
        var builds = 0
        val keys = flow { emit(60_001L); emit(60_500L); emit(119_999L); emit(120_000L) }
        rebuilds(keys, { a, b -> a / 60_000 == b / 60_000 }, Dispatchers.Default, target) { k, _ -> builds++; "m${k / 60_000}" }.toList()
        assertEquals(1, builds)
        assertEquals("m2", target.value)
    }

    @Test fun buildSequenceOnlyTheNewestCounts() {
        val q = BuildSequence()
        val a = q.next(); val b = q.next()
        assertTrue(q.isLatest(b)); assertTrue(!q.isLatest(a))
    }
}
