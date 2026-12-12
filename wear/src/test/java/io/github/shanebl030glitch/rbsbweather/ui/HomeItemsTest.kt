// 0.1.6-dev Stage 2d: the first screen's list items. Every sample at several ages gives unique,
// stable keys, all sections in the same order as 0.1.5, the debug "scrollTo" names, content types
// for reuse, and the same rows as the model. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import io.github.shanebl030glitch.rbsbweather.data.Units
import io.github.shanebl030glitch.rbsbweather.sky.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId

class HomeItemsTest {
    private val samples = File(System.getProperty("rbsb.samples") ?: "../sync/samples", "snapshot/valid").let { d ->
        SampleData.decode(d.listFiles { f -> f.name.endsWith(".json") }!!.associate { it.name.removeSuffix(".json") to it.readText() })
    }.associateBy { it.name }

    private fun model(name: String, ageMs: Long): HomeModel {
        val s = samples.getValue(name).snapshot
        val now = s.fetchedAt + ageMs
        return HomeModel.build(HomeInputs(s, Units.DEFAULT_SETTINGS, now, "v", PhoneStatus.CONNECTED, null, ZoneId.of("Pacific/Auckland"), now), null)
    }

    @Test fun everySampleAtEveryAgeHasUniqueKeysAndAllSectionsInOrder() {
        var checked = 0
        for (name in samples.keys) for (age in listOf(5L, 90L, 4 * 60L, 14 * 60L, 72 * 60L).map { it * 60_000 }) {
            val m = model(name, age)
            val items = homeItems(m)
            val keys = items.map { it.key }
            assertEquals("$name +$age: keys unique", keys.size, keys.toSet().size)
            val titles = items.filterIsInstance<HomeItem.Title>().map { it.key }
            assertEquals("$name +$age: sections in order", HOME_SECTIONS.drop(1), titles)
            assertEquals("$name +$age: one gap after each section", 7, items.count { it is HomeItem.End })
            assertEquals("$name: hour rows", m.hours.take(6), items.filterIsInstance<HomeItem.Hour>().map { it.row })
            assertEquals("$name: day rows", m.days, items.filterIsInstance<HomeItem.Day>().map { it.row })
            assertEquals("$name: details", m.details, items.filterIsInstance<HomeItem.DetailLine>().map { it.detail })
            assertEquals("$name: warnings", m.warnings, items.filterIsInstance<HomeItem.Warning>().map { it.card })
            assertEquals("$name: about lines", m.about, items.filterIsInstance<HomeItem.AboutLine>().map { it.line })
            assertTrue("$name: icon rows have the icon content types",
                items.filter { it is HomeItem.Hour || it is HomeItem.Day }.all { it.type in ICON_ITEM_TYPES })
            checked++
        }
        assertTrue(checked >= 18 * 5)
    }

    @Test fun keysStayTheSameWhileTheRowMeansTheSameThing() {
        val a = homeItems(model("clear-day", 10 * 60_000L))
        val b = homeItems(model("clear-day", 11 * 60_000L))
        assertEquals("the same keys a minute later", a.map { it.key }, b.map { it.key })
        assertEquals("the same forecast rows a minute later", a.filter { it is HomeItem.Hour || it is HomeItem.Day }, b.filter { it is HomeItem.Hour || it is HomeItem.Day })
        val days = a.filterIsInstance<HomeItem.Day>().map { it.key }
        assertTrue(days.all { it.startsWith("day:20") })               // keyed by date, not position
    }

    // 1.0.0-rc1 (plan section 3): the "Sky: ..." timing line at the end of About is a developer reading,
    // listed in debug and perfcheck builds only. Everything else on the page is identical.
    @Test fun skyTimingLineOnlyWithDiagnostics() {
        val m = model("clear-day", 10 * 60_000L)
        val dev = homeItems(m, skyPerf = true)
        val release = homeItems(m, skyPerf = false)
        assertEquals(1, dev.count { it is HomeItem.SkyPerf })
        assertEquals(0, release.count { it is HomeItem.SkyPerf })
        assertEquals("nothing else changes", dev.filter { it !is HomeItem.SkyPerf }, release)
        assertTrue("About still ends with its gap", release.last() is HomeItem.End)
    }
}
