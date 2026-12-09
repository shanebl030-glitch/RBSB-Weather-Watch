// The app's screens and how they connect (Stage 3): the first screen scrolls vertically from the
// sky (decision D1); details open on top and swipe right goes back (Wear OS navigation). Picks the
// data to show: the cached phone snapshot, else (debug builds only, decision D2) a labelled Stage 1
// sample, else the "waiting for your phone" screen. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import io.github.shanebl030glitch.rbsbweather.BuildConfig
import io.github.shanebl030glitch.rbsbweather.data.Units
import io.github.shanebl030glitch.rbsbweather.data.WeatherView
import io.github.shanebl030glitch.rbsbweather.sky.SampleData
import io.github.shanebl030glitch.rbsbweather.sync.ClockFormat
import io.github.shanebl030glitch.rbsbweather.sync.Snapshot
import io.github.shanebl030glitch.rbsbweather.sync.SyncSettings
import io.github.shanebl030glitch.rbsbweather.datalayer.PhoneLink
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the screens show right now. */
private data class Shown(val snapshot: Snapshot?, val settings: SyncSettings, val sampleLine: String?, val sampleName: String?)

@Composable
fun WatchApp(versionName: String, debug: DebugOptions) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { WeatherRepository.store(ctx) }
    val version by WeatherRepository.version.collectAsState()
    val phone by WeatherRepository.phone.collectAsState()
    val real = remember(version) { store.snapshot() }
    val settings = remember(version) {
        val stored = store.settings() ?: Units.DEFAULT_SETTINGS
        if (debug.clock12) stored.copy(clock = ClockFormat.H12) else stored
    }

    // Debug builds only: the Stage 1 samples when no real data has arrived (always labelled).
    val samples = remember { if (BuildConfig.TEST_SAMPLES) SampleData.load(ctx.assets) else emptyList() }
    var sampleIndex by remember { mutableIntStateOf(samples.indexOfFirst { it.name == debug.sample }.coerceAtLeast(0)) }
    val useSample = real == null && samples.isNotEmpty() && debug.noData == null

    // The clock: real time, or for a sample its own moment moving on (plus the debug "age").
    // 0.1.6-dev Stage 2c: the clock isn't read here. The screens read the moment through [now] from
    // their background builders, so a tick no longer recomposes the whole app every 15 seconds.
    val clock = rememberScreenClock()
    val openedAt = remember(sampleIndex) { System.currentTimeMillis() }
    val sample = if (useSample) samples[sampleIndex] else null
    val ageMinutes = debug.ageMinutes
    val nowFn = rememberUpdatedState {
        val tick = clock.value
        sample?.let { it.snapshot.fetchedAt + ageMinutes * 60_000L + (tick - openedAt).coerceAtLeast(0) } ?: tick
    }
    val now: () -> Long = remember { { nowFn.value() } }
    val shown = Shown(
        snapshot = real ?: sample?.snapshot,
        settings = settings,
        sampleLine = sample?.let { "${sampleIndex + 1}/${samples.size}" },
        sampleName = sample?.name,
    )

    // The navigation graph is built once and its screens keep the values they were built with, so
    // every screen reads the current state through this (found on the emulators: without it, a new
    // sample, the clock moving on or new phone data would not reach an open screen).
    val current by rememberUpdatedState(shown)
    val currentPhone by rememberUpdatedState(phone)
    MaterialTheme {
      androidx.compose.runtime.CompositionLocalProvider(LocalSkyFreeze provides debug.skyFrames) {
        val nav = rememberSwipeDismissableNavController()
        LaunchedEffect(debug.route) { debug.route?.let { r -> try { nav.navigate(r) } catch (e: Exception) { } } }
        if (BuildConfig.DEBUG) LaunchedEffect(nav) {
            nav.currentBackStackEntryFlow.collect { e -> android.util.Log.i("RBSBInput", "SCREEN ${e.destination.route}") }
        }
        SwipeDismissableNavHost(navController = nav, startDestination = "home") {
            composable("home") {
                val s = current.snapshot
                if (s == null) {
                    NoDataHero(debug.noData ?: when (currentPhone) {
                        PhoneStatus.NO_APP -> NoDataReason.PHONE_APP_NEEDED
                        PhoneStatus.NOT_CONNECTED -> NoDataReason.NO_PHONE
                        else -> NoDataReason.WAITING
                    }, onRetry = if (debug.noData != null) null else ({ scope.launch { try { PhoneLink.onAppStarted(ctx.applicationContext) } catch (e: Exception) { } } }))
                } else {
                    HomeScreen(
                        inputs = { HomeInputs(current.snapshot ?: s, current.settings, now(), versionName, currentPhone, current.sampleName) },
                        sampleLine = current.sampleLine,
                        onSkyTap = if (current.sampleName != null) ({
                            android.util.Log.i("RBSBInput", "SKY TAP: next sample")
                            sampleIndex = (sampleIndex + 1) % samples.size
                        }) else null,
                        onOpen = { route -> nav.navigate(route) },
                        scrollTo = debug.scrollTo,
                    )
                }
            }
            composable("hours") { current.snapshot?.let { HoursScreen(it, current.settings, now) } }
            composable("day/{date}") { e ->
                val date = e.arguments?.getString("date") ?: ""
                current.snapshot?.let { DayScreen(it, current.settings, now, resolveDay(it, unobserved(now), date)) }
            }
            composable("warning/{id}") { e ->
                val id = e.arguments?.getString("id") ?: ""
                current.snapshot?.let { WarningScreen(it, current.settings, now, resolveWarning(it, current.settings, unobserved(now), id)) }
            }
            composable("moon") { current.snapshot?.let { MoonScreen(it, current.settings, now, onFullScreen = { nav.navigate("moonFull") }) } }
            composable("moonFull") { current.snapshot?.let { MoonFullScreen(it, current.settings, now, onClose = { nav.popBackStack() }) } }
        }
      }
    }
}

/**
 * The screens' clock: the time now, moved on every [intervalMs].
 * 0.1.6-dev Stage 2b: it runs only while the app is in front, and catches up at once when the app
 * comes back. Before, it ticked every 15 s in the background and with the screen off.
 */
@Composable
internal fun rememberScreenClock(intervalMs: Long = 15_000, now: () -> Long = System::currentTimeMillis): State<Long> {
    val tick = remember { mutableLongStateOf(now()) }
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(lifecycle, intervalMs) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            clockLog("run")
            try {
                tick.longValue = now()
                while (true) { delay(intervalMs); tick.longValue = now() }
            } finally { clockLog("stop") }
        }
    }
    return tick
}

/** Debug builds: when the screen clock starts and stops (Stage 2a timer log). */
private fun clockLog(what: String) {
    if (!BuildConfig.DEBUG) return
    try { android.util.Log.i("RBSBInput", "TIMER clock $what") } catch (e: Throwable) { }
}

/** "day/0" (debug: the first forecast day) or a real date. */
private fun resolveDay(s: Snapshot, nowMs: Long, date: String): String =
    date.toIntOrNull()?.let { i -> WeatherView.daysAhead(s, nowMs).getOrNull(i)?.date } ?: date

/** "warning/0" (debug: the first active warning) or a real id. */
private fun resolveWarning(s: Snapshot, st: SyncSettings, nowMs: Long, id: String): String =
    id.toIntOrNull()?.let { i -> WeatherView.activeWarnings(s, nowMs, st.minWarningLevel).getOrNull(i)?.id } ?: id

/** The time now without making the screen redraw when it moves on (it's only used to open a debug route). */
private fun unobserved(now: () -> Long): Long = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { now() }

