package io.github.joynix28.browser.ui

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.PageState
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.MenuLayout
import io.github.joynix28.browser.ui.theme.LocalLook
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** What the user can do with the page, and with the browser. */
@Composable
fun MenuSheet(
    browser: Browser,
    settings: BrowserSettings,
    actions: BrowserActions,
    onFind: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tabs by browser.tabs.state.collectAsStateWithLifecycle()
    val tab = tabs.selected
    val viewId = tab?.viewId
    val hasPage = tab != null && !tab.isNewTab
    val isBookmarked by remember(tab?.url) {
        if (hasPage) browser.database.bookmarks().contains(tab.url) else flowOf(false)
    }.collectAsStateWithLifecycle(false)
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
            if (hasPage) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    QuickAction(R.drawable.ic_arrow_forward, R.string.action_forward, enabled = tab.page.canGoForward) {
                        viewId?.let(commands::goForward)
                        onDismiss()
                    }
                    FilledIconToggleButton(
                        checked = isBookmarked,
                        onCheckedChange = {
                            browser.toggleBookmark(tab.url, tab.title, isBookmarked)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("bookmark"),
                    ) {
                        BrowserIcon(
                            if (isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
                            stringResource(if (isBookmarked) R.string.bookmark_remove else R.string.bookmark_add),
                        )
                    }
                    QuickAction(R.drawable.ic_share, R.string.action_share, onClick = choose { share(context, tab.url, tab.title) })
                    QuickAction(R.drawable.ic_find, R.string.action_find, enabled = viewId != null, onClick = choose(onFind))
                    QuickAction(
                        R.drawable.ic_reader,
                        R.string.action_reader,
                        enabled = viewId != null,
                        onClick = choose { actions.open(Screen.Reader) },
                    )
                }
            }
            MenuGroups(
                listOf(
                    listOf(
                        MenuEntry(R.drawable.ic_add, R.string.action_new_tab, choose { browser.tabs.open(url = null) }),
                        MenuEntry(R.drawable.ic_private, R.string.action_new_private_tab, choose {
                            browser.tabs.open(url = null, isPrivate = true)
                        }),
                    ),
                    listOf(
                        MenuEntry(R.drawable.ic_bookmarks, R.string.bookmarks, choose { actions.open(Screen.Bookmarks) }),
                        MenuEntry(R.drawable.ic_history, R.string.history, choose { actions.open(Screen.History) }),
                        MenuEntry(R.drawable.ic_download, R.string.downloads, choose { actions.open(Screen.Downloads) }),
                    ),
                ),
            )
            if (hasPage && viewId != null) {
                RowGroup {
                    ZoomRow(
                        percent = (tab.page.zoomLevel * 100).toInt(),
                        onZoomOut = { commands.zoomOut(viewId) },
                        onReset = { commands.resetZoom(viewId) },
                        onZoomIn = { commands.zoomIn(viewId) },
                    )
                    SwitchRow(
                        R.drawable.ic_desktop,
                        stringResource(R.string.action_desktop_site),
                        isChecked = tab.isDesktop,
                    ) { isChecked ->
                        browser.tabs.setDesktop(tab.id, isChecked)
                        onDismiss()
                    }
                    if (PageState.Indicator.PlayingAudio in tab.page.indicators || tab.page.isMuted) {
                        MenuRow(
                            if (tab.page.isMuted) R.drawable.ic_volume_up else R.drawable.ic_volume_off,
                            if (tab.page.isMuted) R.string.action_unmute else R.string.action_mute,
                            choose { commands.toggleMute(viewId) },
                        )
                    }
                }
            }
            MenuGroups(
                listOf(
                    listOf(
                        MenuEntry(R.drawable.ic_brush, R.string.studio, choose { actions.open(Screen.Studio()) }),
                        MenuEntry(R.drawable.ic_settings, R.string.settings, choose { actions.open(Screen.Settings) }),
                    ),
                ),
            )
        }
    }
}

/** Something that the menu leads to. */
data class MenuEntry(@param:DrawableRes val icon: Int, @param:StringRes val label: Int, val onClick: () -> Unit)

/** What the menu leads to, as the lines or the tiles that the user prefers. */
@Composable
fun MenuGroups(groups: List<List<MenuEntry>>) {
    when (LocalLook.current.menu) {
        MenuLayout.List -> groups.forEach { entries ->
            RowGroup { entries.forEach { MenuRow(it.icon, it.label, it.onClick) } }
        }
        MenuLayout.Grid -> FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = TILES_IN_ROW,
        ) {
            val entries = groups.flatten()
            entries.forEach { MenuTile(it, Modifier.weight(1f)) }
            // The tiles of the last line are as wide as the others.
            repeat((TILES_IN_ROW - entries.size % TILES_IN_ROW) % TILES_IN_ROW) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private const val TILES_IN_ROW = 3

@Composable
private fun MenuTile(entry: MenuEntry, modifier: Modifier) = Surface(
    onClick = entry.onClick,
    modifier = modifier.height(88.dp),
    shape = MaterialTheme.shapes.largeIncreased,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    Column(
        Modifier.padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        BrowserIcon(entry.icon, null)
        Text(
            stringResource(entry.label),
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

fun share(context: Context, url: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, url)
        .putExtra(Intent.EXTRA_TITLE, title)
    context.startActivity(Intent.createChooser(intent, null))
}

@Composable
private fun QuickAction(@DrawableRes icon: Int, label: Int, enabled: Boolean = true, onClick: () -> Unit) =
    FilledTonalIconButton(onClick = onClick, enabled = enabled) { BrowserIcon(icon, stringResource(label)) }

@Composable
fun MenuRow(@DrawableRes icon: Int, label: Int, onClick: () -> Unit, modifier: Modifier = Modifier) = ListRow(
    headlineContent = { Text(stringResource(label)) },
    modifier = modifier.clickable(onClick = onClick),
    leadingContent = { BrowserIcon(icon, null) },
)

@Composable
fun SwitchRow(
    @DrawableRes icon: Int?,
    title: String,
    isChecked: Boolean,
    subtitle: String? = null,
    onChange: (Boolean) -> Unit,
) = ListRow(
    headlineContent = { Text(title) },
    modifier = Modifier.toggleable(isChecked, role = Role.Switch, onValueChange = onChange),
    supportingContent = subtitle?.let { { Text(it) } },
    leadingContent = icon?.let { { BrowserIcon(it, null) } },
    trailingContent = { Switch(isChecked, onCheckedChange = null) },
)

@Composable
private fun ZoomRow(percent: Int, onZoomOut: () -> Unit, onReset: () -> Unit, onZoomIn: () -> Unit) = ListRow(
    headlineContent = { Text(stringResource(R.string.zoom)) },
    leadingContent = { BrowserIcon(R.drawable.ic_text_fields, null) },
    trailingContent = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onZoomOut) { BrowserIcon(R.drawable.ic_zoom_out, stringResource(R.string.zoom_out)) }
            val resetLabel = stringResource(R.string.zoom_reset)
            Text(
                "$percent %",
                Modifier.clickable(onClickLabel = resetLabel, onClick = onReset).padding(8.dp),
                style = MaterialTheme.typography.labelLarge,
            )
            IconButton(onClick = onZoomIn) { BrowserIcon(R.drawable.ic_zoom_in, stringResource(R.string.zoom_in)) }
        }
    },
)
