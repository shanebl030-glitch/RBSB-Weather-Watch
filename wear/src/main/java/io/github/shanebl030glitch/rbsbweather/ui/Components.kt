// Building blocks for the Stage 3 screens: forecast rows, detail rows, warning cards, the wind
// compass, the real Moon picture and rotary (bezel or crown) scrolling. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text
import io.github.shanebl030glitch.rbsbweather.Perf
import io.github.shanebl030glitch.rbsbweather.scene.AnimatedWeatherIcon
import io.github.shanebl030glitch.rbsbweather.scene.MoonRender
import io.github.shanebl030glitch.rbsbweather.sky.RotaryInput
import kotlinx.coroutines.channels.Channel
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Bezel or crown scrolling for a list, the same on every screen (0.1.6-dev Stage 2e: the detail
 * lists used Wear's own fling handler before). Turns arrive through Compose (when the list has
 * focus) and through the activity's fallback (RotaryInput, which now sends them to this list only
 * while it is the one on screen). Every turn adds to one target and the list glides towards it
 * (RotaryGlide: a time-based share of the rest each frame, so late frames don't make it fall behind).
 * The scroll is applied inside the frame (withFrameNanos), where an animation's scroll belongs:
 * Stage 0 found it applied after the frame, which made the list lay itself out twice.
 *
 * Debug builds log four layers for each glide, so a missed click can be placed exactly:
 * delivered (`ROTARY window`, MainActivity), received (`ROTARY compose` / `ROTARY activity`),
 * moved (`ROTARY scrolled`), and dropped at an end of the list (`ROTARY boundary`).
 */
@Composable
fun Modifier.rotaryScroll(state: ScrollableState, active: Boolean = true): Modifier {
    val focus = remember { FocusRequester() }
    val pending = remember { Channel<Float>(Channel.UNLIMITED) }
    DisposableEffect(active) {
        val unregister = if (active) RotaryInput.register(pending) else null
        onDispose { unregister?.invoke() }
    }
    LaunchedEffect(state, active) {
        if (!active) return@LaunchedEffect
        try { focus.requestFocus() } catch (e: Exception) { }
        while (true) {
            val glide = RotaryGlide()
            glide.add(pending.receive())                          // wait for a turn
            // A38 condition 4: the glide's total time (ms) is kept apart from the time it went on
            // after the last bezel event it received (afterLastMs) and from the first movement (firstMs).
            var moved = 0f; var frames = 0; var events = 1; var boundary = false
            val t0 = System.nanoTime()
            var lastEvent = t0; var firstMove = 0L; var lastFrame = 0L
            val cookie = ++glideCount
            Perf.asyncBegin("Rotary.glide", cookie)
            state.scroll {
                while (!glide.done) {
                    while (true) {
                        val more = pending.tryReceive().getOrNull() ?: break
                        glide.add(more); events++; lastEvent = System.nanoTime()
                    }
                    withFrameNanos { now ->
                        val dt = if (lastFrame == 0L) RotaryGlide.FIRST_FRAME_MS else (now - lastFrame) / 1e6
                        lastFrame = now
                        val step = glide.step(dt)
                        Perf.begin("Rotary.step")
                        val used = scrollBy(step)
                        Perf.end()
                        if (firstMove == 0L && used != 0f) firstMove = System.nanoTime()
                        moved += used; frames++
                        if (glide.applied(step, used)) boundary = true
                        Perf.counter("rotary.remainingPx", glide.remaining.toLong())
                    }
                }
            }
            val tEnd = System.nanoTime()
            Perf.asyncEnd("Rotary.glide", cookie)
            Perf.counter("rotary.remainingPx", 0)
            if (io.github.shanebl030glitch.rbsbweather.BuildConfig.DEBUG) {
                try {
                    android.util.Log.i("RBSBInput", "ROTARY scrolled asked=${glide.asked} moved=$moved frames=$frames ms=${(tEnd - t0) / 1_000_000}" +
                        " events=$events firstMs=${if (firstMove == 0L) -1 else (firstMove - t0) / 1_000_000} afterLastMs=${(tEnd - lastEvent) / 1_000_000}")
                    if (boundary) android.util.Log.i("RBSBInput", "ROTARY boundary dropped=${glide.dropped} (the list was at its ${if (glide.dropped > 0) "bottom" else "top"})")
                } catch (e: Throwable) { }
            }
        }
    }
    return this
        .onRotaryScrollEvent { e -> RotaryInput.seen(e.verticalScrollPixels); pending.trySend(e.verticalScrollPixels); true }
        .focusRequester(focus)
        .focusable()
}

/** Numbers each bezel glide in the trace. */
private var glideCount = 0

/** 0.1.5's share of the remaining bezel distance per frame (now time-based: RotaryGlide). */
const val ROTARY_CHASE = 0.34f

/**
 * Fades list content out towards the top and bottom of the round screen, where the circle cuts
 * rows short, so text reaches the edge softly instead of being clipped mid-letter.
 * Performance, 5 Dec 2026: drawn as the screen's black over the edges instead of fading the list's
 * own pixels in an off-screen buffer, which redrew the whole list into extra memory every frame.
 * On the black background the result is the same picture.
 */
fun Modifier.edgeFade(enabled: Boolean = true, fraction: Float = 0.14f, background: Color = Color.Black): Modifier = if (!enabled) this else this
    .drawWithContent {
        drawContent()
        val band = size.height * fraction
        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to background, 1f to background.copy(alpha = 0f), startY = 0f, endY = band),
            size = androidx.compose.ui.geometry.Size(size.width, band))
        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to background.copy(alpha = 0f), 1f to background, startY = size.height - band, endY = size.height),
            topLeft = Offset(0f, size.height - band), size = androidx.compose.ui.geometry.Size(size.width, band))
    }

