package io.github.joynix28.browser.ui

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.PageState
import io.github.joynix28.browser.pages.HomeScreen
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.MenuLayout
import io.github.joynix28.browser.ui.theme.LocalLook
import io.github.joynix28.browser.ui.theme.SmoothCornerShape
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
    val tabs by browser.tabs.state.collectAsStateWithLifecycle()
    val icons by browser.icons.collectAsStateWithLifecycle()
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
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (hasPage) {
                PageHeader(
                    title = tab.title,
                    site = tab.address.site,
                    icon = icons[tab.address.host],
                    host = tab.address.host,
                    isBookmarked = isBookmarked,
                    onClick = choose(actions::showSite),
                    onBookmark = { browser.toggleBookmark(tab.url, tab.title, isBookmarked) },
                )
                QuickActions(
                    listOfNotNull(
                        QuickAction(R.drawable.ic_arrow_forward, R.string.action_forward, isEnabled = tab.page.canGoForward) {
                            viewId?.let(commands::goForward)
                            onDismiss()
                        },
                        QuickAction(R.drawable.ic_refresh, R.string.action_reload, viewId != null, choose {
                            viewId?.let { commands.reload(it) }
                        }),
                        QuickAction(R.drawable.ic_share, R.string.action_share, onClick = choose { share(context, tab.url, tab.title) }),
                        QuickAction(R.drawable.ic_find, R.string.action_find_short, viewId != null, choose(onFind)),
                        QuickAction(R.drawable.ic_reader, R.string.action_reader_short, viewId != null, choose { actions.open(Screen.Reader) }),
                    ),
                )
            }
            MenuGroups(
                listOf(
                    listOf(
                        MenuEntry(R.drawable.ic_add, R.string.action_new_tab, MenuTint.Blue, choose { browser.tabs.open(url = null) }),
                        MenuEntry(R.drawable.ic_private, R.string.action_new_private_tab, MenuTint.Violet, choose {
                            browser.tabs.open(url = null, isPrivate = true)
                        }),
                    ),
                    listOf(
                        MenuEntry(R.drawable.ic_bookmarks, R.string.bookmarks, MenuTint.Orange, choose { actions.open(Screen.Bookmarks) }),
                        MenuEntry(R.drawable.ic_history, R.string.history, MenuTint.Teal, choose { actions.open(Screen.History) }),
                        MenuEntry(R.drawable.ic_download, R.string.downloads, MenuTint.Green, choose { actions.open(Screen.Downloads) }),
                    ),
                    listOf(
                        MenuEntry(R.drawable.ic_shield, R.string.protection, MenuTint.Indigo, choose { actions.open(Screen.Protection) }),
                        MenuEntry(R.drawable.ic_brush, R.string.studio, MenuTint.Pink, choose { actions.open(Screen.Studio()) }),
                        MenuEntry(R.drawable.ic_settings, R.string.settings, MenuTint.Gray, choose { actions.open(Screen.Settings) }),
                    ),
                ),
            )
            if (hasPage && viewId != null) {
                RowGroup {
                    if (HomeScreen.canPin(context)) {
                        MenuRow(R.drawable.ic_add_to_home, R.string.add_to_home_screen, choose {
                            HomeScreen.pin(context, tab.url, tab.title, icons[tab.address.host])
                        })
                    }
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
                    SwitchRow(
                        R.drawable.ic_dark_mode,
                        stringResource(R.string.settings_darken),
                        isChecked = settings.darkensPages,
                    ) { isChecked -> browser.changeSettings { it.copy(darkensPages = isChecked) } }
                    if (PageState.Indicator.PlayingAudio in tab.page.indicators || tab.page.isMuted) {
                        MenuRow(
                            if (tab.page.isMuted) R.drawable.ic_volume_up else R.drawable.ic_volume_off,
                            if (tab.page.isMuted) R.string.action_unmute else R.string.action_mute,
                            choose { commands.toggleMute(viewId) },
                        )
                    }
                }
            }
        }
    }
}

