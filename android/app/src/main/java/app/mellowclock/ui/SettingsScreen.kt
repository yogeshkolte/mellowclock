package app.mellowclock.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.TextButton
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
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.mellowclock.AppGraph
import app.mellowclock.R
import app.mellowclock.diagnostics.Health
import app.mellowclock.sounds.BundledSound
import java.io.File

/**
 * Settings (design file 60, matching iOS file 37): health-check warnings with a button to the
 * system setting for each, the volume note, the colour theme, the diagnostics export and the licences.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(graph: AppGraph, onBack: () -> Unit, onTheme: () -> Unit, onLicences: () -> Unit) {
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
                supportingContent = { Text(stringResource(ThemePrefs.current(context).value.label)) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                modifier = Modifier.clickable(onClick = onTheme),
            )
            HorizontalDivider()
            TextButton(onClick = { exportDiagnostics(context, graph) }) { Text(stringResource(R.string.export_diagnostics)) }
            Text(stringResource(R.string.diagnostics_note), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()
            TextButton(onClick = onLicences) { Text(stringResource(R.string.sound_licences)) }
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

/** Copies the event log to the cache and opens the share sheet. Nothing is sent otherwise. */
private fun exportDiagnostics(context: Context, graph: AppGraph) {
    val dir = File(context.cacheDir, "diagnostics").apply { mkdirs() }
    val out = File(dir, "mellowclock-events.jsonl")
    out.writeText(graph.log.entries().joinToString("\n", postfix = "\n"))
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", out)
    val send = Intent(Intent.ACTION_SEND).setType("application/jsonl").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.export_diagnostics)))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicencesScreen(sounds: List<BundledSound>, onBack: () -> Unit) {
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.sound_licences)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            items(sounds, key = { it.id }) { s ->
                ListItem(
                    headlineContent = { Text(s.displayName) },
                    supportingContent = {
                        Column {
                            Text(s.licence)
                            if (s.source != "PLACEHOLDER") Text(s.source, style = MaterialTheme.typography.bodySmall)
                        }
                    },
                )
            }
        }
    }
}
