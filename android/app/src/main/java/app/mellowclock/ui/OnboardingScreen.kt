package app.mellowclock.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.mellowclock.AppGraph
import app.mellowclock.R
import java.time.Instant

/**
 * First run (design file 60, matching iOS file 37): explains the quiet start and the volume,
 * asks for notification permission, and offers a test alarm in about a minute.
 */
@Composable
fun OnboardingDialog(graph: AppGraph, onDone: () -> Unit) {
    val context = LocalContext.current
    var asked by remember { mutableStateOf(false) }
    var testAt by remember { mutableStateOf<Instant?>(null) }
    var testFailed by remember { mutableStateOf(false) }
    var testAfterAsk by remember { mutableStateOf(false) }

    fun scheduleTest() {
        testAt = graph.repository.scheduleTestAlarm()
        testFailed = testAt == null
    }

    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        asked = true
        if (testAfterAsk) scheduleTest() else if (testAt == null) onDone()
    }

    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        icon = { Icon(Icons.Filled.Notifications, null, tint = MaterialTheme.colorScheme.tertiary) },
        title = { Text(stringResource(R.string.onboarding_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.onboarding_fade))
                Text(stringResource(R.string.onboarding_volume))
                Text(stringResource(R.string.onboarding_notifications))
                testAt?.let { Text(stringResource(R.string.test_set, AlarmText.clock(context, it)), color = MaterialTheme.colorScheme.tertiary) }
                if (testFailed) Text(stringResource(R.string.test_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = {
                if (notificationsEnabled(context) || asked) scheduleTest()
                else {
                    testAfterAsk = true
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }) { Text(stringResource(R.string.test_in_minute)) }
        },
        confirmButton = {
            Button(onClick = {
                if (asked || notificationsEnabled(context)) onDone()
                else {
                    testAfterAsk = false
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }) { Text(stringResource(if (asked || notificationsEnabled(context)) R.string.done else R.string.allow_notifications)) }
        },
    )
}
