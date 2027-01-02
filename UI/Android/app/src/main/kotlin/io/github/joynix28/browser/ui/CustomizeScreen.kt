package io.github.joynix28.browser.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import io.github.joynix28.browser.R
import io.github.joynix28.browser.home.LauncherIcon
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.AppIcon
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.SearchEngine
import io.github.joynix28.browser.settings.Theme
import io.github.joynix28.browser.settings.ToolbarButton
import io.github.joynix28.browser.settings.ToolbarLayout
import io.github.joynix28.browser.settings.ToolbarPosition
import io.github.joynix28.browser.settings.Water
import io.github.joynix28.browser.ui.theme.waterColors
import io.github.joynix28.browser.ui.water.WaterSurface
import io.github.joynix28.browser.ui.water.picture
import io.github.joynix28.browser.ui.water.rememberWaterState
import io.github.joynix28.browser.ui.water.ripplesIn

/** How the browser looks, and what the fingers do in it. */
@Composable
fun CustomizeScreen(settings: BrowserSettings, actions: SettingsActions) {
    val context = LocalContext.current
    val look = settings.look
    var isPickingColor by rememberSaveable { mutableStateOf(false) }
    fun change(change: (Look) -> Look) = actions.change { it.copy(look = change(it.look)) }

    ListPage(stringResource(R.string.settings_customize), actions::goBack, Modifier.testTag("customize")) {
        free("preview") { LookPreview(look, settings.searchEngine) }
        title(R.string.customize_water)
        free("waters") {
            Waters(look, onChoose = { water -> change { it.copy(water = water) } }, onPick = { isPickingColor = true })
        }
        title(R.string.customize_theme)
        item {
            Segments(
                Theme.entries,
                settings.theme,
                { theme -> actions.change { it.copy(theme = theme) } },
                label = { stringResource(it.label) },
                tag = { "theme_${it.name}" },
            )
        }
        item { SwitchRow(stringResource(R.string.customize_black), look.isBlack, { isOn -> change { it.copy(isBlack = isOn) } }) }
        item {
            SwitchRow(
                stringResource(R.string.customize_moving),
                look.isWaterMoving,
                { isOn -> change { it.copy(isWaterMoving = isOn) } },
                detail = stringResource(R.string.customize_moving_text),
            )
        }
        title(R.string.customize_toolbar)
        item {
            Segments(
                ToolbarPosition.entries,
                look.toolbarPosition,
                { position -> change { it.copy(toolbarPosition = position) } },
                label = { stringResource(if (it == ToolbarPosition.Top) R.string.customize_top else R.string.customize_bottom) },
                tag = { if (it == ToolbarPosition.Top) "toolbar_top" else "toolbar_bottom" },
            )
        }
        item {
            Segments(
                ToolbarLayout.entries,
                look.toolbarLayout,
                { layout -> change { it.copy(toolbarLayout = layout) } },
                label = { stringResource(it.label) },
                tag = { "layout_${it.name}" },
            )
        }
        if (look.toolbarLayout == ToolbarLayout.Simple) {
            item { ShortcutChoice(look.shortcut) { button -> change { it.copy(shortcut = button) } } }
        }
        item {
            SwitchRow(stringResource(R.string.customize_whole_address), look.showsWholeAddress, { isOn ->
                change { it.copy(showsWholeAddress = isOn) }
            })
        }
        item { SwitchRow(stringResource(R.string.accessibility_buttons), look.hasLargeButtons, { isOn -> change { it.copy(hasLargeButtons = isOn) } }) }
        title(R.string.customize_gestures)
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
        title(R.string.customize_icon)
        free("icons") {
            Icons(look.icon) { icon ->
                change { it.copy(icon = icon) }
                LauncherIcon.use(context, icon)
            }
        }
        gap()
        item {
            ChoiceRow(stringResource(R.string.customize_reset), icon = R.drawable.ic_reset) {
                change { Look(home = it.home) }
                LauncherIcon.use(context, AppIcon.Lagoon)
            }
        }
    }
    if (isPickingColor) {
        ColorDialog(look.customColor, onDismiss = { isPickingColor = false }) { color ->
            change { it.copy(water = Water.Custom, customColor = color) }
            isPickingColor = false
        }
    }
}

