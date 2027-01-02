package io.github.joynix28.browser.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import io.github.joynix28.browser.settings.Protection
import io.github.joynix28.browser.settings.Technology

interface ProtectionActions {
    fun change(change: (BrowserSettings) -> BrowserSettings)

    fun setExtensionEnabled(id: String, isEnabled: Boolean)

    fun openExtension(id: String)

    fun finishGhostery()

    fun clearSiteData()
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
    var isAskingToClear by rememberSaveable { mutableStateOf(false) }
    var isChoosingCookies by rememberSaveable { mutableStateOf(false) }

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
        title(R.string.protection_connection)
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
                Modifier.testTag("refuse_unencrypted"),
            )
        }
        item {
            SwitchRow(stringResource(R.string.settings_privacy_signal), settings.sendsPrivacySignal, { isOn ->
                actions.change { it.copy(sendsPrivacySignal = isOn) }
            })
        }
        title(R.string.sites_cookies)
        item {
            ChoiceRow(stringResource(R.string.cookies_policy), detail = stringResource(protection.cookies.label)) { isChoosingCookies = true }
        }
        item {
            SwitchRow(stringResource(R.string.cookies_clear_on_exit), settings.clearsSiteDataOnExit, { isOn ->
                actions.change { it.copy(clearsSiteDataOnExit = isOn) }
            })
        }
        item { ChoiceRow(stringResource(R.string.cookies_clear)) { isAskingToClear = true } }
        title(R.string.protection_technologies)
        items(Technology.entries - Technology.UnencryptedPages) { technology ->
            SwitchRow(stringResource(technology.label), technology !in protection.blocked, { isAllowed ->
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
