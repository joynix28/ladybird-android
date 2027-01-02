// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.ExtensionRights
import io.github.joynix28.browser.engine.PermissionOutcome
import io.github.joynix28.browser.engine.Question
import io.github.joynix28.browser.engine.SelectItem
import io.github.joynix28.browser.pages.PageAddress
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.temporal.IsoFields
import java.util.Locale

/**
 * Shows what a page waits for the user to answer.
 *
 * Each of these names the site that asks, as a page could otherwise pass for the browser or for the system.
 */
@Composable
fun QuestionDialog(browser: Browser, question: Question) {
    val commands = browser.engine.commands

    fun answered(answer: () -> Unit) {
        answer()
        browser.questions.remove(question.id)
    }

    when (question) {
        is Question.Alert -> MessageDialog(
            title = stringResource(R.string.question_says, siteOf(question.origin)),
            text = question.message,
            onConfirm = { answered { commands.answer(question) } },
            onDismiss = { answered { commands.answer(question) } },
        )
        is Question.Confirm -> MessageDialog(
            title = stringResource(R.string.question_says, siteOf(question.origin)),
            text = question.message,
            onConfirm = { answered { commands.answer(question, accepted = true) } },
            onDismiss = { answered { commands.answer(question, accepted = false) } },
            canCancel = true,
        )
        is Question.Prompt -> PromptDialog(question) { text -> answered { commands.answer(question, text) } }
        is Question.LeavePage -> MessageDialog(
            title = stringResource(R.string.question_leave_title),
            text = stringResource(R.string.question_leave_text),
            confirmLabel = stringResource(R.string.question_leave),
            dismissLabel = stringResource(R.string.question_stay),
            onConfirm = { answered { commands.answer(question, accepted = true) } },
            onDismiss = { answered { commands.answer(question, accepted = false) } },
            canCancel = true,
        )
        is Question.OpenExternalApplication -> MessageDialog(
            title = stringResource(R.string.question_open_title, question.application),
            text = stringResource(R.string.question_open_text, siteOf(question.origin)),
            confirmLabel = stringResource(R.string.action_open),
            onConfirm = { answered { commands.answer(question, accepted = true) } },
            onDismiss = { answered { commands.answer(question, accepted = false) } },
            canCancel = true,
        )
        is Question.Paste -> MessageDialog(
            title = stringResource(R.string.question_paste_title),
            text = stringResource(R.string.question_paste_text),
            confirmLabel = stringResource(R.string.action_paste),
            onConfirm = { answered { commands.answer(question, accepted = true) } },
            onDismiss = { answered { commands.answer(question, accepted = false) } },
            canCancel = true,
        )
        is Question.SignIn -> SignInDialog(question) { userName, password ->
            answered { commands.answer(question, userName, password) }
        }
        is Question.Select -> SelectSheet(question) { item -> answered { commands.answer(question, item) } }
        is Question.PickDate -> PickDateDialog(question) { value -> answered { commands.answer(question, value) } }
        is Question.InstallExtension -> ExtensionDialog(
            title = stringResource(if (question.isUpdate) R.string.extension_update_title else R.string.extension_install_title, question.title),
            text = if (question.isSigned) null else stringResource(R.string.extension_unsigned),
            rights = question.rights,
            confirmLabel = stringResource(R.string.extension_install),
        ) { accepted -> answered { commands.answer(question, accepted) } }
        is Question.GrantExtensionRights -> ExtensionDialog(
            title = stringResource(R.string.extension_grant_title, question.title),
            text = null,
            rights = question.rights,
            confirmLabel = stringResource(R.string.extension_allow),
        ) { accepted -> answered { commands.answer(question, accepted) } }
        is Question.PasskeyChoice -> PasskeyDialog(question) { index -> answered { commands.answer(question, index) } }
        // SystemRequests() and PermissionSheet() are for some of these, and the rest is answered without the user.
        else -> {}
    }
}

