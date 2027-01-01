package io.github.joynix28.browser.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.ToolbarButton
import io.github.joynix28.browser.settings.ToolbarLook
import kotlin.math.roundToInt

/** A few choices next to each other, of which one is chosen. */
@Composable
fun <T> ChoiceChips(
    title: String,
    choices: List<T>,
    chosen: T,
    label: @Composable (T) -> String,
    onChoose: (T) -> Unit,
    icon: (T) -> Int? = { null },
) = Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
    Text(title, style = MaterialTheme.typography.bodyLarge)
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { choice ->
            val isChosen = choice == chosen
            FilterChip(
                selected = isChosen,
                onClick = { onChoose(choice) },
                label = { Text(label(choice)) },
                leadingIcon = (if (isChosen) R.drawable.ic_check else icon(choice))?.let { drawable ->
                    { BrowserIcon(drawable, null, Modifier.size(FilterChipDefaults.IconSize)) }
                },
            )
        }
    }
}

/** @param onChange is told of every step, as the preview shows each of them. */
@Composable
fun StepSlider(title: String, value: Int, range: IntRange, step: Int, label: String, onChange: (Int) -> Unit) {
    val state = remember(range) { SliderState(value.toFloat(), trackRange = range.first.toFloat()..range.last.toFloat()) }
    if (state.value.roundToInt() != value) state.value = value.toFloat()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
        Slider(
            state = state,
            onValueChange = { position ->
                val stepped = (range.first + ((position - range.first) / step).roundToInt() * step).coerceIn(range)
                state.value = stepped.toFloat()
                if (stepped != value) onChange(stepped)
            },
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

/** A color to choose. Without one, it stands for those of the wallpaper or for any color. */
@Composable
fun ColorSwatch(color: Color?, @DrawableRes icon: Int?, label: String, isChosen: Boolean, onClick: () -> Unit) {
    val background = color?.let { Brush.linearGradient(listOf(it, it)) } ?: Brush.sweepGradient(rainbow)
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(if (isChosen) MaterialTheme.colorScheme.onSurface else Color.Transparent)
            .padding(if (isChosen) 3.dp else 0.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(if (isChosen) 2.dp else 4.dp)
            .clip(CircleShape)
            .background(background)
            .selectable(isChosen, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val tint = if ((color ?: Color.Gray).luminance() > 0.5f) Color.Black else Color.White
        (if (isChosen) R.drawable.ic_check else icon)?.let { BrowserIcon(it, null, tint = tint) }
    }
}

private val rainbow = listOf(0f, 60f, 120f, 180f, 240f, 300f, 360f).map { Color.hsv(it, 0.65f, 0.9f) }

/** The buttons on each side of the address, which the user adds, moves and removes. */
@Composable
fun ToolbarButtonsEditor(toolbar: ToolbarLook, onChange: (ToolbarLook) -> Unit) {
    val unused = ToolbarButton.entries - toolbar.buttons.toSet()
    SideEditor(
        title = stringResource(R.string.studio_buttons_before),
        buttons = toolbar.before,
        unused = unused,
        canCross = toolbar.after.size < Look.MAXIMUM_BUTTONS,
        onCross = { onChange(toolbar.copy(before = toolbar.before - it, after = listOf(it) + toolbar.after)) },
        onChange = { onChange(toolbar.copy(before = it)) },
    )
    SideEditor(
        title = stringResource(R.string.studio_buttons_after),
        buttons = toolbar.after,
        unused = unused,
        canCross = toolbar.before.size < Look.MAXIMUM_BUTTONS,
        onCross = { onChange(toolbar.copy(after = toolbar.after - it, before = toolbar.before + it)) },
        onChange = { onChange(toolbar.copy(after = it)) },
    )
}

@Composable
private fun SideEditor(
    title: String,
    buttons: List<ToolbarButton>,
    unused: List<ToolbarButton>,
    canCross: Boolean,
    onCross: (ToolbarButton) -> Unit,
    onChange: (List<ToolbarButton>) -> Unit,
) = Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
    Text(title, style = MaterialTheme.typography.bodyLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        buttons.forEachIndexed { index, button ->
            ButtonChip(
                button = button,
                actions = buildList {
                    if (index > 0) add(R.string.studio_move_left to { onChange(buttons.withSwapped(index, index - 1)) })
                    if (index < buttons.lastIndex) add(R.string.studio_move_right to { onChange(buttons.withSwapped(index, index + 1)) })
                    if (canCross) add(R.string.studio_move_across to { onCross(button) })
                    // Nothing else leads to the settings.
                    if (button != ToolbarButton.Menu) add(R.string.studio_remove to { onChange(buttons - button) })
                },
            )
        }
        if (buttons.size < Look.MAXIMUM_BUTTONS && unused.isNotEmpty()) AddChip(unused) { onChange(buttons + it) }
    }
}

private fun <T> List<T>.withSwapped(first: Int, second: Int): List<T> =
    toMutableList().apply { this[first] = this@withSwapped[second].also { this[second] = this@withSwapped[first] } }

@Composable
private fun ButtonChip(button: ToolbarButton, actions: List<Pair<Int, () -> Unit>>) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        InputChip(
            selected = isOpen,
            onClick = { isOpen = true },
            label = { Text(stringResource(button.label)) },
            leadingIcon = { BrowserIcon(button.icon, null, Modifier.size(InputChipDefaults.IconSize)) },
        )
        DropdownMenu(isOpen, onDismissRequest = { isOpen = false }) {
            actions.forEach { (label, action) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        isOpen = false
                        action()
                    },
                )
            }
        }
    }
}

@Composable
private fun AddChip(unused: List<ToolbarButton>, onAdd: (ToolbarButton) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { isOpen = true },
            label = { Text(stringResource(R.string.studio_add_button)) },
            leadingIcon = { BrowserIcon(R.drawable.ic_add, null, Modifier.size(FilterChipDefaults.IconSize)) },
        )
        DropdownMenu(isOpen, onDismissRequest = { isOpen = false }) {
            unused.forEach { button ->
                DropdownMenuItem(
                    text = { Text(stringResource(button.label)) },
                    leadingIcon = { BrowserIcon(button.icon, null) },
                    onClick = {
                        isOpen = false
                        onAdd(button)
                    },
                )
            }
        }
    }
}
