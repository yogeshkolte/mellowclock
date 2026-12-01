package app.mellowclock.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import app.mellowclock.AppGraph
import app.mellowclock.R
import app.mellowclock.ringing.FadeShaper
import app.mellowclock.ringing.HandlerTicker
import app.mellowclock.sounds.BundledSound

/**
 * The Sound sheet (design file 60, matching iOS file 36). v1.0 lists the bundled sounds only;
 * importing is v1.1 (D3). Previews play once with the fade, at media volume.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundPickerSheet(graph: AppGraph, selected: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val preview = remember { Preview(context, graph) }
    DisposableEffect(Unit) { onDispose { preview.stop() } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text(stringResource(R.string.choose_sound), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            Text(stringResource(R.string.included), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            for (sound in graph.library.bundled) {
                SoundRow(sound, sound.id == selected, preview.playingId == sound.id,
                    onPick = {
                        preview.stop()
                        onPick(sound.id)
                    },
                    onPreview = { if (preview.playingId == sound.id) preview.stop() else preview.play(sound) },
                )
            }
            Text(stringResource(R.string.preview_note), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun SoundRow(sound: BundledSound, isSelected: Boolean, isPlaying: Boolean, onPick: () -> Unit, onPreview: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val subtitle = when (sound.id) {
        "birds" -> stringResource(R.string.sub_birds)
        "ocean" -> stringResource(R.string.sub_ocean)
        "water" -> stringResource(R.string.sub_water)
        "chimes" -> stringResource(R.string.sub_chimes)
        "songbirds" -> stringResource(R.string.sub_songbirds)
        "woodland" -> stringResource(R.string.sub_woodland)
        "beach" -> stringResource(R.string.sub_beach)
        "brook" -> stringResource(R.string.sub_brook)
        "bamboo" -> stringResource(R.string.sub_bamboo)
        "daybreak" -> stringResource(R.string.sub_daybreak)
        "melody" -> stringResource(R.string.sub_melody)
        else -> ""
    }
    Row(
        Modifier.fillMaxWidth().background(if (isSelected) colors.primaryContainer else colors.surfaceContainerLow)
            .clickable(onClick = onPick).semantics { selected = isSelected }.padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val (bg, fg) = when {
            isSelected -> colors.primary to colors.onPrimary
            isPlaying -> colors.tertiaryContainer to colors.onTertiaryContainer
            else -> colors.surfaceContainerHighest to colors.onSurfaceVariant
        }
        Box(Modifier.size(40.dp).background(bg, CircleShape), Alignment.Center) {
            Icon(if (isSelected) Icons.Filled.Check else Icons.Filled.PlayArrow, null, tint = fg)
        }
        Column(Modifier.weight(1f)) {
            Text(sound.displayName, style = MaterialTheme.typography.titleMedium)
            Text(
                when {
                    isPlaying -> stringResource(R.string.playing_preview)
                    isSelected -> stringResource(R.string.sound_selected, subtitle)
                    else -> subtitle
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (isPlaying) colors.tertiary else colors.onSurfaceVariant,
            )
        }
        IconButton(onClick = onPreview, modifier = Modifier.size(48.dp)) {
            Icon(
                if (isPlaying) Icons.Filled.Close else Icons.Filled.PlayArrow,
                if (isPlaying) stringResource(R.string.stop_preview) else stringResource(R.string.preview, sound.displayName),
            )
        }
    }
}

/** Plays one bundled sound once, with the live fade starting now. */
private class Preview(private val context: Context, private val graph: AppGraph) {
    var playingId by mutableStateOf<String?>(null)
        private set
    private var player: ExoPlayer? = null
    private var shaper: FadeShaper? = null

    fun play(sound: BundledSound) {
        stop()
        val attrs = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        val p = ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(attrs, true)
            volume = FadeShaper.volumeAt(graph.spec, 0)
            setMediaItem(MediaItem.fromUri(graph.rawUri(sound.androidRaw)))
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) stop()
                }
            })
            prepare()
            play()
        }
        player = p
        playingId = sound.id
        shaper = FadeShaper(graph.spec, HandlerTicker(p.applicationLooper), System::currentTimeMillis)
            .also { it.start({ v -> p.volume = v }, System.currentTimeMillis()) }
    }

    fun stop() {
        shaper?.stop()
        shaper = null
        player?.release()
        player = null
        playingId = null
    }
}
