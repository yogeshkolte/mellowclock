package app.mellowclock.ringing

import android.os.Handler
import android.os.Looper
import app.mellowclock.sounds.FadeSpec

/** Something with a volume, so tests don't need a real player. */
fun interface VolumeTarget {
    fun setVolume(volume: Float)
}

/** Runs a task repeatedly; cancelled through the returned handle. */
fun interface Ticker {
    fun every(periodMs: Long, task: () -> Unit): () -> Unit
}

class HandlerTicker(looper: Looper) : Ticker {
    private val handler = Handler(looper)
    override fun every(periodMs: Long, task: () -> Unit): () -> Unit {
        var cancelled = false
        val r = object : Runnable {
            override fun run() {
                if (cancelled) return
                task()
                // The task may have cancelled itself (the fade ends at 24 s); removeCallbacks can't
                // remove a runnable that is running, so check again before posting the next step.
                if (!cancelled) handler.postDelayed(this, periodMs)
            }
        }
        handler.post(r)
        return {
            cancelled = true
            handler.removeCallbacks(r)
        }
    }
}

/**
 * The live fade (design file 56). Every 50 ms it sets the player's volume from the Fade Spec
 * formula for the time since the scheduled alarm time, so a late start begins at the right
 * point on the curve. Steps are at most 0.05 dB apart. After the ramp the volume is 1.0 and
 * the stepping stops.
 */
class FadeShaper(private val spec: FadeSpec, private val ticker: Ticker, private val clockMs: () -> Long) {
    private var cancel: (() -> Unit)? = null

    val isRunning: Boolean get() = cancel != null

    fun start(player: VolumeTarget, scheduledAtMs: Long) {
        stop()
        cancel = ticker.every(STEP_MS) {
            val elapsed = clockMs() - scheduledAtMs
            player.setVolume(volumeAt(spec, elapsed))
            if (elapsed >= (spec.rampSeconds * 1000).toLong()) stop()
        }
    }

    fun stop() {
        cancel?.invoke()
        cancel = null
    }

    companion object {
        const val STEP_MS = 50L

        /** The player volume (amplitude) [elapsedMs] after the alarm time; 1.0 once the ramp ends. */
        fun volumeAt(spec: FadeSpec, elapsedMs: Long): Float = spec.amplitude(elapsedMs / 1000.0).toFloat()
    }
}
