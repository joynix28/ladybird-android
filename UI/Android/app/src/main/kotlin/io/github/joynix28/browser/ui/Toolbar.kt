// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.Command
import io.github.joynix28.browser.settings.Corners
import io.github.joynix28.browser.settings.Labels
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.SearchEngine
import io.github.joynix28.browser.settings.ToolbarLayout
import io.github.joynix28.browser.settings.ToolbarPosition
import io.github.joynix28.browser.ui.theme.LocalIsPrivate
import io.github.joynix28.browser.ui.theme.LocalLook
import io.github.joynix28.browser.ui.water.WaterState
import io.github.joynix28.browser.ui.water.dropOn
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** What there is to show in the toolbar. */
data class ToolbarState(
    /** The address of the page, or null in a new tab. */
    val address: PageAddress?,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isBookmarked: Boolean = false,
    val tabCount: Int = 1,
    /** Whether the home page is another than the new tab that is on the screen. */
    val canGoHome: Boolean = false,
)

/** What the user does with the toolbar. */
interface ToolbarActions {
    fun editAddress()

    fun showSite()

    fun reload()

    fun stop()

    /** Listens to what there is to search for. */
    fun speak()

    /** Goes to the tab before or after this one. */
    fun goToNeighbor(offset: Int)

    fun showTabs()

    fun press(command: Command)
}

/**
 * The toolbar: the address, and the buttons that the user wants there.
 *
 * @param water the water that it lies on, as in a new tab that is all water. The field is a drop there.
 */
@Composable
fun Dock(
    state: ToolbarState,
    actions: ToolbarActions,
    modifier: Modifier = Modifier,
    engine: SearchEngine? = null,
    water: WaterState? = null,
) {
    val look = LocalLook.current
    val isOnWater = water != null
    val colors = MaterialTheme.colorScheme
    val isHome = state.address == null
    val isFloating = look.isToolbarFloating && !isOnWater
    val isAtTop = look.toolbarPosition == ToolbarPosition.Top
    Surface(
        modifier = modifier.then(if (isFloating) Modifier.padding(horizontal = 10.dp, vertical = 6.dp) else Modifier).fillMaxWidth().testTag("toolbar"),
        shape = if (isFloating) MaterialTheme.shapes.extraLarge else RectangleShape,
        color = if (isOnWater) Color.Transparent else if (isFloating) colors.surfaceContainerLow else colors.surface,
        contentColor = if (isOnWater) Color.White else colors.onSurface,
        shadowElevation = if (isFloating) 4.dp else 0.dp,
    ) {
        Column {
            val hasLine = !isFloating && !isHome
            if (hasLine && !isAtTop) HorizontalDivider(color = colors.outlineVariant)
            if (look.toolbarLayout == ToolbarLayout.Simple && !isHome) {
                OneRow(state, look, actions)
            } else {
                Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    HomeButton(state, look, actions)
                    if (isHome) SearchField(engine, actions, water, Modifier.weight(1f)) else AddressField(state, look, actions, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
                    look.toolbarButtons.forEach { ToolbarButton(it, state, look.toolbarLabels, actions, Modifier.weight(1f)) }
                }
            }
            if (hasLine && isAtTop) HorizontalDivider(color = colors.outlineVariant)
        }
    }
}

