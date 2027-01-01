package io.github.joynix28.browser.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.pages.SearchEngineIcons
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.SearchEngine
import io.github.joynix28.browser.settings.SearchTrait
import java.util.Locale

/** What the web is searched with, and what each of the choices is like. */
@Composable
fun SearchEngineScreen(
    settings: BrowserSettings,
    icons: SearchEngineIcons,
    onChange: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onBack: () -> Unit,
) = BrowserPage(stringResource(R.string.settings_search_engine), onBack) { padding ->
    SearchEngineList(settings, icons, onChange, contentPadding = padding)
}

/** The search engines, each with its icon and what sets it apart. */
@Composable
fun SearchEngineList(
    settings: BrowserSettings,
    icons: SearchEngineIcons?,
    onChange: ((BrowserSettings) -> BrowserSettings) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    LazyColumn(modifier.fillMaxSize().testTag("search_engines"), contentPadding = contentPadding) {
        items(SearchEngine.entries, key = SearchEngine::name) { engine ->
            EngineRow(engine, settings, icons) {
                if (engine == SearchEngine.Own) isAsking = true else onChange { it.copy(searchEngine = engine) }
            }
        }
    }
    if (isAsking) {
        OwnEngineDialog(
            settings.ownSearchUrl,
            onSave = { url ->
                isAsking = false
                onChange { it.copy(searchEngine = SearchEngine.Own, ownSearchUrl = url) }
            },
            onDismiss = { isAsking = false },
        )
    }
}

@Composable
private fun EngineRow(engine: SearchEngine, settings: BrowserSettings, icons: SearchEngineIcons?, onChoose: () -> Unit) {
    val isChosen = engine == settings.searchEngine
    val icon by produceState<ByteArray?>(null, engine) { value = icons?.load(engine) }
    Row(
        Modifier.fillMaxWidth().selectable(isChosen, role = Role.RadioButton, onClick = onChoose).testTag("engine_${engine.name.lowercase()}")
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SiteTile(icon, engine.title.ifEmpty { null }, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(
                engine.title.ifEmpty { stringResource(R.string.search_engine_own) },
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
            Text(
                stringResource(engine.description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val locale = LocalLocale.current.platformLocale
            val country = engine.country?.let { Locale.Builder().setRegion(it).build().getDisplayCountry(locale) }
            val labels = listOfNotNull(country) + engine.traits.map { stringResource(it.label) }
            if (labels.isNotEmpty()) {
                FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    labels.forEach {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        RadioButton(isChosen, onClick = null)
    }
}

@Composable
private fun OwnEngineDialog(url: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(url) }
    val isUsable = SearchEngine.isSearchUrl(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onSave(text.trim()) }, enabled = isUsable) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        title = { Text(stringResource(R.string.search_engine_own)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.search_engine_own_hint, "%s"))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().testTag("own_engine"),
                    label = { Text(stringResource(R.string.search_engine_address)) },
                    isError = text.isNotBlank() && !isUsable,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, KeyboardType.Uri),
                    singleLine = true,
                )
            }
        },
    )
}

@get:StringRes
private val SearchTrait.label: Int
    get() = when (this) {
        SearchTrait.OwnIndex -> R.string.trait_own_index
        SearchTrait.NoProfile -> R.string.trait_no_profile
        SearchTrait.GoodCause -> R.string.trait_good_cause
        SearchTrait.Family -> R.string.trait_family
        SearchTrait.Answers -> R.string.trait_answers
        SearchTrait.Paid -> R.string.trait_paid
        SearchTrait.Free -> R.string.trait_free
    }

@get:StringRes
private val SearchEngine.description: Int
    get() = when (this) {
        SearchEngine.DuckDuckGo -> R.string.engine_duckduckgo
        SearchEngine.Qwant -> R.string.engine_qwant
        SearchEngine.Ecosia -> R.string.engine_ecosia
        SearchEngine.Startpage -> R.string.engine_startpage
        SearchEngine.Brave -> R.string.engine_brave
        SearchEngine.Mojeek -> R.string.engine_mojeek
        SearchEngine.Swisscows -> R.string.engine_swisscows
        SearchEngine.Lilo -> R.string.engine_lilo
        SearchEngine.Google -> R.string.engine_google
        SearchEngine.Bing -> R.string.engine_bing
        SearchEngine.Yahoo -> R.string.engine_yahoo
        SearchEngine.Kagi -> R.string.engine_kagi
        SearchEngine.Marginalia -> R.string.engine_marginalia
        SearchEngine.Etools -> R.string.engine_etools
        SearchEngine.Presearch -> R.string.engine_presearch
        SearchEngine.Wikipedia -> R.string.engine_wikipedia
        SearchEngine.WolframAlpha -> R.string.engine_wolfram_alpha
        SearchEngine.Perplexity -> R.string.engine_perplexity
        SearchEngine.Seznam -> R.string.engine_seznam
        SearchEngine.Naver -> R.string.engine_naver
        SearchEngine.Daum -> R.string.engine_daum
        SearchEngine.YahooJapan -> R.string.engine_yahoo_japan
        SearchEngine.Baidu -> R.string.engine_baidu
        SearchEngine.Sogou -> R.string.engine_sogou
        SearchEngine.CocCoc -> R.string.engine_coc_coc
        SearchEngine.Yandex -> R.string.engine_yandex
        SearchEngine.Own -> R.string.search_engine_own_text
    }
