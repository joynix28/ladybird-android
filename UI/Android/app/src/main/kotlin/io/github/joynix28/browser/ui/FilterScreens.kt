package io.github.joynix28.browser.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.FilterList
import io.github.joynix28.browser.settings.FilterLists
import io.github.joynix28.browser.settings.Protection
import io.github.joynix28.browser.settings.Shield
import java.util.Locale

/** The lists that the blocker goes by, which the user turns on and off one by one, and adds to. */
@Composable
fun FilterListsScreen(
    protection: Protection,
    userLanguages: Set<String>,
    onChange: ((Protection) -> Protection) -> Unit,
    onBack: () -> Unit,
) {
    var isAdding by rememberSaveable { mutableStateOf(false) }

    BrowserPage(
        title = stringResource(R.string.protection_lists),
        onBack = onBack,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text(stringResource(R.string.lists_add)) },
                icon = { BrowserIcon(R.drawable.ic_add, null) },
                onClick = { isAdding = true },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().testTag("filter_lists"),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 96.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.lists_text),
                    Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (protection.ownLists.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.lists_own)) }
                items(protection.ownLists, key = { it }) { url ->
                    OwnList(url) { onChange { it.copy(ownLists = it.ownLists - url) } }
                }
            }
            Shield.entries.forEach { shield ->
                lists(FilterLists.all.filter { it.shield == shield && it.languages.isEmpty() }, protection, userLanguages, onChange) {
                    SectionTitle(stringResource(shield.label))
                }
            }
            lists(FilterLists.all.filter { it.languages.isNotEmpty() }, protection, userLanguages, onChange) {
                SectionTitle(stringResource(R.string.lists_languages))
            }
        }
    }
    if (isAdding) {
        AddListDialog(
            onAdd = { url ->
                isAdding = false
                onChange { it.copy(ownLists = (it.ownLists + url).distinct()) }
            },
            onDismiss = { isAdding = false },
        )
    }
}

private fun LazyListScope.lists(
    lists: List<FilterList>,
    protection: Protection,
    userLanguages: Set<String>,
    onChange: ((Protection) -> Protection) -> Unit,
    title: @Composable () -> Unit,
) {
    item { title() }
    items(lists, key = FilterList::identifier) { list ->
        ListLine(list, list.isUsed(protection, userLanguages)) { isUsed ->
            onChange { it.copy(lists = it.lists + (list.identifier to isUsed)) }
        }
    }
}

@Composable
private fun ListLine(list: FilterList, isUsed: Boolean, onChange: (Boolean) -> Unit) = ListRow(
    headlineContent = { Text(list.title) },
    modifier = Modifier.testTag("list_${list.identifier}").toggleable(isUsed, role = Role.Checkbox, onValueChange = onChange),
    supportingContent = if (list.languages.isEmpty()) {
        null
    } else {
        { Text(list.languages.joinToString { Locale.forLanguageTag(it).getDisplayLanguage(Locale.getDefault()) }) }
    },
    trailingContent = { Checkbox(isUsed, onCheckedChange = null) },
)

@Composable
private fun OwnList(url: String, onRemove: () -> Unit) = ListRow(
    headlineContent = { Text(url.substringAfter("://").substringBefore('/')) },
    supportingContent = { Text(url) },
    trailingContent = {
        IconButton(onClick = onRemove) { BrowserIcon(R.drawable.ic_delete, stringResource(R.string.lists_remove, url)) }
    },
)

@Composable
private fun AddListDialog(onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val address = Protection.listAddress(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { address?.let(onAdd) }, enabled = address != null) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        title = { Text(stringResource(R.string.lists_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.lists_add_text))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().testTag("list_address"),
                    label = { Text(stringResource(R.string.lists_address)) },
                    isError = text.isNotBlank() && address == null,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, KeyboardType.Uri),
                    singleLine = true,
                )
            }
        },
    )
}

/** The rules that the user wrote, or that pressing something on a page added. */
@Composable
fun FilterRulesScreen(rules: String, onSave: (String) -> Unit, onBack: () -> Unit) {
    var text by rememberSaveable(rules) { mutableStateOf(rules) }
    val hasChanged = text != rules
    BrowserPage(
        title = stringResource(R.string.protection_rules),
        onBack = onBack,
        actions = {
            TextButton(onClick = { onSave(text) }, enabled = hasChanged) { Text(stringResource(R.string.action_save)) }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.rules_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(Protection.MAXIMUM_RULES_LENGTH) },
                modifier = Modifier.fillMaxWidth().weight(1f).testTag("rules"),
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                placeholder = { Text(RULE_EXAMPLES, fontFamily = FontFamily.Monospace) },
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, KeyboardType.Uri),
            )
        }
    }
}

private const val RULE_EXAMPLES = "||ads.example.com^\nexample.com##.banner"
