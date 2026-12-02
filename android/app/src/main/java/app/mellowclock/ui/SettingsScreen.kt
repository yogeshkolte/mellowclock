package app.mellowclock.ui

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.mellowclock.R
import app.mellowclock.diagnostics.Health

/**
 * Settings (design file 60, matching iOS file 37): health-check warnings with a button to the
 * system setting for each, the volume note, and the style and colour theme.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onTheme: () -> Unit) {
    val context = LocalContext.current
    var health by remember { mutableStateOf(Health.check(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { health = Health.check(context) }
    val pkg = context.packageName

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.settings)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.settings_alarms), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            if (health.allGood) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.health_ok)) },
                    leadingContent = { Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) },
                )
            }
            if (!health.notificationsEnabled) {
                Warning(stringResource(R.string.health_notifications)) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
                }
            }
            if (health.fullScreenAllowed == false && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                Warning(stringResource(R.string.health_full_screen)) {
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, "package:$pkg".toUri())
                }
            }
            if (health.dndBlocksAlarms) {
                Warning(stringResource(R.string.health_dnd)) { Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS) }
            }
            if (health.batteryOptimized == true) {
                Warning(stringResource(R.string.health_battery)) { Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) }
            }
            Text(stringResource(R.string.settings_volume), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()
            Text(stringResource(R.string.settings_look), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            ListItem(
                headlineContent = { Text(stringResource(R.string.theme)) },
                supportingContent = {
                    Text(stringResource(R.string.theme_summary, stringResource(ThemePrefs.style(context).value.shortLabel),
                        stringResource(ThemePrefs.current(context).value.label)))
                },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                modifier = Modifier.clickable(onClick = onTheme),
            )
        }
    }
}

@Composable
private fun Warning(text: String, intent: () -> Intent) {
    val context = LocalContext.current
    Banner(text)
    OutlinedButton(onClick = {
        runCatching { context.startActivity(intent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }) { Text(stringResource(R.string.open_settings)) }
}
