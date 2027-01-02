// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.pages.SiteCertificate
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Who vouches for a site, until when, and how the connection to it is encrypted. */
@Composable
fun CertificateScreen(host: String, port: Int, onBack: () -> Unit) {
    val result by produceState<Result<SiteCertificate>?>(null, host, port) { value = SiteCertificate.fetch(host, port) }
    BrowserPage(stringResource(R.string.certificate), onBack) { padding ->
        val fetched = result
        when {
            fetched == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> fetched.fold(
                onSuccess = { Certificates(it, Modifier.padding(padding)) },
                onFailure = {
                    EmptyPage(
                        R.drawable.ic_lock_open,
                        stringResource(R.string.certificate_unavailable),
                        stringResource(R.string.certificate_unavailable_text, host),
                        Modifier.padding(padding),
                    )
                },
            )
        }
    }
}

@Composable
fun Certificates(certificate: SiteCertificate, modifier: Modifier = Modifier, now: Instant = Instant.now()) = SelectionContainer {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp).testTag("certificate"),
    ) {
        val own = certificate.certificates.firstOrNull() ?: return@Column
        Validity(own, now)
        SectionTitle(stringResource(R.string.certificate_for))
        Column {
            Detail(R.string.certificate_name, own.name)
            own.organization?.let { Detail(R.string.certificate_organization, it) }
            if (own.names.isNotEmpty()) Detail(R.string.certificate_names, own.names.joinToString("\n"))
        }
        SectionTitle(stringResource(R.string.certificate_by))
        Column {
            Detail(R.string.certificate_name, own.issuer)
            own.issuerOrganization?.let { Detail(R.string.certificate_organization, it) }
            own.issuerCountry?.let {
                Detail(R.string.certificate_country, Locale.Builder().setRegion(it).build().getDisplayCountry(LocalLocale.current.platformLocale))
            }
        }
        SectionTitle(stringResource(R.string.certificate_connection))
        Column {
            Detail(R.string.certificate_protocol, certificate.protocol.replace("TLSv", "TLS "))
            Detail(R.string.certificate_cipher, certificate.cipher)
            Detail(R.string.certificate_key, own.key)
            Detail(R.string.certificate_signature, own.signature)
        }
        SectionTitle(stringResource(R.string.certificate_fingerprints))
        Column {
            Detail(R.string.certificate_sha256, own.sha256, isCode = true)
            Detail(R.string.certificate_sha1, own.sha1, isCode = true)
            Detail(R.string.certificate_serial, own.serialNumber, isCode = true)
        }
        if (certificate.certificates.size > 1) {
            SectionTitle(stringResource(R.string.certificate_chain))
            Column { certificate.certificates.forEachIndexed { index, link -> ChainLink(link, index, now) } }
        }
        Text(
            stringResource(R.string.certificate_note),
            Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** How much of its time a certificate has left. */
@Composable
private fun Validity(certificate: SiteCertificate.Certificate, now: Instant) {
    val isValid = now in certificate.validFrom..certificate.validUntil
    val days = Duration.between(now, certificate.validUntil).toDays().coerceAtLeast(0).toInt()
    ChoiceRow(
        stringResource(if (isValid) R.string.certificate_valid else R.string.certificate_not_valid),
        detail = pluralStringResource(R.plurals.certificate_days, days, days),
        trailing = {
            BrowserIcon(
                if (isValid) R.drawable.ic_verified else R.drawable.ic_warning,
                null,
                tint = if (isValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        },
    )
    Separator()
    Detail(R.string.certificate_from, dateOf(certificate.validFrom))
    Detail(R.string.certificate_to, dateOf(certificate.validUntil))
}

@Composable
private fun dateOf(instant: Instant): String {
    val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocalLocale.current.platformLocale)
    return instant.atZone(ZoneId.systemDefault()).format(format)
}

@Composable
private fun Detail(label: Int, text: String, isCode: Boolean = false) = Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
    Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(
        text,
        style = if (isCode) MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace) else MaterialTheme.typography.bodyLarge,
    )
}

@Composable
private fun ChainLink(certificate: SiteCertificate.Certificate, index: Int, now: Instant) = ListRow(
    headlineContent = { Text(certificate.name) },
    supportingContent = { Text(stringResource(R.string.certificate_until, certificate.issuer, dateOf(certificate.validUntil))) },
    leadingContent = {
        val isValid = now in certificate.validFrom..certificate.validUntil
        BrowserIcon(
            if (index == 0) R.drawable.ic_globe else R.drawable.ic_verified,
            null,
            tint = if (isValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
    },
)
