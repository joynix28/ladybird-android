// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.content.Intent
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.EngineLog

/** What the browser wrote down about itself of late, for whoever looks for the cause of a problem. */
@Composable
fun LogScreen(browser: Browser, onBack: () -> Unit) {
    val context = LocalContext.current
    val status by browser.engine.status.collectAsStateWithLifecycle()
    val lines by produceState<List<String>?>(null) { value = EngineLog.read() }
    val about = EngineLog.about(context, status)
    BrowserPage(
        stringResource(R.string.settings_log),
        onBack,
        actions = {
            IconButton({
                val text = (about + "" + lines.orEmpty()).joinToString("\n").takeLast(MAXIMUM_SHARED_LENGTH)
                val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(intent, null))
            }) { BrowserIcon(R.drawable.ic_share, stringResource(R.string.action_share)) }
        },
    ) { padding ->
        SelectionContainer {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = padding) {
                items(about) { Text(it, style = MaterialTheme.typography.bodyMediumEmphasized) }
                item { Spacer(Modifier.height(16.dp)) }
                val entries = lines
                if (entries != null && entries.isEmpty()) item { Text(stringResource(R.string.log_empty)) }
                items(entries.orEmpty()) { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

private const val MAXIMUM_SHARED_LENGTH = 60_000
