// The first screen: the live animated sky with "now" over it (Stage 2's sky, Stage 3's data).
//  - The sky animates only while it is on screen and the app is in front (it stops when scrolled
//    away, in the background and when the watch dims; the always-on still sky is Stage 4).
//  - Aims for 30 fps; QualityController picks High, Standard or Light detail from measured frame
//    times, and each 10-second window is recorded (SkyStats) for review at Stage 7.
//  - With data 3 h old or more the sky follows the cached forecast for this hour, and the words
//    say so: old or missing weather is never presented as current.
//  - The Moon is the shared NASA renderer, lit live for this moment (decisions D7 to D10).
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import android.content.Context
import android.os.PowerManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.material.Text
import io.github.shanebl030glitch.rbsbweather.Perf
import io.github.shanebl030glitch.rbsbweather.data.Freshness
import io.github.shanebl030glitch.rbsbweather.scene.Conditions
import io.github.shanebl030glitch.rbsbweather.scene.Kind
import io.github.shanebl030glitch.rbsbweather.scene.MoonRender
import io.github.shanebl030glitch.rbsbweather.scene.QualityController
import io.github.shanebl030glitch.rbsbweather.scene.SceneEngine
import io.github.shanebl030glitch.rbsbweather.scene.cloudSpritesPending
import io.github.shanebl030glitch.rbsbweather.scene.drawScene
import io.github.shanebl030glitch.rbsbweather.scene.safeRadial
import io.github.shanebl030glitch.rbsbweather.sky.SkyStats
import io.github.shanebl030glitch.rbsbweather.sky.SkyText
import kotlinx.coroutines.isActive
import kotlin.math.min

/**
 * The animated sky for [cond], filling its box. [active]: animate now (on screen, in front).
 * [animate]: the phone's "animations" setting; off draws a still sky. [nowMs]: the moment shown
 * (the real time, or a debug sample's own moment); the Sun and Moon are placed for it and move on
 * from it in real time. Found in the Stage 3 screenshots: the scene clock was always the real
 * time while a sample's sky was for its own moment, so sample skies showed no Sun or Moon.
 * 0.1.6-dev: given as [clockOffsetMs], the shown moment minus real time (0 for live weather), which
 * stays the same while the clock ticks, so the sky isn't recomposed every 15 seconds.
 */
