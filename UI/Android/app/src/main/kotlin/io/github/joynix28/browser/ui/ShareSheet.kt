// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.pages.PageFiles
import io.github.joynix28.browser.pages.QrCode
import io.github.joynix28.browser.settings.Command
import io.github.joynix28.browser.settings.Labels
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.theme.isDark
import kotlinx.coroutines.launch
import java.io.File

/** All ways to hand a page to someone else, or to keep it: its address, a code for the camera of another phone, its text, and files. */
@Composable
fun ShareSheet(browser: Browser, tab: Tab, actions: BrowserActions, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var making by remember { mutableStateOf<PageFiles.Kind?>(null) }

    fun make(kind: PageFiles.Kind, use: suspend (File) -> Unit) {
        if (making != null) return
        making = kind
        scope.launch {
            val file = browser.pageFiles.make(kind, tab)
            making = null
            if (file != null) use(file) else browser.say(R.string.page_file_failed)
            onDismiss()
        }
    }

    BrowserSheet(onDismiss) {
        ShareContent(
            tab.title,
            tab.url,
            making,
            object : ShareActions {
                override fun send() {
                    share(context, tab.url, tab.title)
                    onDismiss()
                }

                override fun copyAddress() {
                    browser.clipboard.copy(tab.url)
                    browser.say(R.string.link_copied)
                    onDismiss()
                }

                override fun copyText() {
                    browser.copyPage(tab)
                    onDismiss()
                }

                override fun pin() {
                    actions.press(Command.AddToHomeScreen)
                    onDismiss()
                }

                override fun keep(kind: PageFiles.Kind) = make(kind) { file ->
                    browser.say(if (browser.pageFiles.keep(file)) R.string.page_file_kept else R.string.page_file_failed)
                }

                override fun send(kind: PageFiles.Kind) = make(kind) { file -> browser.pageFiles.send(context, file) }

                override fun print() = make(PageFiles.Kind.Pdf) { file -> browser.pageFiles.print(context, file) }
            },
        )
    }
}

interface ShareActions {
    fun send()

    fun copyAddress()

    fun copyText()

    fun pin()

    /** Puts a file with the page into the downloads. */
    fun keep(kind: PageFiles.Kind)

    fun send(kind: PageFiles.Kind)

    fun print()
}

/** @param making the file that is being written, if any. */
@Composable
fun ShareContent(title: String, url: String, making: PageFiles.Kind?, actions: ShareActions) = Column(
    Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp).testTag("share_sheet"),
) {
    val code = remember(url) { QrCode.of(url) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (code != null) QrCodeImage(code, stringResource(R.string.share_code), Modifier.size(136.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(
                url.removePrefix("https://"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
        ShareButton(R.drawable.ic_share, R.string.share_send, "share_send", actions::send)
        ShareButton(R.drawable.ic_link, R.string.share_copy_link, "share_copy", actions::copyAddress)
        ShareButton(R.drawable.ic_copy_all, R.string.share_copy_text, "share_text", actions::copyText)
        ShareButton(R.drawable.ic_add_to_home, R.string.short_add_to_home, "share_pin", actions::pin)
    }
    Separator()
    FileRow(PageFiles.Kind.Pdf, R.drawable.ic_pdf, R.string.page_pdf, making, actions)
    FileRow(PageFiles.Kind.Picture, R.drawable.ic_image, R.string.page_picture, making, actions)
    FileRow(PageFiles.Kind.Source, R.drawable.ic_script, R.string.page_html, making, actions)
    MenuRow(R.drawable.ic_print, R.string.action_print, actions::print, tag = "share_print")
}

@Composable
private fun RowScope.ShareButton(@DrawableRes icon: Int, @StringRes label: Int, tag: String, onClick: () -> Unit) {
    val name = stringResource(label)
    LabeledButton(name, name, Labels.IconsAndNames, onClick, Modifier.weight(1f).testTag(tag)) { size -> BrowserIcon(icon, null, size) }
}

/** A file to keep, or to send with the button at the end. */
@Composable
private fun FileRow(kind: PageFiles.Kind, @DrawableRes icon: Int, @StringRes label: Int, making: PageFiles.Kind?, actions: ShareActions) = ChoiceRow(
    stringResource(label),
    Modifier.testTag("share_${kind.name}"),
    icon,
    detail = stringResource(if (making == kind) R.string.page_file_making else R.string.page_file_keep),
    isEnabled = making == null || making == kind,
    trailing = {
        if (making == kind) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
        } else {
            IconButton({ actions.send(kind) }, enabled = making == null) { BrowserIcon(R.drawable.ic_share, stringResource(R.string.page_file_send)) }
        }
    },
) { actions.keep(kind) }

/** NB: This is black on white in the dark as well, as many phones read nothing else. */
@Composable
fun QrCodeImage(code: QrCode, description: String, modifier: Modifier = Modifier) = Canvas(
    modifier.clip(MaterialTheme.shapes.small).background(Color.White).padding(10.dp).semantics { contentDescription = description },
) {
    val field = size.minDimension / code.size
    for (y in 0 until code.size) for (x in 0 until code.size) {
        // The fields overlap a little, as thin lines show between them otherwise.
        if (code.isDark(x, y)) drawRect(Color.Black, Offset(x * field, y * field), Size(field + 0.5f, field + 0.5f))
    }
}

/** Has the user choose the application that gets an address. */
fun share(context: Context, url: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, url)
        .putExtra(Intent.EXTRA_TITLE, title)
    context.startActivity(Intent.createChooser(intent, null))
}

