// The Weather Tile (0.1.8-dev, document 40). The system asks for the Tile when it is about to be
// shown or after a refresh request; each answer reads the weather the phone already sent (the
// app's WeatherStore: same files, same process), builds the next 6 hours of frames
// (TileContent.timeline) and their layouts (TileLayout), and returns them. Nothing runs between
// requests: no network, no alarms, no wake locks. The pictures are drawn only when the watch asks
// for a set it doesn't have yet (TileIcons). Work happens on one background thread, never the
// main thread. Debug and perfcheck builds log each request with its timing (TILE_LOGS; release
// builds never do). Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.tile

import android.os.Debug
import android.os.SystemClock
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import io.github.shanebl030glitch.rbsbweather.BuildConfig
import io.github.shanebl030glitch.rbsbweather.MainActivity
import io.github.shanebl030glitch.rbsbweather.ui.WeatherRepository
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class WeatherTileService : TileService() {
    private val worker: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "rbsb-tile").apply { isDaemon = true } }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        CallbackToFutureAdapter.getFuture { done ->
            worker.execute { try { done.set(buildTile(requestParams)) } catch (e: Throwable) { done.setException(e) } }
            "rbsb-tile"
        }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        CallbackToFutureAdapter.getFuture { done ->
            worker.execute { try { done.set(buildResources(requestParams)) } catch (e: Throwable) { done.setException(e) } }
            "rbsb-tile-resources"
        }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    private fun widthDp(p: androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters): Float {
        val w = p.screenWidthDp; val h = p.screenHeightDp
        return (if (w > 0 && h > 0) minOf(w, h) else maxOf(w, h, 192)).toFloat()
    }

    private fun fontScale(): Float = resources.configuration.fontScale.takeIf { it > 0f } ?: 1f

    internal fun buildTile(req: RequestBuilders.TileRequest): TileBuilders.Tile {
        val t0 = SystemClock.elapsedRealtimeNanos(); val c0 = Debug.threadCpuTimeNanos()
        val p = req.deviceConfiguration
        val w = widthDp(p); val fs = fontScale()
        val store = WeatherRepository.store(this)
        val now = System.currentTimeMillis()
        val entries = TileContent.timeline(store.snapshot(), store.settings(), now, TileLayout.hourCount(w, fs))
        val open = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(ActionBuilders.AndroidActivity.Builder().setPackageName(packageName).setClassName(MainActivity::class.java.name).build())
            .build()
        val timeline = TimelineBuilders.Timeline.Builder()
        val ids = HashSet<String>()
        for (e in entries) {
            ids += TileLayout.imageIds(e.frame)
            val entry = TimelineBuilders.TimelineEntry.Builder()
                .setLayout(LayoutElementBuilders.Layout.Builder().setRoot(TileLayout.root(e.frame, w, fs, open)).build())
            // An entry with neither end is valid at all times. An unset end is NOT "open": the
            // renderer reads it as 0 (already over), which made a single-frame Tile ("No weather
            // yet", "Weather out of date") keep showing the previous one (found on the emulators).
            if (e.startMs != null || e.endMs != null) {
                entry.setValidity(TimelineBuilders.TimeInterval.Builder()
                    .setStartMillis(e.startMs ?: 0L)
                    .setEndMillis(e.endMs ?: Long.MAX_VALUE)
                    .build())
            }
            timeline.addTimelineEntry(entry.build())
        }
        val version = TileIcons.version(ids, p.screenDensity, w)
        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion(version)
            .setTileTimeline(timeline.build())
            .setFreshnessIntervalMillis(TileContent.REFRESH_MS)
            .build()
        if (BuildConfig.TILE_LOGS) log("TILE request state=${entries.first().frame.state} entries=${entries.size} hours=${TileLayout.hourCount(w, fs)} " +
            "w=${w.toInt()}dp density=${p.screenDensity} font=$fs images=${ids.size} version=$version " +
            "ms=${ms(SystemClock.elapsedRealtimeNanos() - t0)} cpuMs=${ms(Debug.threadCpuTimeNanos() - c0)} procUpMs=${procUpMs()}")
        return tile
    }

    internal fun buildResources(req: RequestBuilders.ResourcesRequest): ResourceBuilders.Resources {
        val t0 = SystemClock.elapsedRealtimeNanos(); val c0 = Debug.threadCpuTimeNanos()
        val p = req.deviceConfiguration
        val w = widthDp(p); val fs = fontScale()
        // The ids asked for; an empty list means "all of them": the ones the current Tile uses.
        val ids = req.resourceIds.ifEmpty {
            val store = WeatherRepository.store(this)
            TileContent.timeline(store.snapshot(), store.settings(), System.currentTimeMillis(), TileLayout.hourCount(w, fs))
                .flatMap { TileLayout.imageIds(it.frame) }.distinct()
        }
        val res = ResourceBuilders.Resources.Builder().setVersion(req.version)
        var bytes = 0
        for (id in ids) {
            val pic = TileIcons.picture(id, p.screenDensity, w) ?: continue
            bytes += pic.png.size
            res.addIdToImageMapping(id, ResourceBuilders.ImageResource.Builder()
                .setInlineResource(ResourceBuilders.InlineImageResource.Builder()
                    .setData(pic.png).setWidthPx(pic.sizePx).setHeightPx(pic.sizePx)
                    .setFormat(ResourceBuilders.IMAGE_FORMAT_UNDEFINED)     // PNG: the platform decodes it
                    .build())
                .build())
        }
        if (BuildConfig.TILE_LOGS) log("TILE resources images=${ids.size} bytes=$bytes version=${req.version} " +
            "ms=${ms(SystemClock.elapsedRealtimeNanos() - t0)} cpuMs=${ms(Debug.threadCpuTimeNanos() - c0)} procUpMs=${procUpMs()}")
        return res.build()
    }

    private fun ms(nanos: Long) = "%.1f".format(nanos / 1e6)
    /** How long the app's process has been running: tells a cold request (process started for it) from a warm one. */
    private fun procUpMs() = SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
    private fun log(s: String) { try { android.util.Log.i(TAG, s) } catch (e: Throwable) { } }

    companion object {
        const val TAG = "RBSBTile"
    }
}

/** Asks the system to fetch the Tile again (new weather or settings arrived). Never throws. */
object TileUpdates {
    fun request(ctx: android.content.Context) {
        try {
            TileService.getUpdater(ctx.applicationContext).requestUpdate(WeatherTileService::class.java)
            if (BuildConfig.TILE_LOGS) android.util.Log.i(WeatherTileService.TAG, "TILE update requested")
        } catch (e: Throwable) { }
    }
}
