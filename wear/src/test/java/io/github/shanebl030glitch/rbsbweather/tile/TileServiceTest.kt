// The Weather Tile service end to end on Robolectric (0.1.8-dev): weather stored the way the phone
// link stores it, then a Tile request and a resources request as the system makes them, checked
// on the layouts it returns: the texts and pictures of each state, the tap action, the refresh
// interval, the timeline, 3 columns on narrow screens, every picture decodable at its size, and
// every layout fitting the round screen at normal font size. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.tile

import android.graphics.BitmapFactory
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.DimensionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import io.github.shanebl030glitch.rbsbweather.MainActivity
import io.github.shanebl030glitch.rbsbweather.data.Outcome
import io.github.shanebl030glitch.rbsbweather.sync.Snapshot
import io.github.shanebl030glitch.rbsbweather.sync.SnapshotCodec
import io.github.shanebl030glitch.rbsbweather.ui.WeatherRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TileServiceTest {
    private val service = Robolectric.buildService(WeatherTileService::class.java).create().get()

    private fun params(w: Int) = DeviceParametersBuilders.DeviceParameters.Builder()
        .setScreenWidthDp(w).setScreenHeightDp(w).setScreenDensity(2f)
        .setScreenShape(DeviceParametersBuilders.SCREEN_SHAPE_ROUND).build()

    private fun store(s: Snapshot?) {
        val st = WeatherRepository.store(service)
        st.clear()
        if (s != null) assertEquals(Outcome.Saved, st.offerSnapshot(SnapshotCodec.encode(s), System.currentTimeMillis()))
    }

    private fun tile(w: Int = 216): TileBuilders.Tile =
        service.buildTile(RequestBuilders.TileRequest.Builder().setDeviceConfiguration(params(w)).build())

    private fun firstRoot(t: TileBuilders.Tile): LayoutElement = t.tileTimeline!!.timelineEntries.first().layout!!.root!!

    /** Texts and picture ids in a layout, in order. */
    private fun walk(e: LayoutElement, texts: MutableList<String>, images: MutableList<String>) {
        when (e) {
            is LayoutElementBuilders.Box -> e.contents.forEach { walk(it, texts, images) }
            is LayoutElementBuilders.Column -> e.contents.forEach { walk(it, texts, images) }
            is LayoutElementBuilders.Row -> e.contents.forEach { walk(it, texts, images) }
            is LayoutElementBuilders.Text -> e.text?.value?.let { texts += it }
            is LayoutElementBuilders.Image -> e.resourceId?.value?.let { images += it }
        }
    }

    private fun content(t: TileBuilders.Tile): Pair<List<String>, List<String>> {
        val texts = mutableListOf<String>(); val images = mutableListOf<String>()
        walk(firstRoot(t), texts, images)
        return texts to images
    }

    private fun dp(d: Any?): Float = (d as? DimensionBuilders.DpProp)?.value ?: 0f

    /** Where the lowest box ends (its layer's top padding plus its height), in dp. */
    private fun stackHeight(t: TileBuilders.Tile): Float {
        val root = firstRoot(t) as LayoutElementBuilders.Box
        return root.contents.maxOf { layer ->
            val l = layer as LayoutElementBuilders.Box
            val top = dp(l.modifiers?.padding?.top)
            val inner = l.contents.single()
            top + when (inner) {
                is LayoutElementBuilders.Box -> dp(inner.height)
                is LayoutElementBuilders.Image -> dp(inner.height)
                else -> 0f
            }
        }
    }

    @Test fun upToDateWeather() {
        val now = System.currentTimeMillis()
        store(TileScenarios.snapshot(now, currentCode = 2, codes = listOf(2, 3, 61, 61)))
        val t = tile()
        assertEquals(TileContent.REFRESH_MS, t.freshnessIntervalMillis)
        assertTrue(t.resourcesVersion.startsWith("t1-"))
        val entries = t.tileTimeline!!.timelineEntries
        assertTrue("a prepared timeline, not one frame", entries.size > 3)
        val (texts, images) = content(t)
        assertTrue(texts.containsAll(listOf("Auckland", "18°", "Partly cloudy", "H 21°  L 13°")))
        assertEquals(4, texts.count { Regex("""\d\d:00""").matches(it) })
        assertTrue(texts.any { it.startsWith("Updated ") })
        assertTrue(images.first().startsWith("h_2_"))
        assertEquals(5, images.size)                                             // the big icon and 4 hours
        // the whole Tile opens the app
        val root = firstRoot(t) as LayoutElementBuilders.Box
        val click = root.modifiers!!.clickable!!.onClick as ActionBuilders.LaunchAction
        assertEquals(MainActivity::class.java.name, click.androidActivity!!.className)
        assertEquals(service.packageName, click.androidActivity!!.packageName)
        assertNotNull(root.modifiers!!.semantics!!.contentDescription)
    }

    @Test fun timelineValidityHasNoGapsAndNoClosedEnds() {
        val now = System.currentTimeMillis()
        store(TileScenarios.snapshot(now))
        val entries = tile().tileTimeline!!.timelineEntries
        assertEquals(0L, entries.first().validity!!.startMillis)
        assertEquals(Long.MAX_VALUE, entries.last().validity!!.endMillis)        // the last frame stays until replaced
        for (i in 1 until entries.size) assertEquals(entries[i - 1].validity!!.endMillis, entries[i].validity!!.startMillis)
        assertTrue(entries.all { it.validity!!.endMillis > it.validity!!.startMillis })
        store(null)
        val single = tile().tileTimeline!!.timelineEntries.single()
        assertEquals(null, single.validity)                                     // valid at all times
    }

    @Test fun narrowScreensShowThreeHours() {
        store(TileScenarios.snapshot(System.currentTimeMillis()))
        val (texts, _) = content(tile(w = 192))
        assertEquals(3, texts.count { Regex("""\d\d:00""").matches(it) })
    }

    @Test fun noWeatherYet() {
        store(null)
        val (texts, images) = content(tile())
        assertEquals(listOf("RBSB-Weather", "No weather yet", "Open RBSB-Weather", "on your phone"), texts)
        assertEquals(listOf(TileIcons.PHONE), images)
    }

    @Test fun everyStateFitsTheScreenAndEveryPictureDecodes() {
        val now = System.currentTimeMillis()
        for (w in listOf(192, 216, 240, 249)) {
            for ((name, s) in TileScenarios.screenshotSet(now)) {
                store(s)
                val t = tile(w)
                val h = stackHeight(t)
                // 216 dp and wider (every supported watch): the mock-up's layout, ending by 93 % of the height;
                // narrower screens: at most 95 %, with the smaller temperature
                val limit = if (w >= 216) 0.93f else 0.95f
                assertTrue("$name at $w dp: content $h dp must end above ${limit * 100} % of the round screen", h <= w * limit)
                // all the pictures the timeline needs, drawn and decodable at their size
                val res = service.buildResources(RequestBuilders.ResourcesRequest.Builder()
                    .setVersion(t.resourcesVersion).setDeviceConfiguration(params(w)).build())
                val ids = t.tileTimeline!!.timelineEntries.flatMap { e -> mutableListOf<String>().also { walk(e.layout!!.root!!, mutableListOf(), it) } }.toSet()
                assertEquals("$name at $w dp", ids, res.idToImageMapping.keys)
                for ((id, img) in res.idToImageMapping) {
                    val inline = img.inlineResource!!
                    val bmp = BitmapFactory.decodeByteArray(inline.data, 0, inline.data.size)
                    assertNotNull("$id decodes", bmp)
                    assertEquals((TileIcons.sizeDp(id, w.toFloat()) * 2f).toInt(), bmp.width)
                }
            }
        }
    }

    @Test fun largeFontKeepsEveryLineApart() {
        val now = System.currentTimeMillis()
        val s = TileScenarios.snapshot(now)
        val fs = 1.3f
        val frame = TileContent.frame(s, null, now, TileLayout.hourCount(216f, fs))
        val open = ActionBuilders.LaunchAction.Builder().build()
        val texts = mutableListOf<String>()
        walk(TileLayout.root(frame, 216f, fs, open), texts, mutableListOf())
        assertEquals(3, texts.count { Regex("""\d\d:00""").matches(it) })   // 3 hour columns
        assertTrue(texts.none { it.startsWith("H ") })                             // the high/low line makes room
        assertTrue(texts.containsAll(listOf("Auckland", "18°", "Partly cloudy")))
    }

    @Test fun warningShownInPlaceOfTheHours() {
        val now = System.currentTimeMillis()
        store(TileScenarios.screenshotSet(now).toMap()["warning"])
        val (texts, images) = content(tile())
        assertTrue(texts.contains("ORANGE WARNING"))
        assertTrue(texts.any { it.startsWith("Heavy rain · until ") })
        assertEquals(1, images.size)                                             // the big icon only: no hour strip
    }
}
