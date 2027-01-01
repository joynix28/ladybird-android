package io.github.joynix28.browser.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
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
    BrowserSheet(onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.padding(horizontal = 24.dp)) {
                Text(address.site, style = MaterialTheme.typography.titleLargeEmphasized)
                Text(
                    tab.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                )
            }
            RowGroup {
                Connection(address)
                val host = address.host
                if (address.connection == PageAddress.Connection.Secure && host != null) {
                    LinkRow(R.drawable.ic_verified, R.string.certificate, R.string.certificate_text) {
                        onDismiss()
                        actions.open(Screen.Certificate(host, address.port))
                    }
                }
            }
            val host = address.host
            if (host != null) {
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
            val permissions = tab.page.permissions.filter { it.decision != null || it.isRequested }
            if (origin != null && viewId != null && permissions.isNotEmpty()) {
                SectionTitle(stringResource(R.string.site_permissions))
                RowGroup {
                    permissions.forEach { permission ->
                        PermissionRow(permission) { isAllowed ->
                            browser.engine.commands.setPermission(
                                viewId,
                                origin,
                                permission.permission,
                                if (isAllowed) PermissionDecision.Allow else PermissionDecision.Block,
                            )
                        }
                    }
                }
                TextButton(
                    onClick = { browser.engine.commands.resetPermissions(viewId, origin) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) { Text(stringResource(R.string.site_permissions_reset)) }
            }
            if (host != null) {
                RowGroup {
                    ListRow(
                        headlineContent = { Text(stringResource(R.string.site_clear_data)) },
                        modifier = Modifier.clickable {
                            onDismiss()
                            browser.clearDataOfSite(tab)
                        },
                        supportingContent = { Text(stringResource(R.string.site_clear_data_text)) },
                        leadingContent = { BrowserIcon(R.drawable.ic_clean, null) },
                    )
                }
            }
        }
    }
}

/** What the user is kept from on a page, and what it may do other than elsewhere. */
@Composable
fun SiteProtection(
    protection: Protection,
    site: String,
    page: PageState,
    onChange: ((Protection) -> Protection) -> Unit,
    onOpenSettings: () -> Unit,
) = RowGroup {
    var showsHosts by remember { mutableStateOf(false) }
    if (protection.isOn) {
        val isTrusted = protection.isTrusted(site)
        SwitchRow(
            if (isTrusted) R.drawable.ic_shield else R.drawable.ic_shield_filled,
            stringResource(R.string.site_protection),
            !isTrusted,
            when {
                isTrusted -> stringResource(R.string.site_protection_off)
                page.blockedCount > 0 -> pluralStringResource(R.plurals.site_blocked, page.blockedCount, page.blockedCount)
                else -> stringResource(R.string.site_nothing_blocked)
            },
        ) { isProtected -> onChange { it.withTrusted(site, !isProtected) } }
        if (page.blockedHosts.isNotEmpty() && !isTrusted) {
            ListRow(
                headlineContent = { Text(stringResource(R.string.site_show_blocked)) },
                modifier = Modifier.clickable { showsHosts = !showsHosts },
                leadingContent = { BrowserIcon(if (showsHosts) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down, null) },
            )
            AnimatedVisibility(showsHosts) {
                Column(Modifier.padding(start = 56.dp, end = 24.dp, bottom = 8.dp)) {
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
                R.drawable.ic_script,
                stringResource(R.string.technology_scripts),
                protection.mayRunScripts(site),
                stringResource(R.string.site_scripts_text),
            ) { mayRun -> onChange { it.withScripts(site, mayRun) } }
        }
    }
    LinkRow(R.drawable.ic_sliders, R.string.protection, R.string.protection_text, onOpenSettings)
}

@Composable
private fun Connection(address: PageAddress) = when (address.connection) {
    PageAddress.Connection.Secure -> InformationRow(
        R.drawable.ic_lock,
        stringResource(R.string.connection_secure),
        stringResource(R.string.connection_secure_text),
    )
    PageAddress.Connection.Insecure -> InformationRow(
        R.drawable.ic_lock_open,
        stringResource(R.string.connection_insecure),
        stringResource(R.string.connection_insecure_text),
        isWarning = true,
    )
    PageAddress.Connection.Local, PageAddress.Connection.Browser -> InformationRow(
        R.drawable.ic_info,
        stringResource(R.string.connection_browser),
        stringResource(R.string.connection_browser_text),
    )
}

@Composable
private fun InformationRow(icon: Int, title: String, text: String, isWarning: Boolean = false) = ListRow(
    headlineContent = { Text(title) },
    supportingContent = { Text(text) },
    leadingContent = {
        BrowserIcon(
            icon,
            null,
            tint = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
    },
)

@Composable
private fun PermissionRow(permission: SitePermission, onChange: (Boolean) -> Unit) {
    val isAllowed = permission.decision == PermissionDecision.Allow || permission.decision == PermissionDecision.AllowOnce
    val name = stringResource(permission.permission.label)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BrowserIcon(permission.permission.icon, null, Modifier.size(24.dp))
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(isAllowed, onCheckedChange = onChange, Modifier.semantics { contentDescription = name })
    }
}

val Permission.label: Int
    get() = when (this) {
        Permission.Camera -> R.string.permission_camera
        Permission.Location -> R.string.permission_location
        Permission.Microphone -> R.string.permission_microphone
        Permission.Notifications -> R.string.permission_notifications
    }

val Permission.icon: Int
    get() = when (this) {
        Permission.Camera -> R.drawable.ic_videocam
        Permission.Location -> R.drawable.ic_location
        Permission.Microphone -> R.drawable.ic_mic
        Permission.Notifications -> R.drawable.ic_notification
    }