/** Whether an extension gets to do what it says. */
@Composable
private fun ExtensionDialog(title: String, text: String?, rights: List<ExtensionRights>, confirmLabel: String, onAnswer: (Boolean) -> Unit) =
    AlertDialog(
        onDismissRequest = { onAnswer(false) },
        confirmButton = { MainButton({ onAnswer(true) }, Modifier.testTag("extension_confirm")) { Text(confirmLabel) } },
        dismissButton = { TextButton({ onAnswer(false) }) { Text(stringResource(R.string.action_cancel)) } },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (text != null) Text(text, color = MaterialTheme.colorScheme.error)
                rights.forEach { RightsOfExtension(it) }
            }
        },
    )

/** Which account to sign in with, or whether to go on with the passkeys of this device. */
@Composable
private fun PasskeyDialog(question: Question.PasskeyChoice, onAnswer: (Int?) -> Unit) = AlertDialog(
    onDismissRequest = { onAnswer(null) },
    title = { Text(stringResource(R.string.passkeys_for, question.site)) },
    text = {
        Column {
            if (question.options.isEmpty()) Text(stringResource(R.string.passkeys_again))
            question.options.forEachIndexed { index, name -> ChoiceRow(name, icon = R.drawable.ic_fingerprint) { onAnswer(index) } }
        }
    },
    confirmButton = {
        if (question.options.isEmpty()) TextButton({ onAnswer(0) }) { Text(stringResource(R.string.action_retry)) }
    },
    dismissButton = { TextButton({ onAnswer(null) }) { Text(stringResource(R.string.action_cancel)) } },
)

private fun siteOf(origin: String): String = PageAddress(origin).host ?: origin

@Composable
private fun MessageDialog(
    title: String,
    text: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    canCancel: Boolean = false,
    confirmLabel: String = stringResource(R.string.action_ok),
    dismissLabel: String = stringResource(R.string.action_cancel),
) = AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = { MainButton(onClick = onConfirm) { Text(confirmLabel) } },
    modifier = Modifier.testTag("question"),
    dismissButton = if (canCancel) {
        { TextButton(onClick = onDismiss) { Text(dismissLabel) } }
    } else {
        null
    },
    title = { Text(title) },
    text = { Text(text, Modifier.verticalScroll(rememberScrollState())) },
)

@Composable
private fun PromptDialog(question: Question.Prompt, onAnswer: (String?) -> Unit) {
    var text by remember(question.id) { mutableStateOf(question.defaultValue) }
    AlertDialog(
        onDismissRequest = { onAnswer(null) },
        confirmButton = { MainButton(onClick = { onAnswer(text) }) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = { onAnswer(null) }) { Text(stringResource(R.string.action_cancel)) } },
        title = { Text(stringResource(R.string.question_says, siteOf(question.origin))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(question.message)
                OutlinedTextField(
                    text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onAnswer(text) }),
                )
            }
        },
    )
}

@Composable
private fun SignInDialog(question: Question.SignIn, onAnswer: (userName: String?, password: String) -> Unit) {
    var userName by remember(question.id) { mutableStateOf("") }
    val password = remember(question.id) { TextFieldState() }
    val address = PageAddress(question.url)

    fun signIn() {
        if (userName.isNotEmpty()) onAnswer(userName, password.text.toString())
    }

    AlertDialog(
        onDismissRequest = { onAnswer(null, "") },
        confirmButton = {
            MainButton(onClick = ::signIn, isEnabled = userName.isNotEmpty()) {
                Text(stringResource(R.string.question_sign_in))
            }
        },
        dismissButton = {
            TextButton(onClick = { onAnswer(null, "") }) { Text(stringResource(R.string.action_cancel)) }
        },
        title = { Text(stringResource(R.string.question_sign_in_title, address.site)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (address.connection == PageAddress.Connection.Insecure) {
                    Text(
                        stringResource(R.string.question_sign_in_insecure),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                OutlinedTextField(
                    userName,
                    onValueChange = { userName = it },
                    label = { Text(stringResource(R.string.question_user_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
                )
                OutlinedSecureTextField(
                    password,
                    label = { Text(stringResource(R.string.question_password)) },
                    onKeyboardAction = { signIn() },
                )
            }
        },
    )
}

@Composable
fun PermissionSheet(question: Question.AskPermission, onAnswer: (PermissionOutcome) -> Unit) {
    BrowserSheet(onDismiss = { onAnswer(PermissionOutcome.Dismissed) }) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp).testTag("permission"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BrowserIcon(question.permission.icon, null, tint = MaterialTheme.colorScheme.primary)
            val permission = stringResource(question.permission.label).lowercase()
            Text(
                stringResource(R.string.permission_title, siteOf(question.origin), permission),
                style = MaterialTheme.typography.headlineSmallEmphasized,
            )
            Text(
                stringResource(if (question.isDeniedBySystem) R.string.permission_denied_by_system else R.string.permission_text),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (question.isDeniedBySystem) {
                MainButton(onClick = { onAnswer(PermissionOutcome.Dismissed) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.action_ok))
                }
                return@Column
            }
            MainButton(onClick = { onAnswer(PermissionOutcome.AllowAlways) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.permission_allow))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onAnswer(PermissionOutcome.AllowOnce) }, Modifier.weight(1f)) {
                    Text(stringResource(R.string.permission_allow_once))
                }
                TextButton(onClick = { onAnswer(PermissionOutcome.Block) }, Modifier.weight(1f)) {
                    Text(stringResource(R.string.permission_block))
                }
            }
        }
    }
}

