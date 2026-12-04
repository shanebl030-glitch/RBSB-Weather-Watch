// Phase B feasibility test (debug builds only). Reads update files from the app's own private
// folder (files/updates, filled by rbsb-update-test.sh through `run-as`), runs UpdateChecks, and
// installs through Android's PackageInstaller with Android's own confirmation required.
// Everything is written to files/update-test-log.txt, which survives the update itself.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.updatetest

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object UpdateLog {
    fun file(ctx: Context) = File(ctx.filesDir, "update-test-log.txt")
    fun add(ctx: Context, line: String) {
        val t = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        runCatching { file(ctx).appendText("$t $line\n") }
    }
    fun text(ctx: Context): String = runCatching { file(ctx).readText() }.getOrDefault("")
}

/** A marker written once and never changed: if it survives an update, the app's data was kept. */
object DataMarker {
    private const val PREFS = "rbsb_update_test"
    fun get(ctx: Context): String {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.getString("marker", null)?.let { return it }
        val m = "M-" + UUID.randomUUID().toString().take(8) + " (made by " + installed(ctx).versionName + ")"
        p.edit().putString("marker", m).commit()
        UpdateLog.add(ctx, "MARKER created: $m")
        return m
    }
}

data class Found(val file: File, val candidate: Candidate, val results: List<CheckResult>) {
    val ok get() = UpdateChecks.allPassed(results)
}

fun sha256(f: File): String = runCatching {
    val md = MessageDigest.getInstance("SHA-256")
    f.inputStream().use { s -> val b = ByteArray(64 * 1024); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
    md.digest().joinToString("") { "%02x".format(it) }
}.getOrDefault("")

private fun hex(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

/** Which way the last signature was read ("signingInfo", "signatures (fallback)" or "none"), for the log. */
var lastSignatureMethod = ""

@Suppress("DEPRECATION")
private fun digests(info: PackageInfo?): Set<String>? {
    val si = info?.signingInfo
    if (si != null) {
        val certs = if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory?.takeLast(1)?.toTypedArray()
        if (!certs.isNullOrEmpty()) { lastSignatureMethod = "signingInfo"; return certs.map { hex(it.toByteArray()) }.toSet() }
    }
    // Android 13 (Wear OS 4) can leave signingInfo empty for an APK file that isn't installed;
    // the older signatures field still carries the signing certificate there.
    val old = info?.signatures
    if (!old.isNullOrEmpty()) { lastSignatureMethod = "signatures (fallback)"; return old.map { hex(it.toByteArray()) }.toSet() }
    lastSignatureMethod = "none"
    return null
}

@Suppress("DEPRECATION")
private fun pkgInfo(pm: PackageManager, name: String?, archive: String?): PackageInfo? = runCatching {
    val flags = PackageManager.GET_SIGNING_CERTIFICATES.toLong() or (if (archive != null) PackageManager.GET_SIGNATURES.toLong() else 0L)
    if (archive != null) pm.getPackageArchiveInfo(archive, PackageManager.PackageInfoFlags.of(flags))
    else pm.getPackageInfo(name!!, PackageManager.PackageInfoFlags.of(flags))
}.getOrNull()

fun installed(ctx: Context): Installed {
    val i = pkgInfo(ctx.packageManager, ctx.packageName, null)
    return Installed(ctx.packageName, i?.longVersionCode ?: -1, i?.versionName ?: "?", digests(i) ?: emptySet())
}

object UpdateEngine {
    const val ACTION_RESULT = "io.github.shanebl030glitch.rbsbweather.updatetest.RESULT"
    fun dir(ctx: Context) = File(ctx.filesDir, "updates").apply { mkdirs() }

    fun scan(ctx: Context): List<Found> {
        val inst = installed(ctx)
        val d = dir(ctx)
        val sums = File(d, "SHA256SUMS").takeIf { it.isFile }?.readText()
        return d.listFiles { f -> f.isFile && f.name.endsWith(".apk") }.orEmpty().sortedBy { it.name }.map { f ->
            val own = File(d, f.name + ".sha256").takeIf { it.isFile }?.readText()
            val info = pkgInfo(ctx.packageManager, null, f.absolutePath)
            val c = Candidate(
                fileName = f.name, sizeBytes = f.length(), sha256Actual = sha256(f),
                sha256Expected = UpdateChecks.expectedSha(f.name, own) ?: UpdateChecks.expectedSha(f.name, sums),
                packageName = info?.packageName, versionCode = info?.longVersionCode, versionName = info?.versionName,
                signerDigests = digests(info),
            )
            val method = lastSignatureMethod
            val r = UpdateChecks.verify(c, inst)
            UpdateLog.add(ctx, "CHECK ${f.name} [signature read via $method]: " + r.joinToString("; ") { "${it.check}=${if (it.ok) "ok" else "FAIL"} (${it.detail})" } + " => " + if (UpdateChecks.allPassed(r)) "INSTALL OFFERED" else "REFUSED")
            Found(f, c, r)
        }
    }

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    /** Opens the "install unknown apps" screen for this app; false if the watch has no such screen. */
    fun openInstallPermission(ctx: Context): Boolean {
        val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val target = ctx.packageManager.resolveActivity(i, 0)
        UpdateLog.add(ctx, "PERMISSION screen ${if (target != null) "exists (${target.activityInfo.packageName})" else "NOT AVAILABLE on this watch"}")
        if (target == null) return false
        return runCatching { ctx.startActivity(i); true }.getOrElse { UpdateLog.add(ctx, "PERMISSION screen failed to open: $it"); false }
    }

    /** Re-checks everything on the exact bytes, then starts an install session. Returns an error, or null. */
    fun install(ctx: Context, found: Found): String? {
        // Checked again just before installing, so a file swapped after the first check can't slip through.
        val again = scan(ctx).firstOrNull { it.file.name == found.file.name } ?: return "the file has gone"
        if (!again.ok) return "the file no longer passes the checks"
        if (!canInstall(ctx)) { UpdateLog.add(ctx, "INSTALL blocked: 'install unknown apps' not allowed for this app"); return "not allowed to install yet" }
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            setSize(again.file.length())
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
        }
        return runCatching {
            val id = pi.createSession(params)
            pi.openSession(id).use { s ->
                val md = MessageDigest.getInstance("SHA-256")
                s.openWrite("update.apk", 0, again.file.length()).use { out ->
                    again.file.inputStream().use { inp -> val b = ByteArray(64 * 1024); while (true) { val n = inp.read(b); if (n < 0) break; md.update(b, 0, n); out.write(b, 0, n) } }
                    s.fsync(out)
                }
                val written = md.digest().joinToString("") { "%02x".format(it) }
                if (written != again.candidate.sha256Expected) { s.abandon(); UpdateLog.add(ctx, "INSTALL abandoned: bytes written don't match the checksum"); return "the file changed while installing" }
                val intent = Intent(ctx, InstallResultReceiver::class.java).setAction(ACTION_RESULT).setPackage(ctx.packageName)
                val pending = PendingIntent.getBroadcast(ctx, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
                UpdateLog.add(ctx, "INSTALL session $id committed: ${again.file.name} (${again.candidate.versionName}), user action required")
                s.commit(pending.intentSender)
            }
            null
        }.getOrElse { UpdateLog.add(ctx, "INSTALL error: $it"); "the installer refused: ${it.message}" }
    }
}
