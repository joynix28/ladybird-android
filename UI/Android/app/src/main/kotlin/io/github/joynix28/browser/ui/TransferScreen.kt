// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.logins.UserVerifier
import io.github.joynix28.browser.pages.QrCode
import io.github.joynix28.browser.transfer.Kind
import io.github.joynix28.browser.transfer.Luggage
import io.github.joynix28.browser.transfer.Mover
import io.github.joynix28.browser.transfer.SealedFile
import io.github.joynix28.browser.transfer.TransferCode
import kotlinx.coroutines.launch
import java.io.File

/** A file for another device, and the code that opens it there. */
class Outgoing(val file: File, val code: TransferCode)

/** A file that the user picked, in the order of what happens to it. */
sealed interface Incoming {
    /** It needs its code. */
    class Locked(val content: ByteArray, val wasWrong: Boolean = false) : Incoming

    data class Open(val luggage: Luggage) : Incoming

    /** @param added how much of each kind is new. */
    data class Done(val added: Map<Kind, Int>) : Incoming

    data object Unknown : Incoming
}

/** Takes what the user has to another device, and brings what the user had in another browser. */
@Composable
fun TransferScreen(browser: Browser, onBack: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val mover = browser.mover
    val counts by produceState(emptyMap<Kind, Int>()) { value = mover.counts() }
    var outgoing by remember { mutableStateOf<Outgoing?>(null) }
    var incoming by remember { mutableStateOf<Incoming?>(null) }
    var isWorking by remember { mutableStateOf(false) }
    var isScanning by rememberSaveable { mutableStateOf(false) }

    fun work(task: suspend () -> Unit) {
        if (isWorking) return
        isWorking = true
        scope.launch {
            try {
                task()
            } finally {
                isWorking = false
            }
        }
    }

    suspend fun secretOfPasskeys(isNew: Boolean): String? =
        browser.passkeySecret.get(activity, resources.getString(R.string.passkeys), resources.getString(R.string.transfer_passkeys_for), isNew)

    fun openWith(code: TransferCode) {
        val locked = incoming as? Incoming.Locked ?: return
        work { incoming = mover.open(locked.content, code)?.let(Incoming::Open) ?: Incoming.Locked(locked.content, wasWrong = true) }
    }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file == null) return@rememberLauncherForActivityResult
        work {
            val content = mover.read(file)
            incoming = when {
                content == null -> Incoming.Unknown
                SealedFile.isOne(content) -> Incoming.Locked(content)
                else -> Luggage.ofOther(content.decodeToString())?.let(Incoming::Open) ?: Incoming.Unknown
            }
        }
    }
    val keepFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Mover.MIME_TYPE)) { target ->
        val file = outgoing?.file
        if (target != null && file != null) work { browser.say(if (mover.keep(file.readBytes(), target)) R.string.transfer_kept else R.string.transfer_failed) }
    }
    val exportPasswords = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { target ->
        if (target != null) work { browser.say(if (browser.exportLogins(target)) R.string.transfer_kept else R.string.transfer_failed) }
    }
    val exportBookmarks = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { target ->
        if (target != null) work { browser.say(if (browser.exportBookmarks(target)) R.string.transfer_kept else R.string.transfer_failed) }
    }

    KeepOutOfScreenshots()
    if (isScanning) {
        BackHandler { isScanning = false }
        CodeReader(
            isLooking = true,
            onFound = { text ->
                TransferCode.of(text)?.let { code ->
                    isScanning = false
                    openWith(code)
                }
            },
            onBack = { isScanning = false },
        )
        return
    }
    TransferContent(
        TransferState(counts, outgoing?.code, incoming, isWorking),
        object : TransferActions {
            override fun pack(kinds: Set<Kind>) = work {
                // The passkeys open with the user, which is enough for the passwords too.
                val secret = if (Kind.Passkeys in kinds) secretOfPasskeys(isNew = false) ?: return@work else null
                if (secret == null && Kind.Passwords in kinds && !UserVerifier.verify(activity, resources.getString(R.string.passwords_unlock))) return@work
                val code = TransferCode.make()
                val file = mover.pack(kinds, secret, code)
                if (file == null) browser.say(R.string.transfer_failed) else outgoing = Outgoing(file, code)
            }

            override fun send() {
                outgoing?.let { mover.send(activity, it.file) }
            }

            override fun keep() {
                outgoing?.let { keepFile.launch(it.file.name) }
            }

            override fun pick() = pickFile.launch(arrayOf("*/*"))

            override fun open(code: TransferCode) = openWith(code)

            override fun scan() {
                isScanning = true
            }

            override fun unpack(luggage: Luggage) = work {
                val hasPasskeys = luggage.credentials.passkeys.isNotEmpty() && UserVerifier.canVerify(activity)
                val secret = if (hasPasskeys) secretOfPasskeys(browser.passkeys.isNew) ?: return@work else null
                incoming = Incoming.Done(mover.unpack(luggage, secret))
            }

            override fun exportPasswords() = work {
                if (UserVerifier.verify(activity, resources.getString(R.string.passwords_unlock))) exportPasswords.launch("passwords.csv")
            }

            override fun exportBookmarks() = exportBookmarks.launch("bookmarks.html")
        },
        onBack,
    )
}