/** One forecast hour: time, icon, temperature, rain chance (and amount when it rains). */
@Composable
fun HourRowView(r: HourRow, animate: Boolean, modifier: Modifier = Modifier) {
    Perf.begin("Row.hour")
    Row(modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(r.time, style = if (r.time == "Now") Type.RowBold else Type.Row, modifier = Modifier.weight(1.15f), maxLines = 1)
        AnimatedWeatherIcon(r.code, r.isDay, size = 26.dp, animate = animate)
        Text(r.temp, style = Type.RowBold, modifier = Modifier.weight(0.9f), textAlign = TextAlign.End, maxLines = 1)
        Column(Modifier.weight(1.05f), horizontalAlignment = Alignment.End) {
            Text(r.rainChance, style = TextStyle(fontSize = 13.sp, color = Palette.Rain), maxLines = 1)
            r.rainAmount?.let { Text(it, style = TextStyle(fontSize = 10.sp, color = Palette.Rain), maxLines = 1) }
        }
    }
    Perf.end()
}

/** One forecast day: day, icon, high/low, rain chance. Tappable for the day's details. */
@Composable
fun DayRowView(r: DayRow, animate: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Perf.begin("Row.day")
    Row(modifier.fillMaxWidth().height(42.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Text(r.label, style = if (r.label == "Today") Type.RowBold else Type.Row, modifier = Modifier.weight(1.1f), maxLines = 1)
        AnimatedWeatherIcon(r.code, true, size = 26.dp, animate = animate)
        Row(Modifier.weight(1.35f), horizontalArrangement = Arrangement.End) {
            Text(r.high, style = Type.RowBold, maxLines = 1)
            Text("/" + r.low, style = TextStyle(fontSize = 15.sp, color = Palette.Quiet), maxLines = 1)
        }
        Text(r.rainChance, style = TextStyle(fontSize = 13.sp, color = Palette.Rain), modifier = Modifier.weight(0.8f), textAlign = TextAlign.End, maxLines = 1)
    }
    Perf.end()
}

/** A label and value on one line. */
@Composable
fun DetailRowView(d: Detail, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(d.label, style = TextStyle(fontSize = 14.sp, color = Palette.Quiet), modifier = Modifier.weight(1f), maxLines = 1)
        Text(d.value, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Palette.Text), maxLines = 1, textAlign = TextAlign.End)
    }
}

