package io.github.joynix28.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.Bookmark
import io.github.joynix28.browser.data.HistoryEntry
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.tabs.Tab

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

    fun open(url: String) {
        if (tab != null) browser.tabs.load(tab.id, url) else browser.tabs.open(url)
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(84.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { Greeting(actions) }
        if (bookmarks.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { PageHeading(stringResource(R.string.bookmarks)) }
            items(bookmarks.take(MAXIMUM_BOOKMARKS), key = { "bookmark ${it.id}" }) { bookmark: Bookmark ->
                Shortcut(bookmark.title, bookmark.url, icons) { open(bookmark.url) }
            }
        }
        val visited = mostVisited.filter { entry -> bookmarks.none { it.url == entry.url } }
        if (visited.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { PageHeading(stringResource(R.string.new_tab_most_visited)) }
            items(visited, key = { "page ${it.url}" }) { entry: HistoryEntry ->
                Shortcut(entry.title, entry.url, icons) { open(entry.url) }
            }
        }
    }
}

private const val MAXIMUM_BOOKMARKS = 12
private const val MAXIMUM_VISITED_PAGES = 8

@Composable
private fun Greeting(actions: BrowserActions) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.size(120.dp).clip(MaterialTheme.shapes.extraLargeIncreased)
                .background(MaterialTheme.colorScheme.primaryContainer),
            tint = Color.Unspecified,
        )
        Text(
            stringResource(R.string.new_tab_greeting),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMediumEmphasized,
            textAlign = TextAlign.Center,
        )
        Surface(
            onClick = actions::editAddress,
            shape = MaterialTheme.shapes.extraLarge,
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

@Composable
private fun PageHeading(text: String) = Text(
    text,
    Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() },
    style = MaterialTheme.typography.titleMediumEmphasized,
)

@Composable
private fun Shortcut(title: String, url: String, icons: Map<String, ByteArray>, onClick: () -> Unit) {
    val address = remember(url) { PageAddress(url) }
    Column(
        Modifier.clip(MaterialTheme.shapes.large).clickable(onClick = onClick).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(shape = MaterialTheme.shapes.largeIncreased, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            SiteIconImage(icons[address.host], address.host, Modifier.padding(12.dp), size = 32.dp)
        }
        Text(
            title.ifBlank { address.site },
            Modifier.width(76.dp),
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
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
