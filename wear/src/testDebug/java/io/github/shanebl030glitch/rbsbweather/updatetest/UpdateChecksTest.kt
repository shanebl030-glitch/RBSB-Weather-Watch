// Every mandatory update check, one way to pass and every way to fail. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.updatetest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateChecksTest {
    private val sha = "a".repeat(64)
    private val key = "b".repeat(64)
    private val installed = Installed("io.github.shanebl030glitch.rbsbweather.dev", 1_000_101, "0.1.1-dev+debug", setOf(key))
    private val good = Candidate("u.apk", 3_000_000, sha, sha, installed.packageName, 1_000_102, "0.1.2-dev+debug", setOf(key))

    private fun failed(c: Candidate) = UpdateChecks.verify(c, installed).filter { !it.ok }.map { it.check }

    @Test fun `a good update passes every check`() {
        val r = UpdateChecks.verify(good, installed)
        assertEquals(Check.entries.toList(), r.map { it.check })
        assertTrue(UpdateChecks.allPassed(r))
    }

    @Test fun `checksum missing, wrong, malformed or unreadable is refused`() {
        assertEquals(listOf(Check.CHECKSUM), failed(good.copy(sha256Expected = null)))
        assertEquals(listOf(Check.CHECKSUM), failed(good.copy(sha256Expected = "c".repeat(64))))
        assertEquals(listOf(Check.CHECKSUM), failed(good.copy(sha256Expected = "1234")))
        assertEquals(listOf(Check.CHECKSUM), failed(good.copy(sha256Actual = "")))
        assertEquals(emptyList<Check>(), failed(good.copy(sha256Expected = sha.uppercase())))   // case doesn't matter
    }

    @Test fun `a different app is refused`() {
        assertEquals(listOf(Check.PACKAGE), failed(good.copy(packageName = "io.github.shanebl030glitch.rbsbweather")))
        assertEquals(listOf(Check.PACKAGE), failed(good.copy(packageName = null)))
    }

    @Test fun `same or older version is refused`() {
        assertEquals(listOf(Check.VERSION), failed(good.copy(versionCode = 1_000_101)))
        assertEquals(listOf(Check.VERSION), failed(good.copy(versionCode = 1_000_100)))
        assertEquals(listOf(Check.VERSION), failed(good.copy(versionCode = null)))
    }

    @Test fun `a different, extra, missing or unreadable signing key is refused`() {
        assertEquals(listOf(Check.SIGNING_KEY), failed(good.copy(signerDigests = setOf("d".repeat(64)))))
        assertEquals(listOf(Check.SIGNING_KEY), failed(good.copy(signerDigests = setOf(key, "d".repeat(64)))))
        assertEquals(listOf(Check.SIGNING_KEY), failed(good.copy(signerDigests = emptySet())))
        assertEquals(listOf(Check.SIGNING_KEY), failed(good.copy(signerDigests = null)))
        assertFalse(UpdateChecks.allPassed(UpdateChecks.verify(good, installed.copy(signerDigests = emptySet()))))
    }

    @Test fun `empty or oversized files are refused`() {
        assertEquals(listOf(Check.SIZE), failed(good.copy(sizeBytes = 0)))
        assertEquals(listOf(Check.SIZE), failed(good.copy(sizeBytes = UpdateChecks.MAX_BYTES + 1)))
    }

    @Test fun `several problems are all reported`() {
        val bad = good.copy(sha256Expected = null, versionCode = 1, signerDigests = setOf("e".repeat(64)))
        assertEquals(listOf(Check.CHECKSUM, Check.VERSION, Check.SIGNING_KEY), failed(bad))
    }

    @Test fun `allPassed needs every check present`() {
        assertFalse(UpdateChecks.allPassed(UpdateChecks.verify(good, installed).drop(1)))
    }

    @Test fun `expected checksum is read from sha256 and SHA256SUMS lines`() {
        assertEquals(sha, UpdateChecks.expectedSha("u.apk", "$sha  u.apk\n"))
        assertEquals(sha, UpdateChecks.expectedSha("u.apk", "${"f".repeat(64)}  other.apk\n${sha.uppercase()} *u.apk"))
        assertEquals(sha, UpdateChecks.expectedSha("u.apk", "$sha  dist/u.apk"))
        assertNull(UpdateChecks.expectedSha("u.apk", "$sha  other.apk"))
        assertNull(UpdateChecks.expectedSha("u.apk", null))
    }
}
