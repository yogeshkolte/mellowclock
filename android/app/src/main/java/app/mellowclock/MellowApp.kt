package app.mellowclock

import android.annotation.SuppressLint
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import app.mellowclock.diagnostics.EventLog
import app.mellowclock.model.MellowAlarm
import app.mellowclock.ringing.AlarmNotifications
import app.mellowclock.scheduling.AndroidAlarmScheduler
import app.mellowclock.scheduling.Reconciler
import app.mellowclock.sounds.BundledSound
import app.mellowclock.sounds.FadeSpec
import app.mellowclock.sounds.SoundLibrary
import app.mellowclock.storage.AlarmStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

class MellowApp : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }

    override fun onCreate() {
        super.onCreate()
        AlarmNotifications.createChannels(this)
    }
}

/**
 * The app's single instances. Everything lives in device-protected storage so receivers, the
 * service and the alarm screen work before first unlock.
 */
class AppGraph(context: Context) {
    private val app = context.applicationContext
    private val dp = app.createDeviceProtectedStorageContext()

    val store = AlarmStore(File(dp.filesDir, "alarms.json"))
    val log = EventLog(File(dp.filesDir, "events.jsonl"))
    val spec = FadeSpec.parse(app.assets.open("fade_spec_v1.json").bufferedReader().readText())
    val library = SoundLibrary(
        BundledSound.parseCatalog(app.assets.open("sound_catalog.json").bufferedReader().readText()),
        ::openRaw,
        File(dp.filesDir, "sounds"),
    )
    val scheduler = AndroidAlarmScheduler(app)
    val reconciler = Reconciler(store, library, scheduler, log, onBlocked = ::notifyBlocked)
    val repository = AlarmRepository(store, library, scheduler, reconciler)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun notifyBlocked(a: MellowAlarm) {
        val text = app.getString(R.string.banner_blocked_missing, a.displayLabel, a.blockedSoundName ?: a.soundId)
        val nm = app.getSystemService(NotificationManager::class.java)
        if (nm.areNotificationsEnabled()) nm.notify(AlarmNotifications.BLOCKED_ID, AlarmNotifications.blocked(app, text))
    }

    // Raw resource names come from sound_catalog.json, so they are looked up by name.
    @SuppressLint("DiscouragedApi")
    fun rawId(name: String): Int = app.resources.getIdentifier(name, "raw", app.packageName)

    /** The `android.resource://` URI ExoPlayer plays a raw resource from. */
    fun rawUri(name: String): Uri = "android.resource://${app.packageName}/${rawId(name)}".toUri()

    private fun openRaw(name: String) = rawId(name).takeIf { it != 0 }?.let { app.resources.openRawResource(it) }
}

val Context.graph: AppGraph get() = (applicationContext as MellowApp).graph
