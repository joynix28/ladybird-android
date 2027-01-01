package io.github.joynix28.browser.ui

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.Accent
import io.github.joynix28.browser.settings.Backdrop
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.ButtonPlace
import io.github.joynix28.browser.settings.ButtonSize
import io.github.joynix28.browser.settings.Corners
import io.github.joynix28.browser.settings.IconShape
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.LookPreset
import io.github.joynix28.browser.settings.MenuLayout
import io.github.joynix28.browser.settings.NewTabLook
import io.github.joynix28.browser.settings.Palette
import io.github.joynix28.browser.settings.TabsLayout
import io.github.joynix28.browser.settings.Theme
import io.github.joynix28.browser.settings.ToolbarPosition
import io.github.joynix28.browser.settings.TypeFace
import io.github.joynix28.browser.ui.theme.BrowserTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Where the user decides how the browser looks, and sees it at once. */
@Composable
fun StudioScreen(browser: Browser, settings: BrowserSettings, firstPart: StudioPart, onBack: () -> Unit) {
    var look by remember { mutableStateOf(settings.look) }
    LaunchedEffect(look) {
        // A finger on a slider changes the look many times in a second.
        delay(SAVING_DELAY)
        browser.changeSettings { it.copy(look = look) }
    }
    DisposableEffect(browser) { onDispose { browser.changeSettings { it.copy(look = look) } } }
    Studio(
        settings = settings.copy(look = look),
        firstPart = firstPart,
        onLookChange = { look = it },
        onThemeChange = { theme -> browser.changeSettings { it.copy(theme = theme) } },
        onBack = onBack,
    )
}

private const val SAVING_DELAY = 200L

@Composable
fun Studio(
    settings: BrowserSettings,
    firstPart: StudioPart,
    onLookChange: (Look) -> Unit,
    onThemeChange: (Theme) -> Unit,
    onBack: () -> Unit,
) {
    var part by rememberSaveable { mutableStateOf(firstPart) }
    val messages = remember { SnackbarHostState() }
    BrowserTheme(settings) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.studio)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            BrowserIcon(R.drawable.ic_arrow_back, stringResource(R.string.action_back))
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(messages) },
        ) { padding ->
            BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
                val isWide = maxWidth > maxHeight
                val previewWidth = (if (isWide) maxHeight * 0.5f else maxHeight * 0.24f).coerceIn(120.dp, 320.dp)
                val controls: @Composable (Modifier) -> Unit = { modifier ->
                    Column(modifier) {
                        PartChips(part) { part = it }
                        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                            StudioControls(part, settings, messages, onLookChange, onThemeChange)
                        }
                    }
                }
                if (isWide) {
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxHeight().padding(24.dp), contentAlignment = Alignment.Center) {
                            BrowserPreview(settings, part, previewWidth)
                        }
                        controls(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            BrowserPreview(settings, part, previewWidth)
                        }
                        controls(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PartChips(chosen: StudioPart, onChoose: (StudioPart) -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup().padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    StudioPart.entries.forEach { part ->
        FilterChip(
            selected = part == chosen,
            onClick = { onChoose(part) },
            label = { Text(stringResource(part.label)) },
            modifier = Modifier.testTag("studio_${part.name.lowercase()}"),
            leadingIcon = { BrowserIcon(part.icon, null, Modifier.size(FilterChipDefaults.IconSize)) },
        )
    }
}

@Composable
private fun StudioControls(
    part: StudioPart,
    settings: BrowserSettings,
    messages: SnackbarHostState,
    onLookChange: (Look) -> Unit,
    onThemeChange: (Theme) -> Unit,
) {
    val look = settings.look
    when (part) {
        StudioPart.Themes -> ThemeControls(settings, messages, onLookChange, onThemeChange)
        StudioPart.Colors -> ColorControls(look, settings.theme, onLookChange, onThemeChange)
        StudioPart.Shapes -> ShapeControls(look, onLookChange)
        StudioPart.Toolbar -> ToolbarControls(look, onLookChange)
        StudioPart.Tabs -> TabsControls(look, onLookChange)
        StudioPart.NewTab -> NewTabControls(look.newTab) { onLookChange(look.copy(newTab = it)) }
        StudioPart.Menu -> ChoiceChips(
            title = stringResource(R.string.studio_menu_layout),
            choices = MenuLayout.entries,
            chosen = look.menu,
            label = { stringResource(if (it == MenuLayout.List) R.string.studio_layout_list else R.string.studio_layout_tiles) },
            onChoose = { onLookChange(look.copy(menu = it)) },
            icon = { if (it == MenuLayout.List) R.drawable.ic_view_list else R.drawable.ic_grid_view },
        )
    }
}

@Composable
private fun ThemeControls(
    settings: BrowserSettings,
    messages: SnackbarHostState,
    onLookChange: (Look) -> Unit,
    onThemeChange: (Theme) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(LookPreset.entries, key = LookPreset::name) { preset ->
            Column(
                Modifier
                    .clip(MaterialTheme.shapes.large)
                    .clickable { onLookChange(preset.look) }
                    .padding(4.dp)
                    .testTag("preset_${preset.name.lowercase()}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BrowserPreview(settings.copy(look = preset.look), StudioPart.Themes, 104.dp, isAnimated = false) {
                    onLookChange(preset.look)
                }
                Text(
                    stringResource(preset.label),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    color = if (settings.look == preset.look) MaterialTheme.colorScheme.primary else Color.Unspecified,
                )
            }
        }
    }
    LightChoice(settings.theme, onThemeChange)

    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val notFound = stringResource(R.string.studio_paste_nothing)
    val done = stringResource(R.string.studio_paste_done)
    RowGroup(Modifier.padding(top = 8.dp)) {
        StudioAction(R.drawable.ic_share, R.string.studio_share, R.string.studio_share_text) {
            shareLook(context, settings.look)
        }
        StudioAction(R.drawable.ic_paste_style, R.string.studio_paste, R.string.studio_paste_text) {
            scope.launch {
                val text = clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)
                val shared = text?.let { Look.fromCode(it.toString()) }
                if (shared != null) onLookChange(shared)
                messages.showSnackbar(if (shared != null) done else notFound)
            }
        }
        StudioAction(R.drawable.ic_reset, R.string.studio_reset, R.string.studio_reset_text) { onLookChange(Look()) }
    }
}

