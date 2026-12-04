// What the animated sky shows, worked out from a forecast: the kind of weather, daylight and
// twilight from the Sun's real altitude, the place the Sun and Moon are worked out for (their
// real positions, SkyProjection.kt), the Moon's phase, and the wind the clouds drift with. A port of the desktop app's scene.py (conditions part), so both
// apps draw the same sky for the same forecast. Plain Kotlin (unit tested).
// Created By Shane BlackbuRn
// Copied from RBSB-Weather for Android v0.7.2 (commit cdf422d94e78cfc1020db5ac3407c765dd6b6738),
// app/src/main/java/io/github/shanebl030glitch/rbsbweather/ui/scene/SceneModel.kt. Watch changes:
//  - reads the Stage 1 sync Snapshot instead of the phone's Forecast (conditionsFromSnapshot);
//  - the Moon (Stage 3 decision D10, replacing Stage 2's option C): phase, illumination, bright
//    limb, position and tilt are calculated live here with the copied Moon code, exactly as
//    Desktop and Android do, so the Moon stays right however old the data is; the snapshot's
//    values are the fallback (MoonNow) and rise and set come from the snapshot when they bracket
//    the moment drawn;
//  - forecast playback (playbackSeconds) is left out: the watch has no playback;
//  - Stage 3: local time comes from the place's time zone (localTime), and with old data the sky
//    follows the cached forecast for the current hour (forecastHour);
//  - the 0.7.3 Sun and Moon correction (Conditions, windDrift's facing, daylight from the Sun's
//    altitude) copied from Android 0.7.3; the Moon's phase stays live with the snapshot as the
//    fallback (D10), and its position and tilt are SkyPositions' (live) at the scene clock.
package io.github.shanebl030glitch.rbsbweather.scene

import io.github.shanebl030glitch.rbsbweather.data.MoonNow
import io.github.shanebl030glitch.rbsbweather.data.SkyPositions
import io.github.shanebl030glitch.rbsbweather.data.WeatherView
import io.github.shanebl030glitch.rbsbweather.sync.SnapHour
import io.github.shanebl030glitch.rbsbweather.sync.Snapshot
import java.time.Instant
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sin

const val FPS = 24

// How long the front cloud layer takes to cross the whole scene, by wind speed (km/h), in scene
// widths, so the big card and a small widget show the same wind the same way.
val CLOUD_CROSSING_S = listOf(0.0 to 150.0, 5.0 to 100.0, 10.0 to 70.0, 20.0 to 50.0, 40.0 to 32.0,
    60.0 to 25.0, 80.0 to 21.0, 100.0 to 19.0)
const val MIN_EAST_WEST = 0.3
const val WIND_EASE_S = 3.0
const val CLOUD_FADE_S = 0.8
const val DAY_MOON_FADE = 0.3
const val PLAYBACK_MAX_S = 24 * 3600.0

/** Front-layer cloud speed in scene widths per second for a wind speed in km/h. */
fun cloudSpeed(windKmh: Double?): Double {
    val v = if (windKmh != null && windKmh.isFinite() && windKmh > 0) windKmh else 0.0
    val pts = CLOUD_CROSSING_S
    if (v >= pts.last().first) return 1.0 / pts.last().second
    for (i in 0 until pts.size - 1) {
        val (k0, t0) = pts[i]; val (k1, t1) = pts[i + 1]
        if (v <= k1) {
            val f = (v - k0) / (k1 - k0)
            return (1.0 / t0) + ((1.0 / t1) - (1.0 / t0)) * f
        }
    }
    return 1.0 / pts.last().second
}

/** +1 drift towards the east, -1 towards the west (with a minimum), for the direction the wind blows FROM (degrees). */
fun windDrift(directionFrom: Double?): Double {
    if (directionFrom == null || !directionFrom.isFinite()) return 1.0
    var east = -sin(Math.toRadians(directionFrom))
    if (abs(east) < 1e-9) east = 0.0
    val side = if (east >= 0) 1.0 else -1.0
    return side * (MIN_EAST_WEST + (1.0 - MIN_EAST_WEST) * abs(east))
}

