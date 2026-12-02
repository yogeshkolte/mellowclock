package app.mellowclock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mellowclock.AlarmRepository
import app.mellowclock.AppGraph
import app.mellowclock.R
import app.mellowclock.model.AlarmState
import app.mellowclock.model.BlockedReason
import app.mellowclock.model.MellowAlarm
import app.mellowclock.ringing.AlarmService
import app.mellowclock.ringing.RingingState
import app.mellowclock.sounds.SoundLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * The alarm list (design file 60, matching iOS file 34): cards with a switch, error strips for
 * blocked alarms, banners, and the add button. While an alarm rings, a Dismiss bar sits at the
 * top: with notifications revoked, the sound plays with nothing else on screen (Spike 0). Swipe a
 * card left, or press and hold it, to delete it (with a confirmation).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmListScreen(graph: AppGraph, onEdit: (MellowAlarm, Boolean) -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    val res = LocalResources.current
    val scope = rememberCoroutineScope()
    val file by graph.store.state.collectAsStateWithLifecycle()
    val status by graph.reconciler.status.collectAsStateWithLifecycle()
    val ringing by RingingState.current.collectAsStateWithLifecycle()
    var message by remember { mutableStateOf<String?>(null) }
    var pickingSoundFor by remember { mutableStateOf<MellowAlarm?>(null) }
    var soundBackDeclined by remember { mutableStateOf(emptySet<java.util.UUID>()) }
    var deleting by remember { mutableStateOf<MellowAlarm?>(null) }
    val repo = graph.repository

    fun act(block: suspend AlarmRepository.() -> AlarmRepository.Result) {
        scope.launch { message = withContext(Dispatchers.IO) { repo.block() }.message(res) }
    }

    fun open(alarm: MellowAlarm) {
        // A blocked alarm opens the Sound sheet (state table: blocked → armed by picking a sound).
        if (alarm.state is AlarmState.Blocked) pickingSoundFor = alarm else onEdit(alarm, false)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.alarms)) },
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, stringResource(R.string.settings)) }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    // At 50 alarms the button looks disabled and explains why when tapped.
                    if (repo.canAddAlarm) onEdit(MellowAlarm.new(7, 0, SoundLibrary.DEFAULT_SOUND_ID, Instant.now()), true)
                    else message = res.getString(R.string.alarm_limit)
                },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.alpha(if (repo.canAddAlarm) 1f else 0.38f),
            ) { Icon(Icons.Filled.Add, stringResource(R.string.add_alarm)) }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ringing?.let { r ->
                item {
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Notifications, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.ringing_now, r.label), Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onTertiaryContainer)
                        Button(onClick = { context.startService(AlarmService.dismissIntent(context, r.alarmId)) }) {
                            Text(stringResource(R.string.dismiss))
                        }
                    }
                }
            }
            item { NextAlarmLine(file.alarms) }
            if (status.aborted != null) item { Banner(stringResource(R.string.store_unreadable)) }
            items(file.alarms.filter { it.id in status.scheduleFailures }, key = { "f" + it.id }) {
                Banner(stringResource(R.string.banner_schedule_failed, it.displayLabel))
            }
            items(file.alarms.filter { it.state is AlarmState.Blocked }, key = { "b" + it.id }) { a ->
                val name = a.blockedSoundName ?: a.soundId
                Banner(
                    if (a.state.blockedReason == BlockedReason.DELETED) stringResource(R.string.banner_blocked_deleted, a.displayLabel, name)
                    else stringResource(R.string.banner_blocked_missing, a.displayLabel, name),
                )
            }
            if (file.alarms.isEmpty()) item { EmptyState() }
            items(file.alarms, key = { it.id }) { alarm ->
                // Swipe left for Delete; the card springs back and the confirmation decides.
                val swipe = rememberSwipeToDismissBoxState()
                SwipeToDismissBox(
                    state = swipe,
                    enableDismissFromStartToEnd = false,
                    onDismiss = {
                        deleting = alarm
                        scope.launch { swipe.reset() }
                    },
                    // Only while swiping: the glass and aurora cards are see-through.
                    backgroundContent = { if (swipe.dismissDirection == SwipeToDismissBoxValue.EndToStart) DeleteBackground() },
                ) {
                AlarmCard(
                    alarm = alarm,
                    soundName = graph.library.displayName(alarm.soundId, file.sounds) ?: alarm.soundId,
                    onOpen = { open(alarm) },
                    onDelete = { deleting = alarm },
                    onToggle = { on ->
                        if (alarm.state is AlarmState.Blocked) pickingSoundFor = alarm
                        else act { setArmed(alarm.id, on) }
                    },
                )
                }
            }
        }
    }

    pickingSoundFor?.let { alarm ->
        SoundPickerSheet(graph, alarm.soundId, onDismiss = { pickingSoundFor = null }) { soundId ->
            pickingSoundFor = null
            act { save(alarm.copy(soundId = soundId)) }
        }
    }

    val soundBack = file.alarms.firstOrNull { it.id in status.soundBack && it.id !in soundBackDeclined }
    if (soundBack != null && pickingSoundFor == null && message == null) {
        AlertDialog(
            onDismissRequest = { soundBackDeclined = soundBackDeclined + soundBack.id },
            text = { Text(stringResource(R.string.sound_back)) },
            confirmButton = { TextButton(onClick = { act { turnOnAfterSoundBack(soundBack.id) } }) { Text(stringResource(R.string.turn_on)) } },
            dismissButton = {
                TextButton(onClick = { soundBackDeclined = soundBackDeclined + soundBack.id }) { Text(stringResource(R.string.not_now)) }
            },
        )
    }
    deleting?.let { alarm ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            text = { Text(stringResource(R.string.delete_alarm_question)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    act { deleteAlarm(alarm.id) }
                }) { Text(stringResource(R.string.delete_alarm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    message?.let { MessageDialog(it) { message = null } }
}

@Composable
fun MessageDialog(text: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
    )
}

@Composable
private fun NextAlarmLine(alarms: List<MellowAlarm>) {
    val context = LocalContext.current
    val now by produceState(Instant.now()) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            value = Instant.now()
        }
    }
    val next = alarms.filter { it.state == AlarmState.Armed }.mapNotNull { it.nextFireAt }.filter { it.isAfter(now) }.minOrNull()
    if (next != null) {
        Text(
            stringResource(R.string.next_alarm, AlarmText.until(context, next, now), AlarmText.dayAndTime(context, next)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
    }
}

@Composable
fun Banner(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Filled.Warning, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
    }
}

/** Shown behind a card as it is swiped left. */
@Composable
private fun DeleteBackground() {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(LocalStyle.current.style.cornerRadius))
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Icon(Icons.Filled.Delete, stringResource(R.string.delete_alarm), tint = MaterialTheme.colorScheme.onErrorContainer)
    }
}

