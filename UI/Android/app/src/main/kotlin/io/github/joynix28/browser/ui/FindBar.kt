package io.github.joynix28.browser.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.EngineEvent

/** Finds text in the page, in place of the toolbar. */
@Composable
fun FindBar(browser: Browser, viewId: Long, onClose: () -> Unit) {
    val commands = browser.engine.commands
    var query by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<EngineEvent.FindResult?>(null) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    LaunchedEffect(viewId) {
        browser.engine.events.collect { event ->
            if (event is EngineEvent.FindResult && event.viewId == viewId) result = event
        }
    }
    DisposableEffect(viewId) { onDispose { commands.endFind(viewId) } }

    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            value = query,
            onValueChange = {
                query = it
                result = null
                if (it.isEmpty()) commands.endFind(viewId) else commands.find(viewId, it)
            },
            modifier = Modifier.weight(1f).focusRequester(focusRequester),
            placeholder = { Text(stringResource(R.string.find_hint)) },
            suffix = { result?.let { MatchCount(it) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { commands.findNext(viewId) }),
            shape = MaterialTheme.shapes.extraLarge,
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        val hasMatches = (result?.total ?: 0) > 0
        IconButton(onClick = { commands.findPrevious(viewId) }, enabled = hasMatches) {
            BrowserIcon(R.drawable.ic_arrow_up, stringResource(R.string.find_previous))
        }
        IconButton(onClick = { commands.findNext(viewId) }, enabled = hasMatches) {
            BrowserIcon(R.drawable.ic_arrow_down, stringResource(R.string.find_next))
        }
        IconButton(onClick = onClose) {
            BrowserIcon(R.drawable.ic_close, stringResource(R.string.action_close))
        }
    }
}

@Composable
private fun MatchCount(result: EngineEvent.FindResult) {
    val total = result.total ?: return
    Text(
        if (total == 0) stringResource(R.string.find_none) else stringResource(R.string.find_count, result.current + 1, total),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = if (total == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