enum class Kind { CLEAR, PARTLY, OVERCAST, FOG, DRIZZLE, RAIN, SNOW, THUNDER }

private val CODE_MAP: Map<Int, Pair<Kind, Double>> = mapOf(
    0 to (Kind.CLEAR to 0.0), 1 to (Kind.PARTLY to 0.25), 2 to (Kind.PARTLY to 0.55), 3 to (Kind.OVERCAST to 1.0),
    45 to (Kind.FOG to 0.7), 48 to (Kind.FOG to 0.9),
    51 to (Kind.DRIZZLE to 0.3), 53 to (Kind.DRIZZLE to 0.55), 55 to (Kind.DRIZZLE to 0.85), 56 to (Kind.DRIZZLE to 0.4), 57 to (Kind.DRIZZLE to 0.7),
    61 to (Kind.RAIN to 0.35), 63 to (Kind.RAIN to 0.6), 65 to (Kind.RAIN to 1.0), 66 to (Kind.RAIN to 0.4), 67 to (Kind.RAIN to 0.8),
    80 to (Kind.RAIN to 0.4), 81 to (Kind.RAIN to 0.7), 82 to (Kind.RAIN to 1.0),
    71 to (Kind.SNOW to 0.3), 73 to (Kind.SNOW to 0.6), 75 to (Kind.SNOW to 1.0), 77 to (Kind.SNOW to 0.3), 85 to (Kind.SNOW to 0.5), 86 to (Kind.SNOW to 0.9),
    95 to (Kind.THUNDER to 0.7), 96 to (Kind.THUNDER to 0.85), 99 to (Kind.THUNDER to 1.0),
)

/** WMO weather code → (kind, intensity 0..1). Unknown codes look partly cloudy. */
fun classify(code: Int?): Pair<Kind, Double> = code?.let { CODE_MAP[it] } ?: (Kind.PARTLY to 0.4)

/**
 * What the sky shows. latitude/longitude: the place the Sun and Moon are worked out for, at the
 * scene's clock (SceneEngine.sky()); null for a placeholder sky (no forecast yet, tests), which
 * puts them at sunAzimuth/sunAltitude and moonAzimuth/moonAltitude instead. windEast: drift on
 * screen, +1 to the right (towards the east when looking north, the west when looking south).
 */
data class Conditions(
    val kind: Kind = Kind.PARTLY,
    val intensity: Double = 0.4,
    val daylight: Double = 1.0,
    val twilight: Double = 0.0,
    val windKmh: Double = 10.0,
    val windEast: Double = 1.0,
    val fromForecast: Boolean = false,
    val cloudCover: Double? = null,
    val moonAge: Double = 0.5,
    val southern: Boolean = false,
    val moonPhaseAngle: Double? = null,
    val moonLimb: Double = 270.0,
    val moonRotation: Double? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val sunAzimuth: Double = 180.0,
    val sunAltitude: Double = 60.0,
    val moonAzimuth: Double = 261.0,
    val moonAltitude: Double = 45.0,
) {
    val cloudAmount: Double get() {
        var base = when (kind) {
            Kind.CLEAR -> 0.0; Kind.PARTLY -> 0.25 + 0.4 * intensity; Kind.OVERCAST -> 1.0; Kind.FOG -> 0.55
            Kind.DRIZZLE -> 0.85; Kind.RAIN -> 0.9; Kind.SNOW -> 0.85; Kind.THUNDER -> 1.0
        }
        if (kind == Kind.CLEAR && cloudCover != null && cloudCover > 0) base = minOf(0.25, cloudCover / 300.0)
        return base
    }

    /** How grey and heavy the clouds are. */
    val darkness: Double get() = when (kind) {
        Kind.CLEAR -> 0.0; Kind.PARTLY -> 0.05; Kind.OVERCAST -> 0.3; Kind.FOG -> 0.1; Kind.DRIZZLE -> 0.35
        Kind.RAIN -> 0.35 + 0.25 * intensity; Kind.SNOW -> 0.2; Kind.THUNDER -> 0.65 + 0.2 * intensity
    }
}

