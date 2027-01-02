// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.extensions.CatalogueEntry
import io.github.joynix28.browser.settings.BrowserSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException
import java.text.NumberFormat

/** Where the catalogue is with an extension. */
private enum class Progress { Getting, Failed }

/** The extensions that others made for Firefox on Android, of which the user can add some. */
@Composable
fun CatalogueScreen(browser: Browser, settings: BrowserSettings, onChange: ((BrowserSettings) -> BrowserSettings) -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val language = LocalLocale.current.platformLocale.toLanguageTag()
    val installed by browser.extensions.installed.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val entries = remember { mutableStateListOf<CatalogueEntry>() }
    val progress = remember { mutableStateMapOf<String, Progress>() }
    var next by remember { mutableStateOf<Int?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var hasFailed by remember { mutableStateOf(false) }

    suspend fun load(page: Int) {
        isLoading = true
        hasFailed = false
        try {
            val result = browser.catalogue.search(query, page, language)
            if (page == 1) entries.clear()
            entries += result.entries.filter { entry -> entries.none { it.id == entry.id } }
            next = result.next
        } catch (_: IOException) {
            hasFailed = true
        } finally {
            isLoading = false
        }
    }

    fun add(entry: CatalogueEntry) {
        progress[entry.id] = Progress.Getting
        scope.launch {
            try {
                browser.extensions.installFrom(browser.catalogue.download(entry))
                progress -= entry.id
            } catch (_: IOException) {
                progress[entry.id] = Progress.Failed
            }
        }
    }

    // While the user still types, the catalogue has nothing to do.
    LaunchedEffect(query, settings.hasExtensionCatalogue) {
        if (!settings.hasExtensionCatalogue) return@LaunchedEffect
        if (entries.isNotEmpty() || query.isNotEmpty()) delay(450)
        load(1)
    }
    ListPage(stringResource(R.string.catalogue), onBack, Modifier.testTag("catalogue")) {
        item("note") { PageNote(stringResource(R.string.catalogue_note)) }
        if (!settings.hasExtensionCatalogue) {
            item("allow") {
                MainButton({ onChange { it.copy(hasExtensionCatalogue = true) } }, Modifier.fillMaxWidth().padding(20.dp).testTag("catalogue_allow")) {
                    Text(stringResource(R.string.catalogue_allow))
                }
            }
            return@ListPage
        }
        item("query") {
            SearchField(query, { query = it }, stringResource(R.string.catalogue_search), Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        }
        items(entries, key = CatalogueEntry::id) { entry ->
            EntryRow(
                entry,
                icon = produceState<ByteArray?>(null, entry.iconUrl) { value = browser.catalogue.icon(entry) }.value,
                isThere = installed.orEmpty().any { it.id == entry.id },
                progress[entry.id],
            ) { add(entry) }
        }
        item("end") {
            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                when {
                    isLoading -> CircularProgressIndicator()
                    hasFailed -> OtherButton({ scope.launch { load(next ?: 1) } }) { Text(stringResource(R.string.catalogue_failed)) }
                    next != null -> OtherButton({ scope.launch { next?.let { load(it) } } }) { Text(stringResource(R.string.catalogue_more)) }
                    entries.isEmpty() -> Text(stringResource(R.string.settings_nothing))
                }
            }
        }
    }
}

@Composable
private fun EntryRow(entry: CatalogueEntry, icon: ByteArray?, isThere: Boolean, progress: Progress?, onAdd: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    SiteTile(icon, entry.name, 44.dp)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(entry.name, style = MaterialTheme.typography.titleMedium)
        Text(entry.summary, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        val users = pluralStringResource(R.plurals.catalogue_users, entry.userCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), formatCount(entry.userCount))
        val facts = listOfNotNull(
            users,
            entry.rating.takeIf { it > 0 }?.let { stringResource(R.string.catalogue_rating, it) },
            stringResource(R.string.catalogue_recommended).takeIf { entry.isRecommended },
        )
        Text(facts.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (progress == Progress.Failed) {
            Text(stringResource(R.string.catalogue_not_added), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
    when {
        isThere -> BrowserIcon(R.drawable.ic_check, stringResource(R.string.catalogue_there), Modifier.padding(12.dp))
        progress == Progress.Getting -> CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.5.dp)
        else -> IconButton(onAdd, Modifier.testTag("catalogue_add_${entry.id}")) {
            BrowserIcon(R.drawable.ic_add, stringResource(R.string.catalogue_add, entry.name))
        }
    }
}

@Composable
private fun formatCount(count: Long): String {
    val locale = LocalLocale.current.platformLocale
    return remember(count, locale) { NumberFormat.getIntegerInstance(locale).format(count) }
}
