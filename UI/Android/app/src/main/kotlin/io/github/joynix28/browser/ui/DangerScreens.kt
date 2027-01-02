// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.danger.DangerList
import io.github.joynix28.browser.danger.Dangers
import io.github.joynix28.browser.settings.BrowserSettings
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

/** What the browser warns of, and who keeps the lists. */
@Composable
fun DangerSettings(settings: BrowserSettings, state: Dangers.State, actions: SettingsActions) = ListPage(
    stringResource(R.string.dangers),
    actions::goBack,
    Modifier.testTag("dangers"),
) {
    item("switch") {
        SwitchRow(stringResource(R.string.dangers_warn), settings.warnsOfDangers, { isOn -> actions.change { it.copy(warnsOfDangers = isOn) } })
    }
    item("note") { PageNote(stringResource(R.string.dangers_text)) }
    if (!settings.warnsOfDangers) return@ListPage
    title(R.string.dangers_lists)
    items(DangerList.entries, key = { it.name }) { list ->
        val count = state.indexes[list]?.size
        ChoiceRow(
            list.title,
            detail = when (count) {
                null -> stringResource(R.string.dangers_waiting)
                else -> pluralStringResource(R.plurals.dangers_count, count, NumberFormat.getIntegerInstance().format(count), list.license)
            },
            trailing = { BrowserIcon(R.drawable.ic_open_in_new, null) },
        ) { actions.openUrl(list.page) }
    }
    val updatedAt = state.updatedAt
    if (updatedAt != null) {
        item("updated") {
            PageNote(stringResource(R.string.dangers_updated, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(updatedAt))))
        }
    }
}

/** Takes the place of a page that a list warns of. */
@Composable
fun DangerPage(list: DangerList, site: String, onLeave: () -> Unit, onOpen: () -> Unit) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 56.dp).testTag("danger"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onErrorContainer) {
            BrowserIcon(R.drawable.ic_danger, null, Modifier.size(44.dp))
            Text(
                stringResource(if (list == DangerList.Phishing) R.string.danger_phishing else R.string.danger_malware),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                stringResource(if (list == DangerList.Phishing) R.string.danger_phishing_text else R.string.danger_malware_text, site),
                style = MaterialTheme.typography.bodyLarge,
            )
            MainButton(onLeave, Modifier.fillMaxWidth().testTag("danger_leave")) { Text(stringResource(R.string.danger_leave)) }
            if (isAsking) {
                Text(stringResource(R.string.danger_open_text, list.title), style = MaterialTheme.typography.bodyMedium)
                TextButton(onOpen, Modifier.testTag("danger_open"), colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)) {
                    Text(stringResource(R.string.danger_open))
                }
            } else {
                TextButton({ isAsking = true }, Modifier.testTag("danger_more"), colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)) {
                    Text(stringResource(R.string.danger_more))
                }
            }
        }
    }
}
