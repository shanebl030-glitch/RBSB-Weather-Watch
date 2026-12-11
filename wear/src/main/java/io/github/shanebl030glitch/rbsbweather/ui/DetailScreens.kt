// The detail screens opened from the first screen (Stage 3): all forecast hours, one day, one
// warning, the Moon and the full-screen Moon (decision D8). Each is a Wear OS list that scrolls
// with the bezel or crown; swipe right goes back. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.scrollAway
import io.github.shanebl030glitch.rbsbweather.Perf
import io.github.shanebl030glitch.rbsbweather.data.Units
import io.github.shanebl030glitch.rbsbweather.data.WeatherView
import io.github.shanebl030glitch.rbsbweather.scene.AnimatedWeatherIcon
import io.github.shanebl030glitch.rbsbweather.sync.Snapshot
import io.github.shanebl030glitch.rbsbweather.sync.SyncSettings
import io.github.shanebl030glitch.rbsbweather.scene.rememberIconClock
import java.time.LocalDate
import java.time.format.TextStyle as DateStyle
import java.util.Locale

/**
 * What a detail screen is built from (0.1.6-dev Stage 2c): the weather, the settings, the moment
 * shown and anything else the screen depends on ([extra]: the day or the warning). The content is
 * rebuilt in the background when the minute changes (as before) or anything else does.
 */
data class MinuteKey(val s: Snapshot, val st: SyncSettings, val nowMs: Long, val extra: Any? = null) {
    fun sameMinute(o: MinuteKey) = s === o.s && st == o.st && nowMs / 60_000 == o.nowMs / 60_000 && extra == o.extra
}

/** A built value that may be null (the background builder needs an object). */
data class Holder<T>(val value: T)

/** A detail screen's content, built in the background each minute (see rememberBackgroundBuild). */
@Composable
private fun <T> rememberMinuteBuild(s: Snapshot, st: SyncSettings, now: () -> Long, extra: Any? = null, build: (MinuteKey) -> T): T {
    val built by rememberBackgroundBuild(key = { MinuteKey(s, st, now(), extra) }, same = { a, b -> a.sameMinute(b) }) { k, prev: Holder<T>? ->
        keep(prev, Holder(build(k)))
    }
    return built.value
}

/** A standard Wear OS detail list with the time, position indicator and bezel scrolling. */
@Composable
fun DetailList(tag: String, icons: Boolean = false, content: ScalingLazyListScope.() -> Unit) {
    val state = rememberScalingLazyListState()   // the title starts near the top, the next item centred
    val side = Round.side()
    // one clock for the screen's animated icons, holding still while the list moves (performance, 5 Dec 2026)
    // 0.1.6-dev Stage 2b: only on screens with animated icons ([icons]); the Moon and warning screens have none.
    // 0.1.7-dev Stage B: "is the list moving" is read only by the clock, so a scroll starting or
    // stopping no longer recomposes this screen and its rows (same timing for the icons).
    val iconClock = rememberIconClock(running = { icons && !state.isScrollInProgress })
    if (io.github.shanebl030glitch.rbsbweather.BuildConfig.INPUT_LOGS) androidx.compose.runtime.SideEffect { debugLog("COMPOSE list $tag") }
    androidx.compose.runtime.CompositionLocalProvider(io.github.shanebl030glitch.rbsbweather.scene.LocalIconClock provides iconClock) {
    Scaffold(
        timeText = { TimeText(modifier = Modifier.scrollAway(state)) },
        positionIndicator = { PositionIndicator(scalingLazyListState = state) },
    ) {
        ScalingLazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize().background(Palette.Background).testTag(tag).rotaryScroll(state),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = side, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            // 0.1.6-dev Stage 2e: the bezel is handled by rotaryScroll, as on the first screen. Wear's
            // own handler took every click here before (Stage 0 capture 2), so the two screens felt
            // different and the detail lists couldn't be measured.
            rotaryScrollableBehavior = null,
            content = content,
        )
    }
    }
}

@Composable
fun HoursScreen(s: Snapshot, st: SyncSettings, now: () -> Long) {
    val rows = rememberMinuteBuild(s, st, now) { k -> Perf.trace("Build.hours") { Rows.hours(k.s, k.st, k.nowMs) } }
    val note = rememberMinuteBuild(s, st, now) { k -> Rows.warningsNote(k.s, k.st, k.nowMs)?.replace("· may be out of date", "· forecast") }
    DetailList("hours", icons = st.animations) {
        item { SectionTitle("Hourly") }
        note?.let { item { Text(it, style = Type.Caption, textAlign = TextAlign.Center) } }
        if (rows.isEmpty()) item { Text("No forecast hours left", style = Type.Body) }
        // 0.1.6-dev Stage 2d: each hour keyed by its own time, so rows keep their place and
        // building blocks as the list moves (ScalingLazyColumn offers keys but no content types)
        val seen = HashSet<String>()
        rows.forEachIndexed { i, r -> val key = "hour:${r.at.ifEmpty { r.time }}"; item(key = if (seen.add(key)) key else "$key#$i") { HourRowView(r, st.animations) } }
    }
}

