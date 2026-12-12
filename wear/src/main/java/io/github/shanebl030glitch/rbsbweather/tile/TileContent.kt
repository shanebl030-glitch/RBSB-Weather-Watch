// What the Weather Tile shows (0.1.8-dev, approved design T1-T6, document 40): plain Kotlin, no
// Android, fully unit tested. It reuses the app's own rules (WeatherView, SkyLinesBuilder, Rows,
// Units, WeatherCodes), so the Tile and the app never disagree about the weather, its age or its
// wording.
//
// A Tile is drawn once and then shown as it is, so instead of waking the app to keep it right,
// timeline() prepares the next 6 hours in advance: one frame per period in which nothing on the
// Tile changes. It starts a new frame wherever something would change:
//   - an hour starts (the hour strip moves on; "now" moves through the forecast);
//   - the data crosses 3 h and 12 h old, or the forecast runs out;
//   - local midnight at the place (today's high and low; "Updated Thu 18:20" names the day);
//   - sunrise and sunset (day or night icons);
//   - a warning starts or ends (warnings expire on time without another phone sync).
// Wear OS switches between the frames by itself, at those times.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.tile

import io.github.shanebl030glitch.rbsbweather.data.Freshness
import io.github.shanebl030glitch.rbsbweather.data.Units
import io.github.shanebl030glitch.rbsbweather.data.WeatherView
import io.github.shanebl030glitch.rbsbweather.sync.SnapHour
import io.github.shanebl030glitch.rbsbweather.sync.Snapshot
import io.github.shanebl030glitch.rbsbweather.sync.SyncSettings
import io.github.shanebl030glitch.rbsbweather.sync.WarningLevel
import io.github.shanebl030glitch.rbsbweather.ui.Rows
import io.github.shanebl030glitch.rbsbweather.ui.SkyLinesBuilder
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Which of the approved layouts a frame uses. */
enum class TileState {
    /** Data under 3 h old: the phone's current conditions. */
    CURRENT,
    /** 3 to 12 h old: the forecast for this hour, an amber note, the update time in amber. */
    OLDER,
    /** Over 12 h old: as OLDER. */
    VERY_OLD,
    /** The forecast no longer covers now: no temperature, "Weather out of date". */
    EXPIRED,
    /** Nothing received yet (or the stored file can't be read). */
    NO_DATA,
}

/** One column of the hour strip: "20:00", the icon, "17°". */
data class TileHour(val label: String, val code: Int?, val isDay: Boolean, val temp: String)

/** An active RED or ORANGE warning, shown in place of the hour strip (decision T4). */
data class TileWarning(val level: WarningLevel, val heading: String, val detail: String)

/** Everything one Tile frame shows. Missing values are "--°" or left out, never guessed. */
data class TileFrame(
    val state: TileState,
    val place: String,
    val code: Int? = null,
    val isDay: Boolean = true,
    val temperature: String = "",
    val condition: String = "",
    val highLow: String? = null,
    /** "Forecast for 15:00" or "Last known · Tue 18:00" (amber), only when "now" isn't current. */
    val note: String? = null,
    val hours: List<TileHour> = emptyList(),
    val warning: TileWarning? = null,
    /** "Updated 19:42", or "Updated Thu 18:20" when the update was on an earlier day. */
    val updated: String? = null,
    /** The update line in amber (data 3 h old or more). */
    val updatedOld: Boolean = false,
    /** The message lines of the EXPIRED and NO_DATA layouts (headline first). */
    val lines: List<String> = emptyList(),
)

/** A frame and when it applies: [startMs] null = from now; [endMs] null = until replaced. */
data class TileEntry(val startMs: Long?, val endMs: Long?, val frame: TileFrame)

object TileContent {
    const val APP_NAME = "RBSB-Weather"
    /**
     * How far ahead the timeline is prepared. The Tile also asks for a fresh timeline hourly, so 6
     * hours leaves a wide margin for a delayed refresh while keeping each answer small (0.1.8-dev:
     * the proposal's 12 hours halved after measuring the cost of a request on the emulators).
     */
    const val HORIZON_MS = 6 * 3_600_000L
    /** The safety-net refresh (freshness interval): hourly, covering anything the timeline can't know. */
    const val REFRESH_MS = 3_600_000L

    private val DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

    val NO_DATA_FRAME = TileFrame(TileState.NO_DATA, APP_NAME, lines = listOf("No weather yet", "Open RBSB-Weather", "on your phone"))

