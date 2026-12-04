package app.mellowclock.ui

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.core.os.UserManagerCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.mellowclock.R
import app.mellowclock.model.Weekday
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The colour theme and style picked in Settings, saved on this phone. Colours for every theme are in Themes.kt. */
object ThemePrefs {
    private const val KEY = "theme"
    private const val STYLE_KEY = "style"
    private var state: MutableState<AppTheme>? = null
    private var styleState: MutableState<AppStyle>? = null

    private const val FILE = "theme"
    private const val OLD_FILE = "ui"

    /**
     * Device-protected storage, so the alarm screen can read the theme before the phone's first
     * unlock after a restart (credential-protected preferences throw then). Versions up to 1.0.1
     * kept the theme in the credential-protected "ui" file; it is copied over once, when the
     * phone is unlocked.
     */
    private fun prefs(context: Context): SharedPreferences {
        val app = context.applicationContext
        val dp = app.createDeviceProtectedStorageContext().getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (!dp.contains(KEY) && !dp.contains(STYLE_KEY) && UserManagerCompat.isUserUnlocked(app)) {
            val old = app.getSharedPreferences(OLD_FILE, Context.MODE_PRIVATE)
            dp.edit {
                old.getString(KEY, null)?.let { putString(KEY, it) }
                old.getString(STYLE_KEY, null)?.let { putString(STYLE_KEY, it) }
            }
        }
        return dp
    }

    /** Before the first unlock the saved choice may not be copied over yet, so nothing is cached. */
    private fun cacheable(context: Context) = UserManagerCompat.isUserUnlocked(context.applicationContext)

    /** The current theme. Reading it in a composable recolours the screen when it changes. */
    fun current(context: Context): MutableState<AppTheme> =
        state ?: mutableStateOf(AppTheme.fromKey(prefs(context).getString(KEY, null)))
            .also { if (cacheable(context)) state = it }

    fun set(context: Context, theme: AppTheme) {
        prefs(context).edit { putString(KEY, theme.key) }
        current(context).value = theme
    }

    /** The current style. Reading it in a composable restyles the screen when it changes. */
    fun style(context: Context): MutableState<AppStyle> =
        styleState ?: mutableStateOf(AppStyle.fromKey(prefs(context).getString(STYLE_KEY, null)))
            .also { if (cacheable(context)) styleState = it }

    fun setStyle(context: Context, style: AppStyle) {
        prefs(context).edit { putString(STYLE_KEY, style.key) }
        style(context).value = style
    }
}

/** The clock sizes from the design system; the rest is the Material 3 type scale (Roboto). */
object ClockText {
    val card = TextStyle(fontSize = 45.sp, fontWeight = FontWeight.Light)
    val hero = TextStyle(fontSize = 96.sp, fontWeight = FontWeight.ExtraLight)
}

/** The colour theme and style around every screen, with the style's background behind it. */
@Composable
fun MellowTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val theme = ThemePrefs.current(context).value
    val style = ThemePrefs.style(context).value
    val dark = style.forcedDark ?: isSystemInDarkTheme()
    val base = if (dark) theme.dark else theme.light
    // Status and navigation bar icons follow the style's mode, not the phone's.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            (view.context as? Activity)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
    }
    CompositionLocalProvider(LocalStyle provides StyleState(style, dark, base)) {
        MaterialTheme(colorScheme = base.styled(style.surfaces(dark)), typography = Typography()) {
            Box(Modifier.fillMaxSize()) {
                StyleBackdrop()
                content()
            }
        }
    }
}

/** Shared text for the alarm list, editor and alarm screen. */
object AlarmText {
    /**
     * "7:00" and "AM". The app always shows 12-hour time with AM/PM, matching the alarm editor,
     * even when the phone uses 24-hour time.
     */
    fun time(context: Context, hour: Int, minute: Int): Pair<String, String?> {
        val t = LocalTime.of(hour, minute)
        val locale = Locale.getDefault()
        return t.format(DateTimeFormatter.ofPattern("h:mm", locale)) to t.format(DateTimeFormatter.ofPattern("a", locale))
    }

    fun clock(context: Context, instant: Instant): String {
        val t = instant.atZone(ZoneId.systemDefault()).toLocalTime()
        val (time, period) = time(context, t.hour, t.minute)
        return if (period == null) time else "$time $period"
    }

    fun repeatSummary(context: Context, days: List<Weekday>): String {
        val set = days.toSet()
        return when {
            set.isEmpty() -> context.getString(R.string.once)
            set.size == 7 -> context.getString(R.string.every_day)
            set == Weekday.weekdays -> context.getString(R.string.weekdays)
            set == Weekday.weekend -> context.getString(R.string.weekends)
            else -> days.sorted().joinToString(", ") { it.shortName }
        }
    }

    /** "8 h 15 min" from [now] until [at], rounded up to the minute. */
    fun until(context: Context, at: Instant, now: Instant): String {
        val minutes = maxOf(0L, (at.toEpochMilli() - now.toEpochMilli() + 59_999) / 60_000).toInt()
        val d = minutes / 1440
        val h = (minutes % 1440) / 60
        val m = minutes % 60
        return when {
            d > 0 -> context.getString(R.string.until_days, d, h)
            h > 0 -> context.getString(R.string.until_hours, h, m)
            else -> context.getString(R.string.until_minutes, m)
        }
    }

    fun dayAndTime(context: Context, at: Instant): String {
        val day = at.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault()))
        return "$day ${clock(context, at)}"
    }
}
