package io.github.joynix28.browser.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.ContextMenu
import io.github.joynix28.browser.engine.EngineCommands.MenuAction
import io.github.joynix28.browser.engine.EngineCommands.MenuTarget
import io.github.joynix28.browser.engine.MediaMenuAction
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Protection
import io.github.joynix28.browser.tabs.Tab

/** What the user can do with what the finger stayed on: a link, a picture, text or something that plays. */
@Composable
fun ContextMenuSheet(browser: Browser, settings: BrowserSettings, tab: Tab, menu: ContextMenu, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val viewId = tab.viewId ?: return
    val commands = browser.engine.commands

    fun choose(action: () -> Unit): () -> Unit = {
        onDismiss()
        action()
    }

    BrowserSheet(onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            (menu.linkUrl ?: menu.selectedText ?: menu.resourceUrl)?.let { subject ->
                Text(
                    subject,
                    Modifier.padding(horizontal = 24.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            menu.selectedText?.let { text ->
                RowGroup {
                    MenuRow(R.drawable.ic_content_copy, R.string.action_copy, choose { commands.copy(viewId) })
                    MenuRow(R.drawable.ic_search, R.string.menu_search_text, choose {
                        browser.tabs.open(settings.searchUrl(text), tab.isPrivate, openedFrom = tab.id)
                    })
                    MenuRow(R.drawable.ic_share, R.string.action_share, choose { share(context, text, "") })
                }
            }
            menu.linkUrl?.let { url ->
                RowGroup {
                    fun go(action: MenuAction) = choose { commands.navigateFromMenu(viewId, menu.id, MenuTarget.Link, action) }
                    MenuRow(R.drawable.ic_tab, R.string.menu_open_link, go(MenuAction.OpenInNewTab))
                    MenuRow(R.drawable.ic_private, R.string.menu_open_link_private, go(MenuAction.OpenInPrivateTab))
                    MenuRow(R.drawable.ic_link, R.string.menu_copy_link, choose { browser.clipboard.copy(url) })
                    MenuRow(R.drawable.ic_share, R.string.menu_share_link, choose { share(context, url, "") })
                    MenuRow(R.drawable.ic_download, R.string.menu_download_link, go(MenuAction.Download))
                }
            }
            menu.resourceUrl?.let {
                RowGroup {
                    fun go(action: MenuAction) =
                        choose { commands.navigateFromMenu(viewId, menu.id, MenuTarget.Resource, action) }
                    MenuRow(R.drawable.ic_image, R.string.menu_open_image, go(MenuAction.OpenInNewTab))
                    MenuRow(R.drawable.ic_download, R.string.menu_download_image, go(MenuAction.Download))
                    if (menu.canCopyImage) {
                        MenuRow(R.drawable.ic_content_copy, R.string.menu_copy_image, choose { commands.copyImageOfMenu(viewId) })
                    }
                }
            }
            menu.media?.let { media ->
                RowGroup {
                    fun control(action: MediaMenuAction) = choose { commands.controlMediaOfMenu(viewId, action) }
                    MenuRow(
                        if (media.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                        if (media.isPlaying) R.string.action_pause else R.string.action_play,
                        control(MediaMenuAction.TogglePlay),
                    )
                    MenuRow(
                        if (media.isMuted) R.drawable.ic_volume_up else R.drawable.ic_volume_off,
                        if (media.isMuted) R.string.action_unmute else R.string.action_mute,
                        control(MediaMenuAction.ToggleMute),
                    )
                    if (media.isVideo) {
                        MenuRow(R.drawable.ic_picture, R.string.menu_picture_in_picture, control(MediaMenuAction.TogglePictureInPicture))
                        MenuRow(R.drawable.ic_fullscreen, R.string.menu_fullscreen, control(MediaMenuAction.ToggleFullscreen))
                    }
                }
            }
            BlockRows(menu, tab) { rule ->
                onDismiss()
                browser.changeProtection(tab) { it.withRule(rule) }
            }
            if (menu.isEditable) {
                RowGroup {
                    if (menu.selectedText != null) {
                        MenuRow(R.drawable.ic_content_cut, R.string.action_cut, choose { commands.cut(viewId) })
                    }
                    MenuRow(R.drawable.ic_content_paste, R.string.action_paste, choose { commands.paste(viewId) })
                    MenuRow(R.drawable.ic_select_all, R.string.action_select_all, choose { commands.selectAll(viewId) })
                }
            }
        }
    }
}

/** Has the page never show again what is under the finger, or anything from where that is from. */
@Composable
private fun BlockRows(menu: ContextMenu, tab: Tab, onBlock: (String) -> Unit) {
    val url = menu.resourceUrl ?: menu.media?.url ?: return
    val rule = Protection.ruleAgainst(url)
    val host = PageAddress(url).host?.takeIf { it != tab.address.host }
    if (rule == null && host == null) return
    RowGroup {
        if (rule != null) MenuRow(R.drawable.ic_block, R.string.menu_block_element, { onBlock(rule) })
        if (host != null) {
            ListRow(
                headlineContent = { Text(stringResource(R.string.menu_block_host, host)) },
                modifier = Modifier.clickable { onBlock("||$host^") },
                leadingContent = { BrowserIcon(R.drawable.ic_shield, null) },
            )
        }
    }
}
