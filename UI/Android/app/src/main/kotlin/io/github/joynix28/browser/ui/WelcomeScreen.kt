// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.InstalledExtension
import io.github.joynix28.browser.engine.Permission
import io.github.joynix28.browser.extensions.BundledExtension
import io.github.joynix28.browser.location.LocationSource
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.HomeBlock
import io.github.joynix28.browser.settings.HomeLook
import io.github.joynix28.browser.settings.Labels
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.SearchEngine
import io.github.joynix28.browser.settings.SearchTrait
import io.github.joynix28.browser.settings.Theme
import io.github.joynix28.browser.settings.ToolbarLayout
import io.github.joynix28.browser.settings.ToolbarPosition
import io.github.joynix28.browser.settings.Water
import io.github.joynix28.browser.settings.WaterHeight
import io.github.joynix28.browser.ui.theme.LocalWater
import io.github.joynix28.browser.ui.water.Shore
import io.github.joynix28.browser.ui.water.WaterSurface
import io.github.joynix28.browser.ui.water.rememberWaterState
import io.github.joynix28.browser.ui.water.ripplesIn
import kotlinx.coroutines.launch

private enum class Step(@param:StringRes val title: Int, @param:StringRes val text: Int) {
    Hello(R.string.welcome_hello, R.string.welcome_hello_text),
    Water(R.string.welcome_water, R.string.welcome_water_text),
    Home(R.string.welcome_home, R.string.welcome_home_text),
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
        WaterSurface(Modifier.matchParentSize(), water, { Shore(shore) })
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
                IconButton({ goTo(pager.currentPage - 1) }, Modifier.size(54.dp).testTag("welcome_back")) {
                    BrowserIcon(R.drawable.ic_arrow_left, stringResource(R.string.action_back))
                }
            }
            val isLast = pager.currentPage == Step.entries.lastIndex
            val label = when (step) {
                Step.Hello -> R.string.welcome_begin
                Step.Ready -> R.string.welcome_done
                else -> R.string.action_next
            }
            val goOn = { if (isLast) onDone() else goTo(pager.currentPage + 1).let {} }
            val place = Modifier.weight(1f).testTag("welcome_next")
            if (step.isAllWater) {
                DropButton(water, goOn, place) { Text(stringResource(label)) }
            } else {
                MainButton(goOn, place.height(54.dp)) { Text(stringResource(label), style = MaterialTheme.typography.titleMedium) }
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
        val style = MaterialTheme.typography.run { if (step.isAllWater) displayLargeEmphasized else displaySmallEmphasized }
        Text(stringResource(step.title), Modifier.semantics { heading() }, color = Color.White, style = style.copy(shadow = shadow))
        Text(stringResource(step.text), color = Color.White, style = MaterialTheme.typography.bodyLargeEmphasized.copy(shadow = shadow))
    }
    if (step.isAllWater) return@Column
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 72.dp, bottom = BUTTON_ROOM + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
    ) {
        when (step) {
            Step.Water -> waterStep(settings, onChange)
            Step.Home -> homeStep(settings.look.home) { change -> onChange { it.copy(look = it.look.copy(home = change(it.look.home))) } }
            Step.Search -> searchStep(settings, onChange)
            Step.Toolbar -> toolbarStep(settings, onChange)
            Step.Blockers -> groups { blockerStep(extensions, onSwitchExtension) }
            Step.Permissions -> groups { permissionStep() }
            Step.Hello, Step.Ready -> {}
        }
    }
}

private fun LazyListScope.homeStep(home: HomeLook, onChange: ((HomeLook) -> HomeLook) -> Unit) {
    item {
        Segments(WaterHeight.entries, home.water, { height -> onChange { it.copy(water = height) } }, { stringResource(it.label) }, { "welcome_water_${it.name}" })
    }
    items(listOf(HomeBlock.LastPage, HomeBlock.Library, HomeBlock.Bookmarks)) { block ->
        SwitchRow(stringResource(block.label), block in home.blocks, { isOn ->
            onChange { it.copy(blocks = if (isOn) it.blocks + block else it.blocks - block) }
        })
    }
    item { SwitchRow(stringResource(R.string.home_greeting), home.greets, { isOn -> onChange { it.copy(greets = isOn) } }) }
    if (home.greets) item { NameField(home.name) { name -> onChange { it.copy(name = name) } } }
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit) = OutlinedTextField(
    name,
    { onChange(it.take(MAXIMUM_NAME)) },
    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).testTag("welcome_name"),
    label = { Text(stringResource(R.string.welcome_name_label)) },
    supportingText = { Text(stringResource(R.string.welcome_name_text)) },
    singleLine = true,
    shape = MaterialTheme.shapes.medium,
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
)

private const val MAXIMUM_NAME = 24

private fun LazyListScope.waterStep(settings: BrowserSettings, onChange: ((BrowserSettings) -> BrowserSettings) -> Unit) {
    item { Waters(settings.look, onChoose = { water -> onChange { it.copy(look = it.look.copy(water = water)) } }, onPick = null) }
    item { Spacer(Modifier.height(16.dp)) }
    item {
        Segments(Theme.entries, settings.theme, { theme -> onChange { it.copy(theme = theme) } }, { stringResource(it.label) }, { "welcome_theme_${it.name}" })
    }
    item {
        SwitchRow(stringResource(R.string.customize_moving), settings.look.isWaterMoving, { isOn ->
            onChange { it.copy(look = it.look.copy(isWaterMoving = isOn)) }
        })
    }
}

private fun LazyListScope.searchStep(settings: BrowserSettings, onChange: ((BrowserSettings) -> BrowserSettings) -> Unit) =
    items(SearchEngine.entries - SearchEngine.Own) { engine ->
        EngineRow(engine, settings.searchEngine == engine, "engine_${engine.name}") { onChange { it.copy(searchEngine = engine) } }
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
    val look = settings.look
    fun change(change: (Look) -> Look) = onChange { it.copy(look = change(it.look)) }
    item { LookPreview(look, settings.searchEngine) }
    item { Spacer(Modifier.height(14.dp)) }
    item {
        Segments(
            ToolbarPosition.entries,
            look.toolbarPosition,
            { position -> change { it.copy(toolbarPosition = position) } },
            { stringResource(if (it == ToolbarPosition.Top) R.string.customize_top else R.string.customize_bottom) },
            { "welcome_position_${it.name}" },
        )
    }
    item {
        Segments(ToolbarLayout.entries, look.toolbarLayout, { layout -> change { it.copy(toolbarLayout = layout) } }, { stringResource(it.label) }, { "welcome_layout_${it.name}" })
    }
    item {
        Segments(Labels.entries, look.toolbarLabels, { labels -> change { it.copy(toolbarLabels = labels) } }, { stringResource(it.label) }, { "welcome_labels_${it.name}" })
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
    item { SystemPermission(Permission.Notifications, listOf(Manifest.permission.POST_NOTIFICATIONS)) }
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
        icon = R.drawable.ic_default_browser,
        isEnabled = roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER),
    )
}