private fun shareLook(context: Context, look: Look) {
    val text = context.getString(R.string.studio_share_message, context.getString(R.string.app_name), look.toCode())
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(intent, null))
}

@Composable
private fun StudioAction(@DrawableRes icon: Int, @StringRes title: Int, @StringRes text: Int, onClick: () -> Unit) = ListRow(
    headlineContent = { Text(stringResource(title)) },
    modifier = Modifier.clickable(onClick = onClick),
    supportingContent = { Text(stringResource(text)) },
    leadingContent = { BrowserIcon(icon, null) },
)

@Composable
private fun LightChoice(theme: Theme, onChange: (Theme) -> Unit) = ChoiceChips(
    title = stringResource(R.string.settings_theme),
    choices = Theme.entries,
    chosen = theme,
    label = { stringResource(it.label) },
    onChoose = onChange,
)

@Composable
private fun ColorControls(look: Look, theme: Theme, onChange: (Look) -> Unit, onThemeChange: (Theme) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Accent.entries.forEach { accent ->
            val color = if (accent == Accent.Custom && look.accent == Accent.Custom) look.customAccent else accent.argb
            ColorSwatch(
                color = color?.let(::Color),
                icon = when (accent) {
                    Accent.Wallpaper -> R.drawable.ic_image
                    Accent.Custom -> R.drawable.ic_palette
                    else -> null
                },
                label = stringResource(accent.label),
                isChosen = accent == look.accent,
            ) { onChange(look.copy(accent = accent)) }
        }
    }
    if (look.accent == Accent.Custom) CustomAccentSliders(look, onChange)
    // The system gives the colors of the wallpaper as they are.
    if (look.accent != Accent.Wallpaper) {
        ChoiceChips(
            title = stringResource(R.string.studio_palette),
            choices = Palette.entries,
            chosen = look.palette,
            label = { stringResource(it.label) },
            onChoose = { onChange(look.copy(palette = it)) },
        )
    }
    LightChoice(theme, onThemeChange)
    SwitchRow(
        R.drawable.ic_dark_mode,
        stringResource(R.string.studio_black),
        look.isBlack,
        stringResource(R.string.studio_black_text),
    ) { onChange(look.copy(isBlack = it)) }
}