@Composable
fun AnimatedSky(cond: Conditions, active: Boolean, animate: Boolean, modifier: Modifier = Modifier, dim: Float = 0f,
                clockOffsetMs: Long = 0L) {
    val ctx = LocalContext.current
    remember { try { MoonRender.init(ctx.applicationContext.assets) } catch (e: Exception) { }; true }
    val engine = remember { SceneEngine(seed = 7).apply { round = true } }
    val offset = clockOffsetMs
    engine.clock = { System.currentTimeMillis() + offset }
    val controller = remember { QualityController() }
    val shade = remember { ShadeCache() }
    val power = remember { ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    val lifecycle = LocalLifecycleOwner.current
    engine.animations = animate

    var frame by remember { mutableLongStateOf(0L) }
    val drawMs = remember { DoubleArray(1) }
    // Debug builds (DebugOptions.skyFrames): a still sky, the same on every run, to compare builds.
    val freeze = LocalSkyFreeze.current
    if (freeze != null) {
        // held at the shown hour: a held minute could differ between two runs when the sample's
        // moment crossed a minute while opening (seen in the first comparison: the Sun moved a little)
        val held = remember { (System.currentTimeMillis() + offset) / 3_600_000 * 3_600_000 }
        engine.clock = { held }
    }
    val frozen = remember { BooleanArray(1) }
    // 0.1.6-dev Stage 2g: the drawing time of each frame (RenderThread and GPU, from Android's frame
    // metrics), so the quality controller can tell the sky's own overload from the watch being busy.
    val drawing = remember { DrawingTime() }
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(view, active, animate) {
        val window = if (active && animate && freeze == null) view.context.findActivity()?.window else null
        val listener = android.view.Window.OnFrameMetricsAvailableListener { _, m, _ ->
            val rt = (m.getMetric(android.view.FrameMetrics.SYNC_DURATION) + m.getMetric(android.view.FrameMetrics.COMMAND_ISSUE_DURATION) +
                m.getMetric(android.view.FrameMetrics.SWAP_BUFFERS_DURATION)) / 1e6
            val gpu = m.getMetric(android.view.FrameMetrics.GPU_DURATION) / 1e6
            drawing.lastMs = maxOf(rt, gpu)
        }
        try { window?.addOnFrameMetricsAvailableListener(listener, DrawingTime.handler) } catch (e: Exception) { }
        onDispose {
            try { window?.removeOnFrameMetricsAvailableListener(listener) } catch (e: Exception) { }
            drawing.lastMs = -1.0
        }
    }
    LaunchedEffect(active, animate) {
        if (!active || !animate || freeze != null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            controller.resetWindow()
            controller.powerSave = power?.isPowerSaveMode == true
            var last = withFrameNanos { it }
            var lastWorkMs = 0.0
            while (isActive) {
                val now = withFrameNanos { it }
                val dt = (now - last) / 1e9
                if (dt < controller.frameInterval - 0.004) continue      // pace to the target frame rate
                last = now
                val t0 = System.nanoTime()
                Perf.begin("Sky.advance")
                engine.quality = controller.quality
                engine.advance(min(dt, 0.25))
                Perf.end()
                val workMs = (System.nanoTime() - t0) / 1e6 + drawMs[0]
                frame++
                Perf.counter("sky.frameGapMs", (dt * 1000).toLong())
                // 0.1.6-dev: the conditions the engine is drawing now. Before, this effect's own copy
                // of `cond` from when it started was logged, so a stall in rain could say CLEAR.
                if (dt > STALL_S) SkyStats.stall(dt * 1000, lastWorkMs, stallContext(engine, engine.cond))
                lastWorkMs = workMs
                controller.onFrame(dt, workMs, System.currentTimeMillis(), drawing.lastMs.takeIf { it >= 0 })?.let { stats ->
                    SkyStats.recordAsync(stats, ctx.filesDir)            // W3: never awaited here
                    controller.powerSave = power?.isPowerSaveMode == true
                }
            }
        }
    }
    // Own layer (performance, 5 Dec 2026): scrolling only moves the finished picture; the scene is
    // drawn again only for a new animation frame. Before, every scroll frame redrew the whole sky.
    Canvas(modifier.fillMaxSize().graphicsLayer().background(Color.Black)) {
        frame                                            // redraw on each animation frame
        Perf.begin("Sky.draw")
        val t0 = System.nanoTime()
        // First frame: the weather before the size, so the sky opens as itself (no fade from the
        // engine's default daytime sky). Later changes still cross-fade.
        if (engine.width <= 1 && engine.cond !== cond) engine.setConditions(cond)
        engine.setSize(size.width.toInt(), size.height.toInt())
        if (engine.cond !== cond) engine.setConditions(cond)
        if (freeze != null && !frozen[0] && engine.width > 1) {
            frozen[0] = true
            repeat(freeze) { engine.advance(1.0 / 30) }
        }
        drawScene(engine, scrim = false, underSun = { readabilityShade(shade) })
        if (dim > 0f) drawRect(Color.Black.copy(alpha = dim))
        drawMs[0] = (System.nanoTime() - t0) / 1e6
        Perf.end()
    }
}

private val Sky = SkyShadow

/** The latest frame's drawing time in ms (-1: not known yet), written on [handler]'s thread. */
class DrawingTime {
    @Volatile var lastMs = -1.0
    companion object {
        private val thread by lazy { android.os.HandlerThread("rbsb-frame-metrics").apply { start() } }
        val handler: android.os.Handler by lazy { android.os.Handler(thread.looper) }
    }
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Debug builds: hold the sky still after this many 1/30 s steps (DebugOptions.skyFrames); null: animate. */
val LocalSkyFreeze = androidx.compose.runtime.staticCompositionLocalOf<Int?> { null }

/** The readability shade's brush, kept for the size it was made for (one object, so its shader is reused). */
class ShadeCache { var size: androidx.compose.ui.geometry.Size? = null; var brush: androidx.compose.ui.graphics.Brush? = null }

/**
 * Readability: a soft dark centre behind the text, under the Sun, Moon and clouds.
 * 0.1.6-dev Stage 2f: the brush is made once per size instead of every frame (the same gradient;
 * SceneDrawParityTest compares the pixels).
 */
fun androidx.compose.ui.graphics.drawscope.DrawScope.readabilityShade(cache: ShadeCache) {
    val r = size.minDimension * 0.5f
    val b = cache.brush?.takeIf { cache.size == size } ?: safeRadial(0f to Color(0x66000000), 0.6f to Color(0x38000000), 1f to Color(0x00000000),
        center = center, radius = r).also { cache.brush = it; cache.size = size }
    drawCircle(b, r, center)
}

/** A frame this much later than the previous one is logged as a stall (W3 diagnostics). */
internal const val STALL_S = 0.1

/** What else was happening at a stall: background Moon/cloud work, garbage collections, the scene. */
private fun stallContext(engine: SceneEngine, cond: Conditions): String {
    val gc = try { android.os.Debug.getRuntimeStat("art.gc.gc-count") + "/" + android.os.Debug.getRuntimeStat("art.gc.blocking-gc-count") } catch (e: Throwable) { "?" }
    return "moonPending=${MoonRender.pendingCount} cloudsPending=${cloudSpritesPending()} gc=$gc kind=${cond.kind} quality=${engine.quality} fading=${engine.fading.size}"
}

/**
 * The sky with "now" over it, laid out in three bands sized from the screen so nothing collides
 * with the time at the top or the round edge (checked at 432 to 498 px):
 *  - top: a status chip (old data) or the warnings chip;
 *  - middle: place, temperature, condition, and "Forecast for 15:00" / "Last known" when not current;
 *  - bottom: today's high and low, the data's age (always shown), and the debug SAMPLE DATA label.
 */
@Composable
fun SkyHero(
    cond: Conditions,
    lines: SkyLines,
    active: Boolean,
    animate: Boolean,
    sampleLine: String?,
    onWarnings: () -> Unit,
    onSkyTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
    clockOffsetMs: Long = 0L,
) {
    val narrow = Round.narrow()
    val h = LocalConfiguration.current.screenHeightDp.dp
    Box(modifier.testTag("sky").pointerInput(onSkyTap != null) { if (onSkyTap != null) detectTapGestures(onTap = { onSkyTap() }) }) {
        AnimatedSky(cond, active, animate, dim = if (lines.freshness == Freshness.EXPIRED) 0.35f else if (lines.freshness == Freshness.VERY_STALE) 0.2f else 0f, clockOffsetMs = clockOffsetMs)
        // top band
        Box(Modifier.align(Alignment.TopCenter).padding(top = h * 0.125f).widthIn(max = h * 0.72f)) {
            when {
                lines.chipText != null -> Chip(lines.chipText, if (lines.chip == ChipKind.EXPIRED) Palette.Expired else Palette.Amber,
                    if (lines.chip == ChipKind.EXPIRED) Color.White else Color(0xFF1A1200), maxLines = 1)
                lines.warningCount > 0 -> {
                    val (bg, fg) = Palette.warning(lines.topWarning ?: io.github.shanebl030glitch.rbsbweather.sync.WarningLevel.WATCH)
                    Chip(SkyLinesBuilder.warningChip(lines.warningCount), bg, fg, Modifier.testTag("warningChip").clickable { onWarnings() }, maxLines = 1)
                }
            }
        }
        // middle band
        Column(Modifier.align(Alignment.Center).offset(y = -h * 0.045f).padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(lines.place, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color.White, shadow = Sky),
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Text(lines.temperature, style = TextStyle(fontSize = if (narrow) 44.sp else 50.sp, fontWeight = FontWeight.Light,
                color = if (lines.dimTemperature) Color(0x99FFFFFF) else Color.White, shadow = Sky))
            Text(lines.condition, style = TextStyle(fontSize = 15.sp, color = Color.White, shadow = Sky),
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            lines.asOf?.let {
                Text(it, style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFFFFE2A8), shadow = Sky),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
        // bottom band
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = h * 0.045f), horizontalAlignment = Alignment.CenterHorizontally) {
            lines.highLow?.let { Text(it, style = TextStyle(fontSize = 13.sp, color = Palette.TextSoft, shadow = Sky)) }
            Text(lines.age, style = TextStyle(fontSize = 12.sp, color = Palette.TextSoft, shadow = Sky),
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = h * 0.66f))
            Spacer(Modifier.height(2.dp))
            if (sampleLine != null) {
                Text("${SkyText.SAMPLE_LABEL} · $sampleLine", modifier = Modifier.background(Palette.Sample, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 1.dp),
                    style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2A1F00)), maxLines = 1)
            } else {
                Text("⌄", style = TextStyle(fontSize = 14.sp, color = Palette.TextSoft, shadow = Sky))   // more below
            }
        }
    }
}

