package io.github.joynix28.browser.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.SearchEngine
import io.github.joynix28.browser.settings.Tone
import io.github.joynix28.browser.settings.ToolbarButton
import io.github.joynix28.browser.settings.ToolbarLayout
import io.github.joynix28.browser.ui.theme.LocalIsPrivate
import io.github.joynix28.browser.ui.theme.LocalLook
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
)

/** What the user does with the toolbar. */
interface ToolbarActions {
    fun editAddress()

    fun showSite()

    fun reload()

    fun stop()

    fun goBack()

    fun goForward()

    fun showTabs()

    fun showMenu()

    /** Listens to what there is to search for. */
    fun speak()

    /** Reads a code with the camera, and opens what is in it. */
    fun scan()

    /** Goes to the tab before or after this one. */
    fun goToNeighbor(offset: Int)

    fun press(button: ToolbarButton)
}

/**
 * The toolbar: a card that floats above the page. In a new tab it has a large field to search with, which gets small once there is
 * a page.
 */
@Composable
fun Dock(state: ToolbarState, actions: ToolbarActions, modifier: Modifier = Modifier, engine: SearchEngine? = null) {
    val look = LocalLook.current
    val isHome = state.address == null
    val isExpanded = look.toolbarLayout == ToolbarLayout.Expanded || isHome
    Surface(
        modifier = modifier.padding(horizontal = 10.dp, vertical = 6.dp).fillMaxWidth().testTag("toolbar"),
        shape = RoundedCornerShape(28.dp),
        color = cardColor,
        shadowElevation = 5.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Column(Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()).padding(6.dp)) {
            if (isExpanded) {
                if (isHome) SearchField(engine, actions) else AddressField(state, look, actions, Modifier.fillMaxWidth())
                Buttons(state, actions, Modifier.padding(top = 2.dp))
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BackButton(state, actions)
                    if (state.canGoForward) ForwardButton(state, actions)
                    AddressField(state, look, actions, Modifier.weight(1f).padding(horizontal = 2.dp))
                    look.shortcut?.let { ShortcutButton(it, state, actions) }
                    TabsButton(state.tabCount, actions::showTabs)
                    MenuButton(actions)
                }
            }
        }
    }
}

/** All buttons, each at the same place whatever the page is. */
@Composable
private fun Buttons(state: ToolbarState, actions: ToolbarActions, modifier: Modifier) = Row(
    modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
) {
    BackButton(state, actions)
    ForwardButton(state, actions)
    ToolbarIcon(R.drawable.ic_add, stringResource(R.string.action_new_tab), "toolbar_new_tab") { actions.press(ToolbarButton.NewTab) }
    TabsButton(state.tabCount, actions::showTabs)
    MenuButton(actions)
}

@Composable
private fun BackButton(state: ToolbarState, actions: ToolbarActions) =
    ToolbarIcon(R.drawable.ic_arrow_left, stringResource(R.string.action_back), "toolbar_back", state.canGoBack, actions::goBack)

@Composable
private fun ForwardButton(state: ToolbarState, actions: ToolbarActions) =
    ToolbarIcon(R.drawable.ic_arrow_right, stringResource(R.string.action_forward), "toolbar_forward", state.canGoForward, actions::goForward)

@Composable
private fun MenuButton(actions: ToolbarActions) =
    ToolbarIcon(R.drawable.ic_more, stringResource(R.string.action_menu), "toolbar_menu", onClick = actions::showMenu)

/** The button that the user chose for the small toolbar. */
@Composable
private fun ShortcutButton(button: ToolbarButton, state: ToolbarState, actions: ToolbarActions) = ToolbarIcon(
    icon = if (button == ToolbarButton.Bookmark && state.isBookmarked) R.drawable.ic_bookmark_filled else button.icon,
    label = stringResource(button.label),
    tag = "toolbar_shortcut",
    isEnabled = !button.needsPage || state.address != null,
) { actions.press(button) }

