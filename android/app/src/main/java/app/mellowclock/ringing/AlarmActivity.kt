package app.mellowclock.ringing

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mellowclock.R
import app.mellowclock.ui.AlarmText
import app.mellowclock.ui.Banner
import app.mellowclock.ui.ClockText
import app.mellowclock.ui.MellowTheme
import kotlinx.coroutines.delay
import java.time.Instant

/**
 * The full-screen alarm screen (design file 57): the time, the label, the fade progress,
 * "Stops by itself at <time>" and Dismiss, or the error when the sound is missing. Back does not
 * dismiss. It closes itself when the service stops.
 */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })
        setContent { MellowTheme { RingingScreen(onGone = ::finish) } }
    }
}

@Composable
private fun RingingScreen(onGone: () -> Unit) {
    val context = LocalContext.current
    val ringing by RingingState.current.collectAsStateWithLifecycle()
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(250)
            value = System.currentTimeMillis()
        }
    }
    val r = ringing
    var seen by remember { mutableStateOf(false) }
    if (r != null) seen = true
    // The screen can open just before the service publishes the alarm, so an empty state only
    // closes it at once after an alarm was shown.
    LaunchedEffect(r == null) {
        if (r == null) {
            if (!seen) delay(3_000)
            onGone()
        }
    }
    if (r == null) return
    val rampMs = 24_000f
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(AlarmText.clock(context, Instant.ofEpochMilli(now)), style = ClockText.hero, textAlign = TextAlign.Center)
            Text(r.label, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(24.dp))
            if (r.error != null) {
                Banner(r.error)
            } else {
                Text(r.soundName, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { ((now - r.scheduledAtMs) / rampMs).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(0.6f),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.stops_by_itself_at, AlarmText.clock(context, Instant.ofEpochMilli(r.autoStopAtMs))),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(48.dp))
            Button(
                onClick = { context.startService(AlarmService.dismissIntent(context, r.alarmId)) },
                modifier = Modifier.fillMaxWidth().height(72.dp),
            ) { Text(stringResource(R.string.dismiss), style = MaterialTheme.typography.titleLarge) }
        }
    }
}
