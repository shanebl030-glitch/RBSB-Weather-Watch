// Phase B feasibility test (debug builds only, branch claude/update-feasibility, never released).
// The checks an update file must pass BEFORE it is handed to Android's installer. All of them are
// mandatory; every check is always evaluated and reported, and the install is offered only when
// all pass. Android itself also refuses an update signed with a different key: this is a second,
// earlier wall, so a bad file is explained in plain words instead of failing inside the installer.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.updatetest

/** What was read from an update file (null = could not be read). */
data class Candidate(
    val fileName: String,
    val sizeBytes: Long,
    val sha256Actual: String,
    val sha256Expected: String?,      // from its .sha256 file or SHA256SUMS; null = none found
    val packageName: String?,
    val versionCode: Long?,
    val versionName: String?,
    val signerDigests: Set<String>?,  // SHA-256 of each signing certificate
)

/** The app as installed now. */
data class Installed(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val signerDigests: Set<String>,
)

enum class Check(val label: String) {
    SIZE("File size"),
    CHECKSUM("SHA-256 checksum"),
    PACKAGE("Same app (package)"),
    VERSION("Newer version"),
    SIGNING_KEY("Same signing key"),
}

data class CheckResult(val check: Check, val ok: Boolean, val detail: String)

object UpdateChecks {
    const val MAX_BYTES = 80L * 1024 * 1024
    private val HEX64 = Regex("^[0-9a-f]{64}$")

    fun verify(c: Candidate, i: Installed): List<CheckResult> = listOf(
        size(c),
        checksum(c),
        pkg(c, i),
        version(c, i),
        signingKey(c, i),
    )

    fun allPassed(results: List<CheckResult>) =
        results.size == Check.entries.size && results.all { it.ok }

    private fun size(c: Candidate) = when {
        c.sizeBytes <= 0 -> CheckResult(Check.SIZE, false, "the file is empty")
        c.sizeBytes > MAX_BYTES -> CheckResult(Check.SIZE, false, "${c.sizeBytes / 1_048_576} MB is too big (limit ${MAX_BYTES / 1_048_576} MB)")
        else -> CheckResult(Check.SIZE, true, "${c.sizeBytes / 1024} KB")
    }

    private fun checksum(c: Candidate): CheckResult {
        val want = c.sha256Expected?.trim()?.lowercase()
        val got = c.sha256Actual.trim().lowercase()
        return when {
            want == null -> CheckResult(Check.CHECKSUM, false, "no checksum file came with it")
            !HEX64.matches(want) -> CheckResult(Check.CHECKSUM, false, "the checksum file is not a SHA-256")
            !HEX64.matches(got) -> CheckResult(Check.CHECKSUM, false, "the file could not be read")
            want != got -> CheckResult(Check.CHECKSUM, false, "doesn't match: the file is damaged or not the one published")
            else -> CheckResult(Check.CHECKSUM, true, "matches (${got.take(12)}…)")
        }
    }

    private fun pkg(c: Candidate, i: Installed) = when (c.packageName) {
        null -> CheckResult(Check.PACKAGE, false, "not a readable Android app")
        i.packageName -> CheckResult(Check.PACKAGE, true, c.packageName)
        else -> CheckResult(Check.PACKAGE, false, "it is a different app (${c.packageName})")
    }

    private fun version(c: Candidate, i: Installed): CheckResult {
        val v = c.versionCode ?: return CheckResult(Check.VERSION, false, "its version could not be read")
        val name = c.versionName ?: v.toString()
        return when {
            v > i.versionCode -> CheckResult(Check.VERSION, true, "$name is newer than ${i.versionName}")
            v == i.versionCode -> CheckResult(Check.VERSION, false, "$name is the version already installed")
            else -> CheckResult(Check.VERSION, false, "$name is older than ${i.versionName}")
        }
    }

    private fun signingKey(c: Candidate, i: Installed): CheckResult {
        val s = c.signerDigests
        return when {
            s.isNullOrEmpty() -> CheckResult(Check.SIGNING_KEY, false, "its signature could not be read")
            i.signerDigests.isEmpty() -> CheckResult(Check.SIGNING_KEY, false, "the installed app's signature could not be read")
            s.map { it.lowercase() }.toSet() != i.signerDigests.map { it.lowercase() }.toSet() ->
                CheckResult(Check.SIGNING_KEY, false, "signed with a different key")
            else -> CheckResult(Check.SIGNING_KEY, true, "same key (${s.first().take(12)}…)")
        }
    }

    /** The expected SHA-256 for [apkName] from a `<apk>.sha256` or `SHA256SUMS` text ("hex  name" lines). */
    fun expectedSha(apkName: String, sumsText: String?): String? {
        if (sumsText == null) return null
        for (raw in sumsText.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val parts = line.split(Regex("\\s+"), limit = 2)
            val name = parts.getOrNull(1)?.removePrefix("*")?.trim()?.substringAfterLast('/')
            if (name == apkName) return parts[0].lowercase()
        }
        return null
    }
}
