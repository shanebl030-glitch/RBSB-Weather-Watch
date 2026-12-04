// Phase B feasibility test (debug builds only): the install session's results. When Android needs
// the user to confirm, its own confirmation screen is shown; every outcome is logged.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.updatetest

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)
        val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                UpdateLog.add(ctx, "RESULT waiting for the user's confirmation on the watch (system screen ${if (confirm != null) "shown" else "MISSING"})")
                UpdateStatus.set("Confirm on the next screen")
                confirm?.let { runCatching { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { e -> UpdateLog.add(ctx, "RESULT confirmation screen failed to open: $e") } }
            }
            PackageInstaller.STATUS_SUCCESS -> { UpdateLog.add(ctx, "RESULT SUCCESS: installed"); UpdateStatus.set("Installed") }
            PackageInstaller.STATUS_FAILURE_ABORTED -> { UpdateLog.add(ctx, "RESULT CANCELLED by the user ($msg)"); UpdateStatus.set("Cancelled: nothing was changed") }
            else -> { UpdateLog.add(ctx, "RESULT FAILED status=$status ($msg)"); UpdateStatus.set("Not installed: $msg") }
        }
    }
}

/** The latest install status, for the test screen. */
object UpdateStatus {
    val state = kotlinx.coroutines.flow.MutableStateFlow("")
    fun set(s: String) { state.value = s }
}
