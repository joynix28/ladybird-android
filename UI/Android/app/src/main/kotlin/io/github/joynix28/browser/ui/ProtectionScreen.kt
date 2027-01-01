package io.github.joynix28.browser.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.Permission
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.CookiePolicy
import io.github.joynix28.browser.settings.DnsProvider
import io.github.joynix28.browser.settings.Protection
import io.github.joynix28.browser.settings.ProtectionLevel
import io.github.joynix28.browser.settings.Shield
import io.github.joynix28.browser.settings.Technology
import java.text.NumberFormat

/** What the user does in the protection center. */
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

    fun change(change: (Protection) -> Protection) = actions.change { it.copy(protection = change(it.protection)) }

    BrowserPage(stringResource(R.string.protection), onBack) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MainSwitch(protection.isOn, blockedTotal) { isOn -> change { it.copy(isOn = isOn) } }
            if (!protection.isOn) return@Column

            SectionTitle(stringResource(R.string.protection_level))
            LevelChoice(protection) { level -> change { it.copy(shields = level.shields, lists = emptyMap()) } }
            ShieldTiles(protection.shields) { shield, isUp -> change { it.withShield(shield, isUp) } }
            RowGroup(Modifier.padding(top = 12.dp)) {
                LinkRow(R.drawable.ic_lists, R.string.protection_lists, R.string.protection_lists_text, actions::openLists)
                LinkRow(R.drawable.ic_rules, R.string.protection_rules, R.string.protection_rules_text, actions::openRules)
            }

            SectionTitle(stringResource(R.string.protection_cookies))
            Cookies(settings, actions)

            SectionTitle(stringResource(R.string.protection_protocols))
            Protocols(settings, actions)

            SectionTitle(stringResource(R.string.protection_technologies))
            RowGroup {
                (Technology.entries - Technology.UnencryptedPages).forEach { technology ->
                    SwitchRow(
                        technology.icon,
                        stringResource(technology.label),
                        technology !in protection.blocked,
                        stringResource(technology.explanation),
                    ) { isAllowed -> change { it.withBlocked(technology, !isAllowed) } }
                }
                SwitchRow(
                    R.drawable.ic_open_in_new,
                    stringResource(R.string.protection_applications),
                    settings.opensApplications,
                    stringResource(R.string.protection_applications_text),
                ) { isAllowed -> actions.change { it.copy(opensApplications = isAllowed) } }
                SwitchRow(
                    R.drawable.ic_frame,
                    stringResource(R.string.protection_pop_ups),
                    !settings.blocksPopUps,
                    stringResource(R.string.protection_pop_ups_text),
                ) { isAllowed -> actions.change { it.copy(blocksPopUps = !isAllowed) } }
            }

            SectionTitle(stringResource(R.string.protection_permissions))
            PermissionDefaults(settings.refusedPermissions) { permission, mayAsk ->
                actions.change {
                    it.copy(refusedPermissions = if (mayAsk) it.refusedPermissions - permission else it.refusedPermissions + permission)
                }
            }

            if (protection.trustedSites.isNotEmpty()) {
                SectionTitle(stringResource(R.string.protection_trusted_sites))
                RowGroup {
                    protection.trustedSites.sorted().forEach { site ->
                        TrustedSite(site) { change { it.withTrusted(site, false) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainSwitch(isOn: Boolean, blockedTotal: Long, onChange: (Boolean) -> Unit) {
    val color by animateColorAsState(
        if (isOn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        label = "protection",
    )
    Surface(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().widthIn(max = 720.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = color,
    ) {
        Row(
            Modifier.testTag("protection_switch").toggleable(isOn, role = Role.Switch, onValueChange = onChange).padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier.size(64.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(
                    if (isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                ),
                contentAlignment = Alignment.Center,
            ) {
                BrowserIcon(
                    if (isOn) R.drawable.ic_shield_filled else R.drawable.ic_shield,
                    null,
                    Modifier.size(32.dp),
                    if (isOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.surface,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (isOn) R.string.protection_on else R.string.protection_off),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                )
                Text(
                    if (isOn) {
                        val quantity = blockedTotal.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                        pluralStringResource(R.plurals.protection_total, quantity, NumberFormat.getIntegerInstance().format(blockedTotal))
                    } else {
                        stringResource(R.string.protection_off_text)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Switch(isOn, onCheckedChange = null)
        }
    }
}

/** What to be kept from in one choice, which a user who chose otherwise can come back to. */
@Composable
fun LevelChoice(protection: Protection, onChoose: (ProtectionLevel) -> Unit) = Column {
    ChoiceChips(
        title = stringResource(
            when (protection.level) {
                ProtectionLevel.Light -> R.string.level_light_text
                ProtectionLevel.Balanced -> R.string.level_balanced_text
                ProtectionLevel.Strong -> R.string.level_strong_text
                null -> R.string.level_custom_text
            },
        ),
        choices = ProtectionLevel.entries,
        chosen = protection.level,
        label = { level ->
            stringResource(
                when (level) {
                    ProtectionLevel.Light -> R.string.level_light
                    ProtectionLevel.Balanced -> R.string.level_balanced
                    ProtectionLevel.Strong, null -> R.string.level_strong
                },
            )
        },
        onChoose = { it?.let(onChoose) },
    )
}

/** What there is to be kept from, two next to each other. */
@Composable
fun ShieldTiles(shields: Set<Shield>, onChange: (Shield, Boolean) -> Unit) = Column(
    Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 720.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    Shield.entries.chunked(2).forEach { pair ->
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { shield ->
                ShieldTile(shield, shield in shields, Modifier.weight(1f).fillMaxHeight()) { onChange(shield, it) }
            }
        }
    }
}

@Composable
private fun ShieldTile(shield: Shield, isUp: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val container by animateColorAsState(
        if (isUp) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        label = "shield",
    )
    Surface(
        modifier
            .testTag("shield_${shield.name.lowercase()}")
            .clip(MaterialTheme.shapes.large)
            .toggleable(isUp, role = Role.Switch, onValueChange = onChange),
        shape = MaterialTheme.shapes.large,
        color = container,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BrowserIcon(shield.icon, null, Modifier.size(28.dp))
                BrowserIcon(
                    if (isUp) R.drawable.ic_shield_filled else R.drawable.ic_shield,
                    null,
                    Modifier.size(20.dp),
                    if (isUp) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                )
            }
            Text(stringResource(shield.label), style = MaterialTheme.typography.titleSmallEmphasized)
            Text(
                stringResource(shield.explanation),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Cookies(settings: BrowserSettings, actions: ProtectionActions) = RowGroup {
    var isAsking by remember { mutableStateOf(false) }
    ChoiceRow(
        R.drawable.ic_cookie,
        stringResource(R.string.cookies_policy),
        CookiePolicy.entries,
        settings.protection.cookies,
        {
            stringResource(
                when (it) {
                    CookiePolicy.KeptApart -> R.string.cookies_kept_apart
                    CookiePolicy.OpenSite -> R.string.cookies_open_site
                    CookiePolicy.None -> R.string.cookies_none
                },
            )
        },
    ) { policy -> actions.change { it.copy(protection = it.protection.copy(cookies = policy)) } }
    SwitchRow(
        R.drawable.ic_clean,
        stringResource(R.string.cookies_clear_on_exit),
        settings.clearsSiteDataOnExit,
        stringResource(R.string.cookies_clear_on_exit_text),
    ) { isChecked -> actions.change { it.copy(clearsSiteDataOnExit = isChecked) } }
    LinkRow(R.drawable.ic_delete, R.string.cookies_clear, R.string.cookies_clear_text) { isAsking = true }
    if (isAsking) {
        AlertDialog(
            onDismissRequest = { isAsking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        isAsking = false
                        actions.clearSiteData()
                    },
                ) { Text(stringResource(R.string.action_clear)) }
            },
            dismissButton = { TextButton(onClick = { isAsking = false }) { Text(stringResource(R.string.action_cancel)) } },
            title = { Text(stringResource(R.string.cookies_clear)) },
            text = { Text(stringResource(R.string.cookies_clear_question)) },
        )
    }
}

@Composable
private fun Protocols(settings: BrowserSettings, actions: ProtectionActions) = RowGroup {
    SwitchRow(
        R.drawable.ic_lock,
        stringResource(R.string.settings_https),
        settings.prefersHttps,
        stringResource(R.string.settings_https_text),
    ) { isChecked -> actions.change { it.copy(prefersHttps = isChecked) } }
    SwitchRow(
        Technology.UnencryptedPages.icon,
        stringResource(Technology.UnencryptedPages.label),
        Technology.UnencryptedPages !in settings.protection.blocked,
        stringResource(Technology.UnencryptedPages.explanation),
    ) { isAllowed ->
        actions.change { it.copy(protection = it.protection.withBlocked(Technology.UnencryptedPages, !isAllowed)) }
    }
    ChoiceRow(
        R.drawable.ic_dns,
        stringResource(R.string.settings_dns),
        DnsProvider.entries,
        settings.dnsProvider,
        { it.title ?: stringResource(R.string.settings_dns_system) },
    ) { provider -> actions.change { it.copy(dnsProvider = provider) } }
    SwitchRow(
        R.drawable.ic_person,
        stringResource(R.string.settings_privacy_signal),
        settings.sendsPrivacySignal,
        stringResource(R.string.settings_privacy_signal_text),
    ) { isChecked -> actions.change { it.copy(sendsPrivacySignal = isChecked) } }
}

@Composable
private fun PermissionDefaults(refused: Set<Permission>, onChange: (Permission, Boolean) -> Unit) = RowGroup {
    Permission.entries.forEach { permission ->
        val mayAsk = permission !in refused
        SwitchRow(
            permission.icon,
            stringResource(permission.label),
            mayAsk,
            stringResource(if (mayAsk) R.string.permission_asked else R.string.permission_refused),
        ) { onChange(permission, it) }
    }
}

@Composable
private fun TrustedSite(site: String, onRemove: () -> Unit) = ListRow(
    headlineContent = { Text(site) },
    leadingContent = { BrowserIcon(R.drawable.ic_verified, null) },
    trailingContent = {
        IconButton(onClick = onRemove) {
            BrowserIcon(R.drawable.ic_close, stringResource(R.string.protection_remove_site, site))
        }
    },
)

/** A line that leads somewhere else. */
@Composable
fun LinkRow(@DrawableRes icon: Int, @StringRes title: Int, @StringRes text: Int, onClick: () -> Unit) = ListRow(
    headlineContent = { Text(stringResource(title)) },
    modifier = Modifier.clickable(onClick = onClick),
    supportingContent = { Text(stringResource(text)) },
    leadingContent = { BrowserIcon(icon, null) },
    trailingContent = { BrowserIcon(R.drawable.ic_chevron_right, null) },
)

@get:DrawableRes
val Shield.icon: Int
    get() = when (this) {
        Shield.Ads -> R.drawable.ic_ads
        Shield.Trackers -> R.drawable.ic_trackers
        Shield.CookieNotices -> R.drawable.ic_cookie
        Shield.Social -> R.drawable.ic_social
        Shield.Annoyances -> R.drawable.ic_annoyance
        Shield.DangerousSites -> R.drawable.ic_dangerous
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
private val Shield.explanation: Int
    get() = when (this) {
        Shield.Ads -> R.string.shield_ads_text
        Shield.Trackers -> R.string.shield_trackers_text
        Shield.CookieNotices -> R.string.shield_cookie_notices_text
        Shield.Social -> R.string.shield_social_text
        Shield.Annoyances -> R.string.shield_annoyances_text
        Shield.DangerousSites -> R.string.shield_dangerous_sites_text
    }

@get:DrawableRes
private val Technology.icon: Int
    get() = when (this) {
        Technology.UnencryptedPages -> R.drawable.ic_no_encryption
        Technology.Scripts -> R.drawable.ic_script
        Technology.OtherSitesScripts -> R.drawable.ic_block
        Technology.OtherSitesFrames -> R.drawable.ic_frame
        Technology.OtherSitesFonts -> R.drawable.ic_font
        Technology.Calls -> R.drawable.ic_call
        Technology.WebSockets -> R.drawable.ic_socket
        Technology.Pings -> R.drawable.ic_ping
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

@get:StringRes
private val Technology.explanation: Int
    get() = when (this) {
        Technology.UnencryptedPages -> R.string.technology_http_text
        Technology.Scripts -> R.string.technology_scripts_text
        Technology.OtherSitesScripts -> R.string.technology_other_scripts_text
        Technology.OtherSitesFrames -> R.string.technology_other_frames_text
        Technology.OtherSitesFonts -> R.string.technology_other_fonts_text
        Technology.Calls -> R.string.technology_calls_text
        Technology.WebSockets -> R.string.technology_web_sockets_text
        Technology.Pings -> R.string.technology_pings_text
    }
