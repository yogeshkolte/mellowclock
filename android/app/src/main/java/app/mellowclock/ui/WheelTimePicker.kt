package app.mellowclock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.mellowclock.R
import kotlinx.coroutines.launch
import java.text.DateFormatSymbols
import kotlin.math.abs

/** Rows shown in each wheel; the middle one is the selected value. */
private const val VISIBLE_ROWS = 5
private const val SIDE_ROWS = VISIBLE_ROWS / 2

/** How many copies of a wrapping wheel's values the list holds, so it feels endless. */
private const val LOOPS = 2_000

/**
 * The alarm time picker: hour (1–12), minute and AM/PM wheels, like the iOS wheel picker.
 * The hour and minute wheels wrap round. [onChange] gets the time as a 24-hour hour and a minute.
 */
@Composable
fun WheelTimePicker(hour: Int, minute: Int, onChange: (hour: Int, minute: Int) -> Unit, modifier: Modifier = Modifier) {
    val res = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val amPm = remember(locale) { DateFormatSymbols.getInstance(locale).amPmStrings }
    val currentOnChange by rememberUpdatedState(onChange)
    // Hour index 0 shows "12", so the 24-hour hour is hourIndex + 12 * pmIndex.
    var hourIndex by remember { mutableIntStateOf(hour % 12) }
    var minuteValue by remember { mutableIntStateOf(minute) }
    var pmIndex by remember { mutableIntStateOf(if (hour >= 12) 1 else 0) }
    fun emit() = currentOnChange(hourIndex + 12 * pmIndex, minuteValue)

    val style = MaterialTheme.typography.headlineMedium
    val density = LocalDensity.current
    // Rows grow with the font size, so large text is never clipped.
    val row = with(density) { maxOf(48.dp, (style.lineHeight * 1.5f).toDp()) }
    val colors = MaterialTheme.colorScheme

    Box(modifier.height(row * VISIBLE_ROWS), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(row).background(colors.surfaceContainerHigh, RoundedCornerShape(12.dp)))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Wheel(12, hourIndex, looping = true, row, row * 1.4f, res.getString(R.string.wheel_hour),
                text = { if (it == 0) "12" else it.toString() }) { hourIndex = it; emit() }
            Wheel(60, minuteValue, looping = true, row, row * 1.4f, res.getString(R.string.wheel_minute),
                text = { it.toString().padStart(2, '0') }) { minuteValue = it; emit() }
            Wheel(2, pmIndex, looping = false, row, row * 1.8f, res.getString(R.string.wheel_am_pm),
                text = { amPm[it] }) { pmIndex = it; emit() }
        }
    }
}

@Composable
private fun Wheel(
    count: Int,
    initial: Int,
    looping: Boolean,
    row: Dp,
    width: Dp,
    description: String,
    text: (Int) -> String,
    onSelect: (Int) -> Unit,
) {
    val res = LocalResources.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val currentOnSelect by rememberUpdatedState(onSelect)
    // A wrapping wheel repeats its values many times and starts in the middle. A fixed wheel has
    // blank rows before and after, so its first and last values can reach the centre.
    val total = if (looping) count * LOOPS else count + 2 * SIDE_ROWS
    val startCentre = if (looping) count * (LOOPS / 2) + initial else initial + SIDE_ROWS
    val state = rememberLazyListState(initialFirstVisibleItemIndex = startCentre - SIDE_ROWS)
    fun valueAt(index: Int) = if (looping) index % count else (index - SIDE_ROWS).coerceIn(0, count - 1)
    fun isValue(index: Int) = looping || index - SIDE_ROWS in 0 until count

    val centre by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.filter { isValue(it.index) }
                .minByOrNull { abs(it.offset + it.size / 2 - mid) }?.index ?: startCentre
        }
    }
    LaunchedEffect(state) {
        var first = true
        snapshotFlow { valueAt(centre) }.collect { value ->
            if (!first) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            first = false
            currentOnSelect(value)
        }
    }
    fun scrollTo(index: Int) {
        scope.launch { state.animateScrollToItem((index - SIDE_ROWS).coerceAtLeast(0)) }
    }
    val value = valueAt(centre)

    LazyColumn(
        state = state,
        flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Center),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(width).height(row * VISIBLE_ROWS).clearAndSetSemantics {
            contentDescription = description
            stateDescription = text(value)
            customActions = listOfNotNull(
                if (looping || value < count - 1) CustomAccessibilityAction(res.getString(R.string.wheel_next)) { scrollTo(centre + 1); true } else null,
                if (looping || value > 0) CustomAccessibilityAction(res.getString(R.string.wheel_previous)) { scrollTo(centre - 1); true } else null,
            )
        },
    ) {
        items(total) { index ->
            Box(
                Modifier.fillMaxWidth().height(row).clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = isValue(index),
                ) { scrollTo(index) },
                contentAlignment = Alignment.Center,
            ) {
                if (isValue(index)) {
                    val distance = abs(index - centre)
                    Text(
                        text(valueAt(index)),
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (distance == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.alpha(
                            when (distance) {
                                0 -> 1f
                                1 -> 0.6f
                                else -> 0.3f
                            },
                        ),
                    )
                }
            }
        }
    }
}
