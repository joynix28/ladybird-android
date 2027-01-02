// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.logins.LoginFile
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.BrowserSettings
import kotlinx.serialization.Serializable

/** Sites that are an exception to what the user chose for all others. */
@Serializable
enum class SiteList(@param:StringRes val title: Int, @param:StringRes val text: Int) {
    /** Open without encryption. */
    Unencrypted(R.string.sites_unencrypted, R.string.sites_unencrypted_text),

    /** Keep their data. */
    Kept(R.string.sites_kept, R.string.sites_kept_text),

    /** Are not asked about for their passwords. */
    WithoutPasswords(R.string.sites_without_passwords, R.string.sites_without_passwords_text),
    ;

    fun of(settings: BrowserSettings): Set<String> = when (this) {
        Unencrypted -> settings.protection.unencryptedSites
        Kept -> settings.keptSites
        WithoutPasswords -> settings.sitesWithoutPasswords
    }

    fun put(settings: BrowserSettings, sites: Set<String>): BrowserSettings = when (this) {
        Unencrypted -> settings.copy(protection = settings.protection.copy(unencryptedSites = sites))
        Kept -> settings.copy(keptSites = sites)
        WithoutPasswords -> settings.copy(sitesWithoutPasswords = sites)
    }

    /** What the settings have for a site that the user typed, or null if that is none. */
    fun entryOf(text: String): String? {
        val origin = LoginFile.originOf(text) ?: return null
        return if (this == WithoutPasswords) origin else PageAddress(origin).host?.removePrefix("www.")
    }
}

@Composable
fun SiteListScreen(list: SiteList, settings: BrowserSettings, onChange: ((BrowserSettings) -> BrowserSettings) -> Unit, onBack: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val sites = list.of(settings)
    val entry = list.entryOf(text)

    fun add() {
        if (entry == null) return
        onChange { list.put(it, list.of(it) + entry) }
        text = ""
    }
    ListPage(stringResource(list.title), onBack, Modifier.testTag("site_list")) {
        item("note") { PageNote(stringResource(list.text)) }
        item("add") {
            OutlinedTextField(
                text,
                { text = it },
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).testTag("site_add"),
                label = { Text(stringResource(R.string.sites_add)) },
                placeholder = { Text(stringResource(R.string.sites_example)) },
                trailingIcon = {
                    IconButton(::add, enabled = entry != null) { BrowserIcon(R.drawable.ic_add, stringResource(R.string.sites_add)) }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions { add() },
            )
        }
        items(sites.sorted(), key = { it }) { site ->
            ChoiceRow(
                PageAddress(site).site.takeIf { "://" in site } ?: site,
                trailing = {
                    IconButton({ onChange { list.put(it, list.of(it) - site) } }) {
                        BrowserIcon(R.drawable.ic_close, stringResource(R.string.sites_remove, site))
                    }
                },
            )
        }
    }
}