/** The page that the menu is about. */
@Composable
fun PageHeader(
    title: String,
    site: String,
    icon: ByteArray?,
    host: String?,
    isBookmarked: Boolean,
    onClick: () -> Unit,
    onBookmark: () -> Unit,
) = Row(
    Modifier.padding(horizontal = 16.dp).clip(MaterialTheme.shapes.large).clickable(onClick = onClick).padding(8.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    SiteTile(icon, host, 48.dp)
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            site,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.StartEllipsis,
        )
    }
    FilledTonalIconToggleButton(checked = isBookmarked, onCheckedChange = { onBookmark() }, Modifier.testTag("bookmark")) {
        BrowserIcon(
            if (isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
            stringResource(if (isBookmarked) R.string.bookmark_remove else R.string.bookmark_add),
        )
    }
}

/** Something that the menu does at once. */
class QuickAction(
    @param:DrawableRes val icon: Int,
    @param:StringRes val label: Int,
    val isEnabled: Boolean = true,
    val onClick: () -> Unit,
)

@Composable
fun QuickActions(actions: List<QuickAction>) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    actions.forEach { action ->
        Column(
            Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.large)
                .background(cardColor)
                .clickable(action.isEnabled, role = Role.Button, onClick = action.onClick)
                .alpha(if (action.isEnabled) 1f else DISABLED_ALPHA)
                .padding(vertical = 12.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BrowserIcon(action.icon, null, Modifier.size(22.dp))
            Text(
                stringResource(action.label),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val DISABLED_ALPHA = 0.38f

/** The colors that tell the parts of the menu from each other. */
enum class MenuTint(private val from: Long, private val to: Long) {
    Blue(0xFF4C9DFF, 0xFF2563EB),
    Violet(0xFFB07CFF, 0xFF7C3AED),
    Orange(0xFFFFB35C, 0xFFF0740B),
    Teal(0xFF45D0CF, 0xFF0E8F98),
    Green(0xFF5DDB8C, 0xFF12915A),
    Indigo(0xFF8C93FF, 0xFF4F46E5),
    Pink(0xFFFF8AC2, 0xFFDB2C83),
    Gray(0xFF9AA3B2, 0xFF5B6473),
    ;

    val brush: Brush get() = Brush.verticalGradient(listOf(Color(from), Color(to)))
}

/** Something that the menu leads to. */
data class MenuEntry(
    @param:DrawableRes val icon: Int,
    @param:StringRes val label: Int,
    val tint: MenuTint,
    val onClick: () -> Unit,
)

/** What the menu leads to, as the lines or the tiles that the user prefers. */
@Composable
fun MenuGroups(groups: List<List<MenuEntry>>) {
    when (LocalLook.current.menu) {
        MenuLayout.List -> groups.forEach { entries ->
            RowGroup {
                entries.forEach { entry ->
                    ListRow(
                        headlineContent = { Text(stringResource(entry.label)) },
                        modifier = Modifier.clickable(onClick = entry.onClick),
                        leadingContent = { TintedIcon(entry, 32.dp) },
                        trailingContent = {
                            BrowserIcon(R.drawable.ic_chevron_right, null, Modifier.size(20.dp), MaterialTheme.colorScheme.outline)
                        },
                    )
                }
            }
        }
        MenuLayout.Grid -> Column(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(cardColor)
                .padding(vertical = 10.dp, horizontal = 4.dp),
        ) {
            groups.flatten().chunked(TILES_IN_ROW).forEach { entries ->
                Row(Modifier.fillMaxWidth()) {
                    entries.forEach { MenuTile(it, Modifier.weight(1f)) }
                    // The tiles of the last line are as wide as the others.
                    repeat(TILES_IN_ROW - entries.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private const val TILES_IN_ROW = 4

@Composable
private fun TintedIcon(entry: MenuEntry, size: Dp) = Box(
    Modifier.size(size).background(entry.tint.brush, SmoothCornerShape(size * 0.3f)),
    contentAlignment = Alignment.Center,
) { BrowserIcon(entry.icon, null, Modifier.size(size * 0.56f), Color.White) }

@Composable
fun MenuTile(entry: MenuEntry, modifier: Modifier) = Column(
    modifier.clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = entry.onClick).padding(vertical = 10.dp, horizontal = 2.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    TintedIcon(entry, 50.dp)
    Text(
        stringResource(entry.label),
        style = MaterialTheme.typography.labelMedium,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

fun share(context: Context, url: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, url)
        .putExtra(Intent.EXTRA_TITLE, title)
    context.startActivity(Intent.createChooser(intent, null))
}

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
