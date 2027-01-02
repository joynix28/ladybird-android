// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.Login
import io.github.joynix28.browser.logins.LoginFile
import io.github.joynix28.browser.logins.Passkey
import io.github.joynix28.browser.logins.PasswordCheck
import io.github.joynix28.browser.logins.PasswordMaker
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.pages.QrCode
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Who the user is on a site, with the password once the user wants to see it. */
@Composable
fun LoginSheet(browser: Browser, login: Login, onDismiss: () -> Unit, onRemove: () -> Unit) {
    val context = LocalContext.current
    val password by produceState<String?>(null, login) { value = browser.logins.passwordOf(login).orEmpty() }
    var isEditing by remember { mutableStateOf(false) }
    BrowserSheet(onDismiss) {
        LoginContent(
            login,
            password.orEmpty(),
            object : LoginActions {
                override fun copyName() = browser.clipboard.copy(login.userName)

                override fun copyPassword() = browser.clipboard.copy(password.orEmpty(), isSensitive = true)

                override fun send(text: String) = share(context, text, "")

                override fun open() {
                    browser.tabs.open(login.origin)
                    onDismiss()
                }

                override fun edit() {
                    isEditing = true
                }

                override fun remove() = onRemove()
            },
        )
    }
    if (isEditing) {
        LoginDialog(browser, login, password.orEmpty()) {
            isEditing = false
            onDismiss()
        }
    }
}

interface LoginActions {
    fun copyName()

    fun copyPassword()

    /** Hands a text to another application. */
    fun send(text: String)

    fun open()

    fun edit()

    fun remove()
}

@Composable
fun LoginContent(login: Login, password: String, actions: LoginActions) = Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
    var isVisible by remember { mutableStateOf(false) }
    var isSharing by remember { mutableStateOf(false) }
    val site = PageAddress(login.origin).site
    val isWeak = remember(login, password) { password.isNotEmpty() && PasswordCheck.isWeak(login, password) }
    SectionTitle(site)
    if (isSharing) return@Column SharedLogin(login, password, actions)
    ChoiceRow(
        login.userName.ifEmpty { stringResource(R.string.passwords_no_name) },
        detail = stringResource(R.string.passwords_name),
        trailing = {
            IconButton(actions::copyName) { BrowserIcon(R.drawable.ic_content_copy, stringResource(R.string.passwords_copy_name)) }
        },
    )
    ChoiceRow(
        if (isVisible) password else "••••••••",
        detail = stringResource(if (isWeak) R.string.passwords_password_weak else R.string.passwords_password),
        trailing = {
            Row {
                IconButton({ isVisible = !isVisible }, Modifier.testTag("password_show")) {
                    BrowserIcon(
                        if (isVisible) R.drawable.ic_hidden else R.drawable.ic_visible,
                        stringResource(if (isVisible) R.string.passwords_hide else R.string.passwords_show),
                    )
                }
                IconButton(actions::copyPassword) { BrowserIcon(R.drawable.ic_content_copy, stringResource(R.string.passwords_copy)) }
            }
        },
    )
    Separator()
    ChoiceRow(stringResource(R.string.action_open), icon = R.drawable.ic_open_in_new, onClick = actions::open)
    ChoiceRow(stringResource(R.string.passwords_share), Modifier.testTag("password_share"), R.drawable.ic_qr_code) { isSharing = true }
    ChoiceRow(stringResource(R.string.action_edit), icon = R.drawable.ic_edit, onClick = actions::edit)
    ChoiceRow(stringResource(R.string.action_delete), icon = R.drawable.ic_delete, onClick = actions::remove)
}

/** A password for someone next to the user, whose phone reads it from the screen. */
@Composable
private fun SharedLogin(login: Login, password: String, actions: LoginActions) {
    val text = stringResource(R.string.passwords_shared, login.origin, login.userName, password)
    val code = remember(text) { QrCode.of(text) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        if (code != null) QrCodeImage(code, stringResource(R.string.passwords_share), Modifier.size(232.dp))
        Text(
            stringResource(R.string.passwords_share_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OtherButton({ actions.send(text) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.passwords_share_send)) }
    }
}

/** A passkey, of which there is nothing to copy: it only signs in, and that after the system verified the user. */
@Composable
fun PasskeySheet(passkey: Passkey, onOpen: () -> Unit, onDismiss: () -> Unit, onRemove: () -> Unit) {
    var isAskingToRemove by remember { mutableStateOf(false) }
    BrowserSheet(onDismiss) {
        PasskeyContent(
            passkey,
            onOpen = {
                onOpen()
                onDismiss()
            },
            onRemove = { isAskingToRemove = true },
        )
    }
    if (isAskingToRemove) {
        AlertDialog(
            onDismissRequest = { isAskingToRemove = false },
            title = { Text(stringResource(R.string.passkey_remove)) },
            text = { Text(stringResource(R.string.passkey_remove_text, passkey.site)) },
            confirmButton = {
                TextButton({
                    isAskingToRemove = false
                    onRemove()
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton({ isAskingToRemove = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
fun PasskeyContent(passkey: Passkey, onOpen: () -> Unit, onRemove: () -> Unit) = Column(Modifier.padding(bottom = 16.dp)) {
    SectionTitle(passkey.site)
    ChoiceRow(
        passkey.userName.ifEmpty { passkey.displayName }.ifEmpty { stringResource(R.string.passwords_no_name) },
        detail = stringResource(R.string.passkey),
        icon = R.drawable.ic_fingerprint,
    )
    val format = remember { DateFormat.getDateInstance(DateFormat.LONG) }
    passkey.createdAt?.let { ChoiceRow(format.format(Date(it)), detail = stringResource(R.string.passkey_created)) }
    passkey.lastUsed?.let { ChoiceRow(format.format(Date(it)), detail = stringResource(R.string.passkey_used)) }
    Separator()
    ChoiceRow(stringResource(R.string.action_open), icon = R.drawable.ic_open_in_new, onClick = onOpen)
    ChoiceRow(stringResource(R.string.action_delete), icon = R.drawable.ic_delete, onClick = onRemove)
}

/** Has the user write down who they are on a site, or change that. */
@Composable
fun LoginDialog(browser: Browser, login: Login?, password: String, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var site by remember { mutableStateOf(login?.origin.orEmpty()) }
    var userName by remember { mutableStateOf(login?.userName.orEmpty()) }
    var text by remember { mutableStateOf(password) }
    val origin = LoginFile.originOf(site)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (login == null) R.string.passwords_add else R.string.passwords_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    site,
                    { site = it },
                    label = { Text(stringResource(R.string.passwords_site)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(userName, { userName = it }, label = { Text(stringResource(R.string.passwords_name)) }, singleLine = true)
                OutlinedTextField(
                    text,
                    { text = it },
                    label = { Text(stringResource(R.string.passwords_password)) },
                    singleLine = true,
                    trailingIcon = {
                        IconButton({ text = PasswordMaker.make() }) { BrowserIcon(R.drawable.ic_dice, stringResource(R.string.login_make)) }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
        },
        confirmButton = {
            TextButton({
                if (origin != null) scope.launch { browser.logins.keep(origin, userName.trim(), text, login) }
                onDismiss()
            }, enabled = origin != null && text.isNotEmpty()) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