@Composable
private fun SelectSheet(question: Question.Select, onAnswer: (Long?) -> Unit) {
    val listState = rememberLazyListState()
    LaunchedEffect(question.id) {
        val index = question.items.indexOfFirst(SelectItem::isSelected)
        if (index > 0) listState.scrollToItem(index)
    }
    BrowserSheet(onDismiss = { onAnswer(null) }) {
        LazyColumn(Modifier.heightIn(max = 480.dp).testTag("select"), listState) {
            items(question.items) { item ->
                if (item.isSeparator) {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    return@items
                }
                ListRow(
                    headlineContent = { Text(item.label) },
                    modifier = Modifier.selectable(
                        selected = item.isSelected,
                        enabled = !item.isDisabled,
                        role = Role.RadioButton,
                        onClick = { onAnswer(item.id) },
                    ),
                    overlineContent = item.group?.let { { Text(it) } },
                    leadingContent = { RadioButton(item.isSelected, onClick = null, enabled = !item.isDisabled) },
                )
            }
        }
    }
}

/** The values are those of HTML: `2027-01-31`, `23:59`, or both with a `T` between them. */
@Composable
private fun PickDateDialog(question: Question.PickDate, onAnswer: (String?) -> Unit) {
    val (initialDate, initialTime) = remember(question.id) { parseDateAndTime(question.value) }
    var pickedDate by remember(question.id) { mutableStateOf<LocalDate?>(null) }
    val needsDate = question.type != "time"
    val needsTime = question.type == "time" || question.type == "datetime-local"

    if (needsDate && pickedDate == null) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (initialDate ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { onAnswer(null) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val date = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                        if (date != null && needsTime) pickedDate = date else onAnswer(date?.let { formatDate(it, question.type) })
                    },
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { onAnswer(null) }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state) }
        return
    }

    val time = initialTime ?: LocalTime.now()
    val state = rememberTimePickerState(time.hour, time.minute)
    AlertDialog(
        onDismissRequest = { onAnswer(null) },
        confirmButton = {
            TextButton(
                onClick = {
                    val text = "%02d:%02d".format(Locale.ROOT, state.hour, state.minute)
                    onAnswer(pickedDate?.let { "${it}T$text" } ?: text)
                },
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = { onAnswer(null) }) { Text(stringResource(R.string.action_cancel)) } },
        text = { TimePicker(state) },
    )
}

internal fun parseDateAndTime(value: String): Pair<LocalDate?, LocalTime?> {
    val (datePart, timePart) = if ('T' in value) value.split('T', limit = 2).let { it[0] to it[1] } else value to value
    fun <T> parse(parser: () -> T): T? = try {
        parser()
    } catch (_: DateTimeException) {
        null
    }
    return parse { LocalDate.parse(if (datePart.length == 7) "$datePart-01" else datePart) } to parse { LocalTime.parse(timePart) }
}

internal fun formatDate(date: LocalDate, type: String): String = when (type) {
    "month" -> date.toString().substring(0, 7)
    "week" -> {
        val fields = IsoFields.WEEK_OF_WEEK_BASED_YEAR
        "%04d-W%02d".format(Locale.ROOT, date.get(IsoFields.WEEK_BASED_YEAR), date.get(fields))
    }
    else -> date.toString()
}
