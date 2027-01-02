package io.github.joynix28.browser.ui

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.Bookmark
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.NewTabLook
import io.github.joynix28.browser.settings.ToolbarPosition
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.theme.LocalLook
import io.github.joynix28.browser.ui.theme.SmoothCornerShape
import io.github.joynix28.browser.ui.theme.pill
import io.github.joynix28.browser.updates.UpdateState
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** What a new tab shows until it has a page: the bookmarks of the user, and the pages that the user goes to the most. */
@Composable
fun NewTabPage(browser: Browser, tab: Tab?, actions: BrowserActions) {
    val isPrivate = tab?.isPrivate == true
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.coverWindow().background(MaterialTheme.colorScheme.surface)) {
            if (!isPrivate) BackdropCanvas(LocalLook.current.newTab.backdrop, Modifier.fillMaxSize())
        }
        Surface(
            Modifier.fillMaxSize().testTag("new_tab"),
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) { if (isPrivate) PrivateTabPage(actions) else RegularTabPage(browser, tab, actions) }
    }
}

/** Has something cover the whole window, wherever in the window its place is. */
@Composable
private fun Modifier.coverWindow(): Modifier {
    val window = LocalWindowInfo.current.containerSize
    return layout { measurable, constraints ->
        val placeable = measurable.measure(Constraints.fixed(window.width, window.height))
        layout(constraints.maxWidth, constraints.maxHeight) {
            val position = coordinates?.positionInWindow() ?: Offset.Zero
            placeable.place(-position.x.roundToInt(), -position.y.roundToInt())
        }
    }
}

@Composable
private fun RegularTabPage(browser: Browser, tab: Tab?, actions: BrowserActions) {
    val bookmarks by remember(browser) { browser.database.bookmarks().all() }.collectAsStateWithLifecycle(emptyList())
    val mostVisited by remember(browser) { browser.database.history().mostVisited(MAXIMUM_VISITED_PAGES) }
        .collectAsStateWithLifecycle(emptyList())
    val icons by browser.icons.collectAsStateWithLifecycle()
    val blockedTotal by browser.settingsRepository.blockedTotal.collectAsStateWithLifecycle(0)
    val tabs by browser.tabs.state.collectAsStateWithLifecycle()
    val updateState by browser.updater.state.collectAsStateWithLifecycle()
    val visited = mostVisited.filter { entry -> bookmarks.none { it.url == entry.url } }

    StartPage(
        content = StartPageContent(
            bookmarks = bookmarks.filter(Bookmark::isPinned).ifEmpty { bookmarks }.take(MAXIMUM_BOOKMARKS)
                .map { StartPageSite(it.url, it.title) },
            mostVisited = visited.map { StartPageSite(it.url, it.title) },
            icons = icons,
            lastTab = tabs.regular.filter { it.id != tab?.id && !it.isNewTab }.maxByOrNull(Tab::lastUsed),
            blockedTotal = blockedTotal,
            newVersion = when (val state = updateState) {
                is UpdateState.Available -> state.update.versionName
                is UpdateState.Ready -> state.update.versionName
                else -> null
            },
        ),
        actions = object : StartPageActions {
            override fun editAddress() = actions.editAddress()

            override fun openPage(url: String) {
                if (tab != null) browser.tabs.load(tab.id, url) else browser.tabs.open(url)
            }

            override fun openTab(id: Long) {
                browser.tabs.select(id)
                // The new tab was only there to get here.
                if (tab != null) browser.tabs.close(tab.id)
            }

            override fun openPrivateTab() {
                browser.tabs.open(url = null, isPrivate = true)
            }

            override fun open(screen: Screen) = actions.open(screen)
        },
    )
}

private const val MAXIMUM_BOOKMARKS = 16
private const val MAXIMUM_VISITED_PAGES = 8

/** A site that the page for a new tab leads to. */
data class StartPageSite(val url: String, val title: String)

/** What there is to show on the page for a new tab. */
class StartPageContent(
    val bookmarks: List<StartPageSite> = emptyList(),
    val mostVisited: List<StartPageSite> = emptyList(),
    val icons: Map<String, ByteArray> = emptyMap(),
    /** The tab that the user was in before. */
    val lastTab: Tab? = null,
    val blockedTotal: Long = 0,
    /** The name of a later version of the browser, if there is one. */
    val newVersion: String? = null,
)

interface StartPageActions {
    fun editAddress()

    fun openPage(url: String)

    fun openTab(id: Long)

    fun openPrivateTab()

