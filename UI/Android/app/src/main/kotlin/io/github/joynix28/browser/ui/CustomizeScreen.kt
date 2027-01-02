package io.github.joynix28.browser.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import io.github.joynix28.browser.R
import io.github.joynix28.browser.home.LauncherIcon
import io.github.joynix28.browser.settings.Accent
import io.github.joynix28.browser.settings.AppIcon
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.Theme
import io.github.joynix28.browser.settings.ToolbarButton
import io.github.joynix28.browser.settings.ToolbarLayout
import io.github.joynix28.browser.settings.ToolbarPosition
import io.github.joynix28.browser.ui.theme.colorOfWallpaper

/** How the browser looks, and what the fingers do in it. */
@Composable
fun CustomizeScreen(settings: BrowserSettings, actions: SettingsActions) {
    val context = LocalContext.current
    val look = settings.look
    var isPickingColor by rememberSaveable { mutableStateOf(false) }
    fun change(change: (Look) -> Look) = actions.change { it.copy(look = change(it.look)) }

    ListPage(stringResource(R.string.settings_customize), actions::goBack, Modifier.testTag("customize")) {
        item { SectionTitle(stringResource(R.string.customize_theme)) }
        items(Theme.entries) { theme ->
            val label = when (theme) {
                Theme.Light -> R.string.theme_light
                Theme.Dark -> R.string.theme_dark
                Theme.System -> R.string.theme_system
            }
            RadioRow(
                stringResource(label),
                settings.theme == theme,
                { actions.change { it.copy(theme = theme) } },
                Modifier.testTag("theme_${theme.name}"),
            )
        }
        item { SwitchRow(stringResource(R.string.customize_black), look.isBlack, { isOn -> change { it.copy(isBlack = isOn) } }) }
        item { Separator() }
        item { SectionTitle(stringResource(R.string.customize_color)) }
        item { Colors(look, onChoose = { accent -> change { it.copy(accent = accent) } }, onPick = { isPickingColor = true }) }
        item { Separator() }
        item { SectionTitle(stringResource(R.string.customize_position)) }
        item {
            RadioRow(stringResource(R.string.customize_top), look.toolbarPosition == ToolbarPosition.Top, {
                change { it.copy(toolbarPosition = ToolbarPosition.Top) }
            }, Modifier.testTag("toolbar_top"))
        }
        item {
            RadioRow(stringResource(R.string.customize_bottom), look.toolbarPosition == ToolbarPosition.Bottom, {
                change { it.copy(toolbarPosition = ToolbarPosition.Bottom) }
            }, Modifier.testTag("toolbar_bottom"))
        }
        item { Separator() }
        item { SectionTitle(stringResource(R.string.customize_layout)) }
        item { Layouts(look) { layout -> change { it.copy(toolbarLayout = layout) } } }
        if (look.toolbarLayout == ToolbarLayout.Simple) {
            item { Separator() }
            item { SectionTitle(stringResource(R.string.customize_shortcut)) }
            items(SHORTCUTS) { button ->
                RadioRow(stringResource(button.label), look.shortcut == button, { change { it.copy(shortcut = button) } }, leading = {
                    BrowserIcon(button.icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                })
            }
            item { RadioRow(stringResource(R.string.customize_shortcut_none), look.shortcut == null, { change { it.copy(shortcut = null) } }) }
        }
        item { Separator() }
        item { SectionTitle(stringResource(R.string.customize_address)) }
        item {
            SwitchRow(stringResource(R.string.customize_whole_address), look.showsWholeAddress, { isOn ->
                change { it.copy(showsWholeAddress = isOn) }
            })
        }
        item { SwitchRow(stringResource(R.string.accessibility_buttons), look.hasLargeButtons, { isOn -> change { it.copy(hasLargeButtons = isOn) } }) }
        item { Separator() }
        item { SectionTitle(stringResource(R.string.customize_gestures)) }
        item {
            SwitchRow(stringResource(R.string.gesture_reload), look.gestures.pullsToReload, { isOn ->
                change { it.copy(gestures = it.gestures.copy(pullsToReload = isOn)) }
            })
        }
        item {
            SwitchRow(stringResource(R.string.gesture_hide), look.gestures.hidesToolbar, { isOn ->
                change { it.copy(gestures = it.gestures.copy(hidesToolbar = isOn)) }
            })
        }
        item {
            SwitchRow(stringResource(R.string.gesture_tabs), look.gestures.swipesBetweenTabs, { isOn ->
                change { it.copy(gestures = it.gestures.copy(swipesBetweenTabs = isOn)) }
            })
        }
        item {
            SwitchRow(stringResource(R.string.gesture_all_tabs), look.gestures.swipesUpToTabs, { isOn ->
                change { it.copy(gestures = it.gestures.copy(swipesUpToTabs = isOn)) }
            })
        }
        item { Separator() }
        item { SectionTitle(stringResource(R.string.customize_icon)) }
        item {
            Icons(look.icon) { icon ->
                change { it.copy(icon = icon) }
                LauncherIcon.use(context, icon)
            }
        }
        item { Separator() }
        item {
            ChoiceRow(stringResource(R.string.customize_reset), icon = R.drawable.ic_reset) {
                change { Look(home = it.home) }
                LauncherIcon.use(context, AppIcon.Green)
            }
        }
    }
    if (isPickingColor) {
        ColorDialog(look.customAccent, onDismiss = { isPickingColor = false }) { color ->
            change { it.copy(accent = Accent.Custom, customAccent = color) }
            isPickingColor = false
        }
    }
}

private val SHORTCUTS = listOf(
    ToolbarButton.NewTab,
    ToolbarButton.Share,
    ToolbarButton.Bookmark,
    ToolbarButton.Home,
    ToolbarButton.Back,
    ToolbarButton.Reload,
    ToolbarButton.Find,
    ToolbarButton.Reader,
    ToolbarButton.Downloads,
)

/** The colors to choose from, each as a dot. */
@Composable
private fun Colors(look: Look, onChoose: (Accent) -> Unit, onPick: () -> Unit) {
    val context = LocalContext.current
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Accent.entries.forEach { accent ->
            val color = when (accent) {
                Accent.Wallpaper -> remember(context) { colorOfWallpaper(context) }
                Accent.Custom -> look.customAccent
                else -> checkNotNull(accent.argb)
            }
            val label = stringResource(accent.label)
            val isSelected = look.accent == accent
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .selectable(isSelected, role = Role.RadioButton) { if (accent == Accent.Custom) onPick() else onChoose(accent) }
                    .semantics { contentDescription = label }
                    .testTag("accent_${accent.name}"),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(32.dp).background(Color(color), CircleShape), contentAlignment = Alignment.Center) {
                    val mark = when {
                        isSelected -> R.drawable.ic_check
                        accent == Accent.Wallpaper -> R.drawable.ic_wallpaper
                        accent == Accent.Custom -> R.drawable.ic_edit
                        else -> null
                    }
                    if (mark != null) BrowserIcon(mark, null, Modifier.size(18.dp), Color.White)
                }
            }
        }
    }
}

