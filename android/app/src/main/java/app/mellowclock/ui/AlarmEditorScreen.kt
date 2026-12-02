package app.mellowclock.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mellowclock.AppGraph
import app.mellowclock.R
import app.mellowclock.model.AlarmRules
import app.mellowclock.model.MellowAlarm
import app.mellowclock.model.Weekday
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/**
 * Add or edit one alarm (design file 60, matching iOS file 35). Saving needs notification
 * permission, because the notification carries the alarm screen and its Dismiss button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditorScreen(graph: AppGraph, original: MellowAlarm, isNew: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val res = LocalResources.current
    val scope = rememberCoroutineScope()
    val file by graph.store.state.collectAsStateWithLifecycle()
    // Always pick the time with AM/PM, even when the phone uses 24-hour time.
    var hour by remember { mutableIntStateOf(original.hour) }
    var minute by remember { mutableIntStateOf(original.minute) }
    var days by remember { mutableStateOf(original.repeatDays) }
    var label by remember { mutableStateOf(original.label ?: "") }
    var soundId by remember { mutableStateOf(original.soundId) }
    var pickingSound by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun save() {
        val draft = original.copy(hour = hour, minute = minute, repeatDays = days, label = label, soundId = soundId)
        scope.launch {
            val text = withContext(Dispatchers.IO) { graph.repository.save(draft) }.message(res)
            if (text == null) onClose() else message = text
        }
    }

    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && notificationsEnabled(context)) save() else message = res.getString(R.string.needs_notifications)
    }

    fun trySave() {
        when {
            notificationsEnabled(context) -> save()
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> message = res.getString(R.string.needs_notifications)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (isNew) R.string.new_alarm else R.string.edit_alarm)) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, stringResource(R.string.close)) } },
                actions = { Button(onClick = ::trySave, Modifier.padding(end = 8.dp)) { Text(stringResource(R.string.save)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.fillMaxWidth().mellowCard().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                WheelTimePicker(hour, minute, onChange = { h, m ->
                    hour = h
                    minute = m
                })
                val now by produceState(Instant.now()) {
                    while (true) {
                        delay(60_000 - System.currentTimeMillis() % 60_000)
                        value = Instant.now()
                    }
                }
                val next = AlarmRules.nextOccurrence(hour, minute, days, now, ZoneId.systemDefault())
                Text(
                    stringResource(R.string.alarm_in, AlarmText.until(context, next, now)) + "\n" + stringResource(R.string.quiet_start),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(Modifier.fillMaxWidth().mellowCard().padding(16.dp)) { RepeatSection(days) { days = it } }
            Column(Modifier.fillMaxWidth().mellowCard().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = label,
                onValueChange = { label = it.take(MellowAlarm.MAX_LABEL_LENGTH) },
                label = { Text(stringResource(R.string.label_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { pickingSound = true },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape), Alignment.Center) {
                    Icon(Icons.Filled.PlayArrow, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.sound), style = MaterialTheme.typography.titleMedium)
                    Text(graph.library.displayName(soundId, file.sounds) ?: soundId, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            }
            if (!isNew) {
                TextButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error)
                    Text(stringResource(R.string.delete_alarm), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }

    if (pickingSound) {
        SoundPickerSheet(graph, soundId, onDismiss = { pickingSound = false }) {
            soundId = it
            pickingSound = false
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            text = { Text(stringResource(R.string.delete_alarm_question)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        withContext(Dispatchers.IO) { graph.repository.deleteAlarm(original.id) }
                        onClose()
                    }
                }) { Text(stringResource(R.string.delete_alarm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    message?.let { MessageDialog(it) { message = null } }
}

fun notificationsEnabled(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

@Composable
private fun RepeatSection(days: List<Weekday>, onChange: (List<Weekday>) -> Unit) {
    val presets = listOf(
        R.string.once to emptySet(), R.string.weekdays to Weekday.weekdays,
        R.string.weekends to Weekday.weekend, R.string.every_day to Weekday.entries.toSet(),
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.repeat), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((name, set) in presets) {
                FilterChip(selected = days.toSet() == set, onClick = { onChange(set.sorted()) }, label = { Text(stringResource(name)) })
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (day in Weekday.entries) {
                val on = day in days
                val colors = MaterialTheme.colorScheme
                val fullName = day.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, LocalConfiguration.current.locales[0])
                Box(
                    Modifier.size(44.dp)
                        .background(if (on) colors.secondaryContainer else colors.surface, CircleShape)
                        .then(if (on) Modifier else Modifier.border(1.dp, colors.outline, CircleShape))
                        .clickable { onChange(if (on) days - day else (days + day).sorted()) }
                        .semantics { contentDescription = fullName; selected = on },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(day.letter, style = MaterialTheme.typography.labelLarge,
                        color = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant)
                }
            }
        }
    }
}
