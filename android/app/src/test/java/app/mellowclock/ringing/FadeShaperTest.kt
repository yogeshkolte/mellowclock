package app.mellowclock.ringing

import app.mellowclock.T
import app.mellowclock.sounds.FadeSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.log10

/** PAR-03 on Android: `volumeAt` against `spec/golden/fade_gain_v1.csv`. */
class FadeShaperTest {
    private val spec = FadeSpec.parse(File(T.specDir, "fade_spec_v1.json").readText())

    private fun db(v: Float) = 20 * log10(v.toDouble())

    @Test fun volumeMatchesGoldenWithinHalfDb() {
        val rows = File(T.specDir, "golden/fade_gain_v1.csv").readLines().drop(1).filter { it.isNotBlank() }
        assertTrue(rows.size > 40)
        for (row in rows) {
            val (t, gain) = row.split(",").let { it[0].toDouble() to it[1].toDouble() }
            val v = FadeShaper.volumeAt(spec, (t * 1000).toLong())
            assertTrue("t=$t: ${db(v)} vs $gain", abs(db(v) - gain) <= 0.5)
        }
    }

    @Test fun lateStartsBeginAtTheRightPoint() {
        assertEquals(-24.0, db(FadeShaper.volumeAt(spec, 0)), 0.01)
        assertEquals(-14.0, db(FadeShaper.volumeAt(spec, 10_000)), 0.01)
        assertEquals(-0.1, db(FadeShaper.volumeAt(spec, 23_900)), 0.01)
        assertEquals(1f, FadeShaper.volumeAt(spec, 24_000))
        assertEquals(1f, FadeShaper.volumeAt(spec, 90_000))
        // Before the alarm time (clock skew) it stays at the floor.
        assertEquals(-24.0, db(FadeShaper.volumeAt(spec, -500)), 0.01)
    }

    /** A ticker driven by hand, with a clock it advances. */
    private class ManualTicker : Ticker {
        var task: (() -> Unit)? = null
        var period = 0L
        override fun every(periodMs: Long, task: () -> Unit): () -> Unit {
            period = periodMs
            this.task = task
            return { this.task = null }
        }
    }

    @Test fun stepsEvery50MsAndStopsAt24Seconds() {
        val ticker = ManualTicker()
        var clock = 1_000_000L
        val volumes = mutableListOf<Float>()
        val shaper = FadeShaper(spec, ticker) { clock }
        shaper.start({ volumes += it }, scheduledAtMs = clock)
        assertEquals(50L, ticker.period)
        assertTrue(shaper.isRunning)
        while (ticker.task != null) {
            ticker.task!!.invoke()
            clock += 50
        }
        assertFalse(shaper.isRunning)
        assertEquals(481, volumes.size) // 0 ms … 24 000 ms in 50 ms steps
        assertEquals(1f, volumes.last())
        // Each step is at most 0.05 dB louder than the one before.
        volumes.zipWithNext().forEach { (a, b) -> assertTrue(db(b) - db(a) in 0.0..0.0501) }
    }

    @Test fun lateStartJumpsInAndStopCancels() {
        val ticker = ManualTicker()
        val clock = 2_000_000L
        val volumes = mutableListOf<Float>()
        val shaper = FadeShaper(spec, ticker) { clock }
        shaper.start({ volumes += it }, scheduledAtMs = clock - 10_000)
        ticker.task!!.invoke()
        assertEquals(-14.0, db(volumes.single()), 0.01)
        shaper.stop()
        assertFalse(shaper.isRunning)
    }
}