@Composable
private fun CustomAccentSliders(look: Look, onChange: (Look) -> Unit) {
    val (hue, chroma) = remember(look.customAccent) { FloatArray(3).also { ColorUtils.colorToM3HCT(look.customAccent, it) } }

    fun change(hue: Int, chroma: Int) =
        onChange(look.copy(customAccent = ColorUtils.M3HCTToColor(hue.toFloat(), chroma.toFloat(), ACCENT_TONE)))

    // A color that the screen cannot show comes back as the closest one, which would take the slider along.
    var chosenHue by remember { mutableStateOf(hue.roundToInt()) }
    var chosenChroma by remember { mutableStateOf(chroma.roundToInt().coerceIn(CHROMAS)) }
    StepSlider(stringResource(R.string.studio_hue), chosenHue, 0..360, 5, "$chosenHue°") {
        chosenHue = it
        change(chosenHue, chosenChroma)
    }
    StepSlider(stringResource(R.string.studio_strength), chosenChroma, CHROMAS, 4, "${chosenChroma * 100 / CHROMAS.last} %") {
        chosenChroma = it
        change(chosenHue, chosenChroma)
    }
}

private const val ACCENT_TONE = 52f
private val CHROMAS = 0..100

@Composable
private fun ShapeControls(look: Look, onChange: (Look) -> Unit) {
    ChoiceChips(
        title = stringResource(R.string.studio_corners),
        choices = Corners.entries,
        chosen = look.corners,
        label = { stringResource(it.label) },
        onChoose = { onChange(look.copy(corners = it)) },
    )
    ChoiceChips(
        title = stringResource(R.string.studio_type_face),
        choices = TypeFace.entries,
        chosen = look.typeFace,
        label = { stringResource(if (it == TypeFace.Elegant) R.string.type_face_elegant else R.string.type_face_system) },
        onChoose = { onChange(look.copy(typeFace = it)) },
    )
    ChoiceChips(
        title = stringResource(R.string.studio_button_size),
        choices = ButtonSize.entries,
        chosen = look.buttonSize,
        label = { stringResource(it.label) },
        onChoose = { onChange(look.copy(buttonSize = it)) },
    )
    ChoiceChips(
        title = stringResource(R.string.studio_icon_shape),
        choices = IconShape.entries,
        chosen = look.newTab.iconShape,
        label = { stringResource(it.label) },
        onChoose = { onChange(look.copy(newTab = look.newTab.copy(iconShape = it))) },
    )
}

@Composable
private fun ToolbarControls(look: Look, onChange: (Look) -> Unit) {
    val toolbar = look.toolbar
    PositionChoice(R.string.settings_toolbar, toolbar.position) { onChange(look.copy(toolbar = toolbar.copy(position = it))) }
    SwitchRow(
        R.drawable.ic_toolbar,
        stringResource(R.string.studio_floating),
        toolbar.isFloating,
        stringResource(R.string.studio_floating_text),
    ) { onChange(look.copy(toolbar = toolbar.copy(isFloating = it))) }
    SwitchRow(
        R.drawable.ic_language,
        stringResource(R.string.studio_whole_address),
        toolbar.showsWholeAddress,
        stringResource(R.string.studio_whole_address_text),
    ) { onChange(look.copy(toolbar = toolbar.copy(showsWholeAddress = it))) }
    SwitchRow(
        R.drawable.ic_text_fields,
        stringResource(R.string.studio_centered_address),
        toolbar.centersAddress,
    ) { onChange(look.copy(toolbar = toolbar.copy(centersAddress = it))) }
    ToolbarButtonsEditor(toolbar) { onChange(look.copy(toolbar = it)) }
    ChoiceChips(
        title = stringResource(R.string.studio_button_size),
        choices = ButtonSize.entries,
        chosen = look.buttonSize,
        label = { stringResource(it.label) },
        onChoose = { onChange(look.copy(buttonSize = it)) },
    )
}

@Composable
private fun PositionChoice(@StringRes title: Int, position: ToolbarPosition, onChange: (ToolbarPosition) -> Unit) = ChoiceChips(
    title = stringResource(title),
    choices = ToolbarPosition.entries,
    chosen = position,
    label = { stringResource(if (it == ToolbarPosition.Bottom) R.string.toolbar_bottom else R.string.toolbar_top) },
    onChoose = onChange,
)

