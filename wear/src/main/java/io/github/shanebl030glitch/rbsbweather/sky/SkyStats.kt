// Frame-timing measurements of the live sky (approved Stage 2 decision 3: record them so the
// quality thresholds can be reviewed and tuned at Stage 7). Each 10-second window is written to
// logcat (tag RBSBSky) and to app-private storage (sky-frame-timing.csv, never more than the last 500 windows; excluded
// from backup like all app data). The latest is shown on the About page.
// 1.0.0-rc1 (production release plan section 3): all of this is a developer diagnostic, so it runs only
// when BuildConfig.DIAG_LOGS is true (debug and perfcheck builds). A release build logs nothing here,
// writes no file and shows no "Sky:" line. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.sky

import android.util.Log
import androidx.compose.runtime.mutableStateOf
import io.github.shanebl030glitch.rbsbweather.BuildConfig
import io.github.shanebl030glitch.rbsbweather.scene.WindowStats
import java.io.File

object SkyStats {
    const val TAG = "RBSBSky"
    const val FILE = "sky-frame-timing.csv"
    const val KEEP = 500

    /**
     * Whether the diagnostics run at all: BuildConfig.DIAG_LOGS (false in release). Variable only so
     * the unit tests can check both settings.
     */
    @Volatile var enabled: Boolean = BuildConfig.DIAG_LOGS

    /** The latest window's one-line summary, for the About page (stays null when not [enabled]). */
    val latest = mutableStateOf<String?>(null)

    /**
     * W3 fix (0.1.5-dev): the file is written on this single background thread, never awaited by
     * the sky's frame loop. Before, the loop suspended at the end of every 10-second window until
     * the file had been appended to, read back in full and sometimes rewritten - a periodic pause.
     */
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "rbsb-skystats").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    }

    /** For the frame loop: logs now, stores in the background. Returns at once; never throws. */
    fun recordAsync(stats: WindowStats, dir: File?) {
        if (!enabled) return
        try { writer.execute { record(stats, dir) } } catch (e: Throwable) { }
    }

    /** Logs a frame that arrived far later than planned, with what else was going on (logcat only). */
    fun stall(gapMs: Double, lastWorkMs: Double, context: String) {
        if (!enabled) return
        try { Log.w(TAG, "SKY STALL gap=%.0fms lastWork=%.1fms %s".format(gapMs, lastWorkMs, context)) } catch (e: Throwable) { }
    }

    /** Logs and stores one window. Safe to call off the main thread; never throws. */
    fun record(stats: WindowStats, dir: File?) {
        try { Log.i(TAG, "SKY FRAME WINDOW ${stats.csv()}") } catch (e: Throwable) { }
        try { latest.value = stats.summary() } catch (e: Throwable) { }
        if (dir == null) return
        try { append(File(dir, FILE), stats.csv()) } catch (e: Exception) { }
    }

    /**
     * Appends a window, starting the file with its header. The file never holds more than [KEEP]
     * windows: as soon as an append takes it over, the oldest are removed (header + last [KEEP]).
     */
    @Synchronized fun append(f: File, line: String) {
        // The file is read once (or when it was changed elsewhere); after that the window count is
        // kept here, so an ordinary append is one small write instead of a full read-back.
        if (!f.exists()) { f.writeText(WindowStats.CSV_HEADER + "\n"); counted = f.path; windows = 0; known = f.length() }
        if (counted != f.path || known != f.length()) {
            // a file from an older version with other columns (0.1.6-dev added two): kept aside, a new one started
            if (f.bufferedReader().use { it.readLine() } != WindowStats.CSV_HEADER) {
                f.renameTo(File(f.parentFile, f.name + ".old")); f.writeText(WindowStats.CSV_HEADER + "\n")
            }
            counted = f.path; windows = f.readLines().size - 1; known = f.length()
        }
        f.appendText(line + "\n")
        windows++
        if (windows > KEEP) {
            val lines = f.readLines()
            f.writeText((listOf(lines.first()) + lines.drop(1).takeLast(KEEP)).joinToString("\n", postfix = "\n"))
            windows = KEEP
        }
        known = f.length()
    }
    private var counted: String? = null
    private var windows = 0
    private var known = -1L
}
