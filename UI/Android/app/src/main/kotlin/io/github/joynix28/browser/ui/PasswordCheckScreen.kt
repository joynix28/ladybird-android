// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.Login
import io.github.joynix28.browser.logins.OpenLogin
import io.github.joynix28.browser.logins.PasswordCheck
import io.github.joynix28.browser.logins.PasswordFlaw
import io.github.joynix28.browser.pages.PageAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Passwords that the user should change. */
@Composable
fun PasswordCheckScreen(browser: Browser, onBack: () -> Unit) = UnlockedPage(browser, stringResource(R.string.passwords_check), onBack) {
    val scope = rememberCoroutineScope()
    val logins by remember(browser) { browser.database.logins().all() }.collectAsStateWithLifecycle(null)
    val icons by browser.icons.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf<LeakSearch>(LeakSearch.NotYet) }
    val open by produceState<List<OpenLogin>?>(null, logins) { value = logins?.let { browser.logins.open(it) } }
    val flaws by produceState<Map<OpenLogin, Set<PasswordFlaw>>?>(null, open, search) {
        val leaked = (search as? LeakSearch.Done)?.leaked.orEmpty()
        value = open?.let { withContext(Dispatchers.Default) { PasswordCheck.flawsOf(it, leaked) } }
    }
    var shown by remember { mutableStateOf<Login?>(null) }

    PasswordCheckContent(
        flaws,
        search,
        icons,
        onSearch = {
            search = LeakSearch.Running
            scope.launch {
                search = try {
                    LeakSearch.Done(browser.leakedPasswords.among(open.orEmpty().map(OpenLogin::password).toSet()))
                } catch (_: IOException) {
                    LeakSearch.Failed
                }
            }
        },
        onShow = { shown = it },
        onBack,
    )
    shown?.let { login ->
        LoginSheet(browser, login, onDismiss = { shown = null }) {
            shown = null
            scope.launch { browser.logins.remove(login) }
        }
    }
}

/** What is known of leaks, for which a service has to be asked. */
sealed interface LeakSearch {
    data object NotYet : LeakSearch

    data object Running : LeakSearch

    data object Failed : LeakSearch

    data class Done(val leaked: Set<String>) : LeakSearch {
        /** NB: Passwords stay out of logs. */
        override fun toString() = "Done(${leaked.size})"
    }
}

@Composable
fun PasswordCheckContent(
    flaws: Map<OpenLogin, Set<PasswordFlaw>>?,
    search: LeakSearch,
    icons: Map<String, ByteArray>,
    onSearch: () -> Unit,
    onShow: (Login) -> Unit,
    onBack: () -> Unit,
) = ListPage(stringResource(R.string.passwords_check), onBack, Modifier.testTag("password_check")) {
    item("leaks") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(
                    when (search) {
                        LeakSearch.Failed -> R.string.leaks_failed
                        is LeakSearch.Done -> if (search.leaked.isEmpty()) R.string.leaks_none else R.string.leaks_some
                        else -> R.string.leaks_text
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (search !is LeakSearch.Done) {
                MainButton(onSearch, Modifier.testTag("leaks_search"), isEnabled = search != LeakSearch.Running) {
                    if (search == LeakSearch.Running) CircularProgressIndicator(Modifier.padding(end = 12.dp).size(20.dp), strokeWidth = 2.5.dp)
                    Text(stringResource(R.string.leaks_search))
                }
            }
        }
    }
    if (flaws == null) return@ListPage
    for (flaw in PasswordFlaw.entries) {
        val logins = flaws.filterValues { flaw in it }.keys.toList()
        if (logins.isEmpty()) continue
        title(flaw.label)
        items(logins, key = { "${flaw.name}-${it.login.id}" }) { (login) ->
            val address = remember(login.origin) { PageAddress(login.origin) }
            ChoiceRow(
                address.site,
                detail = login.userName.ifEmpty { stringResource(R.string.passwords_no_name) },
                leading = { SiteTile(icons[address.host], address.host, 40.dp) },
            ) { onShow(login) }
        }
    }
    if (flaws.isEmpty()) item("good") { PageNote(stringResource(R.string.passwords_all_good)) }
}

@get:StringRes
private val PasswordFlaw.label: Int
    get() = when (this) {
        PasswordFlaw.Leaked -> R.string.passwords_leaked
        PasswordFlaw.Reused -> R.string.passwords_reused
        PasswordFlaw.Weak -> R.string.passwords_weak
    }