@get:StringRes
private val Accent.label: Int
    get() = when (this) {
        Accent.Green -> R.string.color_green
        Accent.Blue -> R.string.color_blue
        Accent.Turquoise -> R.string.color_turquoise
        Accent.Purple -> R.string.color_purple
        Accent.Pink -> R.string.color_pink
        Accent.Red -> R.string.color_red
        Accent.Orange -> R.string.color_orange
        Accent.Gray -> R.string.color_gray
        Accent.Wallpaper -> R.string.color_wallpaper
        Accent.Custom -> R.string.color_custom
    }

/** A color by its hue and its strength, with its number for whoever knows it. */
@Composable
private fun ColorDialog(color: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    val start = remember(color) { FloatArray(3).also { ColorUtils.colorToHSL(color, it) } }
    var hue by rememberSaveable { mutableFloatStateOf(start[0]) }
    var strength by rememberSaveable { mutableFloatStateOf(start[1]) }
    var lightness by rememberSaveable { mutableFloatStateOf(start[2]) }
    val current = ColorUtils.HSLToColor(floatArrayOf(hue, strength, lightness))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.color_custom)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(48.dp).background(Color(current), MaterialTheme.shapes.medium))
                    Text("#%06X".format(current and 0xFFFFFF), style = MaterialTheme.typography.titleMedium)
                }
                Text(stringResource(R.string.color_hue), style = MaterialTheme.typography.labelMedium)
                ValueSlider(hue, 0f..359f, stringResource(R.string.color_hue), { hue = it })
                Text(stringResource(R.string.color_strength), style = MaterialTheme.typography.labelMedium)
                ValueSlider(strength, 0f..1f, stringResource(R.string.color_strength), { strength = it })
                Text(stringResource(R.string.color_lightness), style = MaterialTheme.typography.labelMedium)
                ValueSlider(lightness, 0.15f..0.7f, stringResource(R.string.color_lightness), { lightness = it })
            }
        },
        confirmButton = { TextButton({ onSave(current) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** The two toolbars, drawn small. */
@Composable
private fun Layouts(look: Look, onChoose: (ToolbarLayout) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(24.dp),
) {
    ToolbarLayout.entries.forEach { layout ->
        val isSelected = look.toolbarLayout == layout
        Column(
            Modifier.clip(MaterialTheme.shapes.medium).selectable(isSelected, role = Role.RadioButton) { onChoose(layout) }
                .padding(8.dp).testTag("layout_${layout.name}"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LayoutDrawing(layout, look.toolbarPosition == ToolbarPosition.Top, isSelected)
            Text(
                stringResource(if (layout == ToolbarLayout.Simple) R.string.customize_layout_simple else R.string.customize_layout_expanded),
                style = MaterialTheme.typography.bodyMedium,
            )
            RadioButton(isSelected, onClick = null)
        }
    }
}

@Composable
private fun LayoutDrawing(layout: ToolbarLayout, isAtTop: Boolean, isSelected: Boolean) {
    val colors = MaterialTheme.colorScheme
    val line = if (isSelected) colors.primary else colors.outlineVariant
    val bar = if (isSelected) colors.primary else colors.outline
    Canvas(Modifier.size(width = 84.dp, height = 148.dp)) {
        val stroke = 2.dp.toPx()
        val corner = CornerRadius(8.dp.toPx())
        drawRoundRect(line, Offset(stroke / 2, stroke / 2), Size(size.width - stroke, size.height - stroke), corner, Stroke(stroke))
        val margin = 8.dp.toPx()
        val field = 12.dp.toPx()
        val dot = 2.5.dp.toPx()

        fun address(y: Float, hasButtons: Boolean) {
            val right = if (hasButtons) 30.dp.toPx() else 0f
            drawRoundRect(bar.copy(alpha = 0.35f), Offset(margin, y), Size(size.width - margin * 2 - right, field), CornerRadius(3.dp.toPx()))
            if (hasButtons) repeat(3) { drawCircle(bar, dot, Offset(size.width - margin - dot - it * 10.dp.toPx(), y + field / 2)) }
        }

        fun buttons(y: Float) = repeat(5) { index ->
            drawCircle(bar, dot, Offset(margin + dot + index * (size.width - margin * 2 - dot * 2) / 4, y))
        }
        when {
            layout == ToolbarLayout.Simple -> address(if (isAtTop) margin else size.height - margin - field, hasButtons = true)
            isAtTop -> {
                address(margin, hasButtons = false)
                buttons(size.height - margin - dot)
            }
            else -> {
                address(size.height - margin * 2 - field - dot * 2, hasButtons = false)
                buttons(size.height - margin - dot)
            }
        }
    }
}

@Composable
private fun Icons(selected: AppIcon, onChoose: (AppIcon) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    AppIcon.entries.forEach { icon ->
        val isSelected = icon == selected
        val shape = RoundedCornerShape(14.dp)
        Box(
            Modifier.size(60.dp)
                .border(if (isSelected) 2.5.dp else 1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
                .padding(4.dp).clip(RoundedCornerShape(11.dp)).background(Color(icon.backColor))
                .selectable(isSelected, role = Role.RadioButton) { onChoose(icon) }
                .testTag("icon_${icon.name}"),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(R.drawable.ic_logo),
                contentDescription = stringResource(icon.label),
                modifier = Modifier.size(34.dp),
                colorFilter = ColorFilter.tint(Color(icon.frontColor)),
            )
        }
    }
}

@get:StringRes
private val AppIcon.label: Int
    get() = when (this) {
        AppIcon.Green -> R.string.color_green
        AppIcon.Light -> R.string.theme_light
        AppIcon.Dark -> R.string.theme_dark
        AppIcon.Orange -> R.string.color_orange
    }

private val AppIcon.backColor: Long
    get() = when (this) {
        AppIcon.Green -> 0xFF0B6B4B
        AppIcon.Light -> 0xFFFFFFFF
        AppIcon.Dark -> 0xFF191C1B
        AppIcon.Orange -> 0xFFE2711D
    }

private val AppIcon.frontColor: Long get() = if (this == AppIcon.Light) 0xFF0B6B4B else 0xFFFFFFFF
