// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.Login
import io.github.joynix28.browser.logins.Passkey
import io.github.joynix28.browser.logins.UserVerifier
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.BrowserSettings
import kotlinx.coroutines.launch

/** Shows passwords only once the system verified the user, and never in a screenshot. */
@Composable
fun UnlockedPage(browser: Browser, title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val gate = browser.passwordGate
    val isOpen by gate.isOpen.collectAsStateWithLifecycle()
    val request = stringResource(R.string.passwords_unlock)
    val unlock: () -> Unit = { if (activity != null) scope.launch { if (UserVerifier.verify(activity, request)) gate.open() } }

    DisposableEffect(gate) {
        gate.enter()
        onDispose(gate::leave)
    }
    LaunchedEffect(Unit) { if (!gate.isOpen.value) unlock() }
    KeepOutOfScreenshots()
    if (isOpen) return content()
    BrowserPage(title, onBack) { padding ->
        Column(Modifier.padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.passwords_locked), style = MaterialTheme.typography.bodyLarge)
            MainButton(unlock, Modifier.testTag("passwords_open")) { Text(stringResource(R.string.passwords_open)) }
        }
    }
}

/** What the user signs in with: passwords and passkeys, by site. */
@Composable
fun PasswordsScreen(browser: Browser, settings: BrowserSettings, onShow: (Screen) -> Unit, onBack: () -> Unit) =
    UnlockedPage(browser, stringResource(R.string.passwords_and_passkeys), onBack) {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val resources = LocalResources.current
        val snackbar = remember { SnackbarHostState() }
        val logins by remember(browser) { browser.database.logins().all() }.collectAsStateWithLifecycle(null)
        val passkeys by browser.passkeys.all.collectAsStateWithLifecycle()
        val icons by browser.icons.collectAsStateWithLifecycle()
        var shown by remember { mutableStateOf<Login?>(null) }
        var shownPasskey by remember { mutableStateOf<Passkey?>(null) }
        var isAdding by rememberSaveable { mutableStateOf(false) }

        LaunchedEffect(Unit) { browser.passkeys.read() }
        PasswordList(
            PasswordListState(logins, passkeys, icons, settings.savesPasswords, settings.fillsPasswords, remember { UserVerifier.canVerify(context) }),
            object : PasswordListActions {
                override fun show(login: Login) {
                    shown = login
                }

                override fun show(passkey: Passkey) {
                    shownPasskey = passkey
                }

                override fun show(screen: Screen) = onShow(screen)

                override fun add() {
                    isAdding = true
                }

                override fun change(change: (BrowserSettings) -> BrowserSettings) = browser.changeSettings(change)
            },
            onBack,
            snackbarHost = { SnackbarHost(snackbar) },
        )
        shown?.let { login ->
            LoginSheet(browser, login, onDismiss = { shown = null }) {
                shown = null
                scope.launch {
                    browser.logins.remove(login)
                    val answer = snackbar.showSnackbar(resources.getString(R.string.passwords_removed), resources.getString(R.string.action_undo))
                    if (answer == SnackbarResult.ActionPerformed) browser.logins.restore(login)
                }
            }
        }
        shownPasskey?.let { passkey ->
            PasskeySheet(passkey, onOpen = { browser.tabs.open("https://${passkey.site}") }, onDismiss = { shownPasskey = null }) {
                shownPasskey = null
                scope.launch { browser.passkeys.remove(passkey) }
            }
        }
        if (isAdding) LoginDialog(browser, null, "") { isAdding = false }
    }

@Immutable
data class PasswordListState(
    /** NB: Null until they are read. */
    val logins: List<Login>?,
    val passkeys: List<Passkey>,
    val icons: Map<String, ByteArray>,
    val isOfferingToKeep: Boolean,
    val isFilling: Boolean,
    /** Whether the device has a screen lock, without which there are no passkeys. */
    val canHavePasskeys: Boolean,
)

interface PasswordListActions {
    fun show(login: Login)

    fun show(passkey: Passkey)

    fun show(screen: Screen)

    fun add()

    fun change(change: (BrowserSettings) -> BrowserSettings)
}

