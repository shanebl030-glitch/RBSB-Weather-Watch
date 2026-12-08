// Performance instrumentation (Watch 0.1.6-dev, Stage 2a). Named sections and counters that show
// up in a Perfetto trace (the diagnostic utility records this app's sections: atrace_apps), so a
// slow frame can be pinned to the sky layer, list row, data builder or bezel glide that caused it.
// Stage 0 could only see "Compose:recompose" and "Lazy measure"; these names make the cost visible.
// They cost almost nothing when no trace is being recorded (Android checks one flag), and they
// change nothing on screen. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather

import android.os.Trace

object Perf {
    /** Runs [block] inside a named trace section (Perfetto shows its start, end and thread). */
    inline fun <T> trace(name: String, block: () -> T): T {
        begin(name)
        try { return block() } finally { end() }
    }

    /** Opens a named section on this thread. Always pair with [end] on the same thread. */
    fun begin(name: String) { try { Trace.beginSection(name.take(MAX_NAME)) } catch (e: Throwable) { } }

    /** Closes the section opened last on this thread. */
    fun end() { try { Trace.endSection() } catch (e: Throwable) { } }

    /** A section that can start and end on different frames (for example one bezel glide). */
    fun asyncBegin(name: String, cookie: Int) { try { Trace.beginAsyncSection(name.take(MAX_NAME), cookie) } catch (e: Throwable) { } }

    fun asyncEnd(name: String, cookie: Int) { try { Trace.endAsyncSection(name.take(MAX_NAME), cookie) } catch (e: Throwable) { } }

    /** A number plotted over time in the trace (only when a trace is being recorded). */
    fun counter(name: String, value: Long) {
        try { if (Trace.isEnabled()) Trace.setCounter(name, value) } catch (e: Throwable) { }
    }

    /** Android's limit on section names. */
    const val MAX_NAME = 127
}