@get:StringRes
val Theme.label: Int
    get() = when (this) {
        Theme.Light -> R.string.theme_light
        Theme.Dark -> R.string.theme_dark
        Theme.System -> R.string.theme_system
    }

@get:StringRes
val ToolbarLayout.label: Int
    get() = if (this == ToolbarLayout.Simple) R.string.customize_layout_simple else R.string.customize_layout_expanded

/** The water and the toolbar as they are now, so that nobody has to go back to a page to see them. */
@Composable
fun LookPreview(look: Look, engine: SearchEngine, modifier: Modifier = Modifier) {
    val water = rememberWaterState()
    val isAtTop = look.toolbarPosition == ToolbarPosition.Top
    Box(
        modifier.padding(horizontal = 16.dp).fillMaxWidth().height(248.dp).clip(MaterialTheme.shapes.extraLarge).ripplesIn(water)
            .clearAndSetSemantics {},
    ) {
        WaterSurface(Modifier.matchParentSize(), water, shore = if (isAtTop) 0.9f else 0.74f)
        Dock(
            ToolbarState(address = PREVIEWED_PAGE, canGoBack = true, tabCount = 3),
            NoActions,
            Modifier.align(if (isAtTop) Alignment.TopCenter else Alignment.BottomCenter).padding(4.dp),
            engine,
        )
        Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } })
    }
}

private val PREVIEWED_PAGE = PageAddress("https://fr.wikipedia.org/")

/** For a toolbar that is only there to be looked at. */
private object NoActions : ToolbarActions {
    override fun editAddress() = Unit

    override fun showSite() = Unit

    override fun reload() = Unit

    override fun stop() = Unit

    override fun goBack() = Unit

    override fun goForward() = Unit

    override fun showTabs() = Unit

    override fun showMenu() = Unit

    override fun speak() = Unit

    override fun scan() = Unit

    override fun goToNeighbor(offset: Int) = Unit

    override fun press(button: ToolbarButton) = Unit
}

