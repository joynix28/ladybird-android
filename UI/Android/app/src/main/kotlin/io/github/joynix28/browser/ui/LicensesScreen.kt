package io.github.joynix28.browser.ui

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.joynix28.browser.R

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
    Credit("EasyList, EasyPrivacy", "GPL 3.0, CC BY-SA 3.0", "https://easylist.to"),
    Credit("uBlock Origin filters", "GPL 3.0", "https://github.com/uBlockOrigin/uAssets"),
)

/** Who made what the browser is built from. */
@Composable
fun LicensesScreen(onOpen: (String) -> Unit, onBack: () -> Unit) = ListPage(stringResource(R.string.settings_licenses), onBack) {
    item {
        ChoiceRow(stringResource(R.string.licenses_texts), icon = R.drawable.ic_document, detail = stringResource(R.string.licenses_texts_detail)) {
            onOpen("about:licenses")
        }
    }
    item { Separator() }
    items(credits, key = Credit::name) { credit -> ChoiceRow(credit.name, detail = credit.license) { onOpen(credit.url) } }
}
