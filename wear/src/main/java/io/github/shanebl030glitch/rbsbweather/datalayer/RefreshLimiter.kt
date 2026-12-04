// When the watch asks the phone for fresh weather (Stage 3 decision D4): on opening the app with
// no data or data more than 45 minutes old, never more than once every 10 minutes. The time of the
// last request is kept in a small file in app-private storage, so closing and reopening the app
// (or the system stopping it) can't get round the limit. Plain Kotlin, unit tested.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.datalayer

import io.github.shanebl030glitch.rbsbweather.data.RefreshRule
import java.io.File

class RefreshLimiter(private val file: File) {
    /** When the last request was sent, or null (never, or the file is unreadable). */
    fun lastRequest(): Long? = try { if (file.isFile) file.readText().trim().toLongOrNull() else null } catch (e: Exception) { null }

    /** True if a request should go now; dataAgeMs is the cached snapshot's age (null: none). */
    fun due(dataAgeMs: Long?, nowMs: Long): Boolean = RefreshRule.shouldRequest(dataAgeMs, lastRequest(), nowMs)

    /** Records a request sent at nowMs (best effort: a failed write only means an earlier retry). */
    fun sent(nowMs: Long) {
        try {
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeText(nowMs.toString())
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        } catch (e: Exception) { }
    }
}