class TransferState(
    val counts: Map<Kind, Int>,
    /** The code of the file that is ready to be sent, if there is one. */
    val code: TransferCode? = null,
    val incoming: Incoming? = null,
    val isWorking: Boolean = false,
)

interface TransferActions {
    fun pack(kinds: Set<Kind>)

    fun send()

    fun keep()

    fun pick()

    fun open(code: TransferCode)

    fun scan()

    fun unpack(luggage: Luggage)

    fun exportPasswords()

    fun exportBookmarks()
}

@Composable
fun TransferContent(state: TransferState, actions: TransferActions, onBack: () -> Unit) {
    var left by rememberSaveable { mutableStateOf(emptySet<Kind>()) }
    var isAskingToExport by rememberSaveable { mutableStateOf(false) }
    ListPage(stringResource(R.string.transfer), onBack, Modifier.testTag("transfer")) {
        title(R.string.transfer_out)
        if (state.code != null) {
            item("code") { CodeToShow(state.code, actions) }
        } else {
            item("out-note") { PageNote(stringResource(R.string.transfer_out_text)) }
            items(state.counts.keys.toList(), key = { "out-${it.name}" }) { kind ->
                SwitchRow(stringResource(kind.label), kind !in left, { isOn -> left = if (isOn) left - kind else left + kind }, detail = kind.countText(state.counts[kind]))
            }
            item("pack") {
                val chosen = state.counts.keys - left
                WorkButton(R.string.transfer_pack, state.isWorking, "transfer_pack", isEnabled = chosen.isNotEmpty()) { actions.pack(chosen) }
            }
        }
        gap()
        title(R.string.transfer_in)
        incoming(state, actions)
        gap()
        title(R.string.transfer_other)
        if (Kind.Passwords in state.counts) {
            item("csv") {
                ChoiceRow(stringResource(R.string.passwords_export), icon = R.drawable.ic_key, detail = stringResource(R.string.passwords_export_text)) {
                    isAskingToExport = true
                }
            }
        }
        item("html") {
            ChoiceRow(stringResource(R.string.transfer_bookmarks), icon = R.drawable.ic_bookmark, detail = stringResource(R.string.transfer_bookmarks_text), onClick = actions::exportBookmarks)
        }
    }
    if (isAskingToExport) {
        AlertDialog(
            onDismissRequest = { isAskingToExport = false },
            title = { Text(stringResource(R.string.passwords_export)) },
            text = { Text(stringResource(R.string.passwords_export_warning)) },
            confirmButton = {
                TextButton({
                    isAskingToExport = false
                    actions.exportPasswords()
                }) { Text(stringResource(R.string.passwords_export_confirm)) }
            },
            dismissButton = { TextButton({ isAskingToExport = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** What there is of a file that the user picked. */
private fun GroupedList.incoming(state: TransferState, actions: TransferActions) {
    when (val incoming = state.incoming) {
        is Incoming.Locked -> item("locked") { CodeToType(incoming.wasWrong, state.isWorking, actions) }
        is Incoming.Open -> {
            items(incoming.luggage.kinds, key = { "in-${it.name}" }) { kind ->
                ChoiceRow(stringResource(kind.label), icon = R.drawable.ic_check, detail = kind.countText(incoming.luggage.count(kind)))
            }
            item("unpack") { WorkButton(R.string.transfer_unpack, state.isWorking, "transfer_unpack") { actions.unpack(incoming.luggage) } }
        }
        is Incoming.Done -> {
            item("done") { PageNote(stringResource(if (incoming.added.values.any { it > 0 }) R.string.transfer_done else R.string.transfer_nothing_new)) }
            items(incoming.added.filterValues { it > 0 }.toList(), key = { (kind) -> "done-${kind.name}" }) { (kind, count) ->
                ChoiceRow(stringResource(kind.label), icon = R.drawable.ic_check, detail = kind.countText(count))
            }
            item("again") { PickButton(R.string.transfer_pick_other, actions) }
        }
        Incoming.Unknown -> {
            item("unknown") { PageNote(stringResource(R.string.transfer_unknown)) }
            item("again") { PickButton(R.string.transfer_pick_other, actions) }
        }
        null -> {
            item("in-note") { PageNote(stringResource(R.string.transfer_in_text)) }
            item("pick") { PickButton(R.string.transfer_pick, actions) }
        }
    }
}

@Composable
private fun PickButton(@StringRes text: Int, actions: TransferActions) =
    OtherButton(actions::pick, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).testTag("transfer_pick")) { Text(stringResource(text)) }

/** The button for what takes a moment. */
@Composable
private fun WorkButton(@StringRes text: Int, isWorking: Boolean, tag: String, isEnabled: Boolean = true, onClick: () -> Unit) =
    MainButton(onClick, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).testTag(tag), isEnabled && !isWorking) {
        if (isWorking) CircularProgressIndicator(Modifier.padding(end = 12.dp).size(20.dp), strokeWidth = 2.5.dp)
        Text(stringResource(text))
    }

/** The code for the camera of the other device, and for whoever would rather type it. */
@Composable
private fun CodeToShow(code: TransferCode, actions: TransferActions) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
    Arrangement.spacedBy(16.dp),
    Alignment.CenterHorizontally,
) {
    val picture = remember(code) { QrCode.of(code.toString()) }
    if (picture != null) QrCodeImage(picture, stringResource(R.string.transfer_code), Modifier.size(208.dp))
    Text(
        code.toString(),
        Modifier.testTag("transfer_code"),
        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum, zero"),
        textAlign = TextAlign.Center,
    )
    Text(stringResource(R.string.transfer_code_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    MainButton(actions::send, Modifier.fillMaxWidth().testTag("transfer_send")) { Text(stringResource(R.string.transfer_send)) }
    OtherButton(actions::keep, Modifier.fillMaxWidth().testTag("transfer_keep")) { Text(stringResource(R.string.transfer_keep)) }
}

@Composable
private fun CodeToType(wasWrong: Boolean, isWorking: Boolean, actions: TransferActions) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
    Arrangement.spacedBy(12.dp),
) {
    var text by rememberSaveable { mutableStateOf("") }
    val code = TransferCode.of(text)
    OutlinedTextField(
        text,
        { text = it.uppercase() },
        Modifier.fillMaxWidth().testTag("transfer_code_field"),
        label = { Text(stringResource(R.string.transfer_code)) },
        supportingText = { Text(stringResource(if (wasWrong) R.string.transfer_code_wrong else R.string.transfer_code_where)) },
        isError = wasWrong,
        trailingIcon = {
            IconButton(actions::scan) { BrowserIcon(R.drawable.ic_qr_code_scanner, stringResource(R.string.transfer_code_scan)) }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, KeyboardType.Ascii),
    )
    MainButton({ code?.let(actions::open) }, Modifier.fillMaxWidth().testTag("transfer_open"), code != null && !isWorking) {
        if (isWorking) CircularProgressIndicator(Modifier.padding(end = 12.dp).size(20.dp), strokeWidth = 2.5.dp)
        Text(stringResource(R.string.action_open))
    }
}

@get:StringRes
private val Kind.label: Int
    get() = when (this) {
        Kind.Passwords -> R.string.passwords
        Kind.Passkeys -> R.string.passkeys
        Kind.Bookmarks -> R.string.bookmarks
        Kind.Shortcuts -> R.string.shortcuts
        Kind.Settings -> R.string.settings
    }

private fun Kind.countText(count: Int?): String? = count?.toString()?.takeUnless { this == Kind.Settings }