@Composable
private fun ToolbarIcon(
    @DrawableRes icon: Int,
    label: String,
    tag: String,
    isEnabled: Boolean = true,
    onClick: () -> Unit,
) {
    val isLarge = LocalLook.current.hasLargeButtons
    IconButton(
        onClick,
        modifier = Modifier.size(if (isLarge) 56.dp else 46.dp).testTag(tag),
        enabled = isEnabled,
        shapes = IconButtonDefaults.shapes(),
    ) {
        BrowserIcon(icon, label, Modifier.size(if (isLarge) 28.dp else 24.dp))
    }
}

@Composable
private fun TabsButton(count: Int, onClick: () -> Unit) {
    val description = pluralStringResource(R.plurals.tabs_count, count, count)
    val isLarge = LocalLook.current.hasLargeButtons
    IconButton(
        onClick,
        modifier = Modifier.size(if (isLarge) 56.dp else 46.dp).testTag("tabs").semantics { contentDescription = description },
        shapes = IconButtonDefaults.shapes(),
    ) { TabCount(count, if (isLarge) 28.dp else 24.dp) }
}

/** How many tabs there are, on a stone. */
@Composable
fun TabCount(count: Int, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).border(size * 0.085f, LocalContentColor.current, RoundedCornerShape(size * 0.32f)),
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

/** The field of a new tab, with the search engine that it asks. */
@Composable
private fun SearchField(engine: SearchEngine?, actions: ToolbarActions) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().height(if (LocalLook.current.hasLargeButtons) 64.dp else 56.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(colors.surfaceContainerHigh)
            .clickable(onClickLabel = stringResource(R.string.address_edit), onClick = actions::editAddress)
            .testTag("address"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(start = 10.dp, end = 12.dp)) {
            if (engine != null) EngineLogo(engine, size = 36.dp) else StoneIcon(R.drawable.ic_search, Tone.Lagoon, size = 36.dp)
        }
        Text(
            stringResource(R.string.address_hint),
            Modifier.weight(1f),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconButton(actions::speak, Modifier.size(46.dp).testTag("address_speak")) {
            BrowserIcon(R.drawable.ic_mic, stringResource(R.string.widget_speak), Modifier.size(22.dp), colors.onSurfaceVariant)
        }
        IconButton(actions::scan, Modifier.padding(end = 4.dp).size(46.dp).testTag("address_scan")) {
            BrowserIcon(R.drawable.ic_scan, stringResource(R.string.action_scan), Modifier.size(22.dp), colors.onSurfaceVariant)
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
            .height(if (look.hasLargeButtons) 54.dp else 46.dp)
            .swipes(look, actions)
            .clip(RoundedCornerShape(22.dp))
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
            style = MaterialTheme.typography.bodyLargeEmphasized,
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

/** Whether a button is about the page, which a new tab has none of. */
val ToolbarButton.needsPage: Boolean
    get() = when (this) {
        ToolbarButton.NewTab, ToolbarButton.Downloads -> false
        else -> true
    }

@get:StringRes
val ToolbarButton.label: Int
    get() = when (this) {
        ToolbarButton.NewTab -> R.string.action_new_tab
        ToolbarButton.Share -> R.string.action_share
        ToolbarButton.Bookmark -> R.string.bookmark_add
        ToolbarButton.Home -> R.string.action_home
        ToolbarButton.Back -> R.string.action_back
        ToolbarButton.Forward -> R.string.action_forward
        ToolbarButton.Reload -> R.string.action_reload
        ToolbarButton.Find -> R.string.action_find
        ToolbarButton.Reader -> R.string.action_reader
        ToolbarButton.Downloads -> R.string.downloads
    }

@get:DrawableRes
val ToolbarButton.icon: Int
    get() = when (this) {
        ToolbarButton.NewTab -> R.drawable.ic_add
        ToolbarButton.Share -> R.drawable.ic_share
        ToolbarButton.Bookmark -> R.drawable.ic_bookmark
        ToolbarButton.Home -> R.drawable.ic_home
        ToolbarButton.Back -> R.drawable.ic_arrow_left
        ToolbarButton.Forward -> R.drawable.ic_arrow_right
        ToolbarButton.Reload -> R.drawable.ic_refresh
        ToolbarButton.Find -> R.drawable.ic_find
        ToolbarButton.Reader -> R.drawable.ic_reader
        ToolbarButton.Downloads -> R.drawable.ic_download
    }
