package io.github.joynix28.browser.ui

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.ExtensionButton
import io.github.joynix28.browser.engine.PageState
import io.github.joynix28.browser.home.Shortcut
import io.github.joynix28.browser.pages.HomeScreen
import io.github.joynix28.browser.settings.Tone
import io.github.joynix28.browser.settings.ToolbarButton
import io.github.joynix28.browser.tabs.Tab
import kotlinx.coroutines.flow.flowOf
import kotlin.math.roundToInt

/** What the menu is about. */
@Immutable
data class MenuState(
    /** The tab, if there is a page in it. */
    val page: Tab? = null,
    val icon: ByteArray? = null,
    val isBookmarked: Boolean = false,
    /** The buttons of the extensions that run in the tab. */
    val extensions: List<ExtensionButton> = emptyList(),
    val canPin: Boolean = false,
)

/** What the user does in the menu. The menu stays open only where its name says so. */
interface MenuActions {
    fun openTab(isPrivate: Boolean)

    fun open(screen: Screen)

    fun showSite()

    fun share()

    fun toggleBookmarkAndStay()

    fun find()

    fun copyText()

    fun toggleDesktop()

    fun zoomAndStay(step: Int)

    fun press(extension: ExtensionButton)

    fun addShortcut()

    fun addToHomeScreen()

    fun viewSource()

    fun toggleMute()
}

/** What there is to do with the page, and where else there is to go. */
@Composable
fun MenuSheet(browser: Browser, tab: Tab?, actions: BrowserActions, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val page = tab?.takeIf { !it.isNewTab && it.viewId != null }
    val icons by browser.icons.collectAsStateWithLifecycle()
    val buttons by browser.extensions.buttons.collectAsStateWithLifecycle()
    val isBookmarked by remember(page?.url) {
        if (page != null) browser.database.bookmarks().contains(page.url) else flowOf(false)
    }.collectAsStateWithLifecycle(false)
    val icon = page?.let { icons[it.address.host] }
    val commands = browser.engine.commands

    BrowserSheet(onDismiss) {
        MenuContent(
            MenuState(
                page = page,
                icon = icon,
                isBookmarked = isBookmarked,
                extensions = if (page == null) emptyList() else buttons.filter { !page.isPrivate || it.runsInPrivateTabs },
                canPin = remember(context) { HomeScreen.canPin(context) },
            ),
            object : MenuActions {
                private fun leaveAnd(action: () -> Unit) {
                    onDismiss()
                    action()
                }

                private fun withView(action: (Long) -> Unit) = page?.viewId?.let(action) ?: Unit

                override fun openTab(isPrivate: Boolean) = leaveAnd { browser.tabs.open(url = null, isPrivate = isPrivate) }

                override fun open(screen: Screen) = leaveAnd { actions.open(screen) }

                override fun showSite() = leaveAnd(actions::showSite)

                override fun share() = leaveAnd { actions.press(ToolbarButton.Share) }

                override fun toggleBookmarkAndStay() {
                    if (page != null) browser.toggleBookmark(page.url, page.title)
                }

                override fun find() = leaveAnd(actions::find)

                override fun copyText() = leaveAnd { if (page != null) browser.copyPage(page) }

                override fun toggleDesktop() = leaveAnd { if (page != null) browser.tabs.setDesktop(page.id, !page.isDesktop) }

                override fun zoomAndStay(step: Int) = withView { view ->
                    when {
                        step > 0 -> commands.zoomIn(view)
                        step < 0 -> commands.zoomOut(view)
                        else -> commands.resetZoom(view)
                    }
                }

                override fun press(extension: ExtensionButton) = leaveAnd { withView { commands.clickExtension(it, extension) } }

                override fun addShortcut() = leaveAnd {
                    if (page != null) browser.shortcuts.add(Shortcut(page.title, page.url))
                    browser.say(R.string.shortcut_added)
                }

                override fun addToHomeScreen() = leaveAnd { if (page != null) HomeScreen.pin(context, page.url, page.title, icon) }

                override fun viewSource() = leaveAnd { withView(commands::viewSource) }

                override fun toggleMute() = leaveAnd { withView(commands::toggleMute) }
            },
        )
    }
}

