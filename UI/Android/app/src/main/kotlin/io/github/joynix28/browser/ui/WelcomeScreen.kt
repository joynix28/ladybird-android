package io.github.joynix28.browser.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.InstalledExtension
import io.github.joynix28.browser.engine.Permission
import io.github.joynix28.browser.extensions.BundledExtension
import io.github.joynix28.browser.location.LocationSource
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.SearchEngine
import io.github.joynix28.browser.settings.SearchTrait
import io.github.joynix28.browser.settings.Theme
import io.github.joynix28.browser.settings.Tone
import io.github.joynix28.browser.settings.ToolbarLayout
import io.github.joynix28.browser.settings.ToolbarPosition
import io.github.joynix28.browser.settings.Water
import io.github.joynix28.browser.ui.theme.LocalWater
import io.github.joynix28.browser.ui.water.WaterSurface
import io.github.joynix28.browser.ui.water.rememberWaterState
import io.github.joynix28.browser.ui.water.ripplesIn
import kotlinx.coroutines.launch
import java.time.LocalDateTime

private enum class Step(@param:StringRes val title: Int, @param:StringRes val text: Int) {
    Hello(R.string.welcome_hello, R.string.welcome_hello_text),
    Name(R.string.welcome_name, R.string.welcome_name_text),
    Water(R.string.welcome_water, R.string.welcome_water_text),
    Search(R.string.welcome_search, R.string.welcome_search_text),
    Toolbar(R.string.welcome_toolbar, R.string.welcome_toolbar_text),
    Blockers(R.string.welcome_blockers, R.string.welcome_blockers_text),
    Permissions(R.string.welcome_permissions_title, R.string.welcome_permissions),
    Ready(R.string.welcome_ready, R.string.welcome_ready_text),
    ;

    /** Whether there is only water to see, and nothing to choose. */
    val isAllWater: Boolean get() = this == Hello || this == Ready
}

