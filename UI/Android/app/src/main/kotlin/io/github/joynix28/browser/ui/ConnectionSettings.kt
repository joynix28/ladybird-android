// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.DnsCheck
import io.github.joynix28.browser.settings.DnsFilter
import io.github.joynix28.browser.settings.DnsProvider
import io.github.joynix28.browser.settings.DnsServer
import io.github.joynix28.browser.settings.ProxyMode
import io.github.joynix28.browser.settings.ProxySettings
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/** Who looks up the addresses of sites. */
@Composable
fun DnsSettings(settings: BrowserSettings, actions: SettingsActions) {
    val scope = rememberCoroutineScope()
    val times = remember { mutableStateMapOf<DnsProvider, Long?>() }
    var isMeasuring by remember { mutableStateOf(false) }
    var isEditing by rememberSaveable { mutableStateOf(false) }

    fun measureAll() = scope.launch {
        isMeasuring = true
        times.clear()
        DnsProvider.entries.mapNotNull { provider ->
            val server = (if (provider == DnsProvider.Own) DnsServer.parse(settings.ownDnsUrl) else provider.server) ?: return@mapNotNull null
            launch { times[provider] = DnsCheck.measure(server) }
        }.joinAll()
        isMeasuring = false
    }

    ListPage(stringResource(R.string.settings_dns), actions::goBack) {
        item {
            Text(
                stringResource(R.string.dns_text),
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            RadioRow(
                stringResource(R.string.dns_system),
                settings.dnsProvider == DnsProvider.System,
                { actions.change { it.copy(dnsProvider = DnsProvider.System) } },
                detail = stringResource(R.string.dns_system_text),
                leading = { BrowserIcon(R.drawable.ic_globe, null) },
            )
        }
        items(DnsProvider.entries.filter { it.server != null }, key = { it.name }) { provider ->
            RadioRow(
                provider.title.orEmpty(),
                settings.dnsProvider == provider,
                { actions.change { it.copy(dnsProvider = provider) } },
                Modifier.testTag("dns_${provider.name}"),
                leading = { provider.logo?.let { BrandLogo(it, provider.title.orEmpty()) } },
                detail = listOfNotNull(
                    provider.country?.let(::nameOfCountry),
                    stringResource(provider.filter.label),
                ).joinToString(", "),
                trailing = { DnsTime(provider, times, isMeasuring) },
            )
        }
        item {
            RadioRow(
                stringResource(R.string.dns_own),
                settings.dnsProvider == DnsProvider.Own,
                { isEditing = true },
                detail = settings.ownDnsUrl.ifEmpty { null },
                leading = { BrowserIcon(R.drawable.ic_edit, null) },
                trailing = { DnsTime(DnsProvider.Own, times, isMeasuring) },
            )
        }
        gap()
        item {
            ChoiceRow(
                stringResource(if (isMeasuring) R.string.dns_checking else R.string.dns_check),
                Modifier.testTag("dns_check"),
                R.drawable.ic_schedule,
                detail = stringResource(R.string.dns_check_text),
                isEnabled = !isMeasuring,
            ) { measureAll() }
        }
    }
    if (isEditing) {
        TextDialog(
            title = stringResource(R.string.dns_own),
            label = stringResource(R.string.dns_own_address),
            initialText = settings.ownDnsUrl,
            keyboardType = KeyboardType.Uri,
            isValid = { DnsServer.parse(it) != null },
            onDismiss = { isEditing = false },
            onSave = { url ->
                actions.change { it.copy(ownDnsUrl = url, dnsProvider = DnsProvider.Own) }
                isEditing = false
            },
        )
    }
}

/** How fast a server answered, once the user had them checked. */
@Composable
private fun DnsTime(provider: DnsProvider, times: Map<DnsProvider, Long?>, isMeasuring: Boolean) {
    if (provider !in times) {
        if (isMeasuring) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        return
    }
    val time = times[provider]
    Text(
        if (time == null) stringResource(R.string.dns_no_answer) else stringResource(R.string.dns_milliseconds, time),
        style = MaterialTheme.typography.labelLarge,
        color = if (time == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
    )
}

@get:StringRes
private val DnsFilter.label: Int
    get() = when (this) {
        DnsFilter.None -> R.string.dns_filter_none
        DnsFilter.Malware -> R.string.dns_filter_malware
        DnsFilter.Ads -> R.string.dns_filter_ads
        DnsFilter.Family -> R.string.dns_filter_family
    }

/** What the connections of the browser go through. */
@Composable
fun ProxyScreen(settings: BrowserSettings, actions: SettingsActions) {
    val proxy = settings.proxy
    var editing by rememberSaveable { mutableStateOf<ProxyField?>(null) }
    fun change(change: (ProxySettings) -> ProxySettings) = actions.change { it.copy(proxy = change(it.proxy)) }
    ListPage(stringResource(R.string.settings_proxy), actions::goBack) {
        item {
            RadioRow(
                stringResource(R.string.proxy_phone),
                proxy.mode == ProxyMode.Phone,
                { change { it.copy(mode = ProxyMode.Phone) } },
                detail = stringResource(R.string.proxy_phone_text),
            )
        }
        item { RadioRow(stringResource(R.string.proxy_none), proxy.mode == ProxyMode.None, { change { it.copy(mode = ProxyMode.None) } }) }
        item {
            RadioRow(
                stringResource(R.string.proxy_own),
                proxy.mode == ProxyMode.Own,
                { editing = ProxyField.Address },
                Modifier.testTag("proxy_own"),
                detail = proxy.address.ifEmpty { stringResource(R.string.proxy_own_text) },
            )
        }
        item {
            RadioRow(
                stringResource(R.string.proxy_script),
                proxy.mode == ProxyMode.Script,
                { editing = ProxyField.Script },
                detail = proxy.scriptUrl.ifEmpty { stringResource(R.string.proxy_script_text) },
            )
        }
        if (proxy.mode == ProxyMode.Own) {
            gap()
            item {
                ChoiceRow(
                    stringResource(R.string.proxy_exceptions),
                    icon = R.drawable.ic_globe,
                    detail = proxy.exceptions.ifEmpty { stringResource(R.string.proxy_exceptions_none) },
                ) { editing = ProxyField.Exceptions }
            }
        }
        item { PageNote(stringResource(R.string.proxy_note)) }
    }
    when (editing) {
        ProxyField.Address -> TextDialog(
            title = stringResource(R.string.proxy_own),
            label = stringResource(R.string.proxy_own_hint),
            initialText = proxy.address,
            keyboardType = KeyboardType.Uri,
            isValid = { ProxySettings.parse(it) != null },
            onDismiss = { editing = null },
            onSave = { text ->
                change { it.copy(mode = ProxyMode.Own, address = ProxySettings.parse(text).orEmpty()) }
                editing = null
            },
        )
        ProxyField.Script -> TextDialog(
            title = stringResource(R.string.proxy_script),
            label = stringResource(R.string.proxy_script_hint),
            initialText = proxy.scriptUrl,
            keyboardType = KeyboardType.Uri,
            isValid = ProxySettings::isScript,
            onDismiss = { editing = null },
            onSave = { text ->
                change { it.copy(mode = ProxyMode.Script, scriptUrl = text.trim()) }
                editing = null
            },
        )
        ProxyField.Exceptions -> TextDialog(
            title = stringResource(R.string.proxy_exceptions),
            label = stringResource(R.string.proxy_exceptions_hint),
            initialText = proxy.exceptions,
            keyboardType = KeyboardType.Uri,
            isValid = { true },
            onDismiss = { editing = null },
            onSave = { text ->
                change { it.copy(exceptions = text.trim()) }
                editing = null
            },
        )
        null -> {}
    }
}

private enum class ProxyField { Address, Script, Exceptions }
