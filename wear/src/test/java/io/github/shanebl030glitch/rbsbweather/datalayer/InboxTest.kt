// The phone link's receive path (Stage 3): every Stage 1 sample through Inbox.receive as the
// listener and the start-up read deliver them; ordering (newer, duplicate, older, a reinstalled
// phone, future-dated); paths that aren't the app's ignored; settings applied; and the log never
// carries the weather or the place. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.datalayer

import io.github.shanebl030glitch.rbsbweather.data.Outcome
import io.github.shanebl030glitch.rbsbweather.data.WeatherStore
import io.github.shanebl030glitch.rbsbweather.sync.Arrival
import io.github.shanebl030glitch.rbsbweather.sync.PayloadGzip
import io.github.shanebl030glitch.rbsbweather.sync.SnapshotCodec
import io.github.shanebl030glitch.rbsbweather.sync.SyncFormat
import io.github.shanebl030glitch.rbsbweather.sync.Decoded
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class InboxTest {
    private val samples = File(System.getProperty("rbsb.samples") ?: "../sync/samples")
    private val expected = JSONObject(File(samples, "expected.json").readText())
    private val now = expected.getLong("now")
    private fun gz(rel: String) = PayloadGzip.compress(File(samples, rel).readText())
    private fun newInbox(log: MutableList<String> = mutableListOf(), changed: IntArray = IntArray(1)): Pair<Inbox, WeatherStore> {
        val store = WeatherStore(Files.createTempDirectory("rbsb-inbox").toFile().apply { deleteOnExit() })
        return Inbox(store, onChanged = { changed[0]++ }, log = { log += it }) to store
    }

    @Test fun everySampleThroughTheReceivePath() {
        val snap = expected.getJSONObject("snapshot")
        val valid = snap.getJSONArray("valid"); val invalid = snap.getJSONObject("invalid")
        for (i in 0 until valid.length()) {
            val (inbox, store) = newInbox()
            assertEquals(valid.getString(i), Outcome.Saved, inbox.receive(SyncFormat.PATH_SNAPSHOT, gz(valid.getString(i)), now))
            assertTrue(store.snapshot() != null)
        }
        for (k in invalid.keys()) {
            val (inbox, store) = newInbox()
            val o = inbox.receive(SyncFormat.PATH_SNAPSHOT, gz(k), now)
            assertTrue("$k: $o", o is Outcome.Rejected && o.reason == invalid.getString(k))
            assertNull(store.snapshot())
        }
        val set = expected.getJSONObject("settings")
        val sv = set.getJSONArray("valid"); val si = set.getJSONObject("invalid")
        for (i in 0 until sv.length()) {
            val (inbox, store) = newInbox()
            assertEquals(Outcome.Saved, inbox.receive(SyncFormat.PATH_SETTINGS, gz(sv.getString(i)), now))
            assertTrue(store.settings() != null)                                   // settings applied
        }
        for (k in si.keys()) {
            val (inbox, _) = newInbox()
            val o = inbox.receive(SyncFormat.PATH_SETTINGS, gz(k), now)
            assertTrue("$k: $o", o is Outcome.Rejected && o.reason == si.getString(k))
        }
    }

    @Test fun orderingNewerDuplicateOlderReinstalledAndFutureDated() {
        val changed = IntArray(1)
        val (inbox, store) = newInbox(changed = changed)
        val text = File(samples, "snapshot/valid/clear-day.json").readText()
        val base = (SnapshotCodec.parse(text, null) as Decoded.Ok).value
        fun bytes(s: io.github.shanebl030glitch.rbsbweather.sync.Snapshot) = SnapshotCodec.encode(s)
        assertEquals(Outcome.Saved, inbox.receive(SyncFormat.PATH_SNAPSHOT, bytes(base), now))
        assertEquals(Outcome.Kept(Arrival.DUPLICATE), inbox.receive(SyncFormat.PATH_SNAPSHOT, bytes(base), now))
        assertEquals(Outcome.Kept(Arrival.OLDER), inbox.receive(SyncFormat.PATH_SNAPSHOT, bytes(base.copy(fetchedAt = base.fetchedAt - 60_000, sentAt = base.sentAt - 60_000)), now))
        val newer = base.copy(fetchedAt = base.fetchedAt + 60_000, sentAt = base.sentAt + 60_000)
        assertEquals(Outcome.Saved, inbox.receive(SyncFormat.PATH_SNAPSHOT, bytes(newer), now))
        // a reinstalled phone re-sending the same weather: new sourceId, sequence back to 1
        val reinstalled = newer.copy(sourceId = "reinstalled-phone-01", sequence = 1)
        assertEquals(Outcome.Saved, inbox.receive(SyncFormat.PATH_SNAPSHOT, bytes(reinstalled), now))
        // dated well ahead of the watch's clock: rejected, the cached copy kept
        val o = inbox.receive(SyncFormat.PATH_SNAPSHOT, bytes(reinstalled.copy(fetchedAt = now + 3_600_000, sentAt = now + 3_600_000)), now)
        assertTrue("$o", o is Outcome.Rejected && o.reason == "FUTURE_DATED")
        assertEquals("reinstalled-phone-01", store.snapshot()!!.sourceId)
        assertEquals(3, changed[0])                                                // redrawn only for saves
    }

    @Test fun otherPathsAreIgnoredAndEmptyItemsRejected() {
        val log = mutableListOf<String>()
        val (inbox, store) = newInbox(log)
        assertNull(inbox.receive("/someone/else", gz("snapshot/valid/clear-day.json"), now))
        assertNull(inbox.receive(null, ByteArray(3), now))
        assertNull(inbox.receive("/rbsb/v2/snapshot", gz("snapshot/valid/clear-day.json"), now))
        assertNull(store.snapshot())
        assertTrue(inbox.receive(SyncFormat.PATH_SNAPSHOT, null, now) is Outcome.Rejected)
    }

    @Test fun theLogNeverCarriesTheWeatherOrThePlace() {
        val log = mutableListOf<String>()
        val (inbox, _) = newInbox(log)
        inbox.receive(SyncFormat.PATH_SNAPSHOT, gz("snapshot/valid/clear-day.json"), now)
        inbox.receive(SyncFormat.PATH_SNAPSHOT, gz("snapshot/invalid/bad-timezone.json"), now)
        val text = log.joinToString("\n")
        for (secret in listOf("Auckland", "-36.8", "174.7", "Open-Meteo")) assertTrue("log mentions $secret: $text", secret !in text)
        assertTrue(text, text.contains("saved") && text.contains("rejected: BAD_FORMAT"))   // sync/samples/expected.json
    }
}
