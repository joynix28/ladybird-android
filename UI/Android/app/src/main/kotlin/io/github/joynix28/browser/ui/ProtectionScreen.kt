package io.github.joynix28.browser.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.CookiePolicy
import io.github.joynix28.browser.settings.Protection
import io.github.joynix28.browser.settings.ProtectionLevel
import io.github.joynix28.browser.settings.Shield
import io.github.joynix28.browser.settings.Technology
import java.text.NumberFormat

interface ProtectionActions {
    fun change(change: (BrowserSettings) -> BrowserSettings)

    fun openLists()

    fun openRules()

    fun clearSiteData()
}

/** Where the user decides what to be kept from, and what sites may do. */
@Composable
fun ProtectionScreen(settings: BrowserSettings, blockedTotal: Long, actions: ProtectionActions, onBack: () -> Unit) {
    val protection = settings.protection
    var isAskingToClear by rememberSaveable { mutableStateOf(false) }
    var isChoosingCookies by rememberSaveable { mutableStateOf(false) }

    fun change(change: (Protection) -> Protection) = actions.change { it.copy(protection = change(it.protection)) }

    ListPage(stringResource(R.string.protection), onBack) {
        item {
            SwitchRow(
                stringResource(R.string.protection_switch),
                protection.isOn,
                { isOn -> change { it.copy(isOn = isOn) } },
                Modifier.testTag("protection_switch"),
                detail = if (protection.isOn) {
                    val quantity = blockedTotal.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    pluralStringResource(R.plurals.protection_total, quantity, NumberFormat.getIntegerInstance().format(blockedTotal))
                } else {
                    stringResource(R.string.protection_off_text)
                },
            )
        }
        if (protection.isOn) {
            item { Separator() }
            item { SectionTitle(stringResource(R.string.protection_level)) }
            items(ProtectionLevel.entries) { level -> LevelRow(level, protection) { change { it.copy(shields = level.shields, lists = emptyMap()) } } }
            item { Separator() }
            item { SectionTitle(stringResource(R.string.protection_blocked)) }
            items(Shield.entries) { shield ->
                SwitchRow(
                    stringResource(shield.label),
                    shield in protection.shields,
                    { isUp -> change { it.withShield(shield, isUp) } },
                    Modifier.testTag("shield_${shield.name.lowercase()}"),
                )
            }
            item { Separator() }
            item { ChoiceRow(stringResource(R.string.protection_lists), onClick = actions::openLists) }
            item { ChoiceRow(stringResource(R.string.protection_rules), onClick = actions::openRules) }
        }
        item { Separator() }
        item { SectionTitle(stringResource(R.string.protection_connection)) }
        item {
            SwitchRow(stringResource(R.string.settings_https), settings.prefersHttps, { isOn ->
                actions.change { it.copy(prefersHttps = isOn) }
            })
        }
        item {
            SwitchRow(
                stringResource(Technology.UnencryptedPages.label),
                Technology.UnencryptedPages in protection.blocked,
                { isBlocked -> change { it.withBlocked(Technology.UnencryptedPages, isBlocked) } },
            )
        }
        item {
            SwitchRow(stringResource(R.string.settings_privacy_signal), settings.sendsPrivacySignal, { isOn ->
                actions.change { it.copy(sendsPrivacySignal = isOn) }
            })
        }
        item { Separator() }
        item { SectionTitle(stringResource(R.string.sites_cookies)) }
        item {
            ChoiceRow(stringResource(R.string.cookies_policy), detail = stringResource(protection.cookies.label)) { isChoosingCookies = true }
        }
        item {
            SwitchRow(stringResource(R.string.cookies_clear_on_exit), settings.clearsSiteDataOnExit, { isOn ->
                actions.change { it.copy(clearsSiteDataOnExit = isOn) }
            })
        }
        item { ChoiceRow(stringResource(R.string.cookies_clear)) { isAskingToClear = true } }
        if (protection.isOn) {
            item { Separator() }
            item { SectionTitle(stringResource(R.string.protection_technologies)) }
            items(Technology.entries - Technology.UnencryptedPages) { technology ->
                SwitchRow(stringResource(technology.label), technology !in protection.blocked, { isAllowed ->
                    change { it.withBlocked(technology, !isAllowed) }
                })
            }
        }
        if (protection.trustedSites.isNotEmpty()) {
            item { Separator() }
            item { SectionTitle(stringResource(R.string.protection_trusted_sites)) }
            items(protection.trustedSites.sorted(), key = { it }) { site ->
                ChoiceRow(site, trailing = {
                    IconButton({ change { it.withTrusted(site, false) } }) {
                        BrowserIcon(R.drawable.ic_close, stringResource(R.string.protection_remove_site, site))
                    }
                })
            }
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
    if (isAskingToClear) {
        AlertDialog(
            onDismissRequest = { isAskingToClear = false },
            confirmButton = {
                TextButton({
                    isAskingToClear = false
                    actions.clearSiteData()
                }) { Text(stringResource(R.string.action_clear)) }
            },
            dismissButton = { TextButton({ isAskingToClear = false }) { Text(stringResource(R.string.action_cancel)) } },
            title = { Text(stringResource(R.string.cookies_clear)) },
            text = { Text(stringResource(R.string.cookies_clear_question)) },
        )
    }
}

/** What to be kept from in one choice, which a user who chose otherwise can come back to. */
@Composable
fun LevelRow(level: ProtectionLevel, protection: Protection, onChoose: () -> Unit) {
    val (title, text) = when (level) {
        ProtectionLevel.Light -> R.string.level_light to R.string.level_light_text
        ProtectionLevel.Balanced -> R.string.level_balanced to R.string.level_balanced_text
        ProtectionLevel.Strong -> R.string.level_strong to R.string.level_strong_text
    }
    RadioRow(
        stringResource(title),
        protection.level == level,
        onChoose,
        Modifier.testTag("level_${level.name.lowercase()}"),
        detail = stringResource(text),
    )
}

@get:StringRes
val Shield.label: Int
    get() = when (this) {
        Shield.Ads -> R.string.shield_ads
        Shield.Trackers -> R.string.shield_trackers
        Shield.CookieNotices -> R.string.shield_cookie_notices
        Shield.Social -> R.string.shield_social
        Shield.Annoyances -> R.string.shield_annoyances
        Shield.DangerousSites -> R.string.shield_dangerous_sites
    }

@get:StringRes
private val Technology.label: Int
    get() = when (this) {
        Technology.UnencryptedPages -> R.string.technology_http
        Technology.Scripts -> R.string.technology_scripts
        Technology.OtherSitesScripts -> R.string.technology_other_scripts
        Technology.OtherSitesFrames -> R.string.technology_other_frames
        Technology.OtherSitesFonts -> R.string.technology_other_fonts
        Technology.Calls -> R.string.technology_calls
        Technology.WebSockets -> R.string.technology_web_sockets
        Technology.Pings -> R.string.technology_pings
    }
