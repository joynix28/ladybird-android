// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
    val keyboard = LocalSoftwareKeyboardController.current
    val field = rememberTextFieldState()
    var matchesCase by rememberSaveable { mutableStateOf(false) }
    var result by remember { mutableStateOf<EngineEvent.FindResult?>(null) }
    val focusRequester = remember { FocusRequester() }

    fun find(text: String) {
        result = null
        if (text.isEmpty()) commands.endFind(viewId) else commands.find(viewId, text, matchesCase)
    }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    LaunchedEffect(viewId) {
        browser.engine.events.collect { event ->
            if (event is EngineEvent.FindResult && event.viewId == viewId) result = event
        }
    }
    LaunchedEffect(field, matchesCase) { snapshotFlow { field.text.toString() }.collect(::find) }
    DisposableEffect(viewId) { onDispose { commands.endFind(viewId) } }

    Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            PlainField(
                field,
                stringResource(R.string.find_hint),
                onDone = {
                    commands.findNext(viewId)
                    keyboard?.hide()
                },
                Modifier.weight(1f).focusRequester(focusRequester).testTag("find_input"),
                KeyboardOptions(imeAction = ImeAction.Search),
            )
            result?.let { MatchCount(it) }
            val caseLabel = stringResource(R.string.find_case)
            Text(
                "Aa",
                Modifier.padding(start = 8.dp).clip(MaterialTheme.shapes.small)
                    .background(if (matchesCase) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .toggleable(matchesCase, role = Role.Checkbox) { matchesCase = it }
                    .semantics { contentDescription = caseLabel }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge,
            )
            val hasMatches = (result?.total ?: 0) > 0
            IconButton({ commands.findPrevious(viewId) }, enabled = hasMatches) {
                BrowserIcon(R.drawable.ic_arrow_up, stringResource(R.string.find_previous))
            }
            IconButton({ commands.findNext(viewId) }, enabled = hasMatches) {
                BrowserIcon(R.drawable.ic_arrow_down, stringResource(R.string.find_next))
            }
            IconButton(onClose) { BrowserIcon(R.drawable.ic_close, stringResource(R.string.action_close)) }
        }
    }
}

@Composable
private fun MatchCount(result: EngineEvent.FindResult) {
    val total = result.total ?: return
    Text(
        if (total == 0) stringResource(R.string.find_none) else stringResource(R.string.find_count, result.current + 1, total),
        Modifier.padding(start = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = if (total == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