    fun open(screen: Screen)
}

/** The page for a new tab, as the user arranged it. */
@Composable
fun StartPage(content: StartPageContent, actions: StartPageActions, modifier: Modifier = Modifier) {
    val look = LocalLook.current.newTab
    LazyVerticalGrid(
        columns = GridCells.Adaptive((look.iconSize + 24).dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { Greeting(look, actions::editAddress) }
        if (content.newVersion != null) {
            item(span = { GridItemSpan(maxLineSpan) }) { UpdateCard(content.newVersion) { actions.open(Screen.Updates) } }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Shortcuts(actions) }
        if (content.lastTab != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LastTab(content.lastTab, content.icons[content.lastTab.address.host]) { actions.openTab(content.lastTab.id) }
            }
        }
        if (look.showsBookmarks) section(R.string.bookmarks, "bookmark", content.bookmarks, content.icons, look, actions::openPage)
        if (look.showsMostVisited) {
            section(R.string.new_tab_most_visited, "page", content.mostVisited, content.icons, look, actions::openPage)
        }
        item(span = { GridItemSpan(maxLineSpan) }) { ProtectionCard(content.blockedTotal) { actions.open(Screen.Protection) } }
        item(span = { GridItemSpan(maxLineSpan) }) { CustomizeButton { actions.open(Screen.Studio(StudioPart.NewTab)) } }
    }
}

@Composable
private fun CustomizeButton(onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.clip(LocalLook.current.corners.pill).clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 14.dp).testTag("customize"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val color = MaterialTheme.colorScheme.onSurfaceVariant
            BrowserIcon(R.drawable.ic_brush, null, Modifier.size(18.dp), color)
            Text(stringResource(R.string.studio_open), style = MaterialTheme.typography.labelLarge, color = color)
        }
    }

/** What is a tap away from a new tab. */
@Composable
private fun Shortcuts(actions: StartPageActions) {
    val shape = MaterialTheme.shapes.extraLarge
    Row(Modifier.fillMaxWidth().clip(shape).background(translucentCardColor).lightEdge(shape).padding(vertical = 8.dp, horizontal = 4.dp)) {
        listOf(
            MenuEntry(R.drawable.ic_private, R.string.tabs_private, MenuTint.Violet, actions::openPrivateTab),
            MenuEntry(R.drawable.ic_bookmarks, R.string.bookmarks, MenuTint.Orange) { actions.open(Screen.Bookmarks) },
            MenuEntry(R.drawable.ic_history, R.string.history, MenuTint.Teal) { actions.open(Screen.History) },
            MenuEntry(R.drawable.ic_download, R.string.downloads, MenuTint.Green) { actions.open(Screen.Downloads) },
        ).forEach { MenuTile(it, Modifier.weight(1f)) }
    }
}

