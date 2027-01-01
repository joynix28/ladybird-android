package io.github.joynix28.browser.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import android.text.format.Formatter
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.BuildConfig
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.ui.theme.SmoothCornerShape
import io.github.joynix28.browser.updates.PROJECT
import io.github.joynix28.browser.updates.Update
import io.github.joynix28.browser.updates.UpdateState
import io.github.joynix28.browser.updates.Updater

/** Later versions of the browser: what they bring, and how they get here. */
@Composable
fun UpdateScreen(
    updater: Updater,
    settings: BrowserSettings,
    onChange: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
) {
    val state by updater.state.collectAsStateWithLifecycle()
    BrowserPage(stringResource(R.string.updates), onBack) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(bottom = 32.dp).testTag("updates"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            UpdateStatus(
                state,
                actions = object : UpdateActions {
                    override fun check() {
                        updater.check()
                    }

                    override fun download(update: Update) {
                        updater.download(update)
                    }

                    override fun cancel() = updater.cancel()

                    override fun install(ready: UpdateState.Ready) {
                        updater.install(ready)
                    }
                },
            )
            RowGroup {
                SwitchRow(
                    R.drawable.ic_clock,
                    stringResource(R.string.updates_look),
                    settings.looksForUpdates,
                    stringResource(R.string.updates_look_text),
                ) { isChecked -> onChange { it.copy(looksForUpdates = isChecked) } }
                SwitchRow(
                    R.drawable.ic_style,
                    stringResource(R.string.updates_betas),
                    settings.getsBetas,
                    stringResource(R.string.updates_betas_text),
                ) { isChecked -> onChange { it.copy(getsBetas = isChecked) } }
                LinkRow(R.drawable.ic_history, R.string.updates_all, R.string.updates_all_text) {
                    onOpen("https://github.com/$PROJECT/releases")
                }
            }
            Text(
                stringResource(R.string.updates_signature),
                Modifier.padding(horizontal = 24.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

interface UpdateActions {
    fun check()

    fun download(update: Update)

    fun cancel()

    fun install(ready: UpdateState.Ready)
}

/** Where the browser is with its update, and what the user can do next. */
@Composable
fun UpdateStatus(state: UpdateState, actions: UpdateActions) = Column(
    Modifier.padding(horizontal = 16.dp).fillMaxWidth().background(cardColor, MaterialTheme.shapes.extraLarge).padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    val update = state.update
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (state == UpdateState.Checking || state is UpdateState.Installing) {
            ContainedLoadingIndicator(Modifier.size(56.dp))
        } else {
            val (icon, tint) = when {
                state is UpdateState.Failed -> R.drawable.ic_warning to MenuTint.Orange
                update != null -> R.drawable.ic_update to MenuTint.Green
                else -> R.drawable.ic_check to MenuTint.Indigo
            }
            Box(Modifier.size(56.dp).background(tint.brush, SmoothCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                BrowserIcon(icon, null, Modifier.size(30.dp), Color.White)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(state.title), style = MaterialTheme.typography.titleLargeEmphasized)
            Text(
                stringResource(R.string.about_version, update?.versionName ?: BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (state is UpdateState.Failed) Text(stringResource(state.reason.text), style = MaterialTheme.typography.bodyMedium)
    if (state is UpdateState.Downloading) LinearWavyProgressIndicator({ state.progress }, Modifier.fillMaxWidth())
    if (update != null && update.notes.isNotBlank()) {
        Text(update.notes.withoutMarks(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    NextStep(state, actions)
}

@Composable
private fun NextStep(state: UpdateState, actions: UpdateActions) {
    val context = LocalContext.current
    when (state) {
        UpdateState.Checking, is UpdateState.Installing -> {}
        UpdateState.Current -> Button(onClick = actions::check, Modifier.fillMaxWidth().testTag("update_check")) {
            Text(stringResource(R.string.updates_check))
        }
        is UpdateState.Available -> Button(onClick = { actions.download(state.update) }, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.updates_download, Formatter.formatShortFileSize(context, state.update.file.size)))
        }
        is UpdateState.Downloading -> TextButton(onClick = actions::cancel, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_cancel))
        }
        is UpdateState.Ready -> Button(onClick = { actions.install(state) }, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.updates_install))
        }
        is UpdateState.Failed -> Button(
            onClick = { if (state.update != null) actions.download(state.update) else actions.check() },
            Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.action_retry)) }
    }
}

private val UpdateState.update: Update?
    get() = when (this) {
        UpdateState.Current, UpdateState.Checking -> null
        is UpdateState.Available -> update
        is UpdateState.Downloading -> update
        is UpdateState.Ready -> update
        is UpdateState.Installing -> update
        is UpdateState.Failed -> update
    }

@get:StringRes
private val UpdateState.title: Int
    get() = when (this) {
        UpdateState.Current -> R.string.updates_current
        UpdateState.Checking -> R.string.updates_checking
        is UpdateState.Available -> R.string.update_available
        is UpdateState.Downloading -> R.string.updates_downloading
        is UpdateState.Ready -> R.string.updates_ready
        is UpdateState.Installing -> R.string.updates_installing
        is UpdateState.Failed -> R.string.updates_failed
    }

@get:StringRes
private val UpdateState.Reason.text: Int
    get() = when (this) {
        UpdateState.Reason.Connection -> R.string.updates_failed_connection
        UpdateState.Reason.Damaged -> R.string.updates_failed_damaged
        UpdateState.Reason.NotOurs -> R.string.updates_failed_not_ours
    }

/** The notes of a version are written for GitHub, whose marks for titles and bold words would only be in the way here. */
private fun String.withoutMarks(): String = lines().joinToString("\n") { line ->
    line.trimEnd().replace(Regex("^#+ +"), "").replace(Regex("^[-*] "), "• ").replace("**", "").replace("`", "")
}
