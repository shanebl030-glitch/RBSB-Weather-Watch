// The first screen's list, one row per list item (Watch 0.1.6-dev, Stage 2d). Stage 0 found each
// section (Hourly, Daily, Wind …) was a single list item, so scrolling into one built the whole
// section in one frame on the main thread (about 230 ms each on the watch's debug build). Now every
// title, row, card and gap is its own item with a stable key and a content type, so the list builds
// only the rows coming into view, builds them ahead of time between frames, and reuses the
// building blocks of rows that scrolled away. Each item draws exactly what the same row drew inside
// its section before (same padding, centring and gaps; HomeItemsPictureTest compares the pixels).
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text
import io.github.shanebl030glitch.rbsbweather.AboutInfo
import io.github.shanebl030glitch.rbsbweather.Perf
import io.github.shanebl030glitch.rbsbweather.data.Freshness
import io.github.shanebl030glitch.rbsbweather.sky.SkyStats

/** One item of the first screen's list (after the sky). Immutable; [key] is stable while the row means the same thing. */
sealed class HomeItem(val key: String, val type: String) {
    /** A section's title. Its key is the section's name (the debug "scrollTo" and the warnings chip find it). */
    class Title(section: String, val text: String) : HomeItem(section, "title")
    class Caption(key: String, val text: String, val center: Boolean, val body: Boolean = false) : HomeItem(key, "caption")
    class StaleNote(key: String) : HomeItem(key, "staleNote")
    class DetailLine(key: String, val detail: Detail) : HomeItem(key, "detail")
    class Hour(key: String, val row: HourRow) : HomeItem(key, "hour")
    class AllHours(key: String, val count: Int) : HomeItem(key, "allHours")
    class Day(key: String, val row: DayRow) : HomeItem(key, "day")
    class WindBody(key: String, val wind: WindInfo) : HomeItem(key, "wind")
    class WarningsNote(key: String, val text: String) : HomeItem(key, "warningsNote")
    class Warning(key: String, val card: WarningCard) : HomeItem(key, "warning")
    class MoonCard(key: String, val moon: MoonInfo) : HomeItem(key, "moonCard")
    class AboutLine(key: String, val line: String, val first: Boolean) : HomeItem(key, "about")
    /** The live "Sky: …" line at the end of About (it follows the sky's own measurements). */
    class SkyPerf(key: String) : HomeItem(key, "skyPerf")
    /** The 6 dp gap that ended every section. */
    class End(key: String) : HomeItem(key, "end")

    override fun equals(other: Any?) = other is HomeItem && other.javaClass == javaClass && other.key == key && same(other)
    override fun hashCode() = key.hashCode()
    private fun same(o: HomeItem): Boolean = when (this) {
        is Title -> text == (o as Title).text
        is Caption -> text == (o as Caption).text && center == o.center && body == o.body
        is DetailLine -> detail == (o as DetailLine).detail
        is Hour -> row == (o as Hour).row
        is AllHours -> count == (o as AllHours).count
        is Day -> row == (o as Day).row
        is WindBody -> wind == (o as WindBody).wind
        is WarningsNote -> text == (o as WarningsNote).text
        is Warning -> card == (o as Warning).card
        is MoonCard -> moon == (o as MoonCard).moon
        is AboutLine -> line == (o as AboutLine).line && first == o.first
        is StaleNote, is SkyPerf, is End -> true
    }
}

/** Item types whose rows have animated weather icons (the icon clock runs while one is on screen). */
val ICON_ITEM_TYPES = setOf<Any>("hour", "day")

/**
 * The first screen's items after the sky, in order, from [m]: the same sections, rows, texts and
 * gaps as 0.1.5 drew. Keys are unique (a repeated name gets a number).
 */
