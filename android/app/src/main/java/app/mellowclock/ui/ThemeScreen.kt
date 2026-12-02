package app.mellowclock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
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

/**
 * Settings > Theme (matching iOS): the surface style (glass, aurora or clay) and the nature colour
 * themes that tint it. Picking either changes the app straight away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeScreen(library: SoundLibrary, onBack: () -> Unit) {
    val context = LocalContext.current
    val current = ThemePrefs.current(context).value
    val currentStyle = ThemePrefs.style(context).value
    val dark = LocalStyle.current.dark
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.theme)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp,
        )) {
            item { SectionTitle(stringResource(R.string.style)) }
            item {
                Column(Modifier.mellowCard().clip(RoundedCornerShape(currentStyle.cornerRadius)).selectableGroup()) {
                    for (style in AppStyle.entries) {
                        ListItem(
                            modifier = Modifier.selectable(style == currentStyle, role = Role.RadioButton) { ThemePrefs.setStyle(context, style) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { StylePreview(style, current) },
                            headlineContent = { Text(stringResource(style.label)) },
                            supportingContent = { Text(stringResource(style.blurb)) },
                            trailingContent = { RadioButton(selected = style == currentStyle, onClick = null) },
                        )
                    }
                }
            }
            item { SectionTitle(stringResource(R.string.colour)) }
            item {
                Column(Modifier.mellowCard().clip(RoundedCornerShape(currentStyle.cornerRadius)).selectableGroup()) {
                    for (theme in AppTheme.entries) {
                        val sound = theme.soundId?.let { library.bundledSound(it)?.displayName }
                        ListItem(
                            modifier = Modifier.selectable(theme == current, role = Role.RadioButton) { ThemePrefs.set(context, theme) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Swatch(if (dark) theme.dark else theme.light) },
                            headlineContent = { Text(stringResource(theme.label)) },
                            supportingContent = sound?.let { { Text(stringResource(R.string.theme_made_for, it)) } },
                            trailingContent = { RadioButton(selected = theme == current, onClick = null) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp))
}

/** A small picture of a style: its background with one card on it. */
@Composable
private fun StylePreview(style: AppStyle, theme: AppTheme) {
    val dark = style.forcedDark ?: LocalStyle.current.dark
    val colors = if (dark) theme.dark else theme.light
    val s = style.surfaces(dark)
    val shape = RoundedCornerShape(10.dp)
    Box(Modifier.size(44.dp).clip(shape).background(s.base ?: colors.surface).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        contentAlignment = Alignment.Center) {
        style.backdrop(dark)?.let { Image(painterResource(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        val card = RoundedCornerShape(5.dp)
        Box(
            Modifier.size(30.dp, 14.dp).background(s.card ?: colors.surfaceContainerLow, card)
                .border(1.dp, s.stroke ?: colors.primary.copy(alpha = 0.6f), card),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(Modifier.padding(end = 4.dp).size(9.dp, 5.dp).background(colors.primary, CircleShape))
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
