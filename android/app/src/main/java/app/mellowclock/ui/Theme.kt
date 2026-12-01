package app.mellowclock.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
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

/** Colour tokens from the MellowClock design system ("Still water": calm teal with a soft sky-blue accent), the same as iOS. */
private val Dark = darkColorScheme(
    primary = Color(0xFF8FD0CF), onPrimary = Color(0xFF003738),
    primaryContainer = Color(0xFF1F5558), onPrimaryContainer = Color(0xFFBFE4E3),
    secondary = Color(0xFFB0CCCD), secondaryContainer = Color(0xFF345053), onSecondaryContainer = Color(0xFFCCE8E9),
    tertiary = Color(0xFFAEC6F5), tertiaryContainer = Color(0xFF2F4775), onTertiaryContainer = Color(0xFFD6E3FF),
    error = Color(0xFFFFB4AB), errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    surface = Color(0xFF14272A), background = Color(0xFF14272A), onSurface = Color(0xFFDDE8E8), onBackground = Color(0xFFDDE8E8),
    surfaceContainerLow = Color(0xFF1C3235), surfaceContainerHigh = Color(0xFF243A3D),
    surfaceContainerHighest = Color(0xFF2E4447), onSurfaceVariant = Color(0xFFBEC8C8),
    outline = Color(0xFF8A9A9B), outlineVariant = Color(0xFF3E5355),
)

private val Light = lightColorScheme(
    primary = Color(0xFF2F6F72), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFBFE4E3), onPrimaryContainer = Color(0xFF002022),
    secondary = Color(0xFF4A6365), secondaryContainer = Color(0xFFCCE8E9), onSecondaryContainer = Color(0xFF051F21),
    tertiary = Color(0xFF4A6592), tertiaryContainer = Color(0xFFD6E3FF), onTertiaryContainer = Color(0xFF0A1D3F),
    error = Color(0xFFBA1A1A), errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    surface = Color(0xFFF5F9F9), background = Color(0xFFF5F9F9), onSurface = Color(0xFF172324), onBackground = Color(0xFF172324),
    surfaceContainerLow = Color(0xFFEEF4F4), surfaceContainerHigh = Color(0xFFE3EAEA),
    surfaceContainerHighest = Color(0xFFDDE4E4), onSurfaceVariant = Color(0xFF3F4949),
    outline = Color(0xFF6F7979), outlineVariant = Color(0xFFBEC8C8),
)

/** The clock sizes from the design system; the rest is the Material 3 type scale (Roboto). */
object ClockText {
    val card = TextStyle(fontSize = 45.sp, fontWeight = FontWeight.Light)
    val hero = TextStyle(fontSize = 96.sp, fontWeight = FontWeight.ExtraLight)
}

@Composable
fun MellowTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Typography(), content = content)
}

/** Shared text for the alarm list, editor and alarm screen. */
object AlarmText {
    /** "7:00" and "AM", or "07:00" and null in 24-hour format. */
    fun time(context: Context, hour: Int, minute: Int): Pair<String, String?> {
        val t = LocalTime.of(hour, minute)
        if (DateFormat.is24HourFormat(context)) return t.format(DateTimeFormatter.ofPattern("HH:mm")) to null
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
