// The round watch sky at fixed moments (sky_moments.json: the six test places at sunrise, midday,
// sunset and night on both solstices, polar day and night, and Shane's 30 Nov screenshot moment),
// drawn by the real scene code with the NASA Moon on the round 450 px screen, into
// build/sky-moments/*.png (printed in the CI log for review). The same moments as the phone's
// before/after pictures. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.scene

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.json.JSONObject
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
class SkyMomentsTest {
    @Test fun pictureEachMomentOnTheRoundScreen() {
        MoonRender.init(RuntimeEnvironment.getApplication().assets)
        val text = javaClass.classLoader!!.getResourceAsStream("sky_moments.json")!!.bufferedReader().use { it.readText() }
        val a = JSONObject(text).getJSONArray("moments")
        val out = File("build/sky-moments").apply { mkdirs() }
        val n = 450
        var drawn = 0
        for (i in 0 until a.length()) {
            val m = a.getJSONObject(i)
            val name = ("sky-" + m.getString("name") + "-" + m.getString("date") + "-" + m.getString("label")).lowercase().replace(" ", "-")
            val t = m.getLong("utcMs")
            val snap = snapAt(m.getDouble("lat"), m.getDouble("lon")).let { it.copy(current = it.current.copy(weatherCode = 0, cloudCover = 0.0)) }
            val e = SceneEngine(seed = 7, clock = { t }).apply { round = true }
            e.setConditions(conditionsFromSnapshot(snap, t))
            e.setSize(n, n)
            repeat(8) { e.advance(0.1) }
            val img = ImageBitmap(n, n)
            val d = Drawn()
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(n.toFloat(), n.toFloat())) {
                drawRect(androidx.compose.ui.graphics.Color.Black)
                clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset.Zero, Size(n.toFloat(), n.toFloat()))) }) {
                    drawScene(e, 0f, false, d, moonImage = { px, c ->
                        c.moonPhaseAngle?.let { MoonRender.render(px, it, c.moonLimb, c.southern, c.moonRotation)?.asImageBitmap() } })
                }
            }
            File(out, "$name.png").outputStream().use { img.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("REPORT SKY $name sun=${d.sun} moon=${d.moon} lit=${d.moonLitAngle}")
            drawn++
        }
        assertTrue(drawn >= 50)
    }

    /**
     * Time-lapse frames for Shane's visual review (joined into short videos): the round sky over a
     * whole day, a frame every 15 minutes, partly cloudy with a south-west wind, drawn by the real
     * scene code with the NASA Moon. Auckland on 2 Dec 2026 (the Sun rising on the right and setting
     * on the left) and Tromsø on 21 Jun 2026 (the midnight Sun crossing behind the viewer). Into
     * build/sky-timelapse/<place>/f000.png. Checks that the Sun never jumps between frames except
     * across the point behind the viewer.
     */
    @Test fun dayTimeLapseFrames() {
        MoonRender.init(RuntimeEnvironment.getApplication().assets)
        val n = 450
        data class Run(val name: String, val lat: Double, val lon: Double, val startUtcMs: Long)
        val runs = listOf(
            Run("auckland-2026-12-02", -36.848, 174.763, java.time.Instant.parse("2026-12-01T15:00:00Z").toEpochMilli()),
            Run("tromso-2026-06-21", 69.649, 18.956, java.time.Instant.parse("2026-06-20T22:00:00Z").toEpochMilli()),
        )
        for (r in runs) {
            val out = File("build/sky-timelapse/${r.name}").apply { mkdirs() }
            val snap = snapAt(r.lat, r.lon, windFrom = 225.0).let { it.copy(current = it.current.copy(weatherCode = 2, cloudCover = 45.0)) }
            var t = r.startUtcMs
            val e = SceneEngine(seed = 7, clock = { t }).apply { round = true }
            e.setSize(n, n)
            var lastSun: Pair<Float, Float>? = null
            var bigSteps = 0
            for (k in 0 until 96) {
                t = r.startUtcMs + k * 15 * 60_000L
                e.setConditions(conditionsFromSnapshot(snap, t))
                repeat(3) { e.advance(1 / 30.0) }
                val img = ImageBitmap(n, n)
                val d = Drawn()
                CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(n.toFloat(), n.toFloat())) {
                    drawRect(androidx.compose.ui.graphics.Color.Black)
                    clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset.Zero, Size(n.toFloat(), n.toFloat()))) }) {
                        drawScene(e, 0f, false, d, moonImage = { px, c ->
                            c.moonPhaseAngle?.let { MoonRender.render(px, it, c.moonLimb, c.southern, c.moonRotation)?.asImageBitmap() } })
                    }
                }
                File(out, "f%03d.png".format(k)).outputStream().use { img.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
                val sun = d.sun?.let { it.first to it.second }
                if (sun != null && lastSun != null) {
                    val dx = kotlin.math.abs(sun.first - lastSun.first); val dy = kotlin.math.abs(sun.second - lastSun.second)
                    if (dx > 60f || dy > 60f) bigSteps++              // 15 minutes is at most about 30 px
                }
                lastSun = sun
            }
            println("REPORT TIMELAPSE ${r.name}: 96 frames, Sun steps over 60 px between frames: $bigSteps")
            // Auckland: none. Tromsø: at most the one crossing behind the viewer (the copy carries it across).
            assertTrue("${r.name}: $bigSteps big Sun steps", bigSteps <= (if (r.lat > 60) 1 else 0))
        }
    }
}
