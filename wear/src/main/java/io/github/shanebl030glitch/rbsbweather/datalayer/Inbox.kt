// Everything the phone sends goes through here (Stage 3): the listener's live deliveries and the
// items already stored on the watch, read when the app starts. Only /rbsb/v1/ paths are handled;
// every payload is checked with the Stage 1 codecs and ordering rules by WeatherStore before it
// can replace the cached copy. Only the outcome and rejection reason are logged (tag RBSBSync),
// never the weather or the location. Plain Kotlin, unit tested. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.datalayer

import io.github.shanebl030glitch.rbsbweather.data.Outcome
import io.github.shanebl030glitch.rbsbweather.data.WeatherStore
import io.github.shanebl030glitch.rbsbweather.sync.SyncFormat

class Inbox(
    private val store: WeatherStore,
    /** Called after a payload was saved (the screens redraw). */
    private val onChanged: () -> Unit = {},
    /** Where the outcome is logged; never given the payload. */
    private val log: (String) -> Unit = {},
) {
    /** What happened to one delivery: null when the path isn't the app's (ignored). */
    fun receive(path: String?, bytes: ByteArray?, nowMs: Long = System.currentTimeMillis()): Outcome? {
        if (!SyncFormat.isRbsbPath(path)) return null
        val outcome = when (path) {
            SyncFormat.PATH_SNAPSHOT -> bytes?.let { store.offerSnapshot(it, nowMs) } ?: Outcome.Rejected("EMPTY", "")
            SyncFormat.PATH_SETTINGS -> bytes?.let { store.offerSettings(it, nowMs) } ?: Outcome.Rejected("EMPTY", "")
            else -> { log("ignored unknown path ${path!!.take(60)}"); return null }
        }
        log(describe(path, outcome))
        if (outcome == Outcome.Saved) onChanged()
        return outcome
    }

    companion object {
        /** A log line: the path, and the outcome or rejection reason only. */
        fun describe(path: String, o: Outcome): String = when (o) {
            Outcome.Saved -> "$path saved"
            is Outcome.Kept -> "$path kept the cached copy (${o.arrival})"
            is Outcome.Rejected -> "$path rejected: ${o.reason}" + (if (o.path.isNotEmpty()) " at ${o.path}" else "")
            is Outcome.WriteFailed -> "$path not saved: ${o.error}"
        }
    }
}
