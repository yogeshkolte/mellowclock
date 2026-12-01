package app.mellowclock.ui

import android.content.Context
import android.content.res.Resources
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.mellowclock.AlarmRepository
import app.mellowclock.R
import app.mellowclock.graph
import app.mellowclock.model.MellowAlarm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The app's one activity: the alarm list, with the editor, settings, theme and licences on top. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { MellowTheme { MellowRoot() } }
    }
}

private sealed interface Screen {
    data object List : Screen
    data class Editor(val alarm: MellowAlarm, val isNew: Boolean) : Screen
    data object Settings : Screen
    data object Theme : Screen
    data object Licences : Screen
}

@Composable
private fun MellowRoot() {
    val context = LocalContext.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("ui", Context.MODE_PRIVATE) }
    var onboardingDone by rememberSaveable { mutableStateOf(prefs.getBoolean("onboardingDone", false)) }
    var screen by remember { mutableStateOf<Screen>(Screen.List) }

    // Every return to the app runs a Reconciler pass (design: when the Reconciler runs).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch { withContext(Dispatchers.IO) { graph.repository.reconcile() } }
    }

    when (val s = screen) {
        Screen.List -> AlarmListScreen(
            graph = graph,
            onEdit = { alarm, isNew -> screen = Screen.Editor(alarm, isNew) },
            onSettings = { screen = Screen.Settings },
        )
        is Screen.Editor -> {
            BackHandler { screen = Screen.List }
            AlarmEditorScreen(graph, s.alarm, s.isNew, onClose = { screen = Screen.List })
        }
        Screen.Settings -> {
            BackHandler { screen = Screen.List }
            SettingsScreen(graph, onBack = { screen = Screen.List }, onTheme = { screen = Screen.Theme }, onLicences = { screen = Screen.Licences })
        }
        Screen.Theme -> {
            BackHandler { screen = Screen.Settings }
            ThemeScreen(graph.library, onBack = { screen = Screen.Settings })
        }
        Screen.Licences -> {
            BackHandler { screen = Screen.Settings }
            LicencesScreen(graph.library.bundled, onBack = { screen = Screen.Settings })
        }
    }
    if (!onboardingDone) {
        OnboardingDialog(graph) {
            prefs.edit { putBoolean("onboardingDone", true) }
            onboardingDone = true
        }
    }
}

/** The message for an action's result, or null when it worked. */
fun AlarmRepository.Result.message(res: Resources): String? = when (this) {
    AlarmRepository.Result.Done -> null
    is AlarmRepository.Result.Conflict -> res.getString(R.string.conflict, other.displayLabel)
    AlarmRepository.Result.LimitReached -> res.getString(R.string.alarm_limit)
    AlarmRepository.Result.Invalid -> res.getString(R.string.invalid)
    is AlarmRepository.Result.SaveFailed -> res.getString(R.string.save_failed)
}
