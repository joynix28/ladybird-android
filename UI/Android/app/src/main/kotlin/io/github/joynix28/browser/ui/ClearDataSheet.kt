// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.ClearableData

@get:StringRes
val ClearableData.label: Int
    get() = when (this) {
        ClearableData.History -> R.string.history
        ClearableData.SiteData -> R.string.clear_site_data
        ClearableData.CachedFiles -> R.string.clear_cached_files
        ClearableData.ClosedTabs -> R.string.history_closed_tabs
        ClearableData.DownloadList -> R.string.clear_downloads
    }

@get:StringRes
val ClearableData.text: Int
    get() = when (this) {
        ClearableData.History -> R.string.clear_history_text
        ClearableData.SiteData -> R.string.clear_site_data_text
        ClearableData.CachedFiles -> R.string.clear_cached_files_text
        ClearableData.ClosedTabs -> R.string.clear_closed_tabs_text
        ClearableData.DownloadList -> R.string.clear_downloads_text
    }

/** How far back something is cleared. */
enum class Period(@param:StringRes val label: Int, private val milliseconds: Long?) {
    Hour(R.string.period_hour, 60 * 60 * 1000L),
    Day(R.string.period_day, 24 * 60 * 60 * 1000L),
    Week(R.string.period_week, 7 * 24 * 60 * 60 * 1000L),
    Month(R.string.period_month, 28 * 24 * 60 * 60 * 1000L),
    All(R.string.period_all, null),
    ;

    /** The start of the period, in milliseconds since 1970. */
    fun since(now: Long): Long = milliseconds?.let { now - it } ?: 0
}

/** Has the user choose what the browser forgets, and since when. */
@Composable
fun ClearDataSheet(onClear: (Set<ClearableData>, Period) -> Unit, onDismiss: () -> Unit) {
    var choices by remember { mutableStateOf(setOf(ClearableData.History, ClearableData.SiteData, ClearableData.CachedFiles)) }
    var period by remember { mutableStateOf(Period.Hour) }
    var isChoosingPeriod by remember { mutableStateOf(false) }
    BrowserSheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp).testTag("clear_data")) {
            ChoiceRow(stringResource(R.string.clear_period), detail = stringResource(period.label)) { isChoosingPeriod = true }
            Separator()
            ClearableData.entries.forEach { data ->
                val isChosen = data in choices
                ChoiceRow(
                    stringResource(data.label),
                    Modifier.toggleable(isChosen, role = Role.Checkbox) { choices = if (it) choices + data else choices - data },
                    detail = stringResource(data.text),
                    trailing = { Checkbox(isChosen, onCheckedChange = null) },
                )
            }
            MainButton(
                onClick = { onClear(choices, period) },
                Modifier.padding(16.dp).fillMaxWidth().testTag("clear_now"),
                isEnabled = choices.isNotEmpty(),
            ) { Text(stringResource(R.string.clear_now)) }
        }
    }
    if (isChoosingPeriod) {
        ChoiceDialog(
            stringResource(R.string.clear_period),
            Period.entries,
            period,
            { stringResource(it.label) },
            { isChoosingPeriod = false },
        ) { period = it }
    }
}