    /** The frame for [nowMs]. [hourCount]: columns in the hour strip (4; 3 on narrow screens). */
    fun frame(s: Snapshot?, settings: SyncSettings?, nowMs: Long, hourCount: Int = 4): TileFrame {
        if (s == null) return NO_DATA_FRAME
        val st = settings ?: Units.DEFAULT_SETTINGS
        val zone = WeatherView.zone(s)
        val place = s.place.name.trim().ifEmpty { APP_NAME }
        val f = WeatherView.freshness(s, nowMs)
        val fetched = LocalDateTime.ofInstant(Instant.ofEpochMilli(s.fetchedAt), zone)
        val localNow = WeatherView.localNow(s, nowMs)
        val today = localNow.toLocalDate()
        if (f == Freshness.EXPIRED) {
            return TileFrame(
                TileState.EXPIRED, place, code = s.current.weatherCode, isDay = Rows.isDayAt(s, localNow),
                lines = listOf("Weather out of date", "Last update ${DAY_MONTH.format(fetched)} ${Units.clock(fetched, st.clock)}", "Open the phone app"),
            )
        }
        val sky = SkyLinesBuilder.build(s, st, nowMs)
        val n = WeatherView.now(s, nowMs)
        val sameDay = fetched.toLocalDate() == today
        val updated = "Updated " + (if (sameDay) "" else "${Units.dayName(fetched.dayOfWeek)} ") + Units.clock(fetched, st.clock)
        val state = when (f) {
            Freshness.FRESH, Freshness.AGEING -> TileState.CURRENT
            Freshness.STALE -> TileState.OLDER
            else -> TileState.VERY_OLD
        }
        return TileFrame(
            state = state,
            place = place,
            code = n.weatherCode,
            isDay = Rows.isDayAt(s, localNow),
            temperature = sky.temperature,
            condition = sky.condition,
            highLow = sky.highLow,
            note = sky.asOf,
            hours = nextHours(s, st, nowMs, hourCount),
            warning = warning(s, st, nowMs),
            updated = updated,
            updatedOld = state != TileState.CURRENT,
        )
    }

    /**
     * The next [count] whole hours after the one that is now (decision T5: the current hour is the
     * big number). Hours with the same start (a repeated or skipped local hour on a daylight-saving
     * change day) are shown once.
     */
    fun nextHours(s: Snapshot, st: SyncSettings, nowMs: Long, count: Int): List<TileHour> {
        val seen = HashSet<Long>()
        val out = ArrayList<TileHour>(count)
        for (h in s.hourly) {
            if (out.size >= count) break
            val start = WeatherView.hourStart(s, h) ?: continue
            if (start <= nowMs || !seen.add(start)) continue
            val t = localTime(h) ?: continue
            out += TileHour(Units.hourLabel(t, st.clock), h.weatherCode, Rows.isDayAt(s, t), Units.fmtTemp(h.temperature, st.temperatureUnit))
        }
        return out
    }

    /**
     * The most severe RED or ORANGE warning in force at [nowMs], within the phone's minimum level,
     * or null. A warning that hasn't started yet isn't shown; it appears at its start (timeline).
     */
    fun warning(s: Snapshot, st: SyncSettings, nowMs: Long): TileWarning? {
        val inForce = WeatherView.activeWarnings(s, nowMs, st.minWarningLevel)
            .filter { (it.level == WarningLevel.RED || it.level == WarningLevel.ORANGE) && (it.start == null || it.start!! <= nowMs) }
        val w = inForce.firstOrNull() ?: return null
        val zone = WeatherView.zone(s)
        val today = WeatherView.localNow(s, nowMs).toLocalDate()
        val label = if (w.level == WarningLevel.RED) "RED" else "ORANGE"
        val heading = "$label WARNING" + (if (inForce.size > 1) " +${inForce.size - 1}" else "")
        val until = w.end?.let { e ->
            val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(e), zone)
            " · until " + (if (t.toLocalDate() == today) "" else "${Units.dayName(t.dayOfWeek)} ") + Units.clock(t, st.clock)
        } ?: ""
        return TileWarning(w.level, heading, w.title.trim() + until)
    }

    /**
     * The frames for the next [horizonMs], from [nowMs]: a new frame wherever the Tile would change
     * (see the file comment), consecutive identical frames merged. Never empty.
     */
    fun timeline(s: Snapshot?, settings: SyncSettings?, nowMs: Long, hourCount: Int = 4, horizonMs: Long = HORIZON_MS): List<TileEntry> {
        if (s == null) return listOf(TileEntry(null, null, NO_DATA_FRAME))
        val points = sortedSetOf<Long>()
        val end = nowMs + horizonMs
        fun add(t: Long?) { if (t != null && t > nowMs && t <= end) points += t }
        val zone = WeatherView.zone(s)
        s.hourly.forEach { add(WeatherView.hourStart(s, it)) }
        add(s.fetchedAt + WeatherView.STALE_MS)
        add(s.fetchedAt + WeatherView.VERY_STALE_MS)
        add(WeatherView.forecastEnd(s))
        var day = WeatherView.localNow(s, nowMs).toLocalDate().plusDays(1)
        while (true) {
            val midnight = day.atStartOfDay(zone).toInstant().toEpochMilli()
            if (midnight > end) break
            add(midnight); day = day.plusDays(1)
        }
        s.daily.forEach { d ->
            listOf(d.sunrise, d.sunset).forEach { str ->
                str?.let { try { add(LocalDateTime.parse(it).atZone(zone).toInstant().toEpochMilli()) } catch (e: Exception) { } }
            }
        }
        s.warnings.forEach { add(it.start); add(it.end) }

        val starts = listOf(nowMs) + points
        val out = ArrayList<TileEntry>()
        for ((i, t) in starts.withIndex()) {
            val fr = frame(s, settings, t, hourCount)
            val next = starts.getOrNull(i + 1)
            val last = out.lastOrNull()
            if (last != null && last.frame == fr) out[out.size - 1] = last.copy(endMs = next)
            else out += TileEntry(if (i == 0) null else t, next, fr)
        }
        return out
    }

    private fun localTime(h: SnapHour): LocalDateTime? = try { LocalDateTime.parse(h.time) } catch (e: Exception) { null }
}
