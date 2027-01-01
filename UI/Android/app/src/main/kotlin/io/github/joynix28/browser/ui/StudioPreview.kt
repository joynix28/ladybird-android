package io.github.joynix28.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.PageState
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.ToolbarPosition
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.theme.BrowserTheme

/**
 * The browser as the settings have it look, made smaller. It is the browser itself, so nothing can look otherwise.
 *
 * @param onClick what a finger does, which has no effect on what is shown.
 */
@Composable
fun BrowserPreview(
    settings: BrowserSettings,
    part: StudioPart,
    width: Dp,
    modifier: Modifier = Modifier,
    isAnimated: Boolean = true,
    onClick: () -> Unit = {},
) {
    val density = LocalDensity.current
    val scale = width / PREVIEWED_WIDTH
    val description = stringResource(R.string.studio_preview)
    BrowserTheme(settings) {
        val shape = RoundedCornerShape(width / 10)
        Box(
            modifier
                .size(width, PREVIEWED_HEIGHT * scale)
                .border(2.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface)
                .clearAndSetSemantics { contentDescription = description }
                .consumeWindowInsets(WindowInsets.safeDrawing.union(WindowInsets.ime)),
        ) {
            CompositionLocalProvider(LocalDensity provides Density(density.density * scale, 1f)) {
                when (part) {
                    StudioPart.Tabs -> TabsPreview()
                    StudioPart.Menu -> MenuPreview()
                    StudioPart.Toolbar -> PagePreview(settings, hasPage = true, isAnimated)
                    else -> PagePreview(settings, hasPage = false, isAnimated)
                }
            }
            // Covers the buttons of what is shown.
            Box(Modifier.matchParentSize().clickable(interactionSource = null, indication = null, onClick = onClick))
        }
    }
}

private val PREVIEWED_WIDTH = 392.dp
private val PREVIEWED_HEIGHT = 760.dp

@Composable
private fun PagePreview(settings: BrowserSettings, hasPage: Boolean, isAnimated: Boolean) {
    val toolbar: @Composable () -> Unit = {
        ToolbarBackground {
            Toolbar(
                ToolbarState(
                    address = PageAddress("https://www.wikipedia.org/wiki/Navigateur_web").takeIf { hasPage },
                    canGoBack = true,
                    canGoForward = true,
                    tabCount = 4,
                ),
                NoAddressActions,
                onButton = {},
            )
        }
    }
    val isAtTop = settings.look.toolbar.position == ToolbarPosition.Top
    if (!hasPage) BackdropCanvas(settings.look.newTab.backdrop, Modifier.fillMaxSize(), isAnimated)
    Column(Modifier.fillMaxSize()) {
        if (isAtTop) toolbar()
        Box(Modifier.weight(1f)) {
            if (hasPage) SamplePage() else StartPage(StartPageContent(bookmarks = sampleSites), NoStartPageActions)
        }
        if (!isAtTop) toolbar()
    }
}

private object NoStartPageActions : StartPageActions {
    override fun editAddress() {}

    override fun openPage(url: String) {}

    override fun openTab(id: Long) {}

    override fun openPrivateTab() {}

    override fun open(screen: Screen) {}
}

private object NoAddressActions : AddressActions {
    override fun edit() {}

    override fun showSite() {}

    override fun reload() {}

    override fun stop() {}

    override fun goToNeighbor(offset: Int) {}
}

private val sampleSites = listOf(
    StartPageSite("https://www.wikipedia.org/", "Wikipédia"),
    StartPageSite("https://www.lemonde.fr/", "Le Monde"),
    StartPageSite("https://github.com/", "GitHub"),
    StartPageSite("https://www.openstreetmap.org/", "OpenStreetMap"),
    StartPageSite("https://www.marmiton.org/", "Marmiton"),
    StartPageSite("https://www.sncf-connect.com/", "SNCF"),
)

/** Lines where the text of a page would be. */
@Composable
private fun SamplePage() = Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    val color = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(Modifier.fillMaxWidth(0.7f).height(32.dp).clip(MaterialTheme.shapes.small).background(color))
    Box(Modifier.fillMaxWidth().height(180.dp).clip(MaterialTheme.shapes.large).background(color))
    listOf(1f, 0.95f, 1f, 0.9f, 0.6f).forEach { width ->
        Box(Modifier.fillMaxWidth(width).height(14.dp).clip(MaterialTheme.shapes.small).background(color))
    }
}

@Composable
private fun TabsPreview() {
    val tabs = remember {
        sampleSites.mapIndexed { index, site ->
            Tab(index + 1L, isPrivate = false, page = PageState(url = site.url, title = site.title), lastUsed = index.toLong())
        }
    }
    TabsOverview(
        tabs = tabs,
        selectedId = 2,
        icons = emptyMap(),
        showsPrivate = false,
        onShowPrivate = {},
        actions = object : TabsActions {
            override fun select(id: Long) {}

            override fun close(id: Long) {}

            override fun openNewTab() {}
        },
        onBack = {},
        menu = { _, _ -> },
    )
}

@Composable
private fun MenuPreview() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
    SamplePage()
    Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)))
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(top = 24.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "wikipedia.org",
                Modifier.padding(horizontal = 24.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            MenuGroups(sampleMenu)
        }
    }
}

private val sampleMenu = listOf(
    listOf(
        MenuEntry(R.drawable.ic_add, R.string.action_new_tab, MenuTint.Blue) {},
        MenuEntry(R.drawable.ic_private, R.string.action_new_private_tab, MenuTint.Violet) {},
    ),
    listOf(
        MenuEntry(R.drawable.ic_bookmarks, R.string.bookmarks, MenuTint.Orange) {},
        MenuEntry(R.drawable.ic_history, R.string.history, MenuTint.Teal) {},
        MenuEntry(R.drawable.ic_download, R.string.downloads, MenuTint.Green) {},
    ),
    listOf(
        MenuEntry(R.drawable.ic_shield, R.string.protection, MenuTint.Indigo) {},
        MenuEntry(R.drawable.ic_brush, R.string.studio, MenuTint.Pink) {},
        MenuEntry(R.drawable.ic_settings, R.string.settings, MenuTint.Gray) {},
    ),
)
