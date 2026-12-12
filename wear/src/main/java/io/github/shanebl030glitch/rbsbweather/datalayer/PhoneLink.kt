// The watch side of the phone link (Stage 3), through Google Play services' Wearable Data Layer:
//  - when the app starts: reads the items already stored on the watch through the Inbox (covers a
//    watch app installed after the phone last published), finds out whether the phone and its
//    RBSB-Weather 0.8.0+ are reachable, and asks the phone for fresh weather when the data is
//    missing or over 45 minutes old, at most once every 10 minutes (RefreshLimiter);
//  - the phone's status is shown on the no-data screens and in About.
// Every call has a time limit, so a slow or missing Play services can never hold the app up.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.datalayer

import android.content.Context
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import io.github.shanebl030glitch.rbsbweather.sync.RefreshCodec
import io.github.shanebl030glitch.rbsbweather.sync.RefreshRequest
import io.github.shanebl030glitch.rbsbweather.sync.SyncFormat
import io.github.shanebl030glitch.rbsbweather.tile.TileUpdates
import io.github.shanebl030glitch.rbsbweather.ui.PhoneStatus
import io.github.shanebl030glitch.rbsbweather.ui.WeatherRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

object PhoneLink {
    const val TAG = "RBSBSync"
    private const val CALL_LIMIT_MS = 10_000L

    // New weather or settings: open screens redraw, and the Weather Tile is asked to refresh (0.1.8-dev).
    fun inbox(ctx: Context): Inbox = Inbox(WeatherRepository.store(ctx), onChanged = { WeatherRepository.changed(); TileUpdates.request(ctx) },
        log = { android.util.Log.i(TAG, it) })

    fun limiter(ctx: Context) = RefreshLimiter(File(ctx.applicationContext.filesDir, "weather/last-refresh-request"))

    /** What the start-up check found (for the log and the tests). */
    data class StartResult(val storedItems: Int, val phone: PhoneStatus, val refresh: String)

    /** Everything the app does with the phone when it starts or is brought back to the front. */
    suspend fun onAppStarted(ctx: Context, nowMs: Long = System.currentTimeMillis()): StartResult = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        val n = readStoredItems(app)
        val phone = phoneStatus(app)
        WeatherRepository.setPhone(phone)
        val refresh = requestRefreshIfDue(app, phone, nowMs)
        val r = StartResult(n, phone, refresh)
        android.util.Log.i(TAG, "start: $n stored item(s), phone $phone, refresh $refresh")
        r
    }

    /** Runs the items already in the watch's Data Layer through the Inbox. Returns how many were RBSB items. */
    suspend fun readStoredItems(ctx: Context): Int {
        val buf = withTimeoutOrNull(CALL_LIMIT_MS) {
            try { Wearable.getDataClient(ctx).dataItems.await() } catch (e: Exception) { android.util.Log.i(TAG, "stored items unavailable: ${e.javaClass.simpleName}"); null }
        } ?: return 0
        val inbox = inbox(ctx)
        var n = 0
        try {
            for (item in buf) {
                val path = item.uri.path
                if (SyncFormat.isRbsbPath(path)) { n++; inbox.receive(path, item.data) }
            }
        } finally { buf.release() }
        return n
    }

    /** CONNECTED (the phone app answers to rbsb_phone_v1), NO_APP (a phone, but not the app), NOT_CONNECTED, or UNKNOWN. */
    suspend fun phoneStatus(ctx: Context): PhoneStatus {
        val nodes = withTimeoutOrNull(CALL_LIMIT_MS) {
            try { Wearable.getNodeClient(ctx).connectedNodes.await() } catch (e: Exception) { null }
        } ?: return PhoneStatus.UNKNOWN
        if (nodes.isEmpty()) return PhoneStatus.NOT_CONNECTED
        val capable = phoneNode(ctx)
        return if (capable != null) PhoneStatus.CONNECTED else PhoneStatus.NO_APP
    }

    private suspend fun phoneNode(ctx: Context): String? = withTimeoutOrNull(CALL_LIMIT_MS) {
        try {
            Wearable.getCapabilityClient(ctx).getCapability(SyncFormat.protocolCapability(SyncFormat.CAPABILITY_PHONE), CapabilityClient.FILTER_REACHABLE)
                .await().nodes.let { ns -> (ns.firstOrNull { it.isNearby } ?: ns.firstOrNull())?.id }
        } catch (e: Exception) { null }
    }

    /**
     * Asks the phone for fresh weather when it's due (RefreshLimiter). Returns what happened:
     * "not due", "sent", "no phone app" (nothing to send to), or "failed".
     */
    suspend fun requestRefreshIfDue(ctx: Context, phone: PhoneStatus, nowMs: Long): String {
        val store = WeatherRepository.store(ctx)
        val have = store.snapshot()
        val limiter = limiter(ctx)
        if (!limiter.due(have?.let { nowMs - it.fetchedAt }, nowMs)) return "not due"
        if (phone != PhoneStatus.CONNECTED) {
            WeatherRepository.setRefreshNote(if (phone == PhoneStatus.NOT_CONNECTED) "Phone not reachable" else null)
            return "no phone app"
        }
        val node = phoneNode(ctx) ?: return "no phone app"
        val bytes = RefreshCodec.encode(RefreshRequest(nowMs, have?.fetchedAt))
        val ok = withTimeoutOrNull(CALL_LIMIT_MS) {
            try { Wearable.getMessageClient(ctx).sendMessage(node, SyncFormat.PATH_REFRESH, bytes).await(); true } catch (e: Exception) { false }
        } ?: false
        if (ok) limiter.sent(nowMs)
        return if (ok) "sent" else "failed"
    }
}