@Composable
fun MenuContent(state: MenuState, actions: MenuActions) {
    var showsTools by rememberSaveable { mutableStateOf(false) }
    AnimatedContent(showsTools && state.page != null, label = "menu") { isInTools ->
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isInTools && state.page != null) {
                PageTools(state.page, state.canPin, actions) { showsTools = false }
            } else {
                if (state.page != null) PageMenu(state.page, state, actions) { showsTools = true }
                BrowserMenu(hasPage = state.page != null, actions)
            }
        }
    }
}

/** What is about the page: its name, and what people do with pages most, as large buttons. */
@Composable
private fun PageMenu(page: Tab, state: MenuState, actions: MenuActions, onShowTools: () -> Unit) {
    PageCard(page, state.icon, actions::showSite)
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(R.drawable.ic_share, R.string.action_share, "menu_share", onClick = actions::share)
            Tile(
                if (state.isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
                if (state.isBookmarked) R.string.bookmark_kept else R.string.bookmark_keep,
                "bookmark",
                isOn = state.isBookmarked,
                onClick = actions::toggleBookmarkAndStay,
            )
            Tile(R.drawable.ic_reader, R.string.tile_reader, "menu_reader") { actions.open(Screen.Reader(isSpeaking = false)) }
            Tile(R.drawable.ic_headphones, R.string.tile_listen, "menu_listen") { actions.open(Screen.Reader(isSpeaking = true)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(R.drawable.ic_find, R.string.tile_find, "menu_find", isQuiet = true, onClick = actions::find)
            Tile(R.drawable.ic_copy_all, R.string.tile_copy, "menu_copy", isQuiet = true, onClick = actions::copyText)
            Tile(R.drawable.ic_desktop, R.string.tile_desktop, "menu_desktop", isQuiet = true, isOn = page.isDesktop, onClick = actions::toggleDesktop)
            Tile(R.drawable.ic_sliders, R.string.tile_more, "menu_tools", isQuiet = true, onClick = onShowTools)
        }
    }
    RowGroup {
        ZoomRow((page.page.zoomLevel * 100).roundToInt(), actions)
        state.extensions.forEach { extension -> ExtensionButtonRow(extension, page.viewId) { actions.press(extension) } }
    }
}

/** The page that the menu is about, which leads to what the browser knows of its site. */
@Composable
private fun PageCard(page: Tab, icon: ByteArray?, onClick: () -> Unit) = Row(
    Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(MaterialTheme.shapes.large).clickable(onClick = onClick)
        .padding(horizontal = 4.dp, vertical = 4.dp).testTag("menu_site"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    SiteTile(icon, page.address.host, 48.dp)
    Column(Modifier.weight(1f)) {
        Text(page.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            page.address.site,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    BrowserIcon(R.drawable.ic_shield, stringResource(R.string.menu_site), Modifier.padding(end = 8.dp), MaterialTheme.colorScheme.primary)
}

/** A large button, with its name below its icon. */
@Composable
private fun RowScope.Tile(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    tag: String,
    isOn: Boolean = false,
    isQuiet: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.weight(1f).height(78.dp).semantics { if (isOn) selected = true }.testTag(tag),
        shape = MaterialTheme.shapes.large,
        color = if (isOn) colors.primary else if (isQuiet) cardColor else colors.primaryContainer,
        contentColor = if (isOn) colors.onPrimary else if (isQuiet) colors.onSurface else colors.onPrimaryContainer,
    ) {
        Column(
            Modifier.padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            BrowserIcon(icon, null, Modifier.size(25.dp))
            Text(stringResource(label), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** What is about the browser, whatever the page is. */
@Composable
private fun BrowserMenu(hasPage: Boolean, actions: MenuActions) {
    RowGroup {
        MenuRow(R.drawable.ic_add, R.string.action_new_tab, { actions.openTab(isPrivate = false) }, tag = "menu_new_tab")
        MenuRow(R.drawable.ic_private, R.string.action_new_private_tab, { actions.openTab(isPrivate = true) }, tag = "menu_new_private_tab")
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        LibraryButton(R.drawable.ic_bookmarks, Tone.Sand, R.string.bookmarks, "menu_bookmarks") { actions.open(Screen.Bookmarks) }
        LibraryButton(R.drawable.ic_history, Tone.Sea, R.string.history, "menu_history") { actions.open(Screen.History) }
        LibraryButton(R.drawable.ic_download, Tone.Kelp, R.string.downloads_short, "menu_downloads") { actions.open(Screen.Downloads) }
        LibraryButton(R.drawable.ic_key, Tone.Coral, R.string.passwords_short, "menu_passwords") { actions.open(Screen.Passwords) }
    }
    RowGroup {
        if (!hasPage) MenuRow(R.drawable.ic_extension, R.string.extensions, { actions.open(Screen.Extensions) }, tag = "menu_extensions")
        MenuRow(R.drawable.ic_settings, R.string.settings, { actions.open(Screen.Settings()) }, tag = "menu_settings")
    }
}

/** What is only needed once in a while. */
@Composable
private fun PageTools(page: Tab, canPin: Boolean, actions: MenuActions, onBack: () -> Unit) {
    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(R.drawable.ic_arrow_left, stringResource(R.string.action_back), onBack, Modifier.testTag("menu_back"))
        Text(stringResource(R.string.menu_tools), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleLarge)
    }
    RowGroup {
        MenuRow(R.drawable.ic_bookmark_add, R.string.menu_add_shortcut, actions::addShortcut, tag = "menu_add_shortcut")
        if (canPin) MenuRow(R.drawable.ic_add_to_home, R.string.add_to_home_screen, actions::addToHomeScreen, tag = "menu_add_to_home")
    }
    RowGroup {
        if (PageState.Indicator.PlayingAudio in page.page.indicators || page.page.isMuted) {
            MenuRow(
                if (page.page.isMuted) R.drawable.ic_volume_up else R.drawable.ic_volume_off,
                if (page.page.isMuted) R.string.action_unmute else R.string.action_mute,
                actions::toggleMute,
                tag = "menu_mute",
            )
        }
        MenuRow(R.drawable.ic_script, R.string.menu_source, actions::viewSource, tag = "menu_source")
        MenuRow(R.drawable.ic_shield, R.string.menu_site, actions::showSite, tag = "menu_site_row")
        MenuRow(R.drawable.ic_extension, R.string.extensions, { actions.open(Screen.Extensions) }, tag = "menu_extensions")
    }
}

fun share(context: Context, url: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, url)
        .putExtra(Intent.EXTRA_TITLE, title)
    context.startActivity(Intent.createChooser(intent, null))
}

@Composable
fun MenuRow(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String = "",
    detail: String? = null,
    trailing: @Composable (() -> Unit)? = null,
) = ChoiceRow(
    title = stringResource(label),
    modifier = modifier.testTag(tag),
    icon = icon,
    detail = detail,
    trailing = trailing,
    onClick = onClick,
)

/** Smaller or larger text and pictures, with how large they are now in between. */
@Composable
private fun ZoomRow(percent: Int, actions: MenuActions) {
    val resetLabel = stringResource(R.string.zoom_reset)
    ChoiceRow(
        title = stringResource(R.string.zoom),
        icon = R.drawable.ic_zoom_in,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(R.drawable.ic_remove, stringResource(R.string.zoom_out), { actions.zoomAndStay(-1) }, color = MaterialTheme.colorScheme.primaryContainer)
                Text(
                    "$percent %",
                    Modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = resetLabel, onClick = { actions.zoomAndStay(0) })
                        .padding(vertical = 12.dp).widthIn(min = 54.dp),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                )
                RoundButton(R.drawable.ic_add, stringResource(R.string.zoom_in), { actions.zoomAndStay(1) }, color = MaterialTheme.colorScheme.primaryContainer)
            }
        },
    )
}
