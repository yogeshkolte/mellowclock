package app.mellowclock.spike

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.VolumeShaper
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.pow

/**
 * Rings: foreground service (Q8 type), looping player with USAGE_ALARM, fade from
 * -24 dB to 0 dB over 24 s (linear in dB), auto-stop 3 minutes after the scheduled time.
 */
class AlarmService : Service() {
    private companion object { const val POINTS = 16 }
    private var mediaPlayer: MediaPlayer? = null
    private var shaper: VolumeShaper? = null
    private var exo: ExoPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private var scheduled = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == Spike.ACTION_DISMISS) {
            Spike.log(this, "dismissed after ${System.currentTimeMillis() - scheduled} ms")
            stopSelf()
            return START_NOT_STICKY
        }
        scheduled = intent?.getLongExtra(Spike.EXTRA_SCHEDULED, System.currentTimeMillis()) ?: System.currentTimeMillis()
        if (!goForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "spike:ring").apply { acquire(Spike.AUTO_STOP_MS + 60_000) }
        play()
        val stopIn = scheduled + Spike.AUTO_STOP_MS - System.currentTimeMillis()
        handler.postDelayed({
            Spike.log(this, "auto-stopped at scheduled + 3 min")
            stopSelf()
        }, stopIn.coerceAtLeast(0))
        return START_REDELIVER_INTENT
    }

    private fun goForeground(): Boolean {
        Spike.ensureChannel(this)
        val full = PendingIntent.getActivity(
            this, 2, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val dismiss = PendingIntent.getService(
            this, 3, Intent(this, AlarmService::class.java).setAction(Spike.ACTION_DISMISS),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(this, Spike.CHANNEL_ALARM)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Spike alarm")
            .setContentText("Scheduled ${Spike.stamp(scheduled)}")
            .setCategory(Notification.CATEGORY_ALARM)
            .setFullScreenIntent(full, true)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Dismiss", dismiss).build())
            .build()
        val wanted = Spike.fgsType(this)
        val type = if (wanted == "systemExempted") ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
                   else ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        return try {
            startForeground(Spike.NOTIF_ID, n, type)
            Spike.log(this, "Q8: startForeground type=$wanted OK")
            true
        } catch (e: Exception) {
            Spike.log(this, "Q8: startForeground type=$wanted FAILED: $e")
            false
        }
    }

    /**
     * Fade points from the current offset into the ramp (handles a late start).
     * VolumeShaper accepts at most 16 points (found in Spike 0), so 16 points, one
     * every 1.6 s; linear amplitude between dB-exact points stays within 0.1 dB.
     */
    private fun fadePoints(offsetMs: Long): Pair<FloatArray, FloatArray> {
        val rampMs = 24_000f
        val start = offsetMs.coerceIn(0, 24_000).toFloat()
        val times = FloatArray(POINTS) { it / (POINTS - 1f) }
        val vols = FloatArray(POINTS) {
            val t = start + (rampMs - start) * times[it]
            10f.pow(-24f * (1 - t / rampMs) / 20f)
        }
        return times to vols
    }

    private fun play() {
        val offset = System.currentTimeMillis() - scheduled
        val sound = Spike.soundFile(this)
        if (!sound.exists()) {
            Spike.log(this, "sound missing; playing nothing")
            return
        }
        val (times, vols) = fadePoints(offset)
        val remainingMs = (24_000 - offset).coerceAtLeast(1)
        if (Spike.player(this) == "exoplayer") {
            val p = ExoPlayer.Builder(this).build()
            p.setAudioAttributes(
                androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(C.USAGE_ALARM).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false)
            p.repeatMode = Player.REPEAT_MODE_ONE
            p.setMediaItem(MediaItem.fromUri(sound.toURI().toString()))
            p.volume = vols[0]
            p.prepare()
            p.play()
            exo = p
            // ExoPlayer has no VolumeShaper; step the volume every 100 ms instead.
            val t0 = System.currentTimeMillis()
            handler.post(object : Runnable {
                override fun run() {
                    val f = ((System.currentTimeMillis() - t0).toFloat() / remainingMs).coerceIn(0f, 1f)
                    val i = (f * (POINTS - 1)).toInt().coerceAtMost(POINTS - 2)
                    val frac = f * (POINTS - 1) - i
                    p.volume = vols[i] + (vols[i + 1] - vols[i]) * frac
                    if (f < 1f) handler.postDelayed(this, 100)
                }
            })
            Spike.log(this, "playing ExoPlayer looping, fade offset ${offset} ms")
        } else {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            mp.setDataSource(sound.path)
            mp.isLooping = true
            mp.prepare()
            val cfg = VolumeShaper.Configuration.Builder()
                .setDuration(remainingMs)
                .setCurve(times, vols)
                .setInterpolatorType(VolumeShaper.Configuration.INTERPOLATOR_TYPE_LINEAR)
                .build()
            shaper = mp.createVolumeShaper(cfg).also { it.apply(VolumeShaper.Operation.PLAY) }
            mp.start()
            mediaPlayer = mp
            Spike.log(this, "playing MediaPlayer looping + VolumeShaper, fade offset ${offset} ms")
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        shaper?.close()
        mediaPlayer?.release()
        exo?.release()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }
}
