package io.github.joynix28.browser.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.BlockedHost
import io.github.joynix28.browser.engine.PageState
import io.github.joynix28.browser.engine.Permission
import io.github.joynix28.browser.engine.PermissionDecision
import io.github.joynix28.browser.engine.SitePermission
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Protection
import io.github.joynix28.browser.tabs.Tab

/** Whether the connection to a site is secure, what the user is kept from there, and what the site may use of the device. */
@Composable
fun SiteSheet(browser: Browser, settings: BrowserSettings, tab: Tab, actions: BrowserActions, onDismiss: () -> Unit) {
    val address = tab.address
    val host = address.host
    val icons by browser.icons.collectAsStateWithLifecycle()
    BrowserSheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            ChoiceRow(
                address.site,
                detail = tab.url,
                trailing = { SiteIconImage(icons[host], host, size = 28.dp) },
            )
            Separator()
            Connection(address, isCertificateShown = address.connection == PageAddress.Connection.Secure && host != null) {
                if (host != null) {
                    onDismiss()
                    actions.open(Screen.Certificate(host, address.port))
                }
            }
            if (host != null) {
                Separator()
                SiteProtection(
                    protection = settings.protection,
                    site = tab.page.site ?: host,
                    page = tab.page,
                    onChange = { browser.changeProtection(tab, it) },
                    onOpenSettings = {
                        onDismiss()
                        actions.open(Screen.Protection)
                    },
                )
            }
            val origin = tab.page.origin
            val viewId = tab.viewId
            if (origin != null && viewId != null) {
                Separator()
                SectionTitle(stringResource(R.string.site_permissions))
                SitePermissions(tab.page.permissions, settings.refusedPermissions) { permission, decision ->
                    browser.engine.commands.setPermission(viewId, origin, permission, decision)
                }
            }
            if (host != null) {
                Separator()
                ChoiceRow(
                    stringResource(R.string.site_clear_data),
                    icon = R.drawable.ic_clean,
                    detail = stringResource(R.string.site_clear_data_text),
                ) {
                    onDismiss()
                    browser.clearDataOfSite(tab)
                }
            }
        }
    }
}

/** What the user is kept from on a page, and what it may do other than elsewhere. */
@Composable
private fun SiteProtection(
    protection: Protection,
    site: String,
    page: PageState,
    onChange: ((Protection) -> Protection) -> Unit,
    onOpenSettings: () -> Unit,
) {
    var showsHosts by remember { mutableStateOf(false) }
    if (protection.isOn) {
        val isTrusted = protection.isTrusted(site)
        SwitchRow(
            stringResource(R.string.site_protection),
            !isTrusted,
            { isProtected -> onChange { it.withTrusted(site, !isProtected) } },
            icon = R.drawable.ic_shield,
            detail = when {
                isTrusted -> stringResource(R.string.site_protection_off)
                page.blockedCount > 0 -> pluralStringResource(R.plurals.site_blocked, page.blockedCount, page.blockedCount)
                else -> stringResource(R.string.site_nothing_blocked)
            },
        )
        if (page.blockedHosts.isNotEmpty() && !isTrusted) {
            ChoiceRow(
                stringResource(R.string.site_show_blocked),
                icon = if (showsHosts) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down,
            ) { showsHosts = !showsHosts }
            AnimatedVisibility(showsHosts) {
                Column(Modifier.padding(start = 60.dp, end = 16.dp, bottom = 8.dp)) {
                    page.blockedHosts.sortedByDescending(BlockedHost::count).forEach { blocked ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text(blocked.host, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text(blocked.count.toString(), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
        if (!isTrusted) {
            SwitchRow(
                stringResource(R.string.technology_scripts),
                protection.mayRunScripts(site),
                { mayRun -> onChange { it.withScripts(site, mayRun) } },
                icon = R.drawable.ic_script,
            )
        }
    }
    ChoiceRow(stringResource(R.string.protection), icon = R.drawable.ic_sliders, onClick = onOpenSettings)
}

@Composable
private fun Connection(address: PageAddress, isCertificateShown: Boolean, onShowCertificate: () -> Unit) {
    val (icon, title, text) = when (address.connection) {
        PageAddress.Connection.Secure -> Triple(R.drawable.ic_lock, R.string.connection_secure, R.string.connection_certificate)
        PageAddress.Connection.Insecure -> Triple(R.drawable.ic_lock_open, R.string.connection_insecure, R.string.connection_insecure_text)
        PageAddress.Connection.Local, PageAddress.Connection.Browser ->
            Triple(R.drawable.ic_info, R.string.connection_browser, R.string.connection_browser_text)
    }
    ChoiceRow(
        stringResource(title),
        Modifier.testTag("connection"),
        icon,
        stringResource(text),
        trailing = if (isCertificateShown) {
            { BrowserIcon(R.drawable.ic_chevron_right, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            null
        },
        onClick = if (isCertificateShown) onShowCertificate else null,
    )
}

/** What the site may use of the device. Each opens the choices that there are. */
@Composable
private fun SitePermissions(
    permissions: List<SitePermission>,
    refused: Set<Permission>,
    onChange: (Permission, PermissionDecision?) -> Unit,
) {
    var choosing by rememberSaveable { mutableStateOf<Permission?>(null) }
    Permission.entries.forEach { permission ->
        ChoiceRow(
            stringResource(permission.label),
            icon = permission.icon,
            detail = stringResource(labelOf(decisionOf(permission, permissions, refused))),
        ) { choosing = permission }
    }
    choosing?.let { permission ->
        ChoiceDialog(
            stringResource(permission.label),
            listOf(null, PermissionDecision.Allow, PermissionDecision.Block),
            decisionOf(permission, permissions, refused),
            { stringResource(labelOf(it)) },
            { choosing = null },
        ) { onChange(permission, it) }
    }
}

private fun decisionOf(permission: Permission, permissions: List<SitePermission>, refused: Set<Permission>): PermissionDecision? =
    when (permissions.find { it.permission == permission }?.decision) {
        PermissionDecision.Allow, PermissionDecision.AllowOnce -> PermissionDecision.Allow
        PermissionDecision.Block -> PermissionDecision.Block
        null -> if (permission in refused) PermissionDecision.Block else null
    }

@StringRes
private fun labelOf(decision: PermissionDecision?): Int = when (decision) {
    PermissionDecision.Allow, PermissionDecision.AllowOnce -> R.string.sites_allowed
    PermissionDecision.Block -> R.string.sites_blocked
    null -> R.string.sites_ask
}