/** The waters to choose from, each as a stone that shows it. */
@Composable
fun Waters(look: Look, onChoose: (Water) -> Unit, onPick: (() -> Unit)?, modifier: Modifier = Modifier, labelColor: Color = Color.Unspecified) =
    LazyRow(
        modifier.fillMaxWidth().selectableGroup().testTag("waters"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(Water.entries.filter { it != Water.Custom || onPick != null }) { water ->
            WaterStone(water, look, labelColor) { if (water == Water.Custom && onPick != null) onPick() else onChoose(water) }
        }
    }

@Composable
private fun WaterStone(water: Water, look: Look, labelColor: Color, onClick: () -> Unit) {
    val context = LocalContext.current
    val isSelected = look.water == water
    val ring by animateDpAsState(if (isSelected) 3.dp else 0.dp, label = "ring")
    val colors = remember(water, look.customColor, context) { look.copy(water = water).waterColors(context) }
    Column(
        Modifier.width(82.dp).clip(MaterialTheme.shapes.medium).selectable(isSelected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 6.dp).testTag("water_${water.name}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(66.dp).border(ring, MaterialTheme.colorScheme.primary, StoneShape).padding(if (isSelected) 5.dp else 2.dp)
                .clip(StoneShape).background(Brush.linearGradient(listOf(colors.deep, colors.middle, colors.shallow))),
            contentAlignment = Alignment.Center,
        ) {
            if (water != Water.Wallpaper && water != Water.Custom) {
                Image(painterResource(water.picture), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            val mark = when {
                isSelected -> R.drawable.ic_check
                water == Water.Wallpaper -> R.drawable.ic_wallpaper
                water == Water.Custom -> R.drawable.ic_edit
                else -> null
            }
            if (mark != null) BrowserIcon(mark, null, Modifier.size(26.dp), Color.White)
        }
        Text(
            stringResource(water.label),
            color = labelColor,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@get:StringRes
private val Water.label: Int
    get() = when (this) {
        Water.Lagoon -> R.string.water_lagoon
        Water.Coral -> R.string.water_coral
        Water.Dusk -> R.string.water_dusk
        Water.Mangrove -> R.string.water_mangrove
        Water.Glacier -> R.string.water_glacier
        Water.Abyss -> R.string.water_abyss
        Water.Wallpaper -> R.string.color_wallpaper
        Water.Custom -> R.string.color_custom
    }

/** Two or three choices next to each other, one of which is in use. */
@Composable
fun <T> Segments(
    choices: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    tag: (T) -> String,
    modifier: Modifier = Modifier,
) = Row(
    modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp).selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
) {
    choices.forEachIndexed { index, choice ->
        ToggleButton(
            checked = choice == selected,
            onCheckedChange = { onSelect(choice) },
            modifier = Modifier.weight(1f).semantics { role = Role.RadioButton }.testTag(tag(choice)),
            shapes = when (index) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                choices.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
        ) { Text(label(choice), maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

private val SHORTCUTS = listOf(
    null,
    ToolbarButton.NewTab,
    ToolbarButton.Share,
    ToolbarButton.Bookmark,
    ToolbarButton.Home,
    ToolbarButton.Reload,
    ToolbarButton.Find,
    ToolbarButton.Reader,
    ToolbarButton.Downloads,
)

/** The button that there is next to the address in the small toolbar. */
@Composable
private fun ShortcutChoice(selected: ToolbarButton?, onChoose: (ToolbarButton?) -> Unit) = Column(Modifier.padding(vertical = 10.dp)) {
    Text(stringResource(R.string.customize_shortcut), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyLarge)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SHORTCUTS.forEach { button ->
            val label = stringResource(button?.label ?: R.string.customize_shortcut_none)
            IconToggleButton(
                checked = button == selected,
                onCheckedChange = { onChoose(button) },
                modifier = Modifier.size(48.dp).semantics { contentDescription = label }.testTag("shortcut_${button?.name}"),
                shapes = IconButtonDefaults.toggleableShapes(),
                colors = IconButtonDefaults.iconToggleButtonColors(
                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) { BrowserIcon(button?.icon ?: R.drawable.ic_block, null) }
        }
    }
}

@Composable
private fun Icons(selected: AppIcon, onChoose: (AppIcon) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    AppIcon.entries.forEach { icon ->
        val isSelected = icon == selected
        val label = stringResource(icon.label)
        Box(
            Modifier.size(68.dp).border(if (isSelected) 3.dp else 0.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent, StoneShape)
                .padding(5.dp).clip(StoneShape).selectable(isSelected, role = Role.RadioButton) { onChoose(icon) }
                .semantics { contentDescription = label }
                .testTag("icon_${icon.name}"),
        ) { AppIconImage(icon) }
    }
}

/** An icon of the browser as the launcher shows it. */
@Composable
fun AppIconImage(icon: AppIcon, modifier: Modifier = Modifier) = Box(modifier.fillMaxSize().clipToBounds()) {
    // NB: The outer part of these pictures is for the launcher to move them around, which is not shown.
    val zoom = Modifier.fillMaxSize().scale(1.5f)
    when (icon) {
        AppIcon.Lagoon -> Image(painterResource(R.drawable.icon_water_day), null, zoom)
        AppIcon.Deep -> Image(painterResource(R.drawable.icon_water_deep), null, zoom)
        AppIcon.Night -> Image(painterResource(R.drawable.icon_water_night), null, zoom)
        AppIcon.Sand -> Box(Modifier.fillMaxSize().background(colorResource(R.color.icon_sand)))
    }
    val ray = when (icon) {
        AppIcon.Lagoon, AppIcon.Sand -> R.drawable.ic_launcher_foreground
        AppIcon.Deep -> R.drawable.ic_launcher_foreground_sand
        AppIcon.Night -> R.drawable.ic_launcher_foreground_glow
    }
    Image(painterResource(ray), null, zoom)
}

@get:StringRes
private val AppIcon.label: Int
    get() = when (this) {
        AppIcon.Lagoon -> R.string.water_lagoon
        AppIcon.Deep -> R.string.icon_deep
        AppIcon.Night -> R.string.icon_night
        AppIcon.Sand -> R.string.icon_sand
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