@Composable
private fun TabsControls(look: Look, onChange: (Look) -> Unit) {
    val tabs = look.tabs
    ChoiceChips(
        title = stringResource(R.string.studio_tabs_layout),
        choices = TabsLayout.entries,
        chosen = tabs.layout,
        label = {
            stringResource(
                when (it) {
                    TabsLayout.Grid -> R.string.studio_layout_grid
                    TabsLayout.List -> R.string.studio_layout_list
                    TabsLayout.Cards -> R.string.studio_layout_cards
                },
            )
        },
        onChoose = { onChange(look.copy(tabs = tabs.copy(layout = it))) },
        icon = {
            when (it) {
                TabsLayout.Grid -> R.drawable.ic_grid_view
                TabsLayout.List -> R.drawable.ic_view_list
                TabsLayout.Cards -> R.drawable.ic_cards
            }
        },
    )
    if (tabs.layout == TabsLayout.Grid) {
        ChoiceChips(
            title = stringResource(R.string.studio_columns),
            choices = (0..Look.MAXIMUM_COLUMNS).toList(),
            chosen = tabs.columns,
            label = { if (it == 0) stringResource(R.string.studio_automatic) else it.toString() },
            onChoose = { onChange(look.copy(tabs = tabs.copy(columns = it))) },
        )
    }
    ChoiceChips(
        title = stringResource(R.string.studio_new_tab_button),
        choices = ButtonPlace.entries,
        chosen = tabs.newTabButton,
        label = {
            stringResource(
                when (it) {
                    ButtonPlace.Start -> R.string.studio_place_start
                    ButtonPlace.Center -> R.string.studio_place_center
                    ButtonPlace.End -> R.string.studio_place_end
                    ButtonPlace.Top -> R.string.studio_place_bar
                },
            )
        },
        onChoose = { onChange(look.copy(tabs = tabs.copy(newTabButton = it))) },
    )
    PositionChoice(R.string.studio_tabs_bar, tabs.barPosition) { onChange(look.copy(tabs = tabs.copy(barPosition = it))) }
    SwitchRow(R.drawable.ic_image, stringResource(R.string.studio_tab_pictures), tabs.showsPictures) {
        onChange(look.copy(tabs = tabs.copy(showsPictures = it)))
    }
    SwitchRow(R.drawable.ic_history, stringResource(R.string.studio_newest_first), tabs.newestFirst) {
        onChange(look.copy(tabs = tabs.copy(newestFirst = it)))
    }
}

@Composable
private fun NewTabControls(look: NewTabLook, onChange: (NewTabLook) -> Unit) {
    ChoiceChips(
        title = stringResource(R.string.studio_backdrop),
        choices = Backdrop.entries,
        chosen = look.backdrop,
        label = { stringResource(it.label) },
        onChoose = { onChange(look.copy(backdrop = it)) },
    )
    OutlinedTextField(
        value = look.greeting,
        onValueChange = { onChange(look.copy(greeting = it.take(Look.MAXIMUM_GREETING_LENGTH))) },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        label = { Text(stringResource(R.string.studio_greeting)) },
        placeholder = { Text(stringResource(R.string.new_tab_greeting)) },
        singleLine = true,
    )
    SwitchRow(R.drawable.ic_image, stringResource(R.string.studio_logo), look.showsLogo) { onChange(look.copy(showsLogo = it)) }
    SwitchRow(R.drawable.ic_clock, stringResource(R.string.studio_clock), look.showsClock) { onChange(look.copy(showsClock = it)) }
    SwitchRow(R.drawable.ic_bookmarks, stringResource(R.string.studio_show_bookmarks), look.showsBookmarks) {
        onChange(look.copy(showsBookmarks = it))
    }
    SwitchRow(R.drawable.ic_history, stringResource(R.string.studio_show_most_visited), look.showsMostVisited) {
        onChange(look.copy(showsMostVisited = it))
    }
    SwitchRow(R.drawable.ic_text_fields, stringResource(R.string.studio_icon_titles), look.showsIconTitles) {
        onChange(look.copy(showsIconTitles = it))
    }
    ChoiceChips(
        title = stringResource(R.string.studio_icon_shape),
        choices = IconShape.entries,
        chosen = look.iconShape,
        label = { stringResource(it.label) },
        onChoose = { onChange(look.copy(iconShape = it)) },
    )
    StepSlider(
        title = stringResource(R.string.studio_icon_size),
        value = look.iconSize,
        range = NewTabLook.ICON_SIZES,
        step = 4,
        label = "${look.iconSize * 100 / NewTabLook.DEFAULT_ICON_SIZE} %",
    ) { onChange(look.copy(iconSize = it)) }
}

