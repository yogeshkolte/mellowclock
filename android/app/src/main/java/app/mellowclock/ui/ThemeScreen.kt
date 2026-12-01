package app.mellowclock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.mellowclock.R
import app.mellowclock.sounds.SoundLibrary

/** Settings > Theme (matching iOS): the nature colour themes. Picking one recolours the app straight away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeScreen(library: SoundLibrary, onBack: () -> Unit) {
    val context = LocalContext.current
    val current = ThemePrefs.current(context).value
    val dark = isSystemInDarkTheme()
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.theme)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().selectableGroup(), contentPadding = padding) {
            items(AppTheme.entries, key = { it.key }) { theme ->
                val selected = theme == current
                val sound = theme.soundId?.let { library.bundledSound(it)?.displayName }
                ListItem(
                    modifier = Modifier.selectable(selected, role = Role.RadioButton) { ThemePrefs.set(context, theme) },
                    leadingContent = { Swatch(if (dark) theme.dark else theme.light) },
                    headlineContent = { Text(stringResource(theme.label)) },
                    supportingContent = sound?.let { { Text(stringResource(R.string.theme_made_for, it)) } },
                    trailingContent = { RadioButton(selected = selected, onClick = null) },
                )
            }
        }
    }
}

/** The theme's background with its main and accent colours on top. */
@Composable
private fun Swatch(colors: ColorScheme) {
    Box(
        Modifier.size(44.dp).background(colors.surface, CircleShape).border(1.dp, colors.outlineVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
            Box(Modifier.size(18.dp).background(colors.primary, CircleShape))
            Box(Modifier.size(18.dp).background(colors.tertiary, CircleShape))
        }
    }
}
