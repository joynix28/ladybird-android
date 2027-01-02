package io.github.joynix28.browser.ui

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.PageState
import io.github.joynix28.browser.home.Shortcut
import io.github.joynix28.browser.pages.HomeScreen
import io.github.joynix28.browser.settings.ToolbarButton
import io.github.joynix28.browser.tabs.Tab
import kotlin.math.roundToInt

/** What there is to do with the page, and where else there is to go. */
@Composable
fun MenuSheet(browser: Browser, tab: Tab?, actions: BrowserActions, onDismiss: () -> Unit) {
    var showsTools by rememberSaveable { mutableStateOf(false) }
    fun choose(action: () -> Unit): () -> Unit = {
        onDismiss()
        action()
    }

    BrowserSheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            if (showsTools && tab != null) {
                MenuRow(R.drawable.ic_arrow_left, R.string.menu_tools, onClick = { showsTools = false }, tag = "menu_back")
                Separator()
                PageTools(browser, tab, actions, ::choose)
            } else {
                MainMenu(browser, tab, actions, ::choose, onShowTools = { showsTools = true })
            }
        }
    }
}

@Composable
private fun ColumnScope.MainMenu(
    browser: Browser,
    tab: Tab?,
    actions: BrowserActions,
    choose: (() -> Unit) -> () -> Unit,
    onShowTools: () -> Unit,
) {
    val commands = browser.engine.commands
    val page = tab?.takeIf { !it.isNewTab }
    val viewId = page?.viewId
    if (page != null) {
        PageButtons(browser, page, actions, choose)
        Separator()
    }
    MenuRow(R.drawable.ic_add, R.string.action_new_tab, choose { browser.tabs.open(url = null) }, tag = "menu_new_tab")
    MenuRow(
        R.drawable.ic_private,
        R.string.action_new_private_tab,
        choose { browser.tabs.open(url = null, isPrivate = true) },
        tag = "menu_new_private_tab",
    )
    Separator()
    MenuRow(R.drawable.ic_bookmarks, R.string.bookmarks, choose { actions.open(Screen.Bookmarks) }, tag = "menu_bookmarks")
    MenuRow(R.drawable.ic_history, R.string.history, choose { actions.open(Screen.History) }, tag = "menu_history")
    MenuRow(R.drawable.ic_download, R.string.downloads, choose { actions.open(Screen.Downloads) }, tag = "menu_downloads")
    MenuRow(R.drawable.ic_key, R.string.passwords, choose { actions.open(Screen.Passwords) }, tag = "menu_passwords")
    Separator()
    if (page != null && viewId != null) {
        ExtensionButtons(browser, page, onPress = choose {})
        MenuRow(R.drawable.ic_find, R.string.action_find, choose(actions::find), tag = "menu_find")
        MenuRow(R.drawable.ic_reader, R.string.action_reader, choose { actions.open(Screen.Reader) }, tag = "menu_reader")
        SwitchRow(
            title = stringResource(R.string.action_desktop_site),
            isOn = page.isDesktop,
            onChange = { isOn -> choose { browser.tabs.setDesktop(page.id, isOn) }() },
            modifier = Modifier.testTag("menu_desktop"),
            icon = R.drawable.ic_desktop,
        )
        ZoomRow(
            percent = (page.page.zoomLevel * 100).roundToInt(),
            onZoomOut = { commands.zoomOut(viewId) },
            onReset = { commands.resetZoom(viewId) },
            onZoomIn = { commands.zoomIn(viewId) },
        )
        MenuRow(
            R.drawable.ic_tune,
            R.string.menu_tools,
            onShowTools,
            tag = "menu_tools",
            trailing = { BrowserIcon(R.drawable.ic_chevron_right, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        )
        Separator()
    }
    MenuRow(R.drawable.ic_settings, R.string.settings, choose { actions.open(Screen.Settings()) }, tag = "menu_settings")
}

/** The buttons that are about the page, in one row at the top of the menu. */
@Composable
private fun PageButtons(browser: Browser, page: Tab, actions: BrowserActions, choose: (() -> Unit) -> () -> Unit) {
    val isBookmarked by remember(page.url) { browser.database.bookmarks().contains(page.url) }.collectAsStateWithLifecycle(false)
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        MenuButton(R.drawable.ic_arrow_left, R.string.action_back, page.page.canGoBack, choose(actions::goBack))
        MenuButton(R.drawable.ic_arrow_right, R.string.action_forward, page.page.canGoForward, choose(actions::goForward))
        MenuButton(
            if (isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
            if (isBookmarked) R.string.bookmark_remove else R.string.bookmark_add,
            tag = "bookmark",
            onClick = { browser.toggleBookmark(page.url, page.title) },
        )
        MenuButton(R.drawable.ic_share, R.string.action_share, onClick = choose { actions.press(ToolbarButton.Share) })
        if (page.page.isLoading) {
            MenuButton(R.drawable.ic_close, R.string.action_stop, onClick = choose(actions::stop))
        } else {
            MenuButton(R.drawable.ic_refresh, R.string.action_reload, onClick = choose(actions::reload))
        }
    }
}

@Composable
private fun MenuButton(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    isEnabled: Boolean = true,
    onClick: () -> Unit,
    tag: String = "",
) = IconButton(onClick, Modifier.size(56.dp).testTag(tag), enabled = isEnabled) { BrowserIcon(icon, stringResource(label)) }

/** What is only needed once in a while. */
@Composable
private fun ColumnScope.PageTools(browser: Browser, tab: Tab, actions: BrowserActions, choose: (() -> Unit) -> () -> Unit) {
    val context = LocalContext.current
    val icons by browser.icons.collectAsStateWithLifecycle()
    val viewId = tab.viewId ?: return
    val commands = browser.engine.commands
    MenuRow(R.drawable.ic_bookmark_add, R.string.menu_add_shortcut, choose {
        browser.shortcuts.add(Shortcut(tab.title, tab.url))
    }, tag = "menu_add_shortcut")
    if (HomeScreen.canPin(context)) {
        MenuRow(R.drawable.ic_add_to_home, R.string.add_to_home_screen, choose {
            HomeScreen.pin(context, tab.url, tab.title, icons[tab.address.host])
        }, tag = "menu_add_to_home")
    }
    MenuRow(R.drawable.ic_script, R.string.menu_source, choose { commands.viewSource(viewId) }, tag = "menu_source")
    if (PageState.Indicator.PlayingAudio in tab.page.indicators || tab.page.isMuted) {
        MenuRow(
            if (tab.page.isMuted) R.drawable.ic_volume_up else R.drawable.ic_volume_off,
            if (tab.page.isMuted) R.string.action_unmute else R.string.action_mute,
            choose { commands.toggleMute(viewId) },
            tag = "menu_mute",
        )
    }
    MenuRow(R.drawable.ic_shield, R.string.menu_site, choose(actions::showSite), tag = "menu_site")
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
    modifier = modifier.heightIn(min = 48.dp).testTag(tag),
    icon = icon,
    detail = detail,
    trailing = trailing,
    onClick = onClick,
)

@Composable
private fun ZoomRow(percent: Int, onZoomOut: () -> Unit, onReset: () -> Unit, onZoomIn: () -> Unit) {
    val resetLabel = stringResource(R.string.zoom_reset)
    ChoiceRow(
        title = stringResource(R.string.zoom),
        icon = R.drawable.ic_format_size,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onZoomOut) { BrowserIcon(R.drawable.ic_zoom_out, stringResource(R.string.zoom_out)) }
                Text(
                    "$percent %",
                    Modifier.clickable(onClickLabel = resetLabel, onClick = onReset).padding(vertical = 12.dp).widthIn(min = 52.dp),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                )
                IconButton(onClick = onZoomIn) { BrowserIcon(R.drawable.ic_zoom_in, stringResource(R.string.zoom_in)) }
            }
        },
    )
}
