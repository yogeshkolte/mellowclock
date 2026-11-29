package app.mellowclock.spike

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Plain-View test screen: no Compose needed for a throwaway spike. */
class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var logView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Spike.installSound(this)
        Spike.ensureChannel(this)
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 96, 32, 32) }
        status = TextView(this).apply { textSize = 13f }
        col.addView(status)
        fun button(label: String, action: () -> Unit) =
            col.addView(Button(this).apply { text = label; setOnClickListener { action(); refresh() } })

        button("Ring in 1 minute") { Spike.schedule(this, nextMinute(60)) }
        button("Ring in 3 minutes (time to reboot)") { Spike.schedule(this, nextMinute(180)) }
        button("Ring in 8 hours (Doze test)") { Spike.schedule(this, System.currentTimeMillis() + 8 * 3600_000L) }
        button("Cancel pending alarm") { Spike.cancel(this) }
        button("Toggle FGS type (Q8)") {
            val next = if (Spike.fgsType(this) == "systemExempted") "mediaPlayback" else "systemExempted"
            Spike.prefs(this).edit().putString(Spike.KEY_FGS, next).apply()
            Spike.log(this, "FGS type -> $next")
        }
        button("Toggle player (loop seam)") {
            val next = if (Spike.player(this) == "mediaplayer") "exoplayer" else "mediaplayer"
            Spike.prefs(this).edit().putString(Spike.KEY_PLAYER, next).apply()
            Spike.log(this, "player -> $next")
        }
        button("Delete sound file (missing-file test)") { Spike.soundFile(this).delete(); Spike.log(this, "sound deleted") }
        button("Restore sound file") { Spike.installSound(this); Spike.log(this, "sound restored") }
        button("Full-screen intent settings") {
            startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).setData(android.net.Uri.parse("package:$packageName")))
        }
        button("Notification settings") {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
        button("Share log") {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, Spike.readLog(this)), "Spike log"))
        }
        button("Clear log") { Spike.clearLog(this) }
        logView = TextView(this).apply { textSize = 11f; typeface = android.graphics.Typeface.MONOSPACE }
        col.addView(logView)
        setContentView(ScrollView(this).apply { addView(col) })
        Spike.log(this, "open: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        refresh()
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun nextMinute(atLeastSeconds: Int): Long {
        val t = System.currentTimeMillis() + atLeastSeconds * 1000L
        return t - t % 60_000 + 60_000
    }

    private fun refresh() {
        val nm = getSystemService(NotificationManager::class.java)
        val unlocked = getSystemService(UserManager::class.java).isUserUnlocked
        val pending = Spike.prefs(this).getLong(Spike.KEY_PENDING, 0)
        status.text = buildString {
            appendLine("Pending: ${if (pending > 0) Spike.stamp(pending) else "none"}")
            appendLine("FGS type: ${Spike.fgsType(this@MainActivity)}   Player: ${Spike.player(this@MainActivity)}")
            appendLine("Notifications: ${nm.areNotificationsEnabled()}   Full-screen: ${if (Build.VERSION.SDK_INT >= 34) nm.canUseFullScreenIntent() else "n/a (API 33)"}")
            appendLine("DND alarms allowed: ${nm.consolidatedNotificationPolicy.priorityCategories and android.app.NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS != 0}")
            appendLine("Sound file present: ${Spike.soundFile(this@MainActivity).exists()}   User unlocked: $unlocked")
        }
        logView.text = Spike.readLog(this).lines().takeLast(60).reversed().joinToString("\n")
    }
}

/** Full-screen ringing screen, shown over the lock screen. */
class AlarmActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Spike.log(this, "AlarmActivity shown (full-screen intent)")
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        col.addView(TextView(this).apply { text = "Spike alarm"; textSize = 32f; gravity = Gravity.CENTER })
        col.addView(Button(this).apply {
            text = "Dismiss"
            setOnClickListener {
                startService(Intent(this@AlarmActivity, AlarmService::class.java).setAction(Spike.ACTION_DISMISS))
                finish()
            }
        })
        setContentView(col)
    }
}
