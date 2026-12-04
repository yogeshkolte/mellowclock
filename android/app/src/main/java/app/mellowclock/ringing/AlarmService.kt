package app.mellowclock.ringing

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import app.mellowclock.AlarmRepository
import app.mellowclock.R
import app.mellowclock.ui.AlarmText
import app.mellowclock.diagnostics.EventLog
import app.mellowclock.graph
import app.mellowclock.model.AlarmState
import app.mellowclock.model.Timestamps
import app.mellowclock.scheduling.AndroidAlarmScheduler
import app.mellowclock.sounds.PlaybackSource
import app.mellowclock.sounds.SoundAvailability
import app.mellowclock.sounds.SoundLibrary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

/** What is ringing now, for the alarm screen and the alarm list's Dismiss bar. */
data class Ringing(
    val alarmId: UUID,
    val label: String,
    val soundName: String,
    val scheduledAtMs: Long,
    val autoStopAtMs: Long,
    /** Set when the sound is missing: the error is shown and no sound plays. */
    val error: String? = null,
)

object RingingState {
    internal val mutable = MutableStateFlow<Ringing?>(null)
    val current: StateFlow<Ringing?> = mutable.asStateFlow()
}

/**
 * The ringing foreground service (design file 55): starts in the foreground at once, checks the
 * sound, loops it with ExoPlayer, steps the volume with [FadeShaper], and stops on Dismiss or 3
 * minutes after the scheduled alarm time. It never vibrates and never changes the system volume.
 */