@Composable
private fun EmptyState() {
    Column(Modifier.fillMaxWidth().padding(top = 160.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Filled.Notifications, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.size(8.dp))
        Text(stringResource(R.string.no_alarms), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AlarmCard(alarm: MellowAlarm, soundName: String, onOpen: () -> Unit, onDelete: () -> Unit, onToggle: (Boolean) -> Unit) {
    val context = LocalContext.current
    val on = alarm.state == AlarmState.Armed
    val reason = alarm.state.blockedReason
    val (time, period) = AlarmText.time(context, alarm.hour, alarm.minute)
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    val deleteLabel = stringResource(R.string.delete_alarm)
    // Press and hold for Delete; TalkBack offers it as an action on the card.
    Column(
        Modifier.fillMaxWidth().mellowCard(highlighted = on).clip(RoundedCornerShape(LocalStyle.current.style.cornerRadius))
            .combinedClickable(onClick = onOpen, onLongClick = { menu = true }, onLongClickLabel = deleteLabel)
            .semantics { customActions = listOf(CustomAccessibilityAction(deleteLabel) { onDelete(); true }) }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(deleteLabel, color = colors.error) },
                leadingIcon = { Icon(Icons.Filled.Delete, null, tint = colors.error) },
                onClick = {
                    menu = false
                    onDelete()
                },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                val textColor = if (on || reason != null) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.75f)
                Text(time, style = ClockText.card, color = textColor)
                if (period != null) Text(" $period", style = MaterialTheme.typography.titleMedium, color = textColor,
                    modifier = Modifier.padding(bottom = 8.dp))
            }
            val switchLabel = stringResource(R.string.alarm_switch, listOfNotNull(time, period).joinToString(" "))
            Box(Modifier.alpha(if (reason != null) 0.38f else 1f)) {
                Switch(checked = on, onCheckedChange = onToggle, modifier = Modifier.semantics { contentDescription = switchLabel })
            }
        }
        Text(
            listOfNotNull(AlarmText.repeatSummary(context, alarm.repeatDays), alarm.label, soundName).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        if (reason != null) {
            val name = alarm.blockedSoundName ?: soundName
            Banner(
                if (reason == BlockedReason.DELETED) stringResource(R.string.card_blocked_deleted, name)
                else stringResource(R.string.card_blocked_missing, name),
                Modifier.padding(top = 4.dp),
            )
        }
    }
}