/** What the first screen shows when there is no weather to show (no data yet, or no phone app). */
enum class NoDataReason { WAITING, PHONE_APP_NEEDED, NO_PHONE }

@Composable
fun NoDataHero(reason: NoDataReason, onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    // a plain night sky: no Sun or Moon behind the words (both placed below the horizon)
    val still = remember { Conditions(Kind.CLEAR, 0.0, daylight = 0.0, sunAltitude = -30.0, moonAltitude = -30.0) }
    Box(modifier.testTag("noData")) {
        AnimatedSky(still, active = false, animate = false, dim = 0.45f)
        Column(Modifier.fillMaxSize().padding(horizontal = 30.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            val (title, body) = when (reason) {
                NoDataReason.WAITING -> "Waiting for your phone" to "Open RBSB-Weather on your phone. Version 0.8.0 or newer sends the weather to your watch."
                NoDataReason.PHONE_APP_NEEDED -> "Phone app update needed" to "Your phone is connected, but its RBSB-Weather can't send to the watch yet. Update it to 0.8.0 or newer."
                NoDataReason.NO_PHONE -> "Phone not connected" to "Connect your phone to see the weather. Nothing is shown until real weather arrives."
            }
            Text(title, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White), textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(body, style = Type.Body, textAlign = TextAlign.Center)
            if (onRetry != null) {
                Spacer(Modifier.height(12.dp))
                Chip("Try again", Palette.Card, Palette.Text, Modifier.clickable { onRetry() })
            }
        }
    }
}