/** A rounded card. */
@Composable
fun Card(modifier: Modifier = Modifier, color: Color = Palette.Card, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val m = modifier.fillMaxWidth().background(color, RoundedCornerShape(20.dp))
    Box((if (onClick != null) m.clickable(onClick = onClick) else m).padding(horizontal = 14.dp, vertical = 10.dp)) { content() }
}

/** A warning in the list: coloured by level, tappable for details. */
@Composable
fun WarningCardView(w: WarningCard, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val (bg, fg) = Palette.warning(w.level)
    Card(modifier, bg, onClick) {
        Column {
            Text(w.title, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = fg), maxLines = 2, overflow = TextOverflow.Ellipsis)
            val where = listOf(w.area, w.span).filter { it.isNotBlank() }.joinToString(" · ")
            if (where.isNotEmpty()) Text(where, style = TextStyle(fontSize = 12.sp, color = fg), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The wind compass: N/E/S/W ring and an arrow pointing the way the wind blows to. */
@Composable
fun WindCompass(directionFrom: Double?, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val r = this.size.minDimension / 2f - 2f
            val c = center
            drawCircle(Color(0xFF3A4050), r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            for (k in 0 until 36) {
                val a = Math.toRadians(k * 10.0)
                val l = if (k % 9 == 0) r * 0.14f else r * 0.07f
                drawLine(Color(0xFF7A8496), Offset(c.x + (r * sin(a)).toFloat(), c.y - (r * cos(a)).toFloat()),
                    Offset(c.x + ((r - l) * sin(a)).toFloat(), c.y - ((r - l) * cos(a)).toFloat()), 2f)
            }
            if (directionFrom != null) rotate((directionFrom + 180).toFloat(), c) {
                val tail = Offset(c.x, c.y + r * 0.62f); val head = Offset(c.x, c.y - r * 0.62f)
                drawLine(Palette.Wind, tail, Offset(head.x, head.y + r * 0.2f), r * 0.07f, StrokeCap.Round)
                val p = Path().apply {
                    moveTo(head.x, head.y); lineTo(head.x - r * 0.15f, head.y + r * 0.28f); lineTo(head.x + r * 0.15f, head.y + r * 0.28f); close()
                }
                drawPath(p, Palette.Wind)
            }
        }
        // the cardinal points, upright
        val off = size / 2 - 22.dp                      // inside the tick ring
        Text("N", Modifier.padding(bottom = off * 2), style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Palette.TextSoft))
        Text("S", Modifier.padding(top = off * 2), style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Palette.TextSoft))
        Text("E", Modifier.padding(start = off * 2), style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Palette.TextSoft))
        Text("W", Modifier.padding(end = off * 2), style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Palette.TextSoft))
    }
}

/**
 * The real Moon picture (the shared NASA renderer, decisions D7 to D10), made off the main thread
 * and shown as soon as it is ready. sizeDp: the size on screen; rendered at full pixel resolution.
 */
@Composable
fun MoonPicture(phaseAngle: Double, brightLimb: Double, rotation: Double, sizeDp: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    remember { try { MoonRender.init(ctx.applicationContext.assets) } catch (e: Exception) { }; true }
    val px = with(LocalDensity.current) { sizeDp.toPx() }.roundToInt().coerceIn(16, MoonRender.CACHE_MAX_SIZE)
    MoonRender.ready.intValue                                          // redraw when a picture is ready
    val bmp = MoonRender.renderLater(px, phaseAngle, brightLimb, rotation = rotation)
    if (bmp != null) Image(bmp.asImageBitmap(), contentDescription = "The Moon", modifier = modifier.size(sizeDp))
    else Box(modifier.size(sizeDp))
}
