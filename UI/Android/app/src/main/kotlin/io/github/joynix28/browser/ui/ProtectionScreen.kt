// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.InstalledExtension
import io.github.joynix28.browser.extensions.BundledExtension
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.CookiePolicy
import io.github.joynix28.browser.settings.HttpsOnly
import io.github.joynix28.browser.settings.Protection
import io.github.joynix28.browser.settings.SiteIdentity
import io.github.joynix28.browser.settings.Technology

interface ProtectionActions {
    fun change(change: (BrowserSettings) -> BrowserSettings)

    fun setExtensionEnabled(id: String, isEnabled: Boolean)

    fun openExtension(id: String)

    fun finishGhostery()

    fun open(screen: Screen)
}

/** Where the user decides what to be kept from, and what sites may do. */
@Composable
fun ProtectionScreen(
    settings: BrowserSettings,
    extensions: List<InstalledExtension>,
    isGhosteryWaiting: Boolean,
    actions: ProtectionActions,
    onBack: () -> Unit,
) {
    val protection = settings.protection
    var isChoosingHttps by rememberSaveable { mutableStateOf(false) }
    var isChoosingCookies by rememberSaveable { mutableStateOf(false) }
    var isChoosingIdentity by rememberSaveable { mutableStateOf(false) }

    fun change(change: (Protection) -> Protection) = actions.change { it.copy(protection = change(it.protection)) }

    ListPage(stringResource(R.string.protection), onBack) {
        val blockers = extensions.filter { BundledExtension.of(it.id) != null }
        if (blockers.isNotEmpty()) {
            title(R.string.protection_blockers)
            items(blockers, key = InstalledExtension::id) { extension ->
                BlockerRow(extension, { isOn -> actions.setExtensionEnabled(extension.id, isOn) }, { actions.openExtension(extension.id) })
            }
            if (isGhosteryWaiting) item { NoticeRow(stringResource(R.string.ghostery_waits), stringResource(R.string.ghostery_start), R.drawable.ic_extension, "ghostery_start", actions::finishGhostery) }
            gap()
        }
        title(R.string.protection_dangers)
        item {
            ChoiceRow(
                stringResource(R.string.dangers),
                Modifier.testTag("protection_dangers"),
                detail = stringResource(if (settings.warnsOfDangers) R.string.is_on else R.string.is_off),
            ) { actions.open(Screen.Settings(SettingsPage.Dangers)) }
        }
        title(R.string.protection_connection)
        item {
            ChoiceRow(stringResource(R.string.https_only), Modifier.testTag("https_only"), detail = stringResource(protection.httpsOnly.label)) {
                isChoosingHttps = true
            }
        }
        if (protection.httpsOnly != HttpsOnly.Nowhere) item { SiteListRow(SiteList.Unencrypted, settings, actions::open) }
        item {
            SwitchRow(stringResource(R.string.settings_https), settings.prefersHttps, { isOn ->
                actions.change { it.copy(prefersHttps = isOn) }
            })
        }
        item {
            SwitchRow(stringResource(R.string.settings_privacy_signal), settings.sendsPrivacySignal, { isOn ->
                actions.change { it.copy(sendsPrivacySignal = isOn) }
            })
        }
        item {
            ChoiceRow(stringResource(R.string.site_identity), Modifier.testTag("site_identity"), detail = stringResource(settings.identity.label)) {
                isChoosingIdentity = true
            }
        }
        title(R.string.sites_cookies)
        item {
            ChoiceRow(stringResource(R.string.cookies_policy), detail = stringResource(protection.cookies.label)) { isChoosingCookies = true }
        }
        item {
            ChoiceRow(stringResource(R.string.settings_data), Modifier.testTag("protection_data"), detail = stringResource(R.string.settings_data_text)) {
                actions.open(Screen.Settings(SettingsPage.Data))
            }
        }
        title(R.string.protection_technologies)
        items(Technology.entries.filter { it.label != null }) { technology ->
            SwitchRow(stringResource(checkNotNull(technology.label)), technology !in protection.blocked, { isAllowed ->
                change { it.withBlocked(technology, !isAllowed) }
            })
        }
    }
    if (isChoosingCookies) {
        ChoiceDialog(
            stringResource(R.string.cookies_policy),
            CookiePolicy.entries,
            protection.cookies,
            { stringResource(it.label) },
            { isChoosingCookies = false },
        ) { policy -> change { it.copy(cookies = policy) } }
    }
    if (isChoosingIdentity) {
        ChoiceDialog(
            stringResource(R.string.site_identity),
            SiteIdentity.entries,
            settings.identity,
            { stringResource(it.label) },
            { isChoosingIdentity = false },
            explanation = stringResource(R.string.site_identity_text),
        ) { identity -> actions.change { it.copy(identity = identity) } }
    }
    if (isChoosingHttps) {
        ChoiceDialog(
            stringResource(R.string.https_only),
            HttpsOnly.entries,
            protection.httpsOnly,
            { stringResource(it.label) },
            { isChoosingHttps = false },
        ) { choice -> change { it.withHttpsOnly(choice) } }
    }
}

@get:StringRes
private val SiteIdentity.label: Int
    get() = when (this) {
        SiteIdentity.Own -> R.string.identity_own
        SiteIdentity.Compatible -> R.string.identity_compatible
    }

@get:StringRes
private val HttpsOnly.label: Int
    get() = when (this) {
        HttpsOnly.Everywhere -> R.string.https_everywhere
        HttpsOnly.PrivateTabs -> R.string.https_private
        HttpsOnly.Nowhere -> R.string.https_nowhere
    }

/** What a switch says, for what has one. */
@get:StringRes
private val Technology.label: Int?
    get() = when (this) {
        Technology.UnencryptedPages, Technology.UnencryptedPrivatePages -> null
        Technology.Scripts -> R.string.technology_scripts
        Technology.OtherSitesScripts -> R.string.technology_other_scripts
        Technology.OtherSitesFrames -> R.string.technology_other_frames
        Technology.OtherSitesFonts -> R.string.technology_other_fonts
        Technology.Calls -> R.string.technology_calls
        Technology.WebSockets -> R.string.technology_web_sockets
        Technology.Pings -> R.string.technology_pings
    }
