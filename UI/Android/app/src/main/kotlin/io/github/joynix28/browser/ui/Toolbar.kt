package io.github.joynix28.browser.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.Look
import io.github.joynix28.browser.settings.ToolbarButton
import io.github.joynix28.browser.ui.theme.LocalLook
import io.github.joynix28.browser.ui.theme.pill
import kotlin.math.abs
import kotlin.math.roundToInt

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

/** What the user does with the address in the toolbar. */
interface AddressActions {
    fun edit()

    fun showSite()

    fun reload()

    fun stop()

    /** Goes to the tab before or after this one. */
    fun goToNeighbor(offset: Int)
}

/** The address of the page, among the buttons that the user chose. */
@Composable
fun Toolbar(
    state: ToolbarState,
    addressActions: AddressActions,
    onButton: (ToolbarButton) -> Unit,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    Column(modifier) {
        // NB: The engine does not tell how much of a page is there, so this only shows that it loads.
        AnimatedVisibility(state.isLoading, enter = expandVertically(), exit = shrinkVertically()) {
            LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        }
        Row(
            Modifier.fillMaxWidth().height(look.toolbarHeight.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            look.toolbar.before.forEach { ButtonOfToolbar(it, state, look) { onButton(it) } }
            AddressField(state, look, addressActions, Modifier.weight(1f))
            look.toolbar.after.forEach { ButtonOfToolbar(it, state, look) { onButton(it) } }
        }
    }
}

private val Look.toolbarHeight: Int get() = buttonSize.target + 16

/** Whether a button is about the page, which a new tab has none of. */
private val ToolbarButton.needsPage: Boolean
    get() = when (this) {
        ToolbarButton.Back, ToolbarButton.Forward, ToolbarButton.Bookmark, ToolbarButton.Share, ToolbarButton.Find,
        ToolbarButton.Reader, ToolbarButton.Home,
        -> true
        else -> false
    }

@get:StringRes
val ToolbarButton.label: Int
    get() = when (this) {
        ToolbarButton.Back -> R.string.action_back
        ToolbarButton.Forward -> R.string.action_forward
        ToolbarButton.Home -> R.string.action_home
        ToolbarButton.NewTab -> R.string.action_new_tab
        ToolbarButton.NewPrivateTab -> R.string.action_new_private_tab
        ToolbarButton.Tabs -> R.string.tabs_regular
        ToolbarButton.Bookmark -> R.string.bookmark_add
        ToolbarButton.Bookmarks -> R.string.bookmarks
        ToolbarButton.History -> R.string.history
        ToolbarButton.Downloads -> R.string.downloads
        ToolbarButton.Share -> R.string.action_share
        ToolbarButton.Find -> R.string.action_find
        ToolbarButton.Reader -> R.string.action_reader
        ToolbarButton.Menu -> R.string.action_menu
    }

@get:DrawableRes
val ToolbarButton.icon: Int
    get() = when (this) {
        ToolbarButton.Back -> R.drawable.ic_arrow_back
        ToolbarButton.Forward -> R.drawable.ic_arrow_forward
        ToolbarButton.Home -> R.drawable.ic_home
        ToolbarButton.NewTab -> R.drawable.ic_add
        ToolbarButton.NewPrivateTab -> R.drawable.ic_private
        ToolbarButton.Tabs -> R.drawable.ic_tab
        ToolbarButton.Bookmark -> R.drawable.ic_bookmark
        ToolbarButton.Bookmarks -> R.drawable.ic_bookmarks
        ToolbarButton.History -> R.drawable.ic_history
        ToolbarButton.Downloads -> R.drawable.ic_download
        ToolbarButton.Share -> R.drawable.ic_share
        ToolbarButton.Find -> R.drawable.ic_find
        ToolbarButton.Reader -> R.drawable.ic_reader
        ToolbarButton.Menu -> R.drawable.ic_more
    }

@Composable
private fun ButtonOfToolbar(button: ToolbarButton, state: ToolbarState, look: Look, onClick: () -> Unit) {
    if (button.needsPage && state.address == null) return
    val size = look.buttonSize
    if (button == ToolbarButton.Tabs) return TabsButton(state.tabCount, look, onClick)
    val isBookmarked = button == ToolbarButton.Bookmark && state.isBookmarked
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(size.target.dp).testTag("toolbar_${button.name.lowercase()}"),
        enabled = when (button) {
            ToolbarButton.Back -> state.canGoBack
            ToolbarButton.Forward -> state.canGoForward
            else -> true
        },
    ) {
        BrowserIcon(
            if (isBookmarked) R.drawable.ic_bookmark_filled else button.icon,
            stringResource(if (isBookmarked) R.string.bookmark_remove else button.label),
            Modifier.size(size.icon.dp),
        )
    }
}

