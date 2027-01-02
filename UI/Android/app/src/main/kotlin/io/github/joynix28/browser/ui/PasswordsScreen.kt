package io.github.joynix28.browser.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.Login
import io.github.joynix28.browser.logins.LoginFile
import io.github.joynix28.browser.logins.PasswordMaker
import io.github.joynix28.browser.logins.UserVerifier
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.BrowserSettings
import kotlinx.coroutines.launch

/** Who the user is on sites. What there is can only be seen by whoever can unlock the device. */
@Composable
fun PasswordsScreen(browser: Browser, settings: BrowserSettings, onBack: () -> Unit) {
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val title = stringResource(R.string.passwords_unlock)
    var isOpen by remember { mutableStateOf(false) }
    val unlock: () -> Unit = { if (activity != null) scope.launch { isOpen = UserVerifier.verify(activity, title) } }

    LaunchedEffect(Unit) { unlock() }
    KeepOutOfScreenshots()
    LifecycleStartEffect(Unit) { onStopOrDispose { isOpen = false } }
    if (isOpen) {
        PasswordList(browser, settings, onBack)
        return
    }
    BrowserPage(stringResource(R.string.passwords), onBack) { padding ->
        Column(Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.passwords_locked), style = MaterialTheme.typography.bodyLarge)
            Button(unlock) { Text(stringResource(R.string.passwords_open)) }
        }
    }
}

