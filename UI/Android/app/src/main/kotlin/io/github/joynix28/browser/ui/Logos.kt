// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.extensions.BundledExtension
import io.github.joynix28.browser.settings.DnsProvider
import io.github.joynix28.browser.settings.SearchEngine

/**
 * What a company or a project is known by.
 *
 * @param drawing its sign, or null for the first letter of its name.
 * @param isColored whether the sign has colors of its own, and belongs on white.
 */
class Logo(@param:DrawableRes val drawing: Int?, val color: Long, val isColored: Boolean = false)

/** The sign of someone whose service the browser uses, on a stone of their color. */
@Composable
fun BrandLogo(logo: Logo, name: String, modifier: Modifier = Modifier, size: Dp = 32.dp) = Box(
    modifier.size(size).background(if (logo.isColored) Color.White else Color(logo.color), tileShape(size)),
    contentAlignment = Alignment.Center,
) {
    if (logo.drawing != null) {
        Icon(painterResource(logo.drawing), null, Modifier.size(size * 0.56f), if (logo.isColored) Color.Unspecified else Color.White)
    } else {
        val letter = name.firstOrNull { it.isLetterOrDigit() }?.uppercase().orEmpty()
        val textSize = with(LocalDensity.current) { (size * 0.5f).toSp() }
        Text(letter, color = Color.White, style = MaterialTheme.typography.titleLargeEmphasized.copy(fontSize = textSize, lineHeight = textSize))
    }
}

@Composable
fun EngineLogo(engine: SearchEngine, modifier: Modifier = Modifier, size: Dp = 32.dp) =
    if (engine == SearchEngine.Own) BrowserIcon(R.drawable.ic_search, null, modifier.size(size)) else BrandLogo(engine.logo, engine.title, modifier, size)

val SearchEngine.logo: Logo
    get() = when (this) {
        SearchEngine.DuckDuckGo -> Logo(R.drawable.logo_duckduckgo, 0xFFDE5833)
        SearchEngine.Qwant -> Logo(R.drawable.logo_qwant, 0xFF282B2F)
        SearchEngine.Ecosia -> Logo(R.drawable.logo_ecosia, 0xFF008009)
        SearchEngine.Startpage -> Logo(R.drawable.logo_startpage, 0xFF6563FF)
        SearchEngine.Brave -> Logo(R.drawable.logo_brave, 0xFFFB542B)
        SearchEngine.Mojeek -> Logo(R.drawable.logo_mojeek, 0xFF5B8E21)
        SearchEngine.Swisscows -> Logo(R.drawable.logo_swisscows, 0xFFD32F2F)
        SearchEngine.Lilo -> Logo(null, 0xFF17A2A2)
        SearchEngine.Google -> Logo(R.drawable.logo_google, 0xFFFFFFFF, isColored = true)
        SearchEngine.Bing -> Logo(R.drawable.logo_bing, 0xFF007C8A)
        SearchEngine.Yahoo -> Logo(R.drawable.logo_yahoo, 0xFF5F01D1)
        SearchEngine.Kagi -> Logo(R.drawable.logo_kagi, 0xFFD98E00)
        SearchEngine.Marginalia -> Logo(null, 0xFF5B4636)
        SearchEngine.Etools -> Logo(null, 0xFF2A5CAA)
        SearchEngine.Presearch -> Logo(null, 0xFF127FFF)
        SearchEngine.Wikipedia -> Logo(R.drawable.logo_wikipedia, 0xFF3A3A3A)
        SearchEngine.WolframAlpha -> Logo(R.drawable.logo_wolfram, 0xFFDD1100)
        SearchEngine.Perplexity -> Logo(R.drawable.logo_perplexity, 0xFF12808D)
        SearchEngine.Seznam -> Logo(null, 0xFFCC0000)
        SearchEngine.Naver -> Logo(R.drawable.logo_naver, 0xFF02A84A)
        SearchEngine.Daum -> Logo(null, 0xFF2F6BE6)
        SearchEngine.YahooJapan -> Logo(R.drawable.logo_yahoo, 0xFFD9002B)
        SearchEngine.Baidu -> Logo(R.drawable.logo_baidu, 0xFF2932E1)
        SearchEngine.Sogou -> Logo(R.drawable.logo_sogou, 0xFFE8501A)
        SearchEngine.CocCoc -> Logo(null, 0xFF3A9E1E)
        SearchEngine.Yandex -> Logo(R.drawable.logo_yandex, 0xFFE0321C)
        SearchEngine.Own -> Logo(null, 0xFF009FA8)
    }

/** The sign of who looks up the addresses, or null for the network that the device is in. */
val DnsProvider.logo: Logo?
    get() = when (this) {
        DnsProvider.System, DnsProvider.Own -> null
        DnsProvider.Quad9, DnsProvider.Quad9Open -> Logo(R.drawable.logo_quad9, 0xFFDC205E)
        DnsProvider.Dns4Eu, DnsProvider.Dns4EuAds, DnsProvider.Dns4EuFamily -> Logo(null, 0xFF003399)
        DnsProvider.Fdn -> Logo(null, 0xFFB5179E)
        DnsProvider.Mullvad, DnsProvider.MullvadAds -> Logo(R.drawable.logo_mullvad, 0xFF294D73)
        DnsProvider.AdGuard, DnsProvider.AdGuardFamily -> Logo(R.drawable.logo_adguard, 0xFF3F9A4A)
        DnsProvider.Cloudflare, DnsProvider.CloudflareSecurity, DnsProvider.CloudflareFamily -> Logo(R.drawable.logo_cloudflare, 0xFFE0701A)
        DnsProvider.Google -> Logo(R.drawable.logo_google, 0xFFFFFFFF, isColored = true)
        DnsProvider.OpenDns -> Logo(R.drawable.logo_cisco, 0xFF0D84B5)
        DnsProvider.ControlD -> Logo(null, 0xFF7B2FF2)
        DnsProvider.CleanBrowsing -> Logo(null, 0xFF1F8A70)
    }

val BundledExtension.logo: Logo
    get() = when (this) {
        BundledExtension.Ghostery -> Logo(R.drawable.logo_ghostery, 0xFF0092C7)
        BundledExtension.UBlockOriginLite -> Logo(R.drawable.logo_ublock, 0xFF800000)
    }
