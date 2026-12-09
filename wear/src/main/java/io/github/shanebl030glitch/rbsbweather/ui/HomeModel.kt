// Everything the first screen shows, worked out in one place (Watch 0.1.6-dev, Stage 2c), so it can
// be built off the main thread and handed to the screen complete. The values and the moments they
// change are the same as before (the sky's words every 30 seconds, the forecast, Sun, Moon and
// wind each minute, the "Now" title and the About lines with the screen clock); only where the work
// is done has moved. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import io.github.shanebl030glitch.rbsbweather.AboutInfo
import io.github.shanebl030glitch.rbsbweather.Perf
import io.github.shanebl030glitch.rbsbweather.data.Freshness
import io.github.shanebl030glitch.rbsbweather.data.Units
import io.github.shanebl030glitch.rbsbweather.data.WeatherView
import io.github.shanebl030glitch.rbsbweather.scene.Conditions
import io.github.shanebl030glitch.rbsbweather.scene.conditionsFromSnapshot
import io.github.shanebl030glitch.rbsbweather.sync.Snapshot
import io.github.shanebl030glitch.rbsbweather.sync.SyncSettings
import java.time.ZoneId

/** What the first screen is built from. [nowMs]: the moment shown (real time, or a debug sample's own moment). */
data class HomeInputs(
    val snapshot: Snapshot,
    val settings: SyncSettings,
    val nowMs: Long,
    val versionName: String,
    val phone: PhoneStatus,
    val sampleName: String?,
    /** The watch's own time zone (for times shown in it). */
    val watchZone: ZoneId = ZoneId.systemDefault(),
    /** Real time when the inputs were taken: the sky's clock runs from [nowMs] at this moment. */
    val wallMs: Long = System.currentTimeMillis(),
)

/** The first screen's content. Each part is kept as the same object while it doesn't change. */
data class HomeModel(
    val lines: SkyLines,
    val cond: Conditions,
    val nowTitle: String,
    val details: List<Detail>,
    val hours: List<HourRow>,
    val days: List<DayRow>,
    val wind: WindInfo,
    val warnings: List<WarningCard>,
    val warningsNote: String?,
    val moon: MoonInfo?,
    val about: List<String>,
    /** How far the shown moment is from real time, to the second (0 for live data; a sample's own moment otherwise). */
    val skyOffsetMs: Long,
    /** What it was built from (to know what to rebuild next time). */
    internal val built: Built,
) {
    /** The inputs' identity and time buckets the parts were made for. */
    data class Built(val snapshot: Snapshot, val settings: SyncSettings, val halfMinute: Long, val minute: Long,
                     val forecastHour: Boolean, val watchZone: ZoneId)

    companion object {
        /**
         * Builds the content for [i], keeping parts of [prev] that are still right. Rebuilds:
         *  - the sky's words when the half-minute changes (as before: every 30 s);
         *  - the sky's conditions, forecast rows, details, wind, warnings and Moon when the minute changes;
         *  - everything when new weather or settings arrive or the time zone changes;
         *  - the "Now" title and the About lines every time (they're tiny; equal results are kept).
         */
        fun build(i: HomeInputs, prev: HomeModel?): HomeModel {
            val half = i.nowMs / 30_000
            val minute = i.nowMs / 60_000
            val p = prev?.built
            val sameData = p != null && p.snapshot === i.snapshot && p.settings == i.settings && p.watchZone == i.watchZone
            val s = i.snapshot; val st = i.settings; val now = i.nowMs
            val lines = if (sameData && p!!.halfMinute == half) prev!!.lines
                else keep(prev?.lines, Perf.trace("Build.lines") { SkyLinesBuilder.build(s, st, now, i.watchZone) })
            val forecastHour = lines.freshness == Freshness.STALE || lines.freshness == Freshness.VERY_STALE
            val sameMinute = sameData && p!!.minute == minute
            val cond = if (sameMinute && p!!.forecastHour == forecastHour) prev!!.cond
                else keep(prev?.cond, Perf.trace("Build.cond") { conditionsFromSnapshot(s, now, forecastHour = forecastHour) })
            fun <T> part(old: T?, name: String, make: () -> T): T = if (sameMinute) old as T else keep(old, Perf.trace(name) { make() })
            val details = part(prev?.details, "Build.details") { Rows.nowDetails(s, st, now) }
            val hours = part(prev?.hours, "Build.hours") { Rows.hours(s, st, now) }
            val days = part(prev?.days, "Build.days") { Rows.days(s, st, now) }
            val wind = part(prev?.wind, "Build.wind") { Rows.wind(s, st, now) }
            val warnings = part(prev?.warnings, "Build.warnings") { Rows.warnings(s, st, now, i.watchZone) }
            val warningsNote = if (sameMinute) prev!!.warningsNote else Perf.trace("Build.warningsNote") { Rows.warningsNote(s, st, now, i.watchZone) }
            val moon = if (sameMinute) prev!!.moon else keep(prev?.moon, Perf.trace("Build.moon") { MoonInfoBuilder.build(s, now, st.clock, i.watchZone) })
            val nowTitle = keep(prev?.nowTitle, Rows.nowTitle(s, st, now))
            val about = keep(prev?.about, AboutInfo.lines(i.versionName, statusLines(s, st, now, i.phone, i.sampleName, i.watchZone)))
            val offset = Math.round((i.nowMs - i.wallMs) / 1000.0) * 1000
            val built = keep(p, Built(s, st, half, minute, forecastHour, i.watchZone))
            val next = HomeModel(lines, cond, nowTitle, details, hours, days, wind, warnings, warningsNote, moon, about, offset, built)
            return keep(prev, next)
        }

        /** The data's status for the About section (moved here from WeatherApp, unchanged). */
        fun statusLines(s: Snapshot, st: SyncSettings, nowMs: Long, phone: PhoneStatus, sampleName: String?,
                        watchZone: ZoneId = ZoneId.systemDefault()): List<String> {
            val place = listOf(s.place.name, s.place.admin1, s.place.country).filter { it.isNotBlank() }.distinct().joinToString(", ")
            val zone = WeatherView.zone(s)
            val fetched = Units.clockAt(s.fetchedAt, zone, watchZone, st.clock)
            return listOfNotNull(
                sampleName?.let { "Sample data (debug build): $it" },
                place,
                "${s.provider} · fetched $fetched",
                WeatherView.ageText(WeatherView.ageMs(s, nowMs)),
                when (phone) {
                    PhoneStatus.CONNECTED -> "Phone: connected"
                    PhoneStatus.NO_APP -> "Phone: RBSB-Weather 0.8.0 needed"
                    PhoneStatus.NOT_CONNECTED -> "Phone: not connected"
                    PhoneStatus.UNKNOWN -> null
                },
            )
        }
    }
}