/** The address and the buttons next to each other. Those that cannot do anything for now are not there, to have room for the address. */
@Composable
private fun OneRow(state: ToolbarState, look: Look, actions: ToolbarActions) = Row(
    Modifier.padding(start = 6.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    HomeButton(state, look, actions)
    val buttons = look.toolbarButtons.filter { state.canPress(it) }
    // Back is where people look for it, which is before the address.
    val (before, after) = buttons.partition { it == Command.Back }
    before.forEach { ToolbarButton(it, state, Labels.Icons, actions) }
    AddressField(state, look, actions, Modifier.weight(1f).padding(horizontal = 4.dp))
    after.forEach { ToolbarButton(it, state, Labels.Icons, actions) }
}

@Composable
private fun HomeButton(state: ToolbarState, look: Look, actions: ToolbarActions) {
    if (!look.hasHomeButton || !state.canGoHome || Command.Home in look.toolbarButtons) return
    ToolbarButton(Command.Home, state, Labels.Icons, actions, Modifier.padding(end = 4.dp))
}

private fun ToolbarState.canPress(command: Command): Boolean = when (command) {
    Command.Back -> canGoBack
    Command.Forward -> canGoForward
    Command.Home -> canGoHome
    else -> address != null || !command.needsPage
}

@Composable
private fun ToolbarButton(command: Command, state: ToolbarState, labels: Labels, actions: ToolbarActions, modifier: Modifier = Modifier) {
    val isBookmark = command == Command.Bookmark && state.isBookmarked
    val isTabs = command == Command.Tabs
    val name = stringResource(command.shortLabel)
    LabeledButton(
        name = if (isTabs && labels == Labels.Names) "$name ${state.tabCount}" else name,
        description = if (isTabs) pluralStringResource(R.plurals.tabs_count, state.tabCount, state.tabCount) else stringResource(command.label),
        labels = labels,
        onClick = { actions.press(command) },
        modifier = modifier.testTag("toolbar_${command.name}"),
        isEnabled = state.canPress(command),
        isOn = isBookmark,
    ) { size ->
        if (isTabs) TabCount(state.tabCount, LocalLook.current.buttonSize.icon) else BrowserIcon(if (isBookmark) R.drawable.ic_bookmark_filled else command.icon, null, size)
    }
}

/** How many tabs there are. */
@Composable
fun TabCount(count: Int, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).border(size * 0.085f, LocalContentColor.current, RoundedCornerShape(size * 0.26f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > MAXIMUM_TAB_COUNT) "∞" else count.toString(),
            style = MaterialTheme.typography.labelSmallEmphasized.copy(
                fontSize = with(LocalDensity.current) { (size * if (count > 9) 0.48f else 0.56f).toSp() },
            ),
        )
    }
}

private const val MAXIMUM_TAB_COUNT = 99