@Composable
private fun PasswordList(browser: Browser, settings: BrowserSettings, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val logins by remember(browser) { browser.database.logins().all() }.collectAsStateWithLifecycle(null)
    val icons by browser.icons.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var shown by remember { mutableStateOf<Login?>(null) }
    var isAdding by rememberSaveable { mutableStateOf(false) }
    var isExporting by rememberSaveable { mutableStateOf(false) }
    val resources = LocalResources.current

    val pickImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) {
            scope.launch {
                val count = browser.importLogins(file)
                snackbar.showSnackbar(resources.getQuantityString(R.plurals.passwords_imported, count, count))
            }
        }
    }
    val pickExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { file ->
        if (file != null) scope.launch { browser.exportLogins(file) }
    }

    BrowserPage(
        stringResource(R.string.passwords),
        onBack,
        actions = {
            IconButton({ isAdding = true }, Modifier.testTag("password_add")) { BrowserIcon(R.drawable.ic_add, stringResource(R.string.passwords_add)) }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            val all = logins.orEmpty()
            val found = all.filter { it.origin.contains(query.trim(), ignoreCase = true) || it.userName.contains(query.trim(), ignoreCase = true) }
                .sortedBy { PageAddress(it.origin).site }
            if (all.isNotEmpty()) {
                item(key = "search") {
                    SearchField(query, { query = it }, stringResource(R.string.passwords_search), Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                }
            }
            items(found, key = Login::id) { login ->
                val address = remember(login.origin) { PageAddress(login.origin) }
                ChoiceRow(
                    address.site,
                    Modifier.animateItem(),
                    detail = login.userName.ifEmpty { stringResource(R.string.passwords_no_name) },
                    trailing = { SiteIconImage(icons[address.host], address.host) },
                ) { shown = login }
            }
            if (all.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.passwords_empty),
                        Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item(key = "line") { Separator() }
            item(key = "keep") {
                SwitchRow(stringResource(R.string.passwords_offer), settings.savesPasswords, { isOn ->
                    browser.changeSettings { it.copy(savesPasswords = isOn) }
                })
            }
            item(key = "fill") {
                SwitchRow(stringResource(R.string.passwords_fill), settings.fillsPasswords, { isOn ->
                    browser.changeSettings { it.copy(fillsPasswords = isOn) }
                })
            }
            item(key = "passkeys") {
                ChoiceRow(
                    stringResource(R.string.passkeys),
                    icon = R.drawable.ic_fingerprint,
                    detail = stringResource(if (UserVerifier.canVerify(context)) R.string.passkeys_text else R.string.passkeys_need_lock),
                )
            }
            item(key = "import") {
                ChoiceRow(stringResource(R.string.passwords_import), icon = R.drawable.ic_file_open, detail = stringResource(R.string.passwords_import_text)) {
                    pickImport.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain"))
                }
            }
            if (all.isNotEmpty()) {
                item(key = "export") {
                    ChoiceRow(stringResource(R.string.passwords_export), icon = R.drawable.ic_save) { isExporting = true }
                }
            }
        }
    }
    shown?.let { login ->
        LoginSheet(browser, login, onDismiss = { shown = null }) {
            shown = null
            scope.launch {
                browser.logins.remove(login)
                val isUndone = snackbar.showSnackbar(
                    resources.getString(R.string.passwords_removed),
                    resources.getString(R.string.action_undo),
                ) == SnackbarResult.ActionPerformed
                if (isUndone) browser.logins.restore(login)
            }
        }
    }
    if (isAdding) LoginDialog(browser, null, "") { isAdding = false }
    if (isExporting) {
        AlertDialog(
            onDismissRequest = { isExporting = false },
            title = { Text(stringResource(R.string.passwords_export)) },
            text = { Text(stringResource(R.string.passwords_export_warning)) },
            confirmButton = {
                TextButton({
                    isExporting = false
                    pickExport.launch(EXPORTED_FILE)
                }) { Text(stringResource(R.string.passwords_export_confirm)) }
            },
            dismissButton = { TextButton({ isExporting = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

private const val EXPORTED_FILE = "passwords.csv"

@Composable
private fun LoginSheet(browser: Browser, login: Login, onDismiss: () -> Unit, onRemove: () -> Unit) {
    val password by produceState<String?>(null, login) { value = browser.logins.passwordOf(login).orEmpty() }
    var isVisible by remember { mutableStateOf(false) }
    var isEditing by remember { mutableStateOf(false) }
    BrowserSheet(onDismiss) {
        SectionTitle(PageAddress(login.origin).site)
        ChoiceRow(
            login.userName.ifEmpty { stringResource(R.string.passwords_no_name) },
            detail = stringResource(R.string.passwords_name),
            trailing = {
                IconButton({ browser.clipboard.copy(login.userName) }) {
                    BrowserIcon(R.drawable.ic_content_copy, stringResource(R.string.passwords_copy_name))
                }
            },
        )
        ChoiceRow(
            if (isVisible) password.orEmpty() else "••••••••",
            detail = stringResource(R.string.passwords_password),
            trailing = {
                Row {
                    IconButton({ isVisible = !isVisible }) {
                        BrowserIcon(
                            if (isVisible) R.drawable.ic_hidden else R.drawable.ic_visible,
                            stringResource(if (isVisible) R.string.passwords_hide else R.string.passwords_show),
                        )
                    }
                    IconButton({ browser.clipboard.copy(password.orEmpty(), isSensitive = true) }) {
                        BrowserIcon(R.drawable.ic_content_copy, stringResource(R.string.passwords_copy))
                    }
                }
            },
        )
        Separator()
        ChoiceRow(stringResource(R.string.action_open), icon = R.drawable.ic_open_in_new) {
            browser.tabs.open(login.origin)
            onDismiss()
        }
        ChoiceRow(stringResource(R.string.action_edit), icon = R.drawable.ic_edit) { isEditing = true }
        ChoiceRow(stringResource(R.string.action_delete), icon = R.drawable.ic_delete, onClick = onRemove)
    }
    if (isEditing) {
        LoginDialog(browser, login, password.orEmpty()) {
            isEditing = false
            onDismiss()
        }
    }
}

@Composable
private fun LoginDialog(browser: Browser, login: Login?, password: String, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var site by remember { mutableStateOf(login?.origin.orEmpty()) }
    var userName by remember { mutableStateOf(login?.userName.orEmpty()) }
    var text by remember { mutableStateOf(password) }
    val origin = LoginFile.originOf(if ("://" in site) site.trim() else "https://${site.trim()}")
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

/** Keeps what is on the screen out of screenshots, and out of the list of recent applications. */
@Composable
private fun KeepOutOfScreenshots() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val wasSecure = window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (!wasSecure) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}
