package io.github.joynix28.browser.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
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

/** What the browser keeps of where the user was. */
enum class ClearableData(@param:StringRes val label: Int, @param:StringRes val text: Int) {
    History(R.string.history, R.string.clear_history_text),
    SiteData(R.string.clear_site_data, R.string.clear_site_data_text),
    CachedFiles(R.string.clear_cached_files, R.string.clear_cached_files_text),
    ClosedTabs(R.string.history_closed_tabs, R.string.clear_closed_tabs_text),
    DownloadList(R.string.clear_downloads, R.string.clear_downloads_text),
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
    BrowserSheet(onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp).testTag("clear_data"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.clear_data), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.headlineSmallEmphasized)
            ChoiceChips(
                title = stringResource(R.string.clear_period),
                choices = Period.entries,
                chosen = period,
                label = { stringResource(it.label) },
                onChoose = { period = it },
            )
            RowGroup {
                ClearableData.entries.forEach { data ->
                    val isChosen = data in choices
                    ListRow(
                        headlineContent = { Text(stringResource(data.label)) },
                        modifier = Modifier.toggleable(isChosen, role = Role.Checkbox) { choices = if (it) choices + data else choices - data },
                        supportingContent = { Text(stringResource(data.text)) },
                        trailingContent = { Checkbox(isChosen, onCheckedChange = null) },
                    )
                }
            }
            Button(
                onClick = { onClear(choices, period) },
                Modifier.padding(horizontal = 24.dp).fillMaxWidth().testTag("clear_now"),
                enabled = choices.isNotEmpty(),
            ) { Text(stringResource(R.string.clear_now)) }
        }
    }
}
