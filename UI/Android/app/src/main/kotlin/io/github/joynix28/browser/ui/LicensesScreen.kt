// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.extensions.BundledExtension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Something that the browser is made with, by others. */
private class Credit(val name: String, val license: String, val url: String)

private val credits = listOf(
    Credit("Ladybird", "BSD 2-Clause, © 2018-2026 the Ladybird developers", "https://github.com/LadybirdBrowser/ladybird"),
    Credit("ladybird-android, TenLux-dev", "BSD 2-Clause", "https://github.com/TenLux-dev/ladybird-android"),
    Credit("ladybird-android, drkai-lab", "BSD 2-Clause", "https://github.com/drkai-lab/ladybird-android"),
    Credit("Skia", "BSD 3-Clause", "https://skia.org"),
    Credit("FFmpeg", "LGPL 2.1", "https://ffmpeg.org"),
    Credit("ICU", "Unicode License", "https://icu.unicode.org"),
    Credit("HarfBuzz", "MIT", "https://harfbuzz.github.io"),
    Credit("curl", "curl License", "https://curl.se"),
    Credit("OpenSSL", "Apache 2.0", "https://www.openssl.org"),
    Credit("ANGLE", "BSD 3-Clause", "https://github.com/google/angle"),
    Credit("SQLite", "Public domain", "https://www.sqlite.org"),
    Credit("dav1d", "BSD 2-Clause", "https://code.videolan.org/videolan/dav1d"),
    Credit("AndroidX, Jetpack Compose", "Apache 2.0", "https://developer.android.com/jetpack"),
    Credit("Kotlin", "Apache 2.0", "https://kotlinlang.org"),
    Credit("Material Symbols", "Apache 2.0", "https://fonts.google.com/icons"),
    Credit("Atkinson Hyperlegible Next", "SIL Open Font License 1.1", "https://www.brailleinstitute.org/freefont"),
    Credit(BundledExtension.Ghostery.title, BundledExtension.Ghostery.license, BundledExtension.Ghostery.source),
    Credit(BundledExtension.UBlockOriginLite.title, BundledExtension.UBlockOriginLite.license, BundledExtension.UBlockOriginLite.source),
)

/** The license of the extensions that the browser comes with, which has to come along with them. */
private const val LICENSE_OF_EXTENSIONS = "extensions/GPL-3.0.txt"

/** Who made what the browser is built from. */
@Composable
fun LicensesScreen(onOpen: (String) -> Unit, onBack: () -> Unit) {
    var showsText by rememberSaveable { mutableStateOf(false) }
    if (showsText) LicenseText { showsText = false } else LicenseList(onOpen, { showsText = true }, onBack)
}

@Composable
private fun LicenseText(onBack: () -> Unit) {
    val context = LocalContext.current
    val paragraphs by produceState(emptyList()) {
        value = withContext(Dispatchers.IO) {
            try {
                context.assets.open(LICENSE_OF_EXTENSIONS).use { it.readBytes() }.decodeToString().split("\n\n")
            } catch (_: IOException) {
                emptyList()
            }
        }
    }
    BackHandler(onBack = onBack)
    ListPage(BundledExtension.Ghostery.license, onBack) {
        items(paragraphs) { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun LicenseList(onOpen: (String) -> Unit, onShowText: () -> Unit, onBack: () -> Unit) = ListPage(stringResource(R.string.settings_licenses), onBack) {
    item {
        ChoiceRow(stringResource(R.string.licenses_texts), icon = R.drawable.ic_document, detail = stringResource(R.string.licenses_texts_detail)) {
            onOpen("about:licenses")
        }
    }
    item { ChoiceRow(BundledExtension.Ghostery.license, icon = R.drawable.ic_document, detail = stringResource(R.string.licenses_extensions), onClick = onShowText) }
    gap()
    items(credits, key = Credit::name) { credit -> ChoiceRow(credit.name, detail = credit.license) { onOpen(credit.url) } }
}
