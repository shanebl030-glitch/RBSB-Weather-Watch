// The frame-timing record kept for Stage 7. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.sky

import io.github.shanebl030glitch.rbsbweather.scene.WindowStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class SkyStatsTest {
    @Test fun fileStartsWithItsHeaderAndKeepsTheLatestWindows() {
        val dir = Files.createTempDirectory("skystats").toFile()
        try {
            val f = java.io.File(dir, SkyStats.FILE)
            repeat(SkyStats.KEEP + 150) { i ->
                SkyStats.append(f, "line $i")
                val windows = f.readLines().size - 1
                assertTrue("after append $i the file holds $windows windows", windows <= SkyStats.KEEP)  // never more than 500
                assertEquals(minOf(i + 1, SkyStats.KEEP), windows)
            }
            val lines = f.readLines()
            assertEquals(WindowStats.CSV_HEADER, lines.first())
            assertEquals(SkyStats.KEEP + 1, lines.size)                                 // header + exactly the last 500
            assertEquals("line 150", lines[1])                                          // the oldest 150 were removed
            assertEquals("line ${SkyStats.KEEP + 149}", lines.last())
        } finally { dir.deleteRecursively() }
    }

    // 0.1.6-dev Stage 2g: a file from 0.1.5 (fewer columns) is kept aside and a new one is started
    @Test fun anOlderFileIsKeptAsideNotMixed() {
        val dir = Files.createTempDirectory("skystats3").toFile()
        try {
            val f = java.io.File(dir, SkyStats.FILE)
            val old = "startedAtMs,seconds,frames,fps,workP50Ms,workP90Ms,workMaxMs,slowShare,quality,powerSave,decision,next"
            f.writeText(old + "\n1,10.0,300,30.0,1,2,3,0.0,High,false,keep,High\n")
            SkyStats.append(f, "new 0")
            assertEquals(listOf(WindowStats.CSV_HEADER, "new 0"), f.readLines())
            assertEquals(old, java.io.File(dir, SkyStats.FILE + ".old").readLines().first())
        } finally { dir.deleteRecursively() }
    }

    // W3: the window count is kept in memory, so it must stay right when the file changes behind it.
    @Test fun countStaysRightWhenTheFileIsRemovedOrChangedElsewhere() {
        val dir = Files.createTempDirectory("skystats2").toFile()
        try {
            val f = java.io.File(dir, SkyStats.FILE)
            repeat(10) { SkyStats.append(f, "a $it") }
            f.delete()                                                                  // e.g. app data cleared
            SkyStats.append(f, "b 0")
            assertEquals(listOf(WindowStats.CSV_HEADER, "b 0"), f.readLines())
            f.writeText(WindowStats.CSV_HEADER + "\n" + (0 until SkyStats.KEEP).joinToString("\n") { "c $it" } + "\n")
            SkyStats.append(f, "d 0")                                                   // changed elsewhere: recounted
            val lines = f.readLines()
            assertEquals(SkyStats.KEEP + 1, lines.size)
            assertEquals("c 1", lines[1]); assertEquals("d 0", lines.last())
        } finally { dir.deleteRecursively() }
    }

    // W3: recording from the frame loop hands the work to a background thread and returns at once.
    @Test fun recordAsyncWritesInTheBackground() {
        val dir = Files.createTempDirectory("skystats3").toFile()
        try {
            val stats = WindowStats(0L, 10.0, 300, 30.0, 5.0, 8.0, 12.0, 0.0,
                io.github.shanebl030glitch.rbsbweather.scene.Quality.HIGH, false, "keep",
                io.github.shanebl030glitch.rbsbweather.scene.Quality.HIGH)
            SkyStats.recordAsync(stats, dir)
            val f = java.io.File(dir, SkyStats.FILE)
            val until = System.currentTimeMillis() + 5000
            while (System.currentTimeMillis() < until && (!f.exists() || f.readLines().size < 2)) Thread.sleep(10)
            assertEquals(2, f.readLines().size)
            assertEquals(stats.csv(), f.readLines()[1])
        } finally { dir.deleteRecursively() }
    }

    // 1.0.0-rc1 (plan section 3): with the diagnostics off (release builds) nothing is logged, stored or shown.
    @Test fun whenDisabledNothingIsWrittenOrShown() {
        val dir = Files.createTempDirectory("skystats4").toFile()
        val was = SkyStats.enabled
        try {
            SkyStats.enabled = false
            SkyStats.latest.value = null
            val stats = WindowStats(0L, 10.0, 300, 30.0, 5.0, 8.0, 12.0, 0.0,
                io.github.shanebl030glitch.rbsbweather.scene.Quality.HIGH, false, "keep",
                io.github.shanebl030glitch.rbsbweather.scene.Quality.HIGH)
            SkyStats.recordAsync(stats, dir)
            SkyStats.stall(500.0, 3.0, "test")                        // returns quietly
            Thread.sleep(300)                                         // longer than any background write takes
            assertTrue("no timing file", !java.io.File(dir, SkyStats.FILE).exists())
            assertEquals(null, SkyStats.latest.value)                 // no "Sky:" reading for About
            assertEquals(0, dir.listFiles()!!.size)
        } finally { SkyStats.enabled = was; dir.deleteRecursively() }
    }
}