@Composable
private fun TabsButton(count: Int, look: Look, onClick: () -> Unit) {
    val description = pluralStringResource(R.plurals.tabs_count, count, count)
    val size = look.buttonSize
    IconButton(
        onClick,
        Modifier.size(size.target.dp).testTag("tabs").semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            BrowserIcon(R.drawable.ic_square, null, Modifier.size((size.icon + 4).dp))
            Text(
                if (count > 99) "99+" else count.toString(),
                style = MaterialTheme.typography.labelSmallEmphasized,
            )
        }
    }
}

@Composable
private fun AddressField(state: ToolbarState, look: Look, actions: AddressActions, modifier: Modifier) {
    val address = state.address
    val editLabel = stringResource(R.string.address_edit)
    val shape = look.corners.pill
    val isCentered = look.toolbar.centersAddress
    Surface(
        modifier = modifier.height(look.buttonSize.target.dp).padding(horizontal = 4.dp).swipeToNeighbor(actions::goToNeighbor),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (address == null) {
                BrowserIcon(
                    R.drawable.ic_search,
                    null,
                    Modifier.padding(start = 16.dp).size(20.dp),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                ConnectionButton(address, actions::showSite)
            }
            Text(
                text = when {
                    address == null -> stringResource(R.string.address_hint)
                    look.toolbar.showsWholeAddress -> address.url.removePrefix("https://")
                    else -> address.site
                },
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .clickable(onClickLabel = editLabel, onClick = actions::edit)
                    .padding(start = if (address == null) 12.dp else 0.dp, top = 12.dp, bottom = 12.dp)
                    .testTag("address"),
                style = MaterialTheme.typography.bodyLarge,
                color = if (address == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textAlign = if (isCentered) TextAlign.Center else TextAlign.Start,
                maxLines = 1,
                // The end of a host says whose it is, so what does not fit is left out at its start. In a whole address the
                // host comes first.
                overflow = if (look.toolbar.showsWholeAddress) TextOverflow.Ellipsis else TextOverflow.StartEllipsis,
            )
            if (address != null) {
                IconButton(onClick = if (state.isLoading) actions::stop else actions::reload) {
                    BrowserIcon(
                        if (state.isLoading) R.drawable.ic_close else R.drawable.ic_refresh,
                        stringResource(if (state.isLoading) R.string.action_stop else R.string.action_reload),
                        Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/** Has the field follow a finger to the side, and go to the tab next to this one if it went far enough. */
@Composable
private fun Modifier.swipeToNeighbor(onSwipe: (Int) -> Unit): Modifier {
    var distance by remember { mutableFloatStateOf(0f) }
    val threshold = with(LocalDensity.current) { SWIPE_DISTANCE.toPx() }
    return draggable(
        rememberDraggableState { distance = (distance + it).coerceIn(-threshold * 1.5f, threshold * 1.5f) },
        Orientation.Horizontal,
        onDragStopped = {
            if (abs(distance) >= threshold) onSwipe(if (distance > 0) -1 else 1)
            distance = 0f
        },
    ).offset { IntOffset((distance / 2).roundToInt(), 0) }
}

private val SWIPE_DISTANCE = 64.dp

@Composable
private fun ConnectionButton(address: PageAddress, onClick: () -> Unit) {
    val (icon, description) = when (address.connection) {
        PageAddress.Connection.Secure -> R.drawable.ic_lock to R.string.connection_secure
        PageAddress.Connection.Insecure -> R.drawable.ic_lock_open to R.string.connection_insecure
        PageAddress.Connection.Local, PageAddress.Connection.Browser -> R.drawable.ic_info to R.string.connection_browser
    }
    val isInsecure = address.connection == PageAddress.Connection.Insecure
    IconButton(onClick) {
        BrowserIcon(
            icon,
            stringResource(description),
            Modifier.size(18.dp),
            if (isInsecure) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
