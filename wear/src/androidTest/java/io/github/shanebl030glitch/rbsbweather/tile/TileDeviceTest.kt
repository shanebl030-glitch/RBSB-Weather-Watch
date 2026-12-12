// Puts weather in the app's store for the Tile checks on the emulators (0.1.8-dev,
// scripts/emulator/tile-check.sh): the script runs one "prepare" per scenario, then shows the real
// Tile with the system's own renderer and takes screenshots. The weather is built relative to the
// emulator's clock (TileScenarios, shared with the JVM tests), stored exactly as the phone link
// stores it (WeatherStore.offerSnapshot), and the Tile is asked to refresh as after a phone sync.
// "timeline": the data turns 3 h old 75 s from now and an orange warning ends 40 s from now, so the
// script can watch the Tile change by itself with no new data. Created By Shane BlackbuRn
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
        val snap = when (name) {
            "timeline" -> TileScenarios.snapshot(now, ageMs = 3 * TileScenarios.HOUR - 75_000, codes = listOf(65, 63, 61, 3),
                currentCode = 65, sun = TileScenarios.DAY,
                warnings = listOf(TileScenarios.warning(WarningLevel.ORANGE, "Heavy rain", now - TileScenarios.HOUR, now + 40_000)))
            else -> TileScenarios.screenshotSet(now).toMap().also { require(name in it) { "unknown scenario $name" } }[name]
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
    }
}
