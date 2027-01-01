package io.github.joynix28.browser.ui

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.Permission
import io.github.joynix28.browser.engine.PermissionDecision
import io.github.joynix28.browser.engine.SitePermission
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.tabs.Tab

/** Whether the connection to a site is secure, and what the site may use of the device. */
@Composable
fun SiteSheet(browser: Browser, tab: Tab, onDismiss: () -> Unit) {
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
                if (tab.page.blockedCount > 0) {
                    InformationRow(
                        R.drawable.ic_shield_filled,
                        pluralStringResource(R.plurals.site_blocked, tab.page.blockedCount, tab.page.blockedCount),
                        stringResource(R.string.site_blocked_text),
                    )
                }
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
        }
    }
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