@Composable
fun DayScreen(s: Snapshot, st: SyncSettings, now: () -> Long, date: String) {
    val day = s.daily.firstOrNull { it.date == date }
    // the title ("Today", "Tomorrow" …) depends on the time; built with the rest each minute
    val title = rememberMinuteBuild(s, st, now, date) { k ->
        val d = try { LocalDate.parse(date) } catch (e: Exception) { null }
        val today = WeatherView.localNow(k.s, k.nowMs).toLocalDate()
        d?.let { "${Units.dayLabel(it, today)} ${it.dayOfMonth} ${it.month.getDisplayName(DateStyle.SHORT, Locale.ENGLISH)}" } ?: date
    }
    val details = rememberMinuteBuild(s, st, now, date) { k -> day?.let { Rows.dayDetails(k.s, k.st, it) } ?: emptyList() }
    DetailList("day", icons = st.animations) {
        if (day == null) { item { Text("This day is no longer in the forecast", style = Type.Body, textAlign = TextAlign.Center) }; return@DetailList }
        item { SectionTitle(title) }
        item { AnimatedWeatherIcon(day.weatherCode, true, size = 44.dp, animate = st.animations) }
        item { Text(Rows.condition(day.weatherCode), style = Type.Row, textAlign = TextAlign.Center) }
        item {
            Text("H ${Units.fmtTemp(day.tempMax, st.temperatureUnit)}  L ${Units.fmtTemp(day.tempMin, st.temperatureUnit)}",
                style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Palette.Text))
        }
        details.forEach { item { DetailRowView(it) } }
    }
}

@Composable
fun WarningScreen(s: Snapshot, st: SyncSettings, now: () -> Long, id: String) {
    val w = rememberMinuteBuild(s, st, now, id) { k -> Rows.warnings(k.s, k.st, k.nowMs).firstOrNull { it.id == id } }
    val note = rememberMinuteBuild(s, st, now) { k -> Rows.warningsNote(k.s, k.st, k.nowMs) }
    DetailList("warning") {
        if (w == null) { item { Text("This warning has ended", style = Type.Body, textAlign = TextAlign.Center) }; return@DetailList }
        val (bg, fg) = Palette.warning(w.level)
        item { Chip(w.levelLabel, bg, fg) }
        note?.let { item { Chip(it, Palette.Amber, Color(0xFF1A1200), Modifier.padding(top = 4.dp)) } }
        item { Text(w.title, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Palette.Text), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp)) }
        val where = listOf(w.area, w.span).filter { it.isNotBlank() }
        where.forEach { item { Text(it, style = Type.Caption, textAlign = TextAlign.Center) } }
        if (w.summary.isNotBlank()) item { Text(w.summary, style = Type.Body, modifier = Modifier.padding(top = 6.dp)) }
        if (w.source.isNotBlank()) item { Text(w.source, style = Type.Caption, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp)) }
    }
}

@Composable
fun MoonScreen(s: Snapshot, st: SyncSettings, now: () -> Long, onFullScreen: () -> Unit) {
    val m = rememberMinuteBuild(s, st, now) { k -> Perf.trace("Build.moon") { MoonInfoBuilder.build(k.s, k.nowMs, k.st.clock) } }
    val screen = LocalConfiguration.current.screenWidthDp
    DetailList("moon") {
        item { Text("Moon", style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Palette.MoonTitle)) }
        if (m == null) { item { Text("Moon not available", style = Type.Body) }; return@DetailList }
        item {
            MoonPicture(m.phaseAngle, m.brightLimb, m.rotation, (screen * 0.5f).dp,
                Modifier.padding(vertical = 4.dp).clickable(onClick = onFullScreen).testTag("moonPicture"))
        }
        item { Text(m.name, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Palette.Text)) }
        item { Text(m.litLine, style = Type.Body) }
        item { Spacer(Modifier.height(4.dp)) }
        item { DetailRowView(Detail("Moonrise", m.riseText)) }
        item { DetailRowView(Detail("Moonset", m.setText)) }
        item { Text(m.skyText, style = Type.Caption, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 4.dp)) }
        item { DetailRowView(Detail("Sunrise", m.sunRise)) }
        item { DetailRowView(Detail("Sunset", m.sunSet)) }
        m.upcoming.forEach { (n, d) -> item { DetailRowView(Detail(n, d)) } }
        item { Text("Tap the Moon for full screen", style = Type.Caption, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp)) }
    }
}

/** The Moon filling the round screen (decision D8): the shared NASA renderer at full watch resolution, on its own. Tap or swipe to close. */
@Composable
fun MoonFullScreen(s: Snapshot, st: SyncSettings, now: () -> Long, onClose: () -> Unit) {
    val m = rememberMinuteBuild(s, st, now) { k -> MoonInfoBuilder.build(k.s, k.nowMs, k.st.clock) }
    val screen = LocalConfiguration.current.screenWidthDp
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onClose).testTag("moonFull"), contentAlignment = Alignment.Center) {
        if (m != null) MoonPicture(m.phaseAngle, m.brightLimb, m.rotation, (screen * 0.86f).dp)
        else Text("Moon not available", style = Type.Body)
    }
}