/** Shows a user around the first time, and has the user arrange the browser. What the user chooses changes what is around it. */
@Composable
fun WelcomeScreen(
    settings: BrowserSettings,
    extensions: List<InstalledExtension>,
    onChange: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSwitchExtension: (id: String, isOn: Boolean) -> Unit,
    onDone: () -> Unit,
) {
    val pager = rememberPagerState { Step.entries.size }
    val step = Step.entries[pager.currentPage]
    val water = rememberWaterState()
    val scope = rememberCoroutineScope()
    val shore by animateFloatAsState(if (Step.entries[pager.targetPage].isAllWater) 1.14f else SHORE, MaterialTheme.motionScheme.slowSpatialSpec(), label = "shore")
    fun goTo(index: Int) = scope.launch { pager.animateScrollToPage(index) }

    BackHandler { if (pager.currentPage == 0) onDone() else goTo(pager.currentPage - 1) }
    Box(Modifier.fillMaxSize().ripplesIn(water).testTag("welcome")) {
        WaterSurface(Modifier.matchParentSize(), water, shore)
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            WelcomeStep(Step.entries[page], settings, extensions, onChange, onSwitchExtension)
        }
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 12.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LinearWavyProgressIndicator(
                progress = { (pager.currentPage + pager.currentPageOffsetFraction) / Step.entries.lastIndex },
                modifier = Modifier.weight(1f),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.3f),
            )
            if (step != Step.Ready) {
                TextButton(onDone, Modifier.testTag("welcome_skip"), colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) {
                    Text(stringResource(R.string.welcome_skip))
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (pager.currentPage > 0) {
                FilledTonalIconButton(
                    { goTo(pager.currentPage - 1) },
                    modifier = Modifier.size(58.dp).testTag("welcome_back"),
                    shapes = IconButtonDefaults.shapes(),
                ) { BrowserIcon(R.drawable.ic_arrow_left, stringResource(R.string.action_back)) }
            }
            val isLast = pager.currentPage == Step.entries.lastIndex
            Button(
                { if (isLast) onDone() else goTo(pager.currentPage + 1) },
                modifier = Modifier.weight(1f).height(58.dp).testTag("welcome_next"),
                shapes = ButtonDefaults.shapes(),
                colors = if (step.isAllWater) {
                    ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = LocalWater.current.deep)
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) {
                val label = when (step) {
                    Step.Hello -> R.string.welcome_begin
                    Step.Ready -> R.string.welcome_done
                    else -> R.string.action_next
                }
                Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** How much of the screen is water while there is something to choose. */
private const val SHORE = 0.37f

/** What the buttons below cover. */
private val BUTTON_ROOM = 104.dp

@Composable
private fun WelcomeStep(
    step: Step,
    settings: BrowserSettings,
    extensions: List<InstalledExtension>,
    onChange: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSwitchExtension: (String, Boolean) -> Unit,
) = Column(Modifier.fillMaxSize()) {
    val shadow = Shadow(LocalWater.current.deep.copy(alpha = 0.7f), blurRadius = 30f)
    Column(
        Modifier.fillMaxWidth().fillMaxHeight(if (step.isAllWater) 0.8f else SHORE - 0.075f).padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
    ) {
        val title = if (step == Step.Name && settings.look.home.name.isNotBlank()) {
            stringResource(R.string.greeting_name, stringResource(greetingAt(LocalDateTime.now())), settings.look.home.name.trim())
        } else {
            stringResource(step.title)
        }
        val style = MaterialTheme.typography.run { if (step.isAllWater) displayLargeEmphasized else displaySmallEmphasized }
        Text(title, Modifier.semantics { heading() }, color = Color.White, style = style.copy(shadow = shadow))
        Text(stringResource(step.text), color = Color.White, style = MaterialTheme.typography.bodyLargeEmphasized.copy(shadow = shadow))
    }
    if (step.isAllWater) return@Column
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 72.dp, bottom = BUTTON_ROOM + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
    ) {
        when (step) {
            Step.Name -> item { NameField(settings.look.home.name) { name -> onChange { it.copy(look = it.look.copy(home = it.look.home.copy(name = name))) } } }
            Step.Water -> waterStep(settings, onChange)
            Step.Search -> searchStep(settings, onChange)
            Step.Toolbar -> toolbarStep(settings, onChange)
            Step.Blockers -> groups { blockerStep(extensions, onSwitchExtension) }
            Step.Permissions -> groups { permissionStep() }
            Step.Hello, Step.Ready -> {}
        }
    }
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit) = OutlinedTextField(
    name,
    { onChange(it.take(MAXIMUM_NAME)) },
    Modifier.fillMaxWidth().padding(horizontal = 24.dp).testTag("welcome_name"),
    label = { Text(stringResource(R.string.welcome_name_label)) },
    singleLine = true,
    shape = MaterialTheme.shapes.large,
    textStyle = MaterialTheme.typography.titleLarge,
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
)

private const val MAXIMUM_NAME = 24

private fun LazyListScope.waterStep(settings: BrowserSettings, onChange: ((BrowserSettings) -> BrowserSettings) -> Unit) {
    item { Waters(settings.look, onChoose = { water -> onChange { it.copy(look = it.look.copy(water = water)) } }, onPick = null) }
    item { Spacer(Modifier.height(16.dp)) }
    item {
        RowGroup {
            Box(Modifier.background(rowColor)) {
                Segments(
                    Theme.entries,
                    settings.theme,
                    { theme -> onChange { it.copy(theme = theme) } },
                    label = { stringResource(it.label) },
                    tag = { "welcome_theme_${it.name}" },
                )
            }
            SwitchRow(stringResource(R.string.customize_moving), settings.look.isWaterMoving, { isOn ->
                onChange { it.copy(look = it.look.copy(isWaterMoving = isOn)) }
            })
        }
    }
}

private fun LazyListScope.searchStep(settings: BrowserSettings, onChange: ((BrowserSettings) -> BrowserSettings) -> Unit) =
    items((SearchEngine.entries - SearchEngine.Own).chunked(2)) { pair ->
        Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { engine ->
                EngineCard(engine, settings.searchEngine == engine, Modifier.weight(1f)) { onChange { it.copy(searchEngine = engine) } }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }

/** A search engine with its sign, and what sets it apart. */
@Composable
fun EngineCard(engine: SearchEngine, isSelected: Boolean, modifier: Modifier = Modifier, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Row(
        modifier.clip(shape).background(if (isSelected) colors.primaryContainer else cardColor)
            .border(if (isSelected) 2.5.dp else 0.dp, if (isSelected) colors.primary else Color.Transparent, shape)
            .selectable(isSelected, role = Role.RadioButton, onClick = onSelect).heightIn(min = 72.dp).padding(12.dp)
            .testTag("engine_${engine.name}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EngineLogo(engine, size = 42.dp)
        Column {
            Text(engine.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val trait = engine.traits.firstOrNull()?.let { stringResource(it.label) } ?: engine.country?.let(::nameOfCountry)
            if (trait != null) {
                Text(trait, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@get:StringRes
val SearchTrait.label: Int
    get() = when (this) {
        SearchTrait.OwnIndex -> R.string.trait_own_index
        SearchTrait.NoProfile -> R.string.trait_no_profile
        SearchTrait.GoodCause -> R.string.trait_good_cause
        SearchTrait.Family -> R.string.trait_family
        SearchTrait.Answers -> R.string.trait_answers
        SearchTrait.Paid -> R.string.trait_paid
        SearchTrait.Free -> R.string.trait_free
    }

private fun LazyListScope.toolbarStep(settings: BrowserSettings, onChange: ((BrowserSettings) -> BrowserSettings) -> Unit) {
    fun change(change: (Look) -> Look) = onChange { it.copy(look = change(it.look)) }
    item { LookPreview(settings.look, settings.searchEngine) }
    item { Spacer(Modifier.height(14.dp)) }
    item {
        RowGroup {
            Box(Modifier.background(rowColor)) {
                Segments(
                    ToolbarPosition.entries,
                    settings.look.toolbarPosition,
                    { position -> change { it.copy(toolbarPosition = position) } },
                    label = { stringResource(if (it == ToolbarPosition.Top) R.string.customize_top else R.string.customize_bottom) },
                    tag = { "welcome_position_${it.name}" },
                )
            }
            Box(Modifier.background(rowColor)) {
                Segments(
                    ToolbarLayout.entries,
                    settings.look.toolbarLayout,
                    { layout -> change { it.copy(toolbarLayout = layout) } },
                    label = { stringResource(it.label) },
                    tag = { "welcome_layout_${it.name}" },
                )
            }
        }
    }
}

private fun GroupedList.blockerStep(extensions: List<InstalledExtension>, onChange: (String, Boolean) -> Unit) =
    items(BundledExtension.entries) { bundled ->
        // It takes a moment for them to be there when the browser starts for the first time.
        val extension = extensions.find { it.id == bundled.id }
        SwitchRow(
            bundled.title,
            extension?.isEnabled ?: true,
            { isOn -> onChange(bundled.id, isOn) },
            Modifier.testTag("blocker_${bundled.id}"),
            detail = stringResource(bundled.summary),
            isEnabled = extension != null,
            leading = { BrandLogo(bundled.logo, bundled.title) },
        )
    }

@get:StringRes
val BundledExtension.summary: Int
    get() = when (this) {
        BundledExtension.Ghostery -> R.string.blocker_ghostery
        BundledExtension.UBlockOriginLite -> R.string.blocker_ublock
    }

/** What the system lets the browser do. Sites still have to ask for it one by one. */
private fun GroupedList.permissionStep() {
    item { DefaultBrowserRow() }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        item { SystemPermission(Permission.Notifications, listOf(Manifest.permission.POST_NOTIFICATIONS)) }
    }
    item { SystemPermission(Permission.Camera, listOf(Manifest.permission.CAMERA)) }
    item { SystemPermission(Permission.Microphone, listOf(Manifest.permission.RECORD_AUDIO)) }
    item { SystemPermission(Permission.Location, LocationSource.PERMISSIONS.toList()) }
}

@Composable
private fun SystemPermission(permission: Permission, names: List<String>) {
    val context = LocalContext.current
    var isGranted by remember { mutableStateOf(names.any(context::isGranted)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        isGranted = names.any(context::isGranted)
    }
    SwitchRow(
        stringResource(permission.label),
        isGranted,
        { if (!isGranted) launcher.launch(names.toTypedArray()) },
        icon = permission.icon,
        tone = permission.tone,
    )
}

private fun Context.isGranted(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

/** Has the links of other applications open here. */
@Composable
private fun DefaultBrowserRow() {
    val context = LocalContext.current
    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    var isDefault by remember { mutableStateOf(roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)) }
    val requestRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)
    }
    SwitchRow(
        stringResource(R.string.settings_default_browser),
        isDefault,
        { if (!isDefault) requestRole.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_BROWSER)) },
        icon = R.drawable.ic_globe,
        tone = Tone.Lagoon,
        isEnabled = roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER),
    )
}
