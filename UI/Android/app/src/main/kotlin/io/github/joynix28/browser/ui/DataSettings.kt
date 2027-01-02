// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.ClearableData
import io.github.joynix28.browser.settings.HistoryLifetime

/** What the browser remembers of where the user was, and for how long. */
@Composable
fun DataSettings(settings: BrowserSettings, actions: SettingsActions, onClear: (Set<ClearableData>, Period) -> Unit) {
    var isChoosingLifetime by rememberSaveable { mutableStateOf(false) }
    var isClearing by rememberSaveable { mutableStateOf(false) }
    ListPage(stringResource(R.string.settings_data), actions::goBack, Modifier.testTag("data")) {
        item("now") {
            ChoiceRow(stringResource(R.string.data_clear_now), Modifier.testTag("data_clear"), R.drawable.ic_delete) { isClearing = true }
        }
        title(R.string.data_remember)
        item("lifetime") {
            ChoiceRow(stringResource(R.string.data_history), Modifier.testTag("data_history"), detail = stringResource(settings.historyLifetime.label)) {
                isChoosingLifetime = true
            }
        }
        title(R.string.data_on_exit)
        items(ClearableData.entries, key = { it.name }) { data ->
            SwitchRow(
                stringResource(data.label),
                data in settings.clearedOnExit,
                { isOn -> actions.change { it.copy(clearedOnExit = if (isOn) it.clearedOnExit + data else it.clearedOnExit - data) } },
                Modifier.testTag("exit_${data.name}"),
                detail = stringResource(data.text),
            )
        }
        item("kept") {
            SiteListRow(SiteList.Kept, settings, actions::open)
        }
        item("note") { PageNote(stringResource(R.string.data_on_exit_text)) }
    }
    if (isChoosingLifetime) {
        ChoiceDialog(
            stringResource(R.string.data_history),
            HistoryLifetime.entries,
            settings.historyLifetime,
            { stringResource(it.label) },
            { isChoosingLifetime = false },
        ) { lifetime -> actions.change { it.copy(historyLifetime = lifetime) } }
    }
    if (isClearing) {
        ClearDataSheet(
            onClear = { choices, period ->
                isClearing = false
                onClear(choices, period)
            },
            onDismiss = { isClearing = false },
        )
    }
}

@get:StringRes
private val HistoryLifetime.label: Int
    get() = when (this) {
        HistoryLifetime.Forever -> R.string.lifetime_forever
        HistoryLifetime.Year -> R.string.lifetime_year
        HistoryLifetime.Quarter -> R.string.lifetime_quarter
        HistoryLifetime.Month -> R.string.lifetime_month
        HistoryLifetime.Week -> R.string.lifetime_week
        HistoryLifetime.Day -> R.string.lifetime_day
        HistoryLifetime.Nothing -> R.string.lifetime_nothing
    }

/** The way to sites that are an exception, with how many there are. */
@Composable
fun SiteListRow(list: SiteList, settings: BrowserSettings, onOpen: (Screen) -> Unit) {
    val count = list.of(settings).size
    ChoiceRow(
        stringResource(list.title),
        Modifier.testTag("sites_${list.name}"),
        detail = if (count == 0) stringResource(R.string.sites_none) else pluralStringResource(R.plurals.sites_count, count, count),
    ) { onOpen(Screen.Sites(list)) }
}
