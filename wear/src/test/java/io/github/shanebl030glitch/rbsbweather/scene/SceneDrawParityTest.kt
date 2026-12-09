// 0.1.6-dev Stage 2f: the faster sky drawing gives exactly the same pixels as 0.1.5's, frame by
// frame. For every kind of weather (all samples), at 432, 450 and 498 px, the scene is advanced
// 300 frames of 1/30 s and every frame is drawn twice, by 0.1.5's code (LegacySceneDraw.kt, taken
// unchanged from git) and by the current code, with the readability shade as the watch draws it.
// Every pixel must match. A control proves the comparison sees a one-drop difference.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.scene

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.shanebl030glitch.rbsbweather.sky.SampleData
import io.github.shanebl030glitch.rbsbweather.ui.ShadeCache
import io.github.shanebl030glitch.rbsbweather.ui.readabilityShade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SceneDrawParityTest {
    private val samples = File(System.getProperty("rbsb.samples") ?: "../sync/samples", "snapshot/valid").let { d ->
        SampleData.decode(d.listFiles { f -> f.name.endsWith(".json") }!!.associate { it.name.removeSuffix(".json") to it.readText() })
    }.associateBy { it.name }

    /** 0.1.5's shade: a new brush every frame (SkyHero's underSun lambda then). */
    private val legacyShade: DrawScope.() -> Unit = {
        val r = size.minDimension * 0.5f
        drawCircle(safeRadial(0f to Color(0x66000000), 0.6f to Color(0x38000000), 1f to Color(0x00000000), center = center, radius = r), r, center)
    }

    private fun draw(px: Int, block: DrawScope.() -> Unit): IntArray {
        val img = ImageBitmap(px, px)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(px.toFloat(), px.toFloat())) { block() }
        val b = img.asAndroidBitmap()
        return IntArray(px * px).also { b.getPixels(it, 0, px, 0, 0, px, px) }
    }

    /** Off the main thread, so cloud sprites and the Moon are made at once (no stand-ins): both drawings see the same. */
    private fun <T> offMain(block: () -> T): T {
        var out: Result<T>? = null
        val t = Thread { out = runCatching(block) }
        t.start(); t.join()
        return out!!.getOrThrow()
    }

    private fun compare(sample: String, px: Int, frames: Int = 300, change: ((SceneEngine) -> Unit)? = null): Pair<Int, Int> = offMain {
        MoonRender.init(RuntimeEnvironment.getApplication().assets)
        val s = samples.getValue(sample).snapshot
        val at = s.fetchedAt + 10 * 60_000L
        val e = SceneEngine(seed = 7).apply { round = true; clock = { at } }
        e.setConditions(conditionsFromSnapshot(s, at))
        e.setSize(px, px)
        val cache = ShadeCache()
        var differing = 0; var framesDiffering = 0
        for (f in 0 until frames) {
            e.advance(1.0 / 30)
            val old = draw(px) { legacyDrawScene(e, scrim = false, underSun = legacyShade) }
            change?.invoke(e)
            val new = draw(px) { drawScene(e, scrim = false, underSun = { readabilityShade(cache) }) }
            var d = 0
            for (i in old.indices) if (old[i] != new[i]) d++
            if (d > 0) { differing += d; framesDiffering++ }
        }
        differing to framesDiffering
    }

    private fun check(sample: String) {
        for (px in listOf(432, 450, 498)) {
            val (pixels, frames) = compare(sample, px)
            assertEquals("$sample at $px px: $frames of 300 frames differ ($pixels pixels in all)", 0, pixels)
        }
    }

    @Test fun rainAtNightWithWarnings() = check("rain-night-warnings")
    @Test fun thunder() = check("thunder-warning")
    @Test fun drizzle() = check("drizzle")
    @Test fun snow() = check("snow-northern")
    @Test fun fog() = check("fog")
    @Test fun clearNight() = check("clear-night")
    @Test fun clearDay() = check("clear-day")
    @Test fun partlyCloudyDay() = check("partly-cloudy-day")
    @Test fun overcast() = check("overcast")
    @Test fun polarNight() = check("polar-night")

    /** Control: moving one rain drop by 3 px between the two drawings must be seen. */
    @Test fun controlOneMovedDropIsDetected() {
        val (pixels, frames) = compare("rain-night-warnings", 432, frames = 5) { e ->
            e.weather.drops.firstOrNull { it.y in 40.0..380.0 && it.x in 40.0..380.0 }?.let { it.x += 3.0 }
        }
        assertTrue("one moved drop must change pixels ($pixels in $frames frames)", pixels > 0 && frames == 5)
    }
}
