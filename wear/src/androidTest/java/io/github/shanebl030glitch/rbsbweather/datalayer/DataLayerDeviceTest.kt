// The phone link on the emulator's real Google Play services (Stage 3). A snapshot built from a
// Stage 1 sample (fresh times, its own source id) is written to the watch's own Data Layer:
//  1. the first task the proposal set: does the listener receive an item written on the same
//     device? Measured and reported (LISTENER DELIVERY), not assumed;
//  2. the start-up read (PhoneLink.readStoredItems) brings the stored item through the Inbox into
//     the cache, either way: the agreed fallback path, and how a newly installed watch app catches up;
//  3. through the real Data Layer: a newer snapshot replaces it, a future-dated one is refused,
//     settings are applied, an item on another path is ignored;
//  4. the start-up check reports the phone (none is paired on the emulator: NOT_CONNECTED).
// Results go to files/datalayer/results.txt for the CI log. Everything it writes is deleted after.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.datalayer

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import io.github.shanebl030glitch.rbsbweather.sky.SampleData
import io.github.shanebl030glitch.rbsbweather.sync.SettingsCodec
import io.github.shanebl030glitch.rbsbweather.sync.SnapshotCodec
import io.github.shanebl030glitch.rbsbweather.sync.SyncFormat
import io.github.shanebl030glitch.rbsbweather.sync.SyncSettings
import io.github.shanebl030glitch.rbsbweather.sync.TemperatureUnit
import io.github.shanebl030glitch.rbsbweather.ui.PhoneStatus
import io.github.shanebl030glitch.rbsbweather.ui.WeatherRepository
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DataLayerDeviceTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val results = mutableListOf<String>()
    private fun note(s: String) { results += s; android.util.Log.i("RBSBSync", "DEVICE TEST $s") }

    private suspend fun put(path: String, bytes: ByteArray) {
        Wearable.getDataClient(ctx).putDataItem(PutDataRequest.create(path).setData(bytes).setUrgent()).await()
    }

    private fun waitFor(ms: Long, cond: () -> Boolean): Long? {
        val t0 = System.currentTimeMillis()
        while (System.currentTimeMillis() - t0 < ms) { if (cond()) return System.currentTimeMillis() - t0; Thread.sleep(100) }
        return null
    }

    @Test fun phoneLinkOnTheRealDataLayer() = runBlocking {
        val store = WeatherRepository.store(ctx)
        store.clear()
        val now = System.currentTimeMillis()
        val sample = SampleData.load(ctx.assets).first { it.name == "clear-day" }.snapshot
        val mine = sample.copy(fetchedAt = now - 60_000, sentAt = now - 30_000, sourceId = "device-test-" + (now % 100000), sequence = 1)
        try {
            // 1. live delivery to the listener
            put(SyncFormat.PATH_SNAPSHOT, SnapshotCodec.encode(mine))
            val live = waitFor(20_000) { store.snapshot()?.sourceId == mine.sourceId }
            note(if (live != null) "LISTENER DELIVERY: yes, ${live} ms after writing" else "LISTENER DELIVERY: no (an item written on the same device did not reach the listener within 20 s)")

            // 2. the start-up read, the same Inbox (fallback, and a newly installed app catching up)
            store.clear()
            val n = PhoneLink.readStoredItems(ctx)
            assertTrue("stored RBSB items read: $n", n >= 1)
            assertEquals("start-up read saved it", mine.sourceId, store.snapshot()?.sourceId)
            note("START-UP READ: $n stored item(s), snapshot saved")

            // 3. ordering and checks through the real Data Layer (read back through the Inbox)
            val newer = mine.copy(fetchedAt = now - 10_000, sentAt = now - 5_000)
            put(SyncFormat.PATH_SNAPSHOT, SnapshotCodec.encode(newer))
            PhoneLink.readStoredItems(ctx)
            assertEquals(newer.fetchedAt, store.snapshot()!!.fetchedAt)
            val future = newer.copy(fetchedAt = now + 3_600_000, sentAt = now + 3_600_000)
            put(SyncFormat.PATH_SNAPSHOT, SnapshotCodec.encode(future))
            PhoneLink.readStoredItems(ctx)
            assertEquals("future-dated refused, cached copy kept", newer.fetchedAt, store.snapshot()!!.fetchedAt)
            put(SyncFormat.PATH_SETTINGS, SettingsCodec.encode(SyncSettings(sentAt = now, temperatureUnit = TemperatureUnit.F)))
            PhoneLink.readStoredItems(ctx)
            assertEquals(TemperatureUnit.F, store.settings()?.temperatureUnit)
            put("/someone-else/v1/snapshot", SnapshotCodec.encode(newer.copy(fetchedAt = now - 1_000, sentAt = now)))   // (a valid snapshot on the wrong path)
            PhoneLink.readStoredItems(ctx)
            assertEquals("other paths ignored", newer.fetchedAt, store.snapshot()!!.fetchedAt)
            note("ORDERING: newer saved, future-dated refused, settings applied, other paths ignored")

            // 4. the start-up check on an emulator with no phone
            val r = PhoneLink.onAppStarted(ctx, now)
            note("START-UP CHECK: phone ${r.phone}, refresh ${r.refresh}")
            assertTrue(r.phone == PhoneStatus.NOT_CONNECTED || r.phone == PhoneStatus.UNKNOWN)
            assertNotNull(r.refresh)
        } finally {
            for (p in listOf(SyncFormat.PATH_SNAPSHOT, SyncFormat.PATH_SETTINGS, "/someone-else/v1/snapshot"))
                try { Wearable.getDataClient(ctx).deleteDataItems(android.net.Uri.parse("wear://$p")).await() } catch (e: Exception) { }
            store.clear()
            File(ctx.filesDir, "datalayer").apply { mkdirs() }.resolve("results.txt").writeText(results.joinToString("\n") + "\n")
        }
    }
}
