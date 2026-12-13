// Puts weather in the app's store for the Tile checks on the emulators (0.1.8-dev,
// scripts/emulator/tile-check.sh): the script runs one "prepare" per scenario, then shows the real
// Tile with the system's own renderer and takes screenshots. The weather is built relative to the
// emulator's clock (TileScenarios, shared with the JVM tests), stored exactly as the phone link
// stores it (WeatherStore.offerSnapshot), and the Tile is asked to refresh as after a phone sync.
// "timeline": an orange warning ends 100 s from now and the data turns 3 h old 160 s from now, so the
// script can watch the Tile change by itself with no new data. "requestAgain": a warm Tile request. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.tile

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.shanebl030glitch.rbsbweather.data.Outcome
import io.github.shanebl030glitch.rbsbweather.sync.SettingsCodec
import io.github.shanebl030glitch.rbsbweather.sync.SnapshotCodec
import io.github.shanebl030glitch.rbsbweather.sync.SyncSettings
import io.github.shanebl030glitch.rbsbweather.sync.WarningLevel
import io.github.shanebl030glitch.rbsbweather.ui.WeatherRepository
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TileDeviceTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun prepare() {
        val name = InstrumentationRegistry.getArguments().getString("scenario") ?: "fresh_day"
        val now = System.currentTimeMillis()
        val args = InstrumentationRegistry.getArguments()
        val warnEndS = args.getString("warnEndS")?.toLong() ?: 100L
        val gapS = args.getString("gapS")?.toLong() ?: 1200L
        val snap = when (name) {
            // G2 test A (A49): an orange warning ending warnEndS from now, and the data turning 3 h old gapS
            // after that: the ONLY two scheduled Tile changes in the watched window (checked below), so a
            // change the renderer shows late can only catch up at the next one, gapS later.
            // Clearly labelled as test data, because the physical test (rbsb-watch-tiletest, A50) shows it on a
            // real watch: the place reads "TEST DATA" and the warning "TEST - not a real warning".
            "linger" -> TileScenarios.snapshot(now, ageMs = io.github.shanebl030glitch.rbsbweather.data.WeatherView.STALE_MS - (warnEndS + gapS) * 1000,
                place = "TEST DATA", codes = listOf(65, 63, 61, 3), currentCode = 65, sun = TileScenarios.DAY,
                warnings = listOf(TileScenarios.warning(WarningLevel.ORANGE, "TEST - not a real warning", now - TileScenarios.HOUR, now + warnEndS * 1000)))
            "timeline" -> TileScenarios.snapshot(now, ageMs = 3 * TileScenarios.HOUR - TIMELINE_OLD_MS, codes = listOf(65, 63, 61, 3),
                currentCode = 65, sun = TileScenarios.DAY,
                warnings = listOf(TileScenarios.warning(WarningLevel.ORANGE, "Heavy rain", now - TileScenarios.HOUR, now + TIMELINE_WARNING_MS)))
            else -> TileScenarios.screenshotSet(now).toMap().also { require(name in it) { "unknown scenario $name" } }[name]
        }
        if (name == "linger") {
            // The window must hold exactly the two expected changes; otherwise the run would measure
            // something else (an hour boundary, say), so the test refuses and the script tries later.
            val warnEnd = now + warnEndS * 1000
            val old = snap!!.fetchedAt + io.github.shanebl030glitch.rbsbweather.data.WeatherView.STALE_MS
            val windowEnd = old + 300_000L
            val starts = TileContent.timeline(snap, SyncSettings(sentAt = now), now, 4, windowEnd - now + 1)
                .mapNotNull { it.startMs }.filter { it <= windowEnd }
            android.util.Log.i("RBSBTileSync", "LINGER entries(+s)=${starts.map { (it - now) / 1000 }} expected=[${warnEndS}, ${warnEndS + gapS}]")
            if (starts != listOf(warnEnd, old)) {
                android.util.Log.i("RBSBTileSync", "WINDOW NOT CLEAR")
                throw AssertionError("window not clear: changes at +${starts.map { (it - now) / 1000 }} s")
            }
        }
        val store = WeatherRepository.store(ctx)
        store.clear()
        val outcome = snap?.let { store.offerSnapshot(SnapshotCodec.encode(it), now) }
        if (snap != null) {
            assertEquals(Outcome.Saved, outcome)
            assertEquals(Outcome.Saved, store.offerSettings(SettingsCodec.encode(SyncSettings(sentAt = now)), now))
        }
        TileUpdates.request(ctx)
        File(ctx.filesDir, "tile-check").apply { mkdirs() }.resolve("prepared.txt")
            .writeText("scenario=$name stored=${outcome ?: "none (no weather)"} at=$now\n")
        // 1.0.0-rc1: tile-check.sh waits for this line, then the process stays alive for stayS seconds,
        // as after a real phone delivery (the harness otherwise ends it at once; G2 report, pattern E).
        android.util.Log.i("RBSBTileSync", "PREPARED $name at=$now")
        val stay = InstrumentationRegistry.getArguments().getString("stayS")?.toLong() ?: 0L
        if (stay > 0) Thread.sleep(stay * 1000)
    }

    /** A refresh request while the app's process is already running (a warm Tile request), then waits for it. */
    @Test fun requestAgain() {
        Thread.sleep(6_000)
        TileUpdates.request(ctx)
        Thread.sleep(25_000)
    }

    /**
     * Wear OS 4/5 investigation (1.0.0-rc1, G1): phone-like syncs MINUTES apart in one running process,
     * as when the phone link delivers new weather while the app is cached. Each sync stores a newer
     * snapshot (alternating 11 and 24 degrees, so each refresh visibly changes the Tile) and asks the
     * Tile to refresh, exactly as the phone link's onChanged does. Arguments: syncs (6), intervalS (150),
     * tailS (60: how long the process stays alive after the last sync).
     */
    @Test fun syncSeries() {
        val args = InstrumentationRegistry.getArguments()
        val n = args.getString("syncs")?.toInt() ?: 6
        val intervalMs = (args.getString("intervalS")?.toLong() ?: 150L) * 1000
        val tailMs = (args.getString("tailS")?.toLong() ?: 60L) * 1000
        val store = WeatherRepository.store(ctx)
        for (i in 1..n) {
            val now = System.currentTimeMillis()
            val warm = i % 2 == 0
            val snap = TileScenarios.snapshot(now, ageMs = TileScenarios.MIN, currentTemp = if (warm) 24.0 else 11.0,
                currentCode = if (warm) 0 else 61, codes = if (warm) listOf(0, 1, 2, 3) else listOf(61, 63, 61, 3),
                sun = TileScenarios.DAY, sequence = 100L + i)
            assertEquals(Outcome.Saved, store.offerSnapshot(SnapshotCodec.encode(snap), now))
            TileUpdates.request(ctx)
            android.util.Log.i("RBSBTileSync", "SYNC $i of $n temp=${if (warm) 24 else 11} at=$now")
            Thread.sleep(if (i < n) intervalMs else tailMs)         // after the last: time for its refresh
        }
    }

    companion object {
        /** "timeline": the orange warning ends this long after it is stored, and the data turns 3 h old after [TIMELINE_OLD_MS]. */
        const val TIMELINE_WARNING_MS = 100_000L
        const val TIMELINE_OLD_MS = 160_000L
    }
}