class AlarmService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var player: ExoPlayer? = null
    private var shaper: FadeShaper? = null
    private var focus: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var retry: Runnable? = null
    private val autoStop = Runnable { stop(EventLog.Type.AUTO_STOPPED, "3 minutes after the alarm time") }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.let(AndroidAlarmScheduler::idFrom)
        if (intent?.action == ACTION_DISMISS) {
            stop(EventLog.Type.DISMISSED, "")
            return START_NOT_STICKY
        }
        if (id == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val scheduledAt = intent.getLongExtra(AndroidAlarmScheduler.EXTRA_SCHEDULED_AT, System.currentTimeMillis())
        start(id, scheduledAt)
        // A restarted service gets the alarm and its time back and resumes the curve.
        return START_REDELIVER_INTENT
    }

    private fun start(id: UUID, scheduledAt: Long) {
        val g = graph
        val alarm = runCatching { g.store.load() }.getOrNull()?.alarm(id) ?: g.store.current.alarm(id)
        val label = when {
            alarm != null -> alarm.displayLabel
            id == AlarmRepository.TEST_ALARM_ID -> getString(R.string.test_alarm)
            else -> getString(R.string.alarm)
        }
        val autoStopAt = scheduledAt + AUTO_STOP_MS
        val now = System.currentTimeMillis()
        val ringing = RingingState.current.value
        // Started after its own stop time (a late wake-up or a redelivered start): don't play at all,
        // not even for the moment before the auto-stop runs. A ringing alarm carries on.
        if (now >= autoStopAt) {
            g.log.record(EventLog.Type.AUTO_STOPPED, id, alarm?.soundId, "started after its stop time")
            if (ringing == null) {
                startInForeground(id, label, "")
                stop(EventLog.Type.AUTO_STOPPED, "")
            }
            return
        }
        startInForeground(id, label, getString(R.string.stops_by_itself_at, time(autoStopAt)))

        // A second alarm replaces the one that is ringing. A second start of the same alarm
        // restarts it, so the first player is never left playing.
        if (ringing != null) {
            releasePlayback()
            if (ringing.alarmId != id) g.log.record(EventLog.Type.AUTO_STOPPED, ringing.alarmId, detail = "replaced by another alarm")
        }
        g.log.record(EventLog.Type.FIRED, id, alarm?.soundId,
            "scheduled ${Timestamps.format(Instant.ofEpochMilli(scheduledAt))}, actual ${Instant.ofEpochMilli(now)}")

        val soundId = alarm?.soundId ?: SoundLibrary.DEFAULT_SOUND_ID
        val soundName = g.library.displayName(soundId, g.store.current.sounds) ?: soundId
        RingingState.mutable.value = Ringing(id, label, soundName, scheduledAt, autoStopAt)

        // Held until this alarm's stop time plus a minute, renewed when another alarm takes over.
        val lock = wakeLock ?: getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MellowClock:ringing")
            .apply { setReferenceCounted(false) }
            .also { wakeLock = it }
        lock.acquire((autoStopAt - now).coerceAtLeast(0) + 60_000)
        handler.removeCallbacks(autoStop)
        handler.postAtTime(autoStop, SystemClock.uptimeMillis() + (autoStopAt - now).coerceAtLeast(0))
        playWhenReadable(id, label, soundId, scheduledAt)
    }

    /** Sound check: missing → error, no sound; unreadable → try again every second. */
    private fun playWhenReadable(id: UUID, label: String, soundId: String, scheduledAt: Long) {
        val g = graph
        val sounds = g.store.current.sounds
        when (val availability = g.library.check(soundId, sounds)) {
            SoundAvailability.Available -> play(g.library.playbackSource(soundId, sounds)!!, scheduledAt)
            is SoundAvailability.Unreadable -> {
                g.log.record(EventLog.Type.SOUND_CHECK, id, soundId, "unreadable at ring time: ${availability.why}")
                retry = Runnable { playWhenReadable(id, label, soundId, scheduledAt) }.also { handler.postDelayed(it, 1_000) }
            }
            SoundAvailability.Absent, SoundAvailability.Invalid -> {
                val reason = availability.blockedReason!!
                val name = g.library.displayName(soundId, sounds) ?: soundId
                runCatching {
                    g.store.update { f -> f.copy(alarms = f.alarms.map {
                        if (it.id == id) it.copy(state = AlarmState.Blocked(reason), blockedSoundName = name, nextFireAt = null,
                            updatedAt = Timestamps.truncate(Instant.now())) else it
                    }) }
                }
                g.log.record(EventLog.Type.BLOCKED, id, soundId, reason.code)
                val text = getString(R.string.banner_blocked_missing, label, name)
                RingingState.mutable.value = RingingState.current.value?.copy(error = text)
                getSystemService(NotificationManager::class.java).notify(AlarmNotifications.BLOCKED_ID, AlarmNotifications.blocked(this, text))
            }
        }
    }

    private fun play(source: PlaybackSource, scheduledAt: Long) {
        val uri = when (source) {
            is PlaybackSource.Raw -> graph.rawUri(source.name)
            is PlaybackSource.FileSource -> Uri.fromFile(source.file)
        }
        val attrs = AudioAttributes.Builder().setUsage(C.USAGE_ALARM).setContentType(C.AUDIO_CONTENT_TYPE_SONIFICATION).build()
        val p = ExoPlayer.Builder(this).build().apply {
            // Audio focus is requested below as GAIN_TRANSIENT; ExoPlayer must not manage it.
            setAudioAttributes(attrs, false)
            repeatMode = Player.REPEAT_MODE_ONE
            volume = FadeShaper.volumeAt(graph.spec, System.currentTimeMillis() - scheduledAt)
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
            play()
        }
        player = p
        requestFocus()
        shaper = FadeShaper(graph.spec, HandlerTicker(p.applicationLooper), System::currentTimeMillis)
            .also { it.start({ v -> p.volume = v }, scheduledAt) }
    }

    private fun requestFocus() {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(PlatformAudioAttributes.Builder().setUsage(PlatformAudioAttributes.USAGE_ALARM)
                .setContentType(PlatformAudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .build()
        getSystemService(AudioManager::class.java).requestAudioFocus(req)
        focus = req
    }

    private fun startInForeground(id: UUID, title: String, text: String) {
        val notification = AlarmNotifications.ringing(this, id, title, text)
        // Android 13 has no service types to declare.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(AlarmNotifications.RINGING_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        } else {
            startForeground(AlarmNotifications.RINGING_ID, notification)
        }
    }

    private fun releasePlayback() {
        retry?.let(handler::removeCallbacks)
        retry = null
        shaper?.stop()
        shaper = null
        player?.release()
        player = null
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
    }

    private fun stop(type: EventLog.Type, detail: String) {
        val ringing = RingingState.current.value
        handler.removeCallbacks(autoStop)
        releasePlayback()
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        RingingState.mutable.value = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        val g = graph
        if (ringing != null) g.log.record(type, ringing.alarmId, detail = detail)
        // Turns a one-time alarm that has rung off.
        g.scope.launch { g.reconciler.run() }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        releasePlayback()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun time(ms: Long) = AlarmText.clock(this, Instant.ofEpochMilli(ms))

    companion object {
        const val ACTION_START = "app.mellowclock.START"
        const val ACTION_DISMISS = "app.mellowclock.DISMISS"
        const val AUTO_STOP_MS = 3 * 60_000L

        fun startIntent(context: Context, id: UUID, scheduledAt: Long): Intent =
            Intent(context, AlarmService::class.java).setAction(ACTION_START).setData(AndroidAlarmScheduler.uri(id))
                .putExtra(AndroidAlarmScheduler.EXTRA_SCHEDULED_AT, scheduledAt)

        fun dismissIntent(context: Context, id: UUID): Intent =
            Intent(context, AlarmService::class.java).setAction(ACTION_DISMISS).setData(AndroidAlarmScheduler.uri(id))
    }
}
