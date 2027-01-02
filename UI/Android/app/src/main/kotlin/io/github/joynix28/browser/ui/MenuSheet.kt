// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.ExtensionButton
import io.github.joynix28.browser.engine.PageState
import io.github.joynix28.browser.pages.HomeScreen
import io.github.joynix28.browser.settings.Command
import io.github.joynix28.browser.settings.Labels
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.theme.LocalLook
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

/** What the user does in the menu. */
interface MenuActions {
    fun press(command: Command)

    fun press(extension: ExtensionButton)

    fun showSite()

    /** Makes the page larger or smaller, or as large as it was. The menu stays open. */
    fun zoom(step: Int)

    fun toggleMute()

    fun customize()
}

/** What there is to do with the page, and where else there is to go. */
@Composable
fun MenuSheet(browser: Browser, tab: Tab?, actions: BrowserActions, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val page = tab?.takeIf { !it.isNewTab && it.viewId != null }
    val icons by browser.icons.collectAsStateWithLifecycle()
    val extensions by browser.extensions.buttons.collectAsStateWithLifecycle()
    val isBookmarked by remember(page?.url) {
        if (page != null) browser.database.bookmarks().contains(page.url) else flowOf(false)
    }.collectAsStateWithLifecycle(false)
    val commands = browser.engine.commands
    val state = MenuState(
        page = page,
        icon = page?.let { icons[it.address.host] },
        isBookmarked = isBookmarked,
        extensions = if (page == null) emptyList() else extensions.filter { !page.isPrivate || it.runsInPrivateTabs },
        canPin = remember(context) { HomeScreen.canPin(context) },
    )
    BrowserSheet(onDismiss) {
        MenuContent(
            state,
            object : MenuActions {
                private fun leaveAnd(action: () -> Unit) {
                    onDismiss()
                    action()
                }

                private fun withView(action: (Long) -> Unit) = page?.viewId?.let(action) ?: Unit

                override fun press(command: Command) = when (command) {
                    // Whoever changes this wants to see that it worked.
                    Command.Bookmark -> actions.press(command)
                    Command.NewTab -> leaveAnd { browser.openNewTab() }
                    else -> leaveAnd { actions.press(command) }
                }

                override fun press(extension: ExtensionButton) = leaveAnd { withView { commands.clickExtension(it, extension) } }

                override fun showSite() = leaveAnd(actions::showSite)

                override fun zoom(step: Int) = withView { view ->
                    when {
                        step > 0 -> commands.zoomIn(view)
                        step < 0 -> commands.zoomOut(view)
                        else -> commands.resetZoom(view)
                    }
                }

                override fun toggleMute() = leaveAnd { withView(commands::toggleMute) }

                override fun customize() = leaveAnd { actions.open(Screen.Settings(SettingsPage.Buttons)) }
            },
        )
    }
}

/** What the toolbar has at all times, so that the menu needs no button for it. */
private val OUTSIDE = setOf(Command.Back, Command.Forward, Command.Reload, Command.Tabs, Command.Menu, Command.Scan)

@Composable
fun MenuContent(state: MenuState, actions: MenuActions) {
    val look = LocalLook.current
    var showsAll by rememberSaveable { mutableStateOf(false) }
    val page = state.page
    fun isUseful(command: Command) = (page != null || !command.needsPage) && (command != Command.AddToHomeScreen || state.canPin)
    val chosen = look.menuButtons.filter(::isUseful)
    val others = (Command.entries - look.menuButtons.toSet() - OUTSIDE).filter(::isUseful)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
        if (page != null) PageHeader(page, state.icon, actions::showSite)
        CommandGrid(chosen, state, look.menuLabels, actions)
        if (showsAll) CommandGrid(others, state, look.menuLabels, actions)
        if (page != null) {
            Separator()
            ZoomRow((page.page.zoomLevel * 100).roundToInt(), actions)
            if (PageState.Indicator.PlayingAudio in page.page.indicators || page.page.isMuted) {
                MenuRow(
                    if (page.page.isMuted) R.drawable.ic_volume_up else R.drawable.ic_volume_off,
                    if (page.page.isMuted) R.string.action_unmute else R.string.action_mute,
                    actions::toggleMute,
                    tag = "menu_mute",
                )
            }
            state.extensions.forEach { extension -> ExtensionButtonRow(extension, page.viewId) { actions.press(extension) } }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (others.isNotEmpty()) {
                TextButton({ showsAll = !showsAll }, Modifier.testTag("menu_all")) {
                    Text(stringResource(if (showsAll) R.string.menu_less else R.string.menu_all))
                }
            }
            TextButton(actions::customize, Modifier.testTag("menu_customize")) { Text(stringResource(R.string.menu_customize)) }
        }
    }
}

/** The buttons of the menu, as many next to each other as there is room for. */
@Composable
private fun CommandGrid(commands: List<Command>, state: MenuState, labels: Labels, actions: MenuActions) {
    val columns = when (labels) {
        Labels.Icons -> 5
        Labels.IconsAndNames -> 4
        Labels.Names -> 2
    }
    Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        commands.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { command ->
                    val isOn = command == Command.Bookmark && state.isBookmarked || command == Command.Desktop && state.page?.isDesktop == true
                    LabeledButton(
                        name = stringResource(command.shortLabel),
                        description = stringResource(command.label),
                        labels = labels,
                        onClick = { actions.press(command) },
                        modifier = Modifier.weight(1f).testTag("menu_${command.name}"),
                        isOn = isOn,
                    ) { size -> BrowserIcon(if (isOn && command == Command.Bookmark) R.drawable.ic_bookmark_filled else command.icon, null, size) }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The page that the menu is about, which leads to what the browser knows of its site. */
@Composable
private fun PageHeader(page: Tab, icon: ByteArray?, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp).testTag("menu_site"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    SiteTile(icon, page.address.host, 40.dp)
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
    BrowserIcon(R.drawable.ic_shield, stringResource(R.string.menu_site))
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
                IconButton({ actions.zoom(-1) }, Modifier.testTag("zoom_out")) { BrowserIcon(R.drawable.ic_remove, stringResource(R.string.zoom_out)) }
                Text(
                    "$percent %",
                    Modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = resetLabel, onClick = { actions.zoom(0) })
                        .padding(vertical = 12.dp).widthIn(min = 54.dp),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                )
                IconButton({ actions.zoom(1) }, Modifier.testTag("zoom_in")) { BrowserIcon(R.drawable.ic_add, stringResource(R.string.zoom_in)) }
            }
        },
    )
}
