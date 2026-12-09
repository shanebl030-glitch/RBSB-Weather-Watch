// 0.1.6-dev Stage 2d: the first screen's rows, now one list item each, draw exactly the same
// pixels as 0.1.5's sections did (a copy of 0.1.5's section code is kept below as the reference).
// Drawn for real (Robolectric native graphics) on a round 432 px watch screen, for several samples,
// fresh and old data, all sections from Now to About. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text
import io.github.shanebl030glitch.rbsbweather.AboutInfo
import io.github.shanebl030glitch.rbsbweather.data.Freshness
import io.github.shanebl030glitch.rbsbweather.data.Units
import io.github.shanebl030glitch.rbsbweather.scene.MoonRender
import io.github.shanebl030glitch.rbsbweather.sky.SampleData
import io.github.shanebl030glitch.rbsbweather.sky.SkyStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w216dp-h3000dp-round-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeItemsPictureTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val samples = File(System.getProperty("rbsb.samples") ?: "../sync/samples", "snapshot/valid").let { d ->
        SampleData.decode(d.listFiles { f -> f.name.endsWith(".json") }!!.associate { it.name.removeSuffix(".json") to it.readText() })
    }.associateBy { it.name }

    // ------------------------------------------------ 0.1.5's sections, copied unchanged (reference)
    @Composable
    private fun LegacySection(side: Dp, content: @Composable () -> Unit) {
        Column(Modifier.fillMaxWidth().padding(horizontal = side), horizontalAlignment = Alignment.CenterHorizontally) {
            content()
            Spacer(Modifier.height(6.dp))
        }
    }

    @Composable
    private fun Legacy(m: HomeModel, side: Dp, animate: Boolean, onOpen: (String) -> Unit) {
        val lines = m.lines; val details = m.details; val hours = m.hours; val days = m.days; val wind = m.wind
        val warnings = m.warnings; val warningsNote = m.warningsNote; val moon = m.moon
        LegacySection(side) {
            SectionTitle(m.nowTitle)
            if (details.isEmpty()) Text("No details for now", style = Type.Caption, textAlign = TextAlign.Center)
            details.forEach { DetailRowView(it) }
            if (lines.freshness != Freshness.FRESH && lines.freshness != Freshness.AGEING) {
                Text("Current readings need fresh data from your phone", style = Type.Caption, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp))
            }
        }
        LegacySection(side) {
            SectionTitle("Hourly")
            if (hours.isEmpty()) Text("No forecast hours left", style = Type.Caption)
            hours.take(6).forEach { HourRowView(it, animate) }
            if (hours.size > 6) Chip("All ${hours.size} hours", Palette.Card, Palette.Accent,
                Modifier.padding(top = 6.dp).clickable { onOpen("hours") })
        }
        LegacySection(side) {
            SectionTitle(if (days.size > 1) "Next ${days.size} days" else "Daily")
            if (days.isEmpty()) Text("No forecast days left", style = Type.Caption)
            days.forEach { d -> DayRowView(d, animate, onClick = { onOpen("day/${d.date}") }) }
        }
        LegacySection(side) {
            SectionTitle("Wind")
            WindSection(wind)
        }
        LegacySection(side) {
            SectionTitle("Warnings")
            warningsNote?.let { Chip(it, Palette.Amber, Color(0xFF1A1200), Modifier.padding(bottom = 6.dp)) }
            if (warnings.isEmpty()) Text("No active warnings", style = Type.Body, textAlign = TextAlign.Center)
            warnings.forEach { w -> WarningCardView(w, onClick = { onOpen("warning/${w.id}") }, modifier = Modifier.padding(vertical = 3.dp)) }
        }
        LegacySection(side) {
            SectionTitle("Moon")
            if (moon == null) Text("Moon not available", style = Type.Caption)
            else Card(onClick = { onOpen("moon") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MoonPicture(moon.phaseAngle, moon.brightLimb, moon.rotation, 56.dp)
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(moon.name, style = Type.RowBold, maxLines = 2)
                        Text(moon.litLine.substringBefore(" ·"), style = Type.Caption, maxLines = 1)
                    }
                }
            }
        }
        LegacySection(side) {
            SectionTitle("About")
            val perf = SkyStats.latest.value
            (m.about + listOfNotNull(perf?.let { "Sky: $it" })).forEachIndexed { i, line ->
                Text(line, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    style = when {
                        i == 0 -> TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Palette.Text)
                        line == AboutInfo.MOON_CREDIT || line.startsWith("Sky: ") -> Type.Caption
                        else -> Type.Body
                    })
            }
        }
    }

    // ---------------------------------------------------------------------------------- the test
    /**
     * The list as drawn: the window drawn into a bitmap and cut to the list's bounds. (Compose's
     * own captureToImage waits for a hardware redraw that Robolectric doesn't make.)
     */
    private fun capture(): ImageBitmap {
        rule.waitForIdle()
        val b = rule.onNodeWithTag("list").fetchSemanticsNode().boundsInWindow
        return rule.runOnIdle {
            val view = rule.activity.window.decorView
            val full = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(full))
            val x = b.left.toInt().coerceAtLeast(0); val y = b.top.toInt().coerceAtLeast(0)
            val w = b.width.toInt().coerceAtMost(full.width - x); val h = b.height.toInt().coerceAtMost(full.height - y)
            android.graphics.Bitmap.createBitmap(full, x, y, w, h).asImageBitmap()
        }
    }

    private fun pictures(m: HomeModel, extraSide: Dp = 0.dp): Pair<ImageBitmap, ImageBitmap> {
        var which by mutableStateOf(0)
        // Make the Moon card's picture first, so both pictures show the finished one. Otherwise the
        // renderer shows the latest earlier picture while it works (by design), and the two captures
        // could catch different moments (found in CI: 9,927 pixels of the Moon disc differed once).
        m.moon?.let { moon ->
            MoonRender.init(rule.activity.assets)
            val px = (56 * rule.activity.resources.displayMetrics.density).let { Math.round(it) }.coerceIn(16, MoonRender.CACHE_MAX_SIZE)
            MoonRender.render(px, moon.phaseAngle, moon.brightLimb, rotation = moon.rotation)
        }
        rule.setContent {
            val side = Round.side()
            Column(Modifier.fillMaxWidth().background(Color.Black).testTag("list")) {
                if (which == 0) Legacy(m, side, animate = false, onOpen = {})
                else homeItems(m).forEach { HomeItemView(it, side + extraSide, animate = false, onOpen = {}) }
            }
        }
        // the Moon picture is made in the background: wait for it, so both pictures have it
        rule.waitUntil(20_000) { MoonRender.pendingCount == 0 }
        val legacy = capture()
        which = 1
        rule.waitForIdle()
        rule.waitUntil(20_000) { MoonRender.pendingCount == 0 }
        return legacy to capture()
    }

    private fun differingPixels(a: ImageBitmap, b: ImageBitmap): Int {
        if (a.width != b.width || a.height != b.height) return Int.MAX_VALUE
        val pa = a.toPixelMap(); val pb = b.toPixelMap()
        var diff = 0
        for (y in 0 until a.height) for (x in 0 until a.width) if (pa[x, y] != pb[x, y]) diff++
        return diff
    }

    /**
     * Control: the comparison really sees the second picture. The same items drawn just 1 dp
     * further in must differ, so a pass above can't come from comparing a picture with itself.
     */
    @Test fun controlAOneDpChangeIsDetected() {
        val s = samples.getValue("clear-day").snapshot
        val now = s.fetchedAt + 12 * 60_000L
        val m = HomeModel.build(HomeInputs(s, Units.DEFAULT_SETTINGS, now, "0.1.6-dev", PhoneStatus.CONNECTED, null,
            ZoneId.of("Pacific/Auckland"), wallMs = now), null)
        val (legacy, moved) = pictures(m, extraSide = 1.dp)
        val d = differingPixels(legacy, moved)
        assertTrue("a 1 dp shift must change pixels (differing: $d)", d > 1000)
    }

    private fun assertSamePixels(what: String, a: ImageBitmap, b: ImageBitmap) {
        assertEquals("$what: height", a.height, b.height)
        assertEquals("$what: width", a.width, b.width)
        val pa = a.toPixelMap(); val pb = b.toPixelMap()
        var diff = 0; var first: String? = null
        for (y in 0 until a.height) for (x in 0 until a.width) if (pa[x, y] != pb[x, y]) { diff++; if (first == null) first = "($x,$y) ${pa[x, y]} vs ${pb[x, y]}" }
        assertEquals("$what: pixels that differ (first at $first)", 0, diff)
    }

    private fun check(sample: String, ageMs: Long) {
        val s = samples.getValue(sample).snapshot
        val now = s.fetchedAt + ageMs
        val m = HomeModel.build(HomeInputs(s, Units.DEFAULT_SETTINGS, now, "0.1.6-dev", PhoneStatus.CONNECTED, null,
            ZoneId.of("Pacific/Auckland"), wallMs = now), null)
        val (legacy, items) = pictures(m)
        assertTrue("$sample: the picture has content (${legacy.height} px tall)", legacy.height > 600)
        val px = legacy.toPixelMap()
        var lit = 0
        for (y in 0 until legacy.height step 2) for (x in 0 until legacy.width step 2) if (px[x, y].red + px[x, y].green + px[x, y].blue > 0.3f) lit++
        assertTrue("$sample: text and rows were really drawn ($lit lit sample points)", lit > 500)
        assertSamePixels("$sample +${ageMs / 60_000} min", legacy, items)
    }

    // One picture pair per test (each test gets its own screen).
    @Test fun clearDayFresh() = check("clear-day", 12 * 60_000L)
    @Test fun clearDayFiveHoursOld() = check("clear-day", 5 * 3_600_000L)      // old-data note, forecast-hour labels
    @Test fun rainNightWithWarnings() = check("rain-night-warnings", 30 * 60_000L)
    @Test fun thunderWarning() = check("thunder-warning", 20 * 60_000L)
    @Test fun largest() = check("largest", 15 * 60_000L)                        // the most rows of every kind
    @Test fun minimal() = check("minimal", 15 * 60_000L)                        // empty sections ("No …" lines)
    @Test fun snowNorthernHemisphere() = check("snow-northern", 40 * 60_000L)
}