/** The place's local time now: its observation time moved on by the time since it was fetched (at most 6 hours). */
fun localTime(s: Snapshot, nowMs: Long = System.currentTimeMillis()): LocalDateTime? =
    // Stage 3: the place's real local time (its own time zone), so the sky's day, night and Sun stay
    // right however old the data is. (The phone moved current.time on by at most 6 hours, which was
    // enough for its forecast playback but not for a watch whose data may be a day old.)
    try { WeatherView.localNow(s, nowMs) } catch (e: Exception) { null }

/** The forecast hour that contains a local time. */
fun hourlyAt(s: Snapshot, local: LocalDateTime?): SnapHour? {
    local ?: return null
    val key = local.toString().take(13)
    return s.hourly.firstOrNull { it.time.take(13) == key }
}

/**
 * The Moon's phase angle (0 = full, 180 = new), as MoonRender uses it, from the snapshot's lit
 * fraction: illumination = (1 + cos(phase angle)) / 2.
 */
fun phaseAngleFromIllumination(illumination: Double): Double =
    Math.toDegrees(acos((2 * illumination.coerceIn(0.0, 1.0) - 1).coerceIn(-1.0, 1.0)))

/**
 * Scene conditions from a snapshot, moving the place's clock on by the time since it was fetched.
 * offsetS > 0: the sky that many seconds from now (that hour's weather, daylight and the Moon's
 * phase for that instant); the wind stays as now. The Sun and Moon themselves are placed by the
 * scene for its clock (SceneEngine.sky()).
 */
fun conditionsFromSnapshot(s: Snapshot, nowMs: Long = System.currentTimeMillis(), offsetS: Double = 0.0,
                           withMoon: Boolean = true, forecastHour: Boolean = false): Conditions {
    val c = s.current
    val atMs = nowMs + (offsetS * 1000).toLong()
    val localNow = localTime(s, nowMs)?.plusSeconds(offsetS.toLong())
    var code = c.weatherCode
    var cover = c.cloudCover
    // forecastHour (Stage 3, data 3 h old or more): the sky follows the cached forecast for this hour.
    if (offsetS > 0 || forecastHour) {
        val hp = hourlyAt(s, localNow)
        if (hp?.weatherCode != null) { code = hp.weatherCode; cover = null }
    }
    val (kind, intensity) = classify(code)
    val lat = s.place.latitude; val lon = s.place.longitude
    val east = (if (c.wind.direction != null) windDrift(c.wind.direction) else 1.0) * SkyProjection.eastIsRight(lat)
    val at = Instant.ofEpochMilli(atMs)
    val sky = try { SkyPositions.at(at, lat, lon) } catch (e: Exception) { null }
    val daylight = sky?.let { SkyProjection.daylight(it.sun.altitude) } ?: if (c.isDay) 1.0 else 0.0
    val twilight = sky?.let { SkyProjection.twilight(it.sun.altitude) } ?: 0.0
    var cond = Conditions(kind = kind, intensity = intensity, daylight = daylight, twilight = twilight,
        windKmh = c.wind.speed ?: 0.0, windEast = east, fromForecast = true, cloudCover = cover,
        southern = lat < 0, latitude = if (sky != null) lat else null, longitude = if (sky != null) lon else null)
    if (sky != null) cond = cond.copy(sunAzimuth = sky.sun.azimuth, sunAltitude = sky.sun.altitude,
        moonAzimuth = sky.moon.azimuth, moonAltitude = sky.moon.altitude, moonRotation = sky.parallactic)
    // Phase and illumination: live for this moment (decision D10), the snapshot's if that fails.
    val ph = MoonNow.phase(at, s.moon)
    if (ph != null) cond = cond.copy(moonAge = (ph.elongation / 360.0).coerceIn(0.0, 1.0),
        moonPhaseAngle = if (withMoon) ph.phaseAngle else null, moonLimb = sky?.brightLimb ?: ph.brightLimb)
    return cond
}