/** Leads back to where the user was. */
@Composable
private fun LastTab(tab: Tab, icon: ByteArray?, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.extraLarge
    Row(
        Modifier.fillMaxWidth().clip(shape).background(translucentCardColor).lightEdge(shape).clickable(onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Snapshot(tab, Modifier.size(width = 84.dp, height = 64.dp).clip(MaterialTheme.shapes.medium))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.new_tab_go_on),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(tab.title, style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        SiteTile(icon, tab.address.host, 32.dp)
    }
}

private fun LazyGridScope.section(
    @StringRes title: Int,
    key: String,
    sites: List<StartPageSite>,
    icons: Map<String, ByteArray>,
    look: NewTabLook,
    onOpen: (String) -> Unit,
) {
    if (sites.isEmpty()) return
    item(span = { GridItemSpan(maxLineSpan) }) { PageHeading(stringResource(title)) }
    items(sites.distinctBy(StartPageSite::url), key = { "$key ${it.url}" }) { site ->
        Shortcut(site, icons, look) { onOpen(site.url) }
    }
}

@Composable
private fun UpdateCard(version: String, onClick: () -> Unit) = InformationCard(
    R.drawable.ic_update,
    MenuTint.Green,
    stringResource(R.string.update_available),
    stringResource(R.string.about_version, version),
    onClick,
)

/** What the blocker did so far, which leads to what it goes by. */
@Composable
private fun ProtectionCard(blockedTotal: Long, onClick: () -> Unit) = InformationCard(
    R.drawable.ic_shield_filled,
    MenuTint.Indigo,
    stringResource(R.string.protection_on),
    if (blockedTotal == 0L) {
        stringResource(R.string.protection_text)
    } else {
        val quantity = blockedTotal.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        pluralStringResource(R.plurals.protection_total, quantity, NumberFormat.getIntegerInstance().format(blockedTotal))
    },
    onClick,
)

@Composable
private fun InformationCard(@DrawableRes icon: Int, tint: MenuTint, title: String, text: String, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.extraLarge
    Row(
        Modifier.padding(top = 6.dp).fillMaxWidth().clip(shape).background(translucentCardColor).lightEdge(shape).clickable(onClick = onClick)
            .padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).background(tint.brush, SmoothCornerShape(13.dp)),
            contentAlignment = Alignment.Center,
        ) { BrowserIcon(icon, null, tint = Color.White) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        BrowserIcon(R.drawable.ic_chevron_right, null, Modifier.size(20.dp), MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun Greeting(look: NewTabLook, onEditAddress: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        if (look.showsLogo) {
            Icon(
                painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(88.dp).background(MaterialTheme.colorScheme.primaryContainer, SmoothCornerShape(26.dp)),
                tint = Color.Unspecified,
            )
        }
        val now by rememberNow()
        val locale = LocalLocale.current.platformLocale
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (look.showsClock) {
                Text(timeOf(now, locale), style = MaterialTheme.typography.displayLargeEmphasized.copy(fontSize = 76.sp, lineHeight = 80.sp))
            }
            Text(
                dateOf(now, locale),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                look.greeting.ifBlank { stringResource(greetingAt(now.hour)) },
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.displaySmallEmphasized,
            )
        }
        // At the bottom, the toolbar has the same field where the thumb is.
        if (LocalLook.current.toolbar.position == ToolbarPosition.Bottom) return@Column
        Row(
            Modifier.fillMaxWidth().height(58.dp).glass(LocalLook.current.corners.pill, elevation = 18.dp)
                .clickable(role = Role.Button, onClick = onEditAddress).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrowserIcon(R.drawable.ic_search, null, tint = MaterialTheme.colorScheme.primary)
            Text(
                stringResource(R.string.address_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@StringRes
private fun greetingAt(hour: Int): Int = when (hour) {
    in 5..17 -> R.string.greeting_day
    in 18..22 -> R.string.greeting_evening
    else -> R.string.greeting_night
}

/** The time, which changes with every minute. */
@Composable
private fun rememberNow(): State<LocalDateTime> = produceState(LocalDateTime.now()) {
    while (true) {
        value = LocalDateTime.now()
        delay(MILLISECONDS_PER_MINUTE - System.currentTimeMillis() % MILLISECONDS_PER_MINUTE)
    }
}

/** The time as the user is used to read it. */
@Composable
private fun timeOf(now: LocalDateTime, locale: Locale): String {
    val context = LocalContext.current
    val format = remember(locale, context) {
        val skeleton = if (DateFormat.is24HourFormat(context)) "Hm" else "hm"
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    }
    return now.format(format)
}

@Composable
private fun dateOf(now: LocalDateTime, locale: Locale): String {
    val format = remember(locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale) }
    return now.format(format).replaceFirstChar { it.titlecase(locale) }
}

private const val MILLISECONDS_PER_MINUTE = 60_000L

@Composable
private fun PageHeading(text: String) = Text(
    text,
    Modifier.padding(top = 14.dp, bottom = 2.dp).semantics { heading() },
    style = MaterialTheme.typography.titleLargeEmphasized,
)

@Composable
private fun Shortcut(site: StartPageSite, icons: Map<String, ByteArray>, look: NewTabLook, onClick: () -> Unit) {
    val address = remember(site.url) { PageAddress(site.url) }
    val title = site.title.ifBlank { address.site }
    Column(
        Modifier.clip(MaterialTheme.shapes.large).clickable(onClick = onClick)
            .then(if (look.showsIconTitles) Modifier else Modifier.semantics { contentDescription = title })
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SiteTile(icons[address.host], address.host, look.iconSize.dp, shape = look.iconShape.toShape(look.iconSize.dp))
        if (look.showsIconTitles) {
            Text(
                title,
                Modifier.width((look.iconSize + 20).dp),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PrivateTabPage(actions: BrowserActions) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        BrowserIcon(R.drawable.ic_private, null, Modifier.size(64.dp), MaterialTheme.colorScheme.primary)
        Text(
            stringResource(R.string.private_title),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMediumEmphasized,
            textAlign = TextAlign.Center,
        )
        Card(
            onClick = actions::editAddress,
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.private_forgotten), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.private_limits),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