@Composable
fun PasswordList(state: PasswordListState, actions: PasswordListActions, onBack: () -> Unit, snackbarHost: @Composable () -> Unit = {}) {
    var query by rememberSaveable { mutableStateOf("") }
    BrowserPage(
        stringResource(R.string.passwords_and_passkeys),
        onBack,
        actions = {
            IconButton({ actions.show(Screen.Transfer) }, Modifier.testTag("passwords_transfer")) {
                BrowserIcon(R.drawable.ic_transfer, stringResource(R.string.transfer))
            }
            IconButton(actions::add, Modifier.testTag("password_add")) { BrowserIcon(R.drawable.ic_add, stringResource(R.string.passwords_add)) }
        },
        snackbarHost = snackbarHost,
    ) { padding ->
        val logins = state.logins.orEmpty()
        val entries = remember(logins, state.passkeys, query) { entriesOf(logins, state.passkeys, query.trim()) }
        LazyColumn(Modifier.fillMaxSize().testTag("list"), contentPadding = padding) {
            if (logins.isNotEmpty() || state.passkeys.isNotEmpty()) {
                item("search") {
                    SearchField(query, { query = it }, stringResource(R.string.passwords_search), Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }
            }
            if (logins.isNotEmpty() && query.isEmpty()) {
                item("check") {
                    ChoiceRow(
                        stringResource(R.string.passwords_check),
                        Modifier.testTag("passwords_check"),
                        R.drawable.ic_shield,
                        stringResource(R.string.passwords_check_text),
                    ) { actions.show(Screen.PasswordCheck) }
                }
            }
            items(entries, key = Entry::key) { entry -> EntryRow(entry, state.icons, actions) }
            if (state.logins != null && logins.isEmpty() && state.passkeys.isEmpty()) {
                item("empty") {
                    PageNote(stringResource(R.string.passwords_empty))
                    ChoiceRow(stringResource(R.string.passwords_bring), icon = R.drawable.ic_transfer, detail = stringResource(R.string.passwords_bring_text)) {
                        actions.show(Screen.Transfer)
                    }
                }
            }
            item("settings") {
                Separator()
                SwitchRow(stringResource(R.string.passwords_offer), state.isOfferingToKeep, { isOn -> actions.change { it.copy(savesPasswords = isOn) } })
                SwitchRow(stringResource(R.string.passwords_fill), state.isFilling, { isOn -> actions.change { it.copy(fillsPasswords = isOn) } })
                ChoiceRow(stringResource(SiteList.WithoutPasswords.title)) { actions.show(Screen.Sites(SiteList.WithoutPasswords)) }
                PageNote(stringResource(if (state.canHavePasskeys) R.string.passkeys_text else R.string.passkeys_need_lock))
            }
        }
    }
}

/** A line of the list. */
private sealed interface Entry {
    val key: String
    val site: String

    data class OfLogin(val login: Login, override val site: String) : Entry {
        override val key get() = "login-${login.id}"
    }

    data class OfPasskey(val passkey: Passkey) : Entry {
        override val key get() = "passkey-${passkey.id}"
        override val site get() = passkey.site
    }
}

private fun entriesOf(logins: List<Login>, passkeys: List<Passkey>, query: String): List<Entry> {
    val ofLogins = logins.filter { it.origin.contains(query, ignoreCase = true) || it.userName.contains(query, ignoreCase = true) }
        .map { Entry.OfLogin(it, PageAddress(it.origin).site) }
    val ofPasskeys = passkeys.filter { it.site.contains(query, ignoreCase = true) || it.userName.contains(query, ignoreCase = true) }.map(Entry::OfPasskey)
    return (ofLogins + ofPasskeys).sortedBy(Entry::site)
}

@Composable
private fun EntryRow(entry: Entry, icons: Map<String, ByteArray>, actions: PasswordListActions) = when (entry) {
    is Entry.OfLogin -> {
        val host = remember(entry.login.origin) { PageAddress(entry.login.origin).host }
        ChoiceRow(
            entry.site,
            detail = entry.login.userName.ifEmpty { stringResource(R.string.passwords_no_name) },
            leading = { SiteTile(icons[host], host, 40.dp) },
        ) { actions.show(entry.login) }
    }
    is Entry.OfPasskey -> ChoiceRow(
        entry.site,
        detail = entry.passkey.userName.ifEmpty { entry.passkey.displayName },
        leading = { SiteTile(icons[entry.site] ?: icons["www.${entry.site}"], entry.site, 40.dp) },
        trailing = { BrowserIcon(R.drawable.ic_fingerprint, stringResource(R.string.passkey)) },
    ) { actions.show(entry.passkey) }
}

/** Keeps what is on the screen out of screenshots, and out of the list of recent applications. */
@Composable
fun KeepOutOfScreenshots() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val wasSecure = window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (!wasSecure) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}
