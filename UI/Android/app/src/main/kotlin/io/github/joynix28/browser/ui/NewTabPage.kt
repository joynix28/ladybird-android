package io.github.joynix28.browser.ui

import android.text.format.DateFormat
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.NewTabLook
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.theme.LocalLook
import io.github.joynix28.browser.ui.theme.pill
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** What a new tab shows until it has a page: the bookmarks of the user, and the pages that the user goes to the most. */
@Composable
fun NewTabPage(browser: Browser, tab: Tab?, actions: BrowserActions) {
    Surface(Modifier.fillMaxSize().testTag("new_tab"), color = MaterialTheme.colorScheme.surface) {
        if (tab?.isPrivate == true) {
            PrivateTabPage(actions)
        } else {
            RegularTabPage(browser, tab, actions)
        }
    }
}

@Composable
private fun RegularTabPage(browser: Browser, tab: Tab?, actions: BrowserActions) {
    val bookmarks by remember(browser) { browser.database.bookmarks().all() }.collectAsStateWithLifecycle(emptyList())
    val mostVisited by remember(browser) { browser.database.history().mostVisited(MAXIMUM_VISITED_PAGES) }
        .collectAsStateWithLifecycle(emptyList())
    val icons by browser.icons.collectAsStateWithLifecycle()
    val visited = mostVisited.filter { entry -> bookmarks.none { it.url == entry.url } }

    StartPage(
        bookmarks = bookmarks.take(MAXIMUM_BOOKMARKS).map { StartPageSite(it.url, it.title) },
        mostVisited = visited.map { StartPageSite(it.url, it.title) },
        icons = icons,
        onEditAddress = actions::editAddress,
        onCustomize = { actions.open(Screen.Studio(StudioPart.NewTab)) },
        onOpen = { url -> if (tab != null) browser.tabs.load(tab.id, url) else browser.tabs.open(url) },
    )
}

private const val MAXIMUM_BOOKMARKS = 16
private const val MAXIMUM_VISITED_PAGES = 8

/** A site that the page for a new tab leads to. */
data class StartPageSite(val url: String, val title: String)

/** The page for a new tab, as the user arranged it. */
@Composable
fun StartPage(
    bookmarks: List<StartPageSite>,
    mostVisited: List<StartPageSite>,
    icons: Map<String, ByteArray>,
    onEditAddress: () -> Unit,
    onCustomize: () -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    isAnimated: Boolean = true,
) {
    val look = LocalLook.current.newTab
    Box(modifier.fillMaxSize()) {
        BackdropCanvas(look.backdrop, Modifier.matchParentSize(), isAnimated)
        LazyVerticalGrid(
            columns = GridCells.Adaptive((look.iconSize + 28).dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { Greeting(look, onEditAddress) }
            if (look.showsBookmarks) section(R.string.bookmarks, "bookmark", bookmarks, icons, look, onOpen)
            if (look.showsMostVisited) section(R.string.new_tab_most_visited, "page", mostVisited, icons, look, onOpen)
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
                    TextButton(onClick = onCustomize, Modifier.testTag("customize")) {
                        BrowserIcon(R.drawable.ic_brush, null, Modifier.size(18.dp))
                        Text(stringResource(R.string.studio_open), Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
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
private fun Greeting(look: NewTabLook, onEditAddress: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (look.showsLogo) {
            Icon(
                painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(112.dp).clip(MaterialTheme.shapes.extraLargeIncreased)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                tint = Color.Unspecified,
            )
        }
        if (look.showsClock) Clock()
        Text(
            look.greeting.ifBlank { stringResource(R.string.new_tab_greeting) },
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMediumEmphasized,
            textAlign = TextAlign.Center,
        )
        Surface(
            onClick = onEditAddress,
            shape = LocalLook.current.corners.pill,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(20.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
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
}

/** The time and the date, as the user is used to read them. */
@Composable
private fun Clock() {
    val locale = LocalLocale.current.platformLocale
    val context = LocalContext.current
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(MILLISECONDS_PER_MINUTE - System.currentTimeMillis() % MILLISECONDS_PER_MINUTE)
        }
    }
    val time = remember(locale, context) {
        val skeleton = if (DateFormat.is24HourFormat(context)) "Hm" else "hm"
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    }
    val date = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale)
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(now.format(time), style = MaterialTheme.typography.displayLargeEmphasized)
        Text(
            now.format(date).replaceFirstChar { it.titlecase(locale) },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val MILLISECONDS_PER_MINUTE = 60_000L

@Composable
private fun PageHeading(text: String) = Text(
    text,
    Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() },
    style = MaterialTheme.typography.titleMediumEmphasized,
)

@Composable
private fun Shortcut(site: StartPageSite, icons: Map<String, ByteArray>, look: NewTabLook, onClick: () -> Unit) {
    val address = remember(site.url) { PageAddress(site.url) }
    val title = site.title.ifBlank { address.site }
    Column(
        Modifier.clip(MaterialTheme.shapes.large).clickable(onClick = onClick)
            .then(if (look.showsIconTitles) Modifier else Modifier.semantics { contentDescription = title })
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ShapedSiteIcon(icons[address.host], address.host, look.iconShape, look.iconSize.dp)
        if (look.showsIconTitles) {
            Text(
                title,
                Modifier.width((look.iconSize + 20).dp),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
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
