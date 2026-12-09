// The 0.1.5-dev sky drawing (SceneDraw.kt at commit 3887649), kept unchanged except for its
// function names, as the reference for SceneDrawParityTest (0.1.6-dev Stage 2f): the new drawing
// must give exactly the same pixels. Generated from git; do not edit. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.scene

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private fun Color.a(alpha: Int) = copy(alpha = (alpha / 255f).coerceIn(0f, 1f))

// ------------------------------------------------------------------ the scene
/**
 * Draws the whole scene into the current DrawScope (its size). rounded: corner radius in px.
 * moonImage: the real Moon picture at a size, or null to draw a simple one.
 */
internal fun DrawScope.legacyDrawScene(e: SceneEngine, rounded: Float = 0f, scrim: Boolean = true, drawn: Drawn? = null,
                        moonImage: ((Int, Conditions) -> ImageBitmap?)? = ::defaultMoonImage,
                        underSun: (DrawScope.() -> Unit)? = null,
                        overlay: (DrawScope.() -> Unit)? = null) {
    val w = size.width; val h = size.height
    if (w < 2 || h < 2) return
    val clip = Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, w, h), CornerRadius(rounded))) }
    sceneAssetsReady.intValue                                     // redraw when a cloud made in the background is ready
    clipPath(clip) {
        val c = e.cond
        val (top, bot) = e.shownSkyColors()
        drawRect(Brush.verticalGradient(listOf(top, bot)))
        val amount = e.shownCloudAmount()
        if (c.daylight < 0.6 && amount < 0.95) {
            val vis = (1 - c.daylight / 0.6) * (1 - amount * 0.8)
            for (s in e.stars) {
                val a = vis * (0.55 + 0.45 * sin(e.t * 1.7 + s.phase))
                drawCircle(Color(255, 255, 240).a((220 * max(0.0, a)).toInt()), (s.size * 0.6).toFloat(), Offset(s.x.toFloat(), s.y.toFloat()))
            }
        }
        underSun?.invoke(this)
        drawn?.sun = null; drawn?.moon = null; drawn?.moonLitAngle = null
        if (amount < 0.97) {
            val veil = if (amount > 0.4) 1 - max(0.0, amount - 0.4) / 0.6 else 1.0
            if (c.daylight > 0.05) legacyDrawSun(e, veil * min(1.0, c.daylight * 1.5), drawn)
            legacyDrawMoon(e, veil * (1.0 - DAY_MOON_FADE * c.daylight), drawn, moonImage)
        }
        val layers = e.fading.map { Triple(it.first, it.second, it.third) } + Triple(e.clouds.toList(), c.darkness, e.cloudFade)
        for ((clouds, darkness, alpha) in layers) {
            for (cl in clouds.sortedBy { it.layer }) {
                var dk = darkness * (0.75 + 0.12 * cl.layer)
                if (c.daylight < 0.5) dk = min(1.0, dk + 0.5 * (1 - c.daylight * 2))
                val scale = e.quality.spriteScale
                val sw = if (scale >= 1.0) cl.w else max(1, (cl.w * scale).roundToInt())
                val sh = if (scale >= 1.0) cl.h else max(1, (cl.h * scale).roundToInt())
                val spr = cloudSpriteOrLater(sw, sh, dk, cl.seed) ?: continue
                val al = (cl.opacity * (if (c.daylight > 0.2) 0.9 else 0.8) * alpha).toFloat().coerceIn(0f, 1f)
                if (spr.width == max(1, cl.w) && spr.height == max(1, cl.h)) drawImage(spr, Offset(cl.x.toFloat(), cl.y.toFloat()), alpha = al)
                else drawImage(spr, IntOffset.Zero, IntSize(spr.width, spr.height),            // a stand-in, scaled, until the exact one is ready
                    IntOffset(cl.x.roundToInt(), cl.y.roundToInt()), IntSize(max(1, cl.w), max(1, cl.h)), alpha = al)
            }
        }
        for (old in e.oldWeather) legacyDrawWeather(e, old, old.alpha)
        legacyDrawWeather(e, e.weather, e.cloudFade)
        val bolt = e.bolt
        if (c.kind == Kind.THUNDER && e.flash > 0) {
            if (bolt != null && e.flash > 0.45) {
                val p = Path().apply {
                    moveTo(bolt[0].first.toFloat(), bolt[0].second.toFloat())
                    bolt.drop(1).forEach { lineTo(it.first.toFloat(), it.second.toFloat()) }
                }
                drawPath(p, Color(180, 200, 255, 90), style = Stroke(7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(p, Color(255, 255, 255, 240), style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            val flicker = e.flash * (0.6 + 0.4 * abs(sin(e.flash * 25)))
            drawRect(Color(235, 240, 255).a((120 * flicker).toInt()))
        }
        if (scrim) drawRect(Brush.horizontalGradient(0f to Color(0, 0, 0, 105), 1f to Color(0, 0, 0, 0), startX = 0f, endX = w * 0.7f))
        overlay?.invoke(this)
    }
}

private fun DrawScope.legacyDrawWeather(e: SceneEngine, wx: Weather, opacity: Double) {
    if (opacity <= 0.0) return
    val c = wx.cond
    val w = size.width; val h = size.height
    val op = opacity.toFloat().coerceIn(0f, 1f)
    if (wx.fog.isNotEmpty()) {
        val fogCol = mix(Color(70, 78, 88), Color(235, 238, 240), c.daylight)
        for (f in wx.fog) {
            val ctr = Offset(f.x.toFloat(), f.y.toFloat())
            val brush = safeRadial(listOf(fogCol.copy(alpha = (f.alpha * c.intensity).toFloat().coerceIn(0f, 1f)), fogCol.copy(alpha = 0f)), ctr, w * 0.55f)
            drawOval(brush, Offset(ctr.x - w * 0.55f, ctr.y - h * 0.16f), Size(w * 1.1f, h * 0.32f), alpha = op)
        }
    }
    if (wx.drops.isNotEmpty()) {
        val heavy = c.kind != Kind.DRIZZLE
        val slant = (e.precipDirection() * min(0.45, 0.06 + c.windKmh / 120)).toFloat()
        val length = h * (if (heavy) 0.075f else 0.035f)
        val base = mix(Color(150, 170, 200), Color(205, 222, 245), c.daylight)
        for ((band, alpha) in listOf(0.85 to 110, 1.0 to 170)) {
            val col = base.a(if (heavy) alpha else (alpha * 0.7).toInt())
            val stroke = if (band == 1.0) 1.4f else 1.0f
            for (d in wx.drops) {
                if ((d.speed > 0.88) != (band == 1.0)) continue
                val x = d.x.toFloat(); val y = d.y.toFloat(); val sp = d.speed.toFloat()
                drawLine(col, Offset(x, y), Offset(x - slant * length * sp, y - length * sp), stroke, StrokeCap.Round, alpha = op)
            }
        }
        for (s in wx.splashes) {
            val k = (s.age / 0.25).toFloat()
            val rw = 2 + 7 * k
            drawArc(base.a((150 * (1 - k)).toInt()), 180f, 180f, false, Offset(s.x.toFloat() - rw, s.y.toFloat() - rw * 0.35f),
                Size(2 * rw, rw * 0.7f), alpha = op, style = Stroke(1f))
        }
    }
    for (f in wx.flakes) drawCircle(Color(255, 255, 255).a((150 + 30 * f.size).toInt()), f.size.toFloat(), Offset(f.x.toFloat(), f.y.toFloat()), alpha = op)
}

private fun DrawScope.legacyDrawSun(e: SceneEngine, alpha: Double, drawn: Drawn?) {
    if (alpha <= 0.01) return
    val w = size.width; val h = size.height
    val rad = min(w, h) * 0.11f
    val sky = e.sky()
    if (!sky.sun.up) return                                      // below the horizon
    val (x, y) = SkyProjection.place(e.round, sky.sun.azimuth, sky.sun.altitude, sky.lat, w, h, rad)
    val cy = y.toFloat()
    drawn?.sun = Triple(x.toFloat(), cy, sky.sun.altitude)
    val warm = SkyProjection.warmth(sky.sun.altitude)
    val core = mix(Color(255, 248, 215), Color(255, 190, 110), warm.coerceIn(0.0, 1.0))
    val a0 = alpha.toFloat().coerceIn(0f, 1f)
    // at the point behind the viewer the Sun is drawn at both ends of the panorama, so it slides across
    for ((cxD, weight) in SkyProjection.copies(e.round, sky.sun.azimuth, sky.lat, x, y, w, h, rad)) {
        val cx = cxD.toFloat()
        val a = a0 * weight
        val ctr = Offset(cx, cy)
        drawCircle(safeRadial(0f to core.a(150), 0.35f to core.a(55), 1f to core.a(0), center = ctr, radius = rad * 4.2f), rad * 4.2f, ctr, alpha = a)
        translate(cx, cy) {
            rotate((e.t * 6).toFloat() % 360f, Offset.Zero) {
                val ray = core.a(40)
                for (i in 0 until 12) {
                    rotate(30f * (i + 1), Offset.Zero) {
                        val p = Path().apply {
                            moveTo(-rad * 0.18f, 0f)
                            lineTo(0f, -rad * (2.4f + 0.25f * sin(e.t * 2 + i).toFloat()))
                            lineTo(rad * 0.18f, 0f); close()
                        }
                        drawPath(p, ray, alpha = a)
                    }
                }
            }
        }
        drawCircle(safeRadial(listOf(Color(255, 255, 245), core), Offset(cx - rad * 0.3f, cy - rad * 0.3f), rad * 1.3f), rad, ctr, alpha = a)
    }
}

private fun DrawScope.legacyDrawMoon(e: SceneEngine, alpha: Double, drawn: Drawn?, moonImage: ((Int, Conditions) -> ImageBitmap?)?) {
    val c = e.cond
    val sky = e.sky()
    if (alpha <= 0.01 || !sky.moon.up) return                   // only drawn when it's really in the sky
    val w = size.width; val h = size.height
    val rad = min(w, h) * 0.09f
    val place = { az: Double, alt: Double -> SkyProjection.place(e.round, az, alt, sky.lat, w, h, rad) }
    val (x, y) = place(sky.moon.azimuth, sky.moon.altitude)
    val cy = y.toFloat()
    // the lit side as it really appears (bright limb - parallactic angle from the zenith), carried
    // through the projection: docs/SKY_PROJECTION.md section 6
    val (lit, rotation) = SkyProjection.moonTurn(sky.brightLimb, sky.parallactic, sky.moon.azimuth, sky.moon.altitude, place)
    drawn?.moon = Triple(x.toFloat(), cy, sky.moon.altitude)
    drawn?.moonLitAngle = lit
    val day = c.daylight.coerceIn(0.0, 1.0)
    val a0 = alpha.toFloat().coerceIn(0f, 1f)
    val px = max(16, ((rad * 2 / 8).roundToInt()) * 8)
    val shown = c.copy(moonPhaseAngle = sky.phaseAngle ?: c.moonPhaseAngle, moonLimb = sky.brightLimb, moonRotation = rotation)
    val img = try { moonImage?.invoke(px, shown) } catch (ex: Exception) { null }
    for ((cxD, weight) in SkyProjection.copies(e.round, sky.moon.azimuth, sky.lat, x, y, w, h, rad)) {
        val cx = cxD.toFloat()
        val a = a0 * weight
        val ctr = Offset(cx, cy)
        drawCircle(safeRadial(listOf(Color(220, 230, 255).a((70 * (1 - day)).toInt()), Color(220, 230, 255, 0)), ctr, rad * 3), rad * 3, ctr, alpha = a)
        if (img != null) {
            val dst = IntSize((2 * rad).roundToInt(), (2 * rad).roundToInt())
            val off = IntOffset((cx - rad).roundToInt(), (cy - rad).roundToInt())
            if (day < 1.0) drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), off, dst, alpha = (a * (1 - day)).toFloat())
            if (day > 0.0) drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), off, dst, alpha = (a * day).toFloat(), blendMode = BlendMode.Screen)
            continue
        }
        // the simple drawn Moon (no textures): disc, maria, then the phase, lit on the right and
        // then turned so the lit side is where it really appears
        rotate((270.0 - lit).toFloat(), ctr) {
            val pale = Color(238, 238, 226)
            drawCircle(pale, rad, ctr, alpha = a)
            drawOval(Color(200, 200, 190, 120), Offset(cx - rad * 0.3f - rad * 0.28f, cy - rad * 0.2f - rad * 0.22f), Size(rad * 0.56f, rad * 0.44f), alpha = a)
            drawOval(Color(200, 200, 190, 120), Offset(cx + rad * 0.25f - rad * 0.2f, cy + rad * 0.25f - rad * 0.16f), Size(rad * 0.4f, rad * 0.32f), alpha = a)
            val illum = sky.phaseAngle?.let { (1 + cos(Math.toRadians(it))) / 2 } ?: ((1 - cos(c.moonAge * 2 * PI)) / 2)
            if (illum < 0.985) {
                val disc = Rect(cx - rad, cy - rad, cx + rad, cy + rad)
                val half = Path().apply {
                    moveTo(cx, cy - rad)
                    arcTo(disc, -90f, 180f, false)
                    close()
                }
                val tw = rad * abs(1 - 2 * illum).toFloat()
                val ell = Path().apply { addOval(Rect(cx - tw, cy - rad, cx + tw, cy + rad)) }
                val litPath = Path().apply { op(half, ell, if (illum >= 0.5) PathOperation.Union else PathOperation.Difference) }
                drawCircle(mix(e.shownSkyColors().first, Color(70, 72, 80), 0.35), rad * 1.01f, ctr, alpha = a)
                drawPath(litPath, pale, alpha = a)
            }
        }
    }
}