fun homeItems(m: HomeModel, skyPerf: Boolean = SkyStats.enabled): List<HomeItem> = Perf.trace("Build.homeItems") {
    val out = ArrayList<HomeItem>(64)
    val used = HashMap<String, Int>()
    fun k(base: String): String { val n = used.merge(base, 1, Int::plus)!!; return if (n == 1) base else "$base#$n" }

    // Now
    out += HomeItem.Title(k("details"), m.nowTitle)
    if (m.details.isEmpty()) out += HomeItem.Caption(k("details:empty"), "No details for now", center = true)
    m.details.forEach { out += HomeItem.DetailLine(k("detail:${it.label}"), it) }
    if (m.lines.freshness != Freshness.FRESH && m.lines.freshness != Freshness.AGEING) out += HomeItem.StaleNote(k("details:stale"))
    out += HomeItem.End(k("details:end"))
    // Hourly
    out += HomeItem.Title(k("hourly"), "Hourly")
    if (m.hours.isEmpty()) out += HomeItem.Caption(k("hourly:empty"), "No forecast hours left", center = false)
    m.hours.take(6).forEach { out += HomeItem.Hour(k("hour:${it.at.ifEmpty { it.time }}"), it) }
    if (m.hours.size > 6) out += HomeItem.AllHours(k("hourly:all"), m.hours.size)
    out += HomeItem.End(k("hourly:end"))
    // Daily
    out += HomeItem.Title(k("daily"), if (m.days.size > 1) "Next ${m.days.size} days" else "Daily")
    if (m.days.isEmpty()) out += HomeItem.Caption(k("daily:empty"), "No forecast days left", center = false)
    m.days.forEach { out += HomeItem.Day(k("day:${it.date}"), it) }
    out += HomeItem.End(k("daily:end"))
    // Wind
    out += HomeItem.Title(k("wind"), "Wind")
    out += HomeItem.WindBody(k("wind:body"), m.wind)
    out += HomeItem.End(k("wind:end"))
    // Warnings
    out += HomeItem.Title(k("warnings"), "Warnings")
    m.warningsNote?.let { out += HomeItem.WarningsNote(k("warnings:note"), it) }
    if (m.warnings.isEmpty()) out += HomeItem.Caption(k("warnings:empty"), "No active warnings", center = true, body = true)
    m.warnings.forEach { out += HomeItem.Warning(k("warning:${it.id}"), it) }
    out += HomeItem.End(k("warnings:end"))
    // Moon
    out += HomeItem.Title(k("moon"), "Moon")
    if (m.moon == null) out += HomeItem.Caption(k("moon:none"), "Moon not available", center = false)
    else out += HomeItem.MoonCard(k("moon:card"), m.moon)
    out += HomeItem.End(k("moon:end"))
    // About
    out += HomeItem.Title(k("about"), "About")
    m.about.forEachIndexed { i, line -> out += HomeItem.AboutLine(k("about:$i"), line, first = i == 0) }
    // The live "Sky: ..." timing line: a developer reading, debug and perfcheck builds only (1.0.0-rc1)
    if (skyPerf) out += HomeItem.SkyPerf(k("about:sky"))
    out += HomeItem.End(k("about:end"))
    out
}

/**
 * Draws one item exactly as its row was drawn inside its section in 0.1.5: in a column [side] in
 * from each edge, centred, with the same modifiers and styles.
 */
@Composable
fun HomeItemView(item: HomeItem, side: Dp, animate: Boolean, onOpen: (String) -> Unit) {
    Perf.begin("Home.${item.type}")                       // each item's build cost in a trace (Stage 2a names)
    Column(Modifier.fillMaxWidth().padding(horizontal = side), horizontalAlignment = Alignment.CenterHorizontally) {
        when (item) {
            is HomeItem.Title -> SectionTitle(item.text)
            is HomeItem.Caption -> if (item.center) Text(item.text, style = if (item.body) Type.Body else Type.Caption, textAlign = TextAlign.Center)
                                   else Text(item.text, style = Type.Caption)
            is HomeItem.StaleNote -> Text("Current readings need fresh data from your phone", style = Type.Caption, textAlign = TextAlign.Center,
                                          modifier = Modifier.padding(top = 4.dp))
            is HomeItem.DetailLine -> DetailRowView(item.detail)
            is HomeItem.Hour -> HourRowView(item.row, animate)
            is HomeItem.AllHours -> Chip("All ${item.count} hours", Palette.Card, Palette.Accent, Modifier.padding(top = 6.dp).clickable { onOpen("hours") })
            is HomeItem.Day -> DayRowView(item.row, animate, onClick = { onOpen("day/${item.row.date}") })
            is HomeItem.WindBody -> WindSection(item.wind)
            is HomeItem.WarningsNote -> Chip(item.text, Palette.Amber, Color(0xFF1A1200), Modifier.padding(bottom = 6.dp))
            is HomeItem.Warning -> WarningCardView(item.card, onClick = { onOpen("warning/${android.net.Uri.encode(item.card.id)}") },
                                                   modifier = Modifier.padding(vertical = 3.dp))
            is HomeItem.MoonCard -> Card(onClick = { onOpen("moon") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MoonPicture(item.moon.phaseAngle, item.moon.brightLimb, item.moon.rotation, 56.dp)
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(item.moon.name, style = Type.RowBold, maxLines = 2)
                        Text(item.moon.litLine.substringBefore(" ·"), style = Type.Caption, maxLines = 1)
                    }
                }
            }
            is HomeItem.AboutLine -> AboutText(item.line, item.first)
            is HomeItem.SkyPerf -> SkyStats.latest.value?.let { AboutText("Sky: $it", first = false) }
            is HomeItem.End -> Spacer(Modifier.height(6.dp))
        }
    }
    Perf.end()
}

/** One About line, styled as before (the first line bold; the Moon credit and the sky's figures small). */
@Composable
private fun AboutText(line: String, first: Boolean) {
    Text(line, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        style = when {
            first -> TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Palette.Text)
            line == AboutInfo.MOON_CREDIT || line.startsWith("Sky: ") -> Type.Caption
            else -> Type.Body
        })
}
