// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.text.format.Formatter
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.FinishedDownload
import io.github.joynix28.browser.downloads.DownloadNotice
import io.github.joynix28.browser.downloads.DownloadNotifications
import io.github.joynix28.browser.logins.Logins
import io.github.joynix28.browser.logins.PasswordMaker
import io.github.joynix28.browser.logins.UserVerifier
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.tabs.Tab
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the browser has to say while the user looks at a page, above the toolbar, without covering more of it than needed. */
@Composable
fun Notices(browser: Browser, tab: Tab?, actions: BrowserActions, modifier: Modifier = Modifier) {
    val download by browser.downloads.notice.collectAsStateWithLifecycle()
    val login by browser.logins.proposal.collectAsStateWithLifecycle()
    val message by browser.message.collectAsStateWithLifecycle()
    Column(
        modifier.fillMaxWidth().widthIn(max = 560.dp).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        message?.let { Message(it) { browser.say(null) } }
        login?.let { proposal -> if (tab?.isPrivate != true) LoginNotice(browser, proposal) }
        download?.let { DownloadPopup(browser, it, actions) }
    }
}

@Composable
private fun Notice(tag: String, content: @Composable ColumnScope.() -> Unit) = Surface(
    Modifier.fillMaxWidth().testTag(tag),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surface,
    shadowElevation = 6.dp,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
) { Column(content = content) }

/** Something that was done, which goes away by itself. */
@Composable
private fun ColumnScope.Message(@StringRes text: Int, onEnd: () -> Unit) {
    LaunchedEffect(text) {
        delay(MESSAGE_TIME_IN_MILLISECONDS)
        onEnd()
    }
    Surface(
        Modifier.align(Alignment.CenterHorizontally).semantics { liveRegion = LiveRegionMode.Polite }.testTag("message"),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 4.dp,
    ) { Text(stringResource(text), Modifier.padding(horizontal = 20.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMediumEmphasized) }
}

/** How far a download is, and then the button that opens it. */
@Composable
private fun DownloadPopup(browser: Browser, notice: DownloadNotice, actions: BrowserActions) {
    val context = LocalContext.current
    val finished = notice.finished
    LaunchedEffect(notice.id, finished != null) {
        // What the user should not open at once stays until the user has read that.
        if (finished == null || notice.mayInstall) return@LaunchedEffect
        delay(NOTICE_TIME_IN_MILLISECONDS)
        browser.downloads.dismissNotice()
    }
    Notice("download_notice") {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(notice.fileName, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, style = MaterialTheme.typography.bodyLarge)
                Text(
                    when {
                        notice.isBlocked -> stringResource(R.string.download_danger)
                        finished != null && notice.mayInstall -> stringResource(R.string.download_installs)
                        finished != null -> stringResource(R.string.download_done, Formatter.formatShortFileSize(context, finished.size))
                        notice.hasFailed -> stringResource(R.string.download_failed)
                        notice.totalSize != null -> stringResource(
                            R.string.download_progress,
                            Formatter.formatShortFileSize(context, notice.downloadedSize),
                            Formatter.formatShortFileSize(context, notice.totalSize),
                        )
                        else -> stringResource(R.string.download_running, Formatter.formatShortFileSize(context, notice.downloadedSize))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (finished != null) {
                TextButton({
                    browser.downloads.dismissNotice()
                    if (!browser.openDownload(context, finished)) actions.open(Screen.Downloads)
                }, Modifier.testTag("download_open")) { Text(stringResource(R.string.action_open)) }
            } else if (!notice.isBlocked) {
                TextButton({
                    browser.downloads.dismissNotice()
                    actions.open(Screen.Downloads)
                }) { Text(stringResource(R.string.action_show)) }
            }
            IconButton(browser.downloads::dismissNotice) { BrowserIcon(R.drawable.ic_close, stringResource(R.string.action_close)) }
        }
        if (finished == null && !notice.hasFailed && !notice.isBlocked) {
            val progress = notice.progress
            if (progress != null) {
                LinearProgressIndicator({ progress }, Modifier.fillMaxWidth(), drawStopIndicator = {})
            } else {
                HorizontalDivider(thickness = 4.dp, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** Opens a file in the application that the user has for it. Returns whether there is one, and whether the file still is there. */
fun openElsewhere(context: Context, download: FinishedDownload): Boolean = try {
    context.startActivity(DownloadNotifications.viewIntent(download.contentUri.toUri(), download.mimeType))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    // The user deleted the file, or moved it elsewhere.
    false
}

/** Offers to keep what the user just signed in with. */
@Composable
private fun LoginNotice(browser: Browser, proposal: Logins.Proposal) {
    val scope = rememberCoroutineScope()
    val site = remember(proposal.origin) { PageAddress(proposal.origin).site }
    Notice("login_notice") {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(
                stringResource(if (proposal.known == null) R.string.login_keep else R.string.login_update, site),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (proposal.userName.isNotEmpty()) {
                Text(proposal.userName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton({
                    browser.changeSettings { it.copy(sitesWithoutPasswords = it.sitesWithoutPasswords + proposal.origin) }
                    browser.logins.withdrawProposal()
                }) { Text(stringResource(R.string.login_never)) }
                TextButton(browser.logins::withdrawProposal) { Text(stringResource(R.string.login_not_now)) }
                TextButton({ scope.launch { browser.logins.keep(proposal) } }, Modifier.testTag("login_keep")) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

/** What the browser can fill in, above the keyboard. */
@Composable
fun LoginSuggestions(browser: Browser, tab: Tab?) {
    val offer by browser.logins.offer.collectAsStateWithLifecycle()
    val settings by browser.settings.collectAsStateWithLifecycle()
    val current = offer?.takeIf { it.viewId == tab?.viewId && settings?.fillsPasswords == true } ?: return
    val activity = LocalActivity.current ?: return
    val scope = rememberCoroutineScope()
    val title = stringResource(R.string.login_fill_title)
    var isWaiting by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp).testTag("login_suggestions"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrowserIcon(R.drawable.ic_key, null, Modifier.padding(horizontal = 8.dp).size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        if (current.isForNewPassword) {
            TextButton({ browser.logins.fillInNewPassword(current, PasswordMaker.make()) }) { Text(stringResource(R.string.login_make)) }
        } else {
            current.logins.forEach { login ->
                TextButton({
                    if (isWaiting) return@TextButton
                    isWaiting = true
                    scope.launch {
                        // Only who can unlock the device gets to use what is kept on it.
                        if (UserVerifier.verify(activity, title)) browser.logins.fillIn(current, login)
                        isWaiting = false
                    }
                }) { Text(login.userName.ifEmpty { PageAddress(login.origin).site }) }
            }
        }
    }
}

private const val MESSAGE_TIME_IN_MILLISECONDS = 3_000L
private const val NOTICE_TIME_IN_MILLISECONDS = 10_000L