@get:StringRes
private val StudioPart.label: Int
    get() = when (this) {
        StudioPart.Themes -> R.string.studio_themes
        StudioPart.Colors -> R.string.studio_colors
        StudioPart.Shapes -> R.string.studio_shapes
        StudioPart.Toolbar -> R.string.studio_toolbar
        StudioPart.Tabs -> R.string.tabs_regular
        StudioPart.NewTab -> R.string.new_tab_title
        StudioPart.Menu -> R.string.action_menu
    }

@get:DrawableRes
private val StudioPart.icon: Int
    get() = when (this) {
        StudioPart.Themes -> R.drawable.ic_style
        StudioPart.Colors -> R.drawable.ic_palette
        StudioPart.Shapes -> R.drawable.ic_shapes
        StudioPart.Toolbar -> R.drawable.ic_toolbar
        StudioPart.Tabs -> R.drawable.ic_tab
        StudioPart.NewTab -> R.drawable.ic_add
        StudioPart.Menu -> R.drawable.ic_more
    }

@get:StringRes
val LookPreset.label: Int
    get() = when (this) {
        LookPreset.Classic -> R.string.preset_classic
        LookPreset.Midnight -> R.string.preset_midnight
        LookPreset.Ocean -> R.string.preset_ocean
        LookPreset.Candy -> R.string.preset_candy
        LookPreset.Forest -> R.string.preset_forest
        LookPreset.Paper -> R.string.preset_paper
        LookPreset.Terminal -> R.string.preset_terminal
        LookPreset.OneHand -> R.string.preset_one_hand
    }

@get:StringRes
private val Accent.label: Int
    get() = when (this) {
        Accent.Wallpaper -> R.string.accent_wallpaper
        Accent.Teal -> R.string.accent_teal
        Accent.Blue -> R.string.accent_blue
        Accent.Indigo -> R.string.accent_indigo
        Accent.Violet -> R.string.accent_violet
        Accent.Pink -> R.string.accent_pink
        Accent.Red -> R.string.accent_red
        Accent.Orange -> R.string.accent_orange
        Accent.Yellow -> R.string.accent_yellow
        Accent.Lime -> R.string.accent_lime
        Accent.Green -> R.string.accent_green
        Accent.Cyan -> R.string.accent_cyan
        Accent.Brown -> R.string.accent_brown
        Accent.Gray -> R.string.accent_gray
        Accent.Custom -> R.string.accent_custom
    }

@get:StringRes
private val Palette.label: Int
    get() = when (this) {
        Palette.Balanced -> R.string.palette_balanced
        Palette.Vivid -> R.string.palette_vivid
        Palette.Playful -> R.string.palette_playful
        Palette.Muted -> R.string.palette_muted
        Palette.Monochrome -> R.string.palette_monochrome
    }

@get:StringRes
private val Corners.label: Int
    get() = when (this) {
        Corners.Square -> R.string.corners_square
        Corners.Slight -> R.string.corners_slight
        Corners.Round -> R.string.corners_round
        Corners.VeryRound -> R.string.corners_very_round
    }

@get:StringRes
private val ButtonSize.label: Int
    get() = when (this) {
        ButtonSize.Small -> R.string.size_small
        ButtonSize.Medium -> R.string.size_medium
        ButtonSize.Large -> R.string.size_large
        ButtonSize.Huge -> R.string.size_huge
    }

@get:StringRes
private val Backdrop.label: Int
    get() = when (this) {
        Backdrop.Plain -> R.string.backdrop_plain
        Backdrop.Glow -> R.string.backdrop_glow
        Backdrop.Aurora -> R.string.backdrop_aurora
        Backdrop.Mesh -> R.string.backdrop_mesh
    }

@get:StringRes
private val IconShape.label: Int
    get() = when (this) {
        IconShape.Circle -> R.string.shape_circle
        IconShape.Rounded -> R.string.shape_rounded
        IconShape.Square -> R.string.shape_square
        IconShape.Cookie -> R.string.shape_cookie
        IconShape.Clover -> R.string.shape_clover
        IconShape.Sunny -> R.string.shape_sunny
    }
