package app.mellowclock.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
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

/** The theme picked in Settings, saved on this phone. Colours for every theme are in Themes.kt. */
object ThemePrefs {
    private const val KEY = "theme"
    private var state: MutableState<AppTheme>? = null

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("ui", Context.MODE_PRIVATE)

    /** The current theme. Reading it in a composable recolours the screen when it changes. */
    fun current(context: Context): MutableState<AppTheme> =
        state ?: mutableStateOf(AppTheme.fromKey(prefs(context).getString(KEY, null))).also { state = it }

    fun set(context: Context, theme: AppTheme) {
        prefs(context).edit { putString(KEY, theme.key) }
        current(context).value = theme
    }
}

/** The clock sizes from the design system; the rest is the Material 3 type scale (Roboto). */
object ClockText {
    val card = TextStyle(fontSize = 45.sp, fontWeight = FontWeight.Light)
    val hero = TextStyle(fontSize = 96.sp, fontWeight = FontWeight.ExtraLight)
}

@Composable
fun MellowTheme(content: @Composable () -> Unit) {
    val theme = ThemePrefs.current(LocalContext.current).value
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) theme.dark else theme.light, typography = Typography(), content = content)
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
