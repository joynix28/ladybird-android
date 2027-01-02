package io.github.joynix28.browser.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.ToolbarButton
import io.github.joynix28.browser.settings.ToolbarLayout
import io.github.joynix28.browser.ui.theme.LocalIsPrivate
import io.github.joynix28.browser.ui.theme.LocalLook
import kotlin.math.abs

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

    /** Goes to the tab before or after this one. */
    fun goToNeighbor(offset: Int)

    fun press(button: ToolbarButton)
}

/** The row with the address. In the simple toolbar, the buttons are in it as well. */
@Composable
fun AddressRow(state: ToolbarState, actions: ToolbarActions, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    Row(
        modifier.fillMaxWidth().height(if (look.hasLargeButtons) 64.dp else 56.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AddressField(state, look, actions, Modifier.weight(1f))
        if (look.toolbarLayout == ToolbarLayout.Simple) {
            look.shortcut?.let { shortcut ->
                ToolbarIcon(
                    icon = if (shortcut == ToolbarButton.Bookmark && state.isBookmarked) R.drawable.ic_bookmark_filled else shortcut.icon,
                    label = stringResource(shortcut.label),
                    tag = "toolbar_shortcut",
                    isEnabled = !shortcut.needsPage || state.address != null,
                ) { actions.press(shortcut) }
            }
            TabsButton(state.tabCount, actions::showTabs)
            ToolbarIcon(R.drawable.ic_more, stringResource(R.string.action_menu), "toolbar_menu", onClick = actions::showMenu)
        }
    }
}

/** The row with the buttons, in the larger toolbar. */
@Composable
fun ButtonRow(state: ToolbarState, actions: ToolbarActions, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    Row(
        modifier.fillMaxWidth().height(if (look.hasLargeButtons) 60.dp else 50.dp).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolbarIcon(R.drawable.ic_arrow_left, stringResource(R.string.action_back), "toolbar_back", state.canGoBack, actions::goBack)
        ToolbarIcon(
            R.drawable.ic_arrow_right,
            stringResource(R.string.action_forward),
            "toolbar_forward",
            state.canGoForward,
            actions::goForward,
        )
        ToolbarIcon(R.drawable.ic_add, stringResource(R.string.action_new_tab), "toolbar_new_tab") { actions.press(ToolbarButton.NewTab) }
        TabsButton(state.tabCount, actions::showTabs)
        ToolbarIcon(R.drawable.ic_more, stringResource(R.string.action_menu), "toolbar_menu", onClick = actions::showMenu)
    }
}

@Composable
private fun ToolbarIcon(
    @DrawableRes icon: Int,
    label: String,
    tag: String,
    isEnabled: Boolean = true,
    onClick: () -> Unit,
) {
    val isLarge = LocalLook.current.hasLargeButtons
    IconButton(onClick, Modifier.size(if (isLarge) 56.dp else 48.dp).testTag(tag), enabled = isEnabled) {
        BrowserIcon(icon, label, Modifier.size(if (isLarge) 28.dp else 24.dp))
    }
}

@Composable
private fun TabsButton(count: Int, onClick: () -> Unit) {
    val description = pluralStringResource(R.plurals.tabs_count, count, count)
    val isLarge = LocalLook.current.hasLargeButtons
    IconButton(onClick, Modifier.size(if (isLarge) 56.dp else 48.dp).testTag("tabs").semantics { contentDescription = description }) {
        TabCount(count, if (isLarge) 26.dp else 22.dp)
    }
}

/** How many tabs there are, in a square that stands for one. */
@Composable
fun TabCount(count: Int, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).border(size * 0.085f, LocalContentColor.current, RoundedCornerShape(size * 0.2f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > MAXIMUM_TAB_COUNT) "∞" else count.toString(),
            style = MaterialTheme.typography.labelSmallEmphasized.copy(
                fontSize = with(LocalDensity.current) { (size * if (count > 9) 0.5f else 0.58f).toSp() },
            ),
        )
    }
}

private const val MAXIMUM_TAB_COUNT = 99

@Composable
private fun AddressField(state: ToolbarState, look: Look, actions: ToolbarActions, modifier: Modifier) {
    val address = state.address
    val editLabel = stringResource(R.string.address_edit)
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .height(if (look.hasLargeButtons) 50.dp else 42.dp)
            .swipes(look, actions)
            .clip(MaterialTheme.shapes.medium)
            .background(colors.surfaceContainerHigh)
            .clickable(onClickLabel = editLabel, onClick = actions::editAddress)
            .testTag("address"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (address == null) {
            BrowserIcon(R.drawable.ic_search, null, Modifier.padding(start = 12.dp, end = 10.dp).size(20.dp), colors.onSurfaceVariant)
            Text(
                stringResource(R.string.address_hint),
                Modifier.weight(1f).padding(end = 12.dp),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            return@Row
        }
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
            modifier = Modifier.size(42.dp).testTag("reload"),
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

/** What the address says about the connection, which opens what the browser knows about the site. */
@Composable
private fun ConnectionButton(address: PageAddress, onClick: () -> Unit) {
    val (icon, label) = when (address.connection) {
        PageAddress.Connection.Secure -> R.drawable.ic_lock to R.string.connection_secure
        PageAddress.Connection.Insecure -> R.drawable.ic_no_encryption to R.string.connection_insecure
        PageAddress.Connection.Local, PageAddress.Connection.Browser -> R.drawable.ic_document to R.string.connection_browser
    }
    val isInsecure = address.connection == PageAddress.Connection.Insecure
    IconButton(onClick, Modifier.size(42.dp).testTag("site")) {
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