/** The field of a new tab, with the search engine that it asks. On the water, it is a drop. */
@Composable
private fun SearchField(engine: SearchEngine?, actions: ToolbarActions, water: WaterState?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val hint = if (water != null) Color.White else colors.onSurfaceVariant
    val shape = if (water != null && LocalLook.current.corners != Corners.Square) CircleShape else MaterialTheme.shapes.large
    Row(
        modifier.height(LocalLook.current.buttonSize.target + if (water != null) 10.dp else 6.dp)
            .then(if (water != null) Modifier.dropOn(water) else Modifier.background(colors.surfaceContainerHigh, shape))
            .clip(shape)
            .clickable(onClickLabel = stringResource(R.string.address_edit), onClick = actions::editAddress)
            .testTag("address"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(start = if (water != null) 16.dp else 12.dp, end = 12.dp)) {
            if (engine != null && engine != SearchEngine.Own) EngineLogo(engine, size = 28.dp) else BrowserIcon(R.drawable.ic_search, null, Modifier.size(24.dp), hint)
        }
        Text(
            stringResource(R.string.address_hint),
            Modifier.weight(1f),
            color = hint,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconButton(actions::speak, Modifier.testTag("address_speak")) {
            BrowserIcon(R.drawable.ic_mic, stringResource(R.string.widget_speak), Modifier.size(22.dp), hint)
        }
        IconButton({ actions.press(Command.Scan) }, Modifier.padding(end = if (water != null) 6.dp else 0.dp).testTag("address_scan")) {
            BrowserIcon(R.drawable.ic_scan, stringResource(R.string.action_scan), Modifier.size(22.dp), hint)
        }
    }
}

/** The address of the page. Water runs into it while the page loads. */
@Composable
private fun AddressField(state: ToolbarState, look: Look, actions: ToolbarActions, modifier: Modifier) {
    val address = state.address ?: return
    val editLabel = stringResource(R.string.address_edit)
    val colors = MaterialTheme.colorScheme
    val loadingLabel = stringResource(R.string.page_loading)
    Row(
        modifier
            .height(look.buttonSize.target - 2.dp)
            .swipes(look, actions)
            .clip(MaterialTheme.shapes.large)
            .background(colors.surfaceContainerHigh)
            .filling(state.isLoading, colors.primaryContainer)
            .clickable(onClickLabel = editLabel, onClick = actions::editAddress)
            .semantics { if (state.isLoading) stateDescription = loadingLabel }
            .testTag("address"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ConnectionButton(address, actions::showSite)
        Text(
            text = if (look.showsWholeAddress) address.url.removePrefix("https://").removeSuffix("/") else address.site,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconButton(
            onClick = if (state.isLoading) actions::stop else actions::reload,
            modifier = Modifier.size(44.dp).testTag("reload"),
        ) {
            BrowserIcon(
                if (state.isLoading) R.drawable.ic_close else R.drawable.ic_refresh,
                stringResource(if (state.isLoading) R.string.action_stop else R.string.action_reload),
                Modifier.size(20.dp),
                colors.onSurfaceVariant,
            )
        }
    }
}

/**
 * Fills something with water from the left for as long as a page loads.
 *
 * NB: The engine does not tell how much of a page is there. The water gets slower the further it is, and only reaches the other side
 *     once the page is complete.
 */
@Composable
private fun Modifier.filling(isLoading: Boolean, color: Color): Modifier {
    val level = remember { Animatable(0f) }
    val strength = remember { Animatable(0f) }
    LaunchedEffect(isLoading) {
        if (isLoading) {
            level.snapTo(0.04f)
            strength.snapTo(1f)
            level.animateTo(0.9f, tween(FILLING_TIME, easing = { part -> 1f - (1f - part) * (1f - part) * (1f - part) }))
        } else if (strength.value > 0f) {
            level.animateTo(1.06f, tween(260))
            strength.animateTo(0f, tween(360))
        }
    }
    if (strength.value == 0f) return this
    val wave by rememberInfiniteTransition(label = "wave").animateFloat(
        0f,
        2f * PI.toFloat(),
        infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "phase",
    )
    val path = remember { Path() }
    return drawBehind {
        val height = size.height
        val swing = 5.dp.toPx()
        path.reset()
        path.moveTo(0f, 0f)
        for (step in 0..WAVE_STEPS) {
            val y = height * step / WAVE_STEPS
            path.lineTo(level.value * size.width + swing * sin(y / height * 2f * PI.toFloat() + wave), y)
        }
        path.lineTo(0f, height)
        path.close()
        drawPath(path, color, alpha = strength.value)
    }
}

private const val FILLING_TIME = 9_000
private const val WAVE_STEPS = 16

/** What the address says about the connection, which opens what the browser knows about the site. */
@Composable
private fun ConnectionButton(address: PageAddress, onClick: () -> Unit) {
    val (icon, label) = when (address.connection) {
        PageAddress.Connection.Secure -> R.drawable.ic_lock to R.string.connection_secure
        PageAddress.Connection.Insecure -> R.drawable.ic_no_encryption to R.string.connection_insecure
        PageAddress.Connection.Local, PageAddress.Connection.Browser -> R.drawable.ic_document to R.string.connection_browser
    }
    val isInsecure = address.connection == PageAddress.Connection.Insecure
    IconButton(onClick, Modifier.size(44.dp).testTag("site")) {
        BrowserIcon(
            if (LocalIsPrivate.current && !isInsecure) R.drawable.ic_private else icon,
            stringResource(label),
            Modifier.size(18.dp),
            if (isInsecure) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A finger that goes sideways over the address changes the tab, and one that goes up shows all of them. */
@Composable
private fun Modifier.swipes(look: Look, actions: ToolbarActions): Modifier {
    val gestures = look.gestures
    if (!gestures.swipesBetweenTabs && !gestures.swipesUpToTabs) return this
    val distance = with(LocalDensity.current) { SWIPE_DISTANCE.toPx() }
    val current by rememberUpdatedState(actions)
    return pointerInput(gestures) {
        var moved = Offset.Zero
        detectDragGestures(
            onDragStart = { moved = Offset.Zero },
            onDragEnd = {
                when {
                    abs(moved.x) > abs(moved.y) ->
                        if (gestures.swipesBetweenTabs && abs(moved.x) >= distance) current.goToNeighbor(if (moved.x < 0) 1 else -1)
                    gestures.swipesUpToTabs && abs(moved.y) >= distance -> current.showTabs()
                }
            },
        ) { change, amount ->
            change.consume()
            moved += amount
        }
    }
}

private val SWIPE_DISTANCE = 40.dp
