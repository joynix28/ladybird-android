package io.github.joynix28.browser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.pages.AddressInput
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.pages.Suggestion
import io.github.joynix28.browser.pages.Suggestions
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.ToolbarPosition
import kotlinx.coroutines.delay

/** Where the user types an address or something to search for. The suggestions are next to the keyboard. */
@Composable
fun AddressScreen(
    browser: Browser,
    settings: BrowserSettings,
    isPrivate: Boolean,
    initialText: String,
    onOpen: (String) -> Unit,
    onSelectTab: (Long) -> Unit,
    onClose: () -> Unit,
) {
    var input by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initialText, TextRange(0, initialText.length)))
    }
    val tabs by browser.tabs.state.collectAsStateWithLifecycle()
    val icons by browser.icons.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    val suggestions = remember(browser) {
        Suggestions(browser.database.history(), browser.database.bookmarks(), browser.engine.commands, browser.engine.events)
    }
    var local by remember { mutableStateOf<List<Suggestion>>(emptyList()) }
    var searches by remember { mutableStateOf<List<Suggestion>>(emptyList()) }

    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    LaunchedEffect(input.text) {
        // The address of the page that is open is nothing to look for.
        if (input.text == initialText) {
            local = emptyList()
            searches = emptyList()
            return@LaunchedEffect
        }
        local = suggestions.local(input.text, tabs.tabs, isPrivate)
        if (!settings.showsSearchSuggestions || isPrivate) return@LaunchedEffect
        delay(SEARCH_DELAY_IN_MILLISECONDS)
        searches = suggestions.fromSearchEngine(input.text, settings.searchEngine)
    }

    fun open(text: String) {
        when (val parsed = AddressInput.parse(text)) {
            is AddressInput.Address ->
                onOpen(if (settings.prefersHttps) parsed.url else parsed.url.withoutAssumedHttps(parsed))
            is AddressInput.Search -> onOpen(settings.searchEngine.searchUrl(parsed.query))
            AddressInput.Nothing -> onClose()
        }
    }

    val field: @Composable () -> Unit = {
        AddressInputField(
            input,
            onInput = { input = it },
            onGo = { open(input.text) },
            onClose,
            Modifier.focusRequester(focusRequester),
        )
    }
    val list: @Composable (Modifier) -> Unit = { modifier ->
        val isReversed = settings.look.toolbar.position == ToolbarPosition.Bottom
        LazyColumn(modifier.fillMaxWidth(), reverseLayout = isReversed, contentPadding = PaddingValues(vertical = 8.dp)) {
            items(local + searches, key = ::keyOf) { suggestion ->
                SuggestionRow(
                    suggestion = suggestion,
                    icon = { host -> icons[host] },
                    onClick = {
                        when (suggestion) {
                            is Suggestion.GoTo -> open(suggestion.text)
                            is Suggestion.SearchFor -> onOpen(settings.searchEngine.searchUrl(suggestion.query))
                            is Suggestion.OpenTab -> onSelectTab(suggestion.tab.id)
                            is Suggestion.Page -> onOpen(suggestion.url)
                        }
                    },
                    onEdit = { text -> input = TextFieldValue(text, TextRange(text.length)) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.safeDrawingPadding()) {
            if (settings.look.toolbar.position == ToolbarPosition.Top) {
                field()
                list(Modifier.weight(1f))
            } else {
                list(Modifier.weight(1f))
                field()
            }
        }
    }
}

private const val SEARCH_DELAY_IN_MILLISECONDS = 200L

private fun keyOf(suggestion: Suggestion): String = when (suggestion) {
    is Suggestion.GoTo -> "address"
    is Suggestion.SearchFor -> if (suggestion.isTyped) "typed" else "search ${suggestion.query}"
    is Suggestion.OpenTab -> "tab ${suggestion.tab.id}"
    is Suggestion.Page -> "page ${suggestion.url}"
}

private fun String.withoutAssumedHttps(address: AddressInput.Address) =
    if (address.canFallBackToHttp) replaceFirst("https://", "http://") else this

@Composable
private fun AddressInputField(
    input: TextFieldValue,
    onInput: (TextFieldValue) -> Unit,
    onGo: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextField(
            value = input,
            onValueChange = onInput,
            modifier = modifier.weight(1f).testTag("address_input"),
            placeholder = { Text(stringResource(R.string.address_hint)) },
            leadingIcon = {
                IconButton(onClick = onClose) {
                    BrowserIcon(R.drawable.ic_arrow_back, stringResource(R.string.action_back))
                }
            },
            trailingIcon = {
                if (input.text.isNotEmpty()) {
                    IconButton(onClick = { onInput(TextFieldValue()) }) {
                        BrowserIcon(R.drawable.ic_close, stringResource(R.string.action_clear))
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { onGo() }),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun SuggestionRow(
    suggestion: Suggestion,
    icon: (String?) -> ByteArray?,
    onClick: () -> Unit,
    onEdit: (String) -> Unit,
    modifier: Modifier,
) {
    val title: String
    val subtitle: String?
    when (suggestion) {
        is Suggestion.GoTo -> {
            title = suggestion.address.url
            subtitle = stringResource(R.string.suggestion_go_to)
        }
        is Suggestion.SearchFor -> {
            title = suggestion.query
            subtitle = if (suggestion.isTyped) stringResource(R.string.suggestion_search) else null
        }
        is Suggestion.OpenTab -> {
            title = suggestion.tab.title
            subtitle = stringResource(R.string.suggestion_open_tab)
        }
        is Suggestion.Page -> {
            title = suggestion.title.ifBlank { suggestion.url }
            subtitle = suggestion.url
        }
    }
    ListItem(
        onClick = onClick,
        modifier = modifier,
        supportingContent = subtitle?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        leadingContent = {
            when (suggestion) {
                is Suggestion.GoTo -> BrowserIcon(R.drawable.ic_globe, null)
                is Suggestion.SearchFor -> BrowserIcon(R.drawable.ic_search, null)
                is Suggestion.OpenTab -> BrowserIcon(R.drawable.ic_tab, null)
                is Suggestion.Page -> {
                    val host = PageAddress(suggestion.url).host
                    SiteIconImage(icon(host), host)
                }
            }
        },
        trailingContent = {
            val text = (suggestion as? Suggestion.SearchFor)?.takeUnless { it.isTyped }?.query
                ?: (suggestion as? Suggestion.Page)?.url
            if (text != null) {
                IconButton(onClick = { onEdit(text) }) {
                    BrowserIcon(R.drawable.ic_edit, stringResource(R.string.suggestion_edit))
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    ) { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}
