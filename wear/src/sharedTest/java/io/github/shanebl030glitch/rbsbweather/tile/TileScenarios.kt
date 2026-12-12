// Weather for the Tile tests (0.1.8-dev), built relative to a chosen "now" so every state can be
// produced on demand: by the JVM tests (exact times, daylight-saving days) and by the on-device
// tests on the emulators (the real Tile renderer, with times relative to the emulator's clock).
// Shared by src/test and src/androidTest. Values are illustrative. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.tile

import io.github.shanebl030glitch.rbsbweather.sync.MoonState
import io.github.shanebl030glitch.rbsbweather.sync.SnapCurrent
import io.github.shanebl030glitch.rbsbweather.sync.SnapDay
import io.github.shanebl030glitch.rbsbweather.sync.SnapHour
import io.github.shanebl030glitch.rbsbweather.sync.SnapPlace
import io.github.shanebl030glitch.rbsbweather.sync.SnapWarning
import io.github.shanebl030glitch.rbsbweather.sync.Snapshot
import io.github.shanebl030glitch.rbsbweather.sync.SunTimes
import io.github.shanebl030glitch.rbsbweather.sync.WarningLevel
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object TileScenarios {
    private val LOCAL = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")
    const val HOUR = 3_600_000L
    const val MIN = 60_000L

    /**
     * A snapshot fetched [ageMs] before [nowMs] at [place] in [zone]: 48 forecast hours from the
     * fetch hour, days from the fetch day, sunrise 06:00 and sunset 20:30 local.
     * [codes] cycle through the forecast hours (the first one is the current condition unless [currentCode]).
     */
    fun snapshot(
        nowMs: Long,
        ageMs: Long = 10 * MIN,
        zone: String = "Pacific/Auckland",
        place: String = "Auckland",
        currentCode: Int? = null,
        currentTemp: Double? = 18.0,
        isDay: Boolean = true,
        codes: List<Int> = listOf(2, 3, 61, 61),
        temps: (Int) -> Double = { i -> 18.0 - (i % 24) * 0.5 },
        high: Double? = 21.0,
        low: Double? = 13.0,
        hours: Int = 48,
        days: Int = 3,
        warnings: List<SnapWarning> = emptyList(),
        sequence: Long = 1,
        /** Sunrise and sunset, local "HH:mm". Screenshots force day ("00:00", "23:59") or night ("23:58", "23:59"). */
        sun: Pair<String, String> = "06:00" to "20:30",
    ): Snapshot {
        val z = ZoneId.of(zone)
        val fetchedAt = nowMs - ageMs
        val fetched = LocalDateTime.ofInstant(Instant.ofEpochMilli(fetchedAt), z)
        // Hours as real instants shown in local time, as a provider sends them: on the day daylight
        // saving starts the missing local hour is absent; on the day it ends the repeated local hour
        // is sent once (the sync format refuses repeated times).
        val firstHour = Instant.ofEpochMilli(fetchedAt).truncatedTo(ChronoUnit.HOURS)
        val hourly = (0 until hours).map { i ->
            val t = LocalDateTime.ofInstant(firstHour.plusSeconds(3600L * i), z)
            SnapHour(time = LOCAL.format(t), temperature = temps(i), precipitationProbability = 20.0, weatherCode = codes[i % codes.size])
        }.distinctBy { it.time }
        val daily = (0 until days).map { d ->
            val date = fetched.toLocalDate().plusDays(d.toLong())
            SnapDay(date = date.toString(), weatherCode = codes.first(), tempMax = high, tempMin = low,
                sunrise = date.toString() + "T" + sun.first, sunset = date.toString() + "T" + sun.second)
        }
        val offset = z.rules.getOffset(Instant.ofEpochMilli(fetchedAt)).totalSeconds
        return Snapshot(
            provider = "open-meteo",
            fetchedAt = fetchedAt,
            sentAt = fetchedAt + 1_000,
            sequence = sequence,
            sourceId = "tile-test-scenario",
            place = SnapPlace(place, -36.848, 174.763, zone, offset, "New Zealand", ""),
            current = SnapCurrent(time = LOCAL.format(fetched.truncatedTo(ChronoUnit.MINUTES)), isDay = isDay,
                temperature = currentTemp, weatherCode = currentCode ?: codes.first()),
            hourly = hourly,
            daily = daily,
            warnings = warnings,
            sun = SunTimes(),
            moon = MoonState(at = fetchedAt, phase = 90.0, phaseName = "First quarter", illumination = 0.5, brightLimb = 270.0, tilt = 0.0),
        )
    }

    fun warning(level: WarningLevel, title: String, start: Long?, end: Long?, id: String = "w-${level.wire}-$title") =
        SnapWarning(id = id.take(60), level = level, title = title, official = true, area = "Auckland", start = start, end = end,
            source = "MetService", hazard = "rain")

    /** The emulator screenshot set: name to snapshot (null = no weather). Mirrors the approved mock-ups. */
    val DAY = "00:00" to "23:59"
    val NIGHT = "23:58" to "23:59"

    fun screenshotSet(nowMs: Long): List<Pair<String, Snapshot?>> = listOf(
        "fresh_day" to snapshot(nowMs, currentCode = 2, isDay = true, codes = listOf(2, 3, 61, 61), sun = DAY),
        "rain_night" to snapshot(nowMs, place = "Wellington", currentCode = 63, currentTemp = 12.0, isDay = false,
            codes = listOf(63, 61, 51, 3), temps = { i -> 12.0 - (i % 24) * 0.5 }, high = 14.0, low = 9.0, sun = NIGHT),
        "clear_night" to snapshot(nowMs, place = "Queenstown", currentCode = 0, currentTemp = 7.0, isDay = false,
            codes = listOf(0, 0, 1, 1), temps = { i -> 7.0 - (i % 24) * 0.5 }, high = 19.0, low = 4.0, sun = NIGHT),
        "stale" to snapshot(nowMs, ageMs = 4 * HOUR, codes = listOf(3, 61, 61, 3), sun = DAY),
        "very_stale" to snapshot(nowMs, ageMs = 26 * HOUR, codes = listOf(45, 3, 2, 1), sun = DAY),
        "long_names" to snapshot(nowMs, place = "Palmerston North", currentCode = 99, currentTemp = 23.0, codes = listOf(95, 80, 2, 1), sun = DAY),
        "warning" to snapshot(nowMs, currentCode = 65, currentTemp = 16.0, codes = listOf(65, 63, 61, 3), sun = DAY,
            warnings = listOf(warning(WarningLevel.ORANGE, "Heavy rain", nowMs - HOUR, nowMs + 3 * HOUR))),
        "expired" to snapshot(nowMs, ageMs = 60 * HOUR, hours = 48, days = 2, sun = DAY),
        "no_data" to null,
    )
}
