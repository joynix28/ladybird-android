// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.Bookmark
import io.github.joynix28.browser.data.HistoryEntry
import io.github.joynix28.browser.home.Shortcut
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Command
import io.github.joynix28.browser.settings.HomeBlock
import io.github.joynix28.browser.settings.HomeLook
import io.github.joynix28.browser.settings.WaterHeight
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.ui.theme.LocalLook
import io.github.joynix28.browser.ui.theme.LocalWater
import io.github.joynix28.browser.ui.theme.OnWater
import io.github.joynix28.browser.ui.water.Shore
import io.github.joynix28.browser.ui.water.WaterState
import io.github.joynix28.browser.ui.water.WaterSurface
import io.github.joynix28.browser.ui.water.rememberWaterState
import io.github.joynix28.browser.ui.water.ripplesIn
import io.github.joynix28.browser.updates.Update
import kotlinx.coroutines.delay
import kotlinx.serialization.json.add
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What there is to show in a new tab. */
@Immutable
data class HomeState(
    val shortcuts: List<Shortcut> = emptyList(),
    val visited: List<HistoryEntry> = emptyList(),
    val latest: List<HistoryEntry> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val icons: Map<String, ByteArray> = emptyMap(),
    val picture: ImageBitmap? = null,
    val update: Update? = null,
    val isGhosteryWaiting: Boolean = false,
)

/** What the user does in a new tab. */
interface HomeActions {
    fun open(url: String)

    fun openInNewTab(url: String)

    fun show(screen: Screen)

    fun add(shortcut: Shortcut)

    fun replace(shortcut: Shortcut, other: Shortcut)

    fun remove(shortcut: Shortcut)

    fun move(shortcut: Shortcut, offset: Int)

    fun finishGhostery()
}

/**
 * A new tab.
 *
 * @param padding what the toolbar covers.
 */
@Composable
fun HomePage(
    browser: Browser,
    settings: BrowserSettings,
    tab: Tab?,
    actions: BrowserActions,
    padding: PaddingValues,
    water: WaterState,
    tide: () -> Float,
    modifier: Modifier = Modifier,
) {
    if (tab?.isPrivate == true) return PrivateHomePage(browser.notifier, browser::showPrivateTabsNotification, padding, water, tide, modifier)
    val icons by browser.icons.collectAsStateWithLifecycle()
    val bookmarks by browser.database.bookmarks().all().collectAsStateWithLifecycle(emptyList())
    val visited by remember { browser.database.history().mostVisited(MAXIMUM_SHORTCUTS) }.collectAsStateWithLifecycle(emptyList())
    val latest by remember { browser.database.history().latest(MAXIMUM_ROWS) }.collectAsStateWithLifecycle(emptyList())
    val shortcuts by browser.shortcuts.all.collectAsStateWithLifecycle()
    val picture by browser.homePicture.image.collectAsStateWithLifecycle()
    val update by browser.updater.state.collectAsStateWithLifecycle()
    val isGhosteryWaiting by browser.extensions.isGhosteryWaiting.collectAsStateWithLifecycle(false)
    HomeContent(
        settings.look.home,
        HomeState(shortcuts, visited, latest, bookmarks, icons, picture, update.offered, isGhosteryWaiting),
        remember(browser, actions, tab?.id) {
            object : HomeActions {
                override fun open(url: String) {
                    if (tab == null) browser.tabs.open(url) else browser.tabs.load(tab.id, url)
                }

                override fun openInNewTab(url: String) {
                    browser.tabs.open(url)
                }

                override fun show(screen: Screen) = actions.open(screen)

                override fun add(shortcut: Shortcut) = browser.shortcuts.add(shortcut)

                override fun replace(shortcut: Shortcut, other: Shortcut) = browser.shortcuts.replace(shortcut, other)

                override fun remove(shortcut: Shortcut) = browser.shortcuts.remove(shortcut)

                override fun move(shortcut: Shortcut, offset: Int) = browser.shortcuts.move(shortcut, offset)

                override fun finishGhostery() = browser.finishGhostery()
            }
        },
        padding,
        modifier,
        water,
        tide,
    )
}

/**
 * The lagoon, and the sites that the user goes to.
 *
 * @param water what moves, which the toolbar is a part of.
 * @param tide how far the water is in, from 0 for not at all to 1.
 */
@Composable
fun HomeContent(
    home: HomeLook,
    state: HomeState,
    actions: HomeActions,
    padding: PaddingValues,
    modifier: Modifier = Modifier,
    water: WaterState = rememberWaterState(),
    tide: () -> Float = { 1f },
) {
    val isAllWater = home.water == WaterHeight.Full
    val picture = state.picture?.takeIf { home.hasPicture }
    Box(modifier.fillMaxSize().ripplesIn(water).testTag("home")) {
        if (!isAllWater) {
            Box(Modifier.matchParentSize().graphicsLayer { alpha = tide() }.background(MaterialTheme.colorScheme.surface))
            HomeList(home, state, actions, padding, { tide() }) { Backdrop(picture, water, { HALF_SHORE }, it) }
            return@Box
        }
        Backdrop(picture, water, { Shore(lerp(LOW_TIDE, Shore.AboveAll.line, tide()), isAbove = true) }, Modifier.matchParentSize(), tide)
        // What lies on the water comes once the water is there.
        OnWater { HomeList(home, state, actions, padding, { ((tide() - 0.7f) / 0.3f).coerceIn(0f, 1f) }) {} }
    }
}

private val HALF_SHORE = Shore(0.90f)

/** Where the line of the water is once all of it is gone. */
private const val LOW_TIDE = 1.16f

@Composable
private fun HomeList(
    home: HomeLook,
    state: HomeState,
    actions: HomeActions,
    padding: PaddingValues,
    strength: () -> Float,
    backdrop: @Composable (Modifier) -> Unit,
) {
    val list = rememberLazyListState()
    LazyColumn(
        Modifier.fillMaxSize().graphicsLayer { alpha = strength() },
        list,
        PaddingValues(bottom = padding.calculateBottomPadding() + 12.dp),
    ) {
        item("water") {
            HomeHeader(
                home,
                padding.calculateTopPadding(),
                onCustomize = { actions.show(Screen.Settings(SettingsPage.Home)) },
                // The water goes away more slowly than what is on the shore.
                offset = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset * 0.45f else 0f },
                backdrop = backdrop,
            )
        }
        state.update?.let { update ->
            item("update") {
                val text = stringResource(R.string.update_available, update.title)
                NoticeRow(text, stringResource(R.string.updates_get), R.drawable.ic_update, "home_update") { actions.show(Screen.Updates) }
            }
        }
        if (state.isGhosteryWaiting) {
            item("ghostery") {
                val text = stringResource(R.string.ghostery_waits)
                NoticeRow(text, stringResource(R.string.ghostery_start), R.drawable.ic_extension, "home_ghostery", actions::finishGhostery)
            }
        }
        home.blocks.forEach { block -> homeBlock(block, home, state, actions) }
    }
}

private fun LazyListScope.homeBlock(block: HomeBlock, home: HomeLook, state: HomeState, actions: HomeActions) {
    when (block) {
        HomeBlock.Shortcuts -> item("shortcuts") { Shortcuts(home, state.shortcuts, state.visited, state.icons, actions) }
        HomeBlock.Library -> item("library") { Library(actions) }
        HomeBlock.LastPage -> {
            val last = state.latest.firstOrNull() ?: return
            item("last-title") { SectionTitle(stringResource(R.string.home_resume)) }
            item("last") { PageRow(last.title, last.url, state.icons, onClick = { actions.open(last.url) }) }
        }
        HomeBlock.Bookmarks -> {
            if (state.bookmarks.isEmpty()) return
            item("bookmarks-title") { SectionHeader(stringResource(R.string.bookmarks), "home_bookmarks") { actions.show(Screen.Bookmarks) } }
            items(state.bookmarks.sortedByDescending { it.isPinned }.take(MAXIMUM_ROWS), key = { "bookmark-${it.url}" }) { bookmark ->
                PageRow(bookmark.title, bookmark.url, state.icons, onClick = { actions.open(bookmark.url) })
            }
        }
        HomeBlock.History -> {
            val entries = state.latest.drop(if (HomeBlock.LastPage in home.blocks) 1 else 0)
            if (entries.isEmpty()) return
            item("history-title") { SectionHeader(stringResource(R.string.history), "home_history") { actions.show(Screen.History) } }
            items(entries, key = { "history-${it.url}" }) { entry ->
                PageRow(entry.title, entry.url, state.icons, onClick = { actions.open(entry.url) })
            }
        }
    }
}

/** The water, or the picture that the user chose instead. */
@Composable
private fun Backdrop(picture: ImageBitmap?, water: WaterState, shore: () -> Shore, modifier: Modifier, tide: () -> Float = { 1f }) {
    val ground = if (shore().isAbove) Color.Transparent else MaterialTheme.colorScheme.surface
    if (picture == null) return WaterSurface(modifier, water, shore, ground)
    Image(picture, null, modifier.graphicsLayer { alpha = tide() }, contentScale = ContentScale.Crop)
}

/** As much room as the water has, with the time and the greeting for whoever wants them. */
@Composable
private fun HomeHeader(
    home: HomeLook,
    topPadding: Dp,
    onCustomize: () -> Unit,
    offset: () -> Float,
    backdrop: @Composable (Modifier) -> Unit,
) {
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val height = window * if (home.water == WaterHeight.Low) 0.24f else 0.44f
    Box(Modifier.fillMaxWidth().heightIn(min = height).clipToBounds()) {
        backdrop(Modifier.matchParentSize().graphicsLayer { translationY = offset() })
        val top = if (topPadding > 0.dp) Modifier.padding(top = topPadding) else Modifier.statusBarsPadding()
        IconButton(onCustomize, Modifier.align(Alignment.TopEnd).then(top).padding(8.dp).testTag("home_customize")) {
            BrowserIcon(R.drawable.ic_tune, stringResource(R.string.home_customize), tint = Color.White)
        }
        if (home.greets || home.showsClock) {
            Greeting(home, Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, top = 96.dp, bottom = 84.dp))
        }
    }
}

/** The time, and hello as people say it at this time of the day. */
@Composable
fun Greeting(home: HomeLook, modifier: Modifier = Modifier, shade: Color = LocalWater.current.deep) {
    val now by currentMinute()
    val hello = stringResource(greetingAt(now))
    val style = LocalTextStyle.current.copy(shadow = Shadow(shade.copy(alpha = 0.65f), blurRadius = 28f))
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (home.showsClock) {
            Text(
                now.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)),
                color = Color.White,
                style = MaterialTheme.typography.displayLarge.merge(style.copy(fontSize = TextUnit.Unspecified)),
            )
        }
        if (home.greets) {
            Text(
                if (home.name.isBlank()) hello else stringResource(R.string.greeting_name, hello, home.name.trim()),
                Modifier.semantics { heading() },
                color = Color.White,
                style = MaterialTheme.typography.displayMediumEmphasized.copy(shadow = style.shadow),
            )
        }
        Text(
            now.format(DateTimeFormatter.ofPattern(datePattern())),
            color = Color.White,
            style = MaterialTheme.typography.bodyLargeEmphasized.copy(shadow = style.shadow),
        )
    }
}

/** The day of the week, the day and the month, in the order of the language. */
@Composable
private fun datePattern(): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM") }
}

@StringRes
internal fun greetingAt(time: LocalDateTime): Int = when {
    time.monthValue == 1 && time.dayOfMonth <= 3 -> R.string.greeting_new_year
    time.hour in 5..11 -> R.string.greeting_morning
    time.hour in 12..17 -> R.string.greeting_afternoon
    time.hour in 18..22 -> R.string.greeting_evening
    else -> R.string.greeting_night
}

@Composable
private fun currentMinute(): State<LocalDateTime> = produceState(LocalDateTime.now()) {
    while (true) {
        value = LocalDateTime.now()
        delay((60 - value.second) * 1000L)
    }
}

/** The ways to what the browser keeps. */
@Composable
private fun Library(actions: HomeActions) = Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
    val labels = LocalLook.current.menuLabels
    mapOf(
        Command.Bookmarks to Screen.Bookmarks,
        Command.History to Screen.History,
        Command.Downloads to Screen.Downloads,
        Command.Passwords to Screen.Passwords,
    ).forEach { (command, screen) ->
        LabeledButton(
            stringResource(command.shortLabel),
            stringResource(command.label),
            labels,
            onClick = { actions.show(screen) },
            modifier = Modifier.weight(1f),
        ) { size -> BrowserIcon(command.icon, null, size) }
    }
}

@Composable
private fun SectionHeader(title: String, tag: String, onShowAll: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(end = 12.dp),
    verticalAlignment = Alignment.Bottom,
) {
    SectionTitle(title, Modifier.weight(1f))
    TextButton(onShowAll, Modifier.testTag(tag)) { Text(stringResource(R.string.action_show_all)) }
}

/** A page that the user was on or kept, in one line with its site below it. */
@Composable
fun PageRow(
    title: String,
    url: String,
    icons: Map<String, ByteArray>,
    modifier: Modifier = Modifier,
    detail: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val address = remember(url) { PageAddress(url) }
    Row(
        modifier.fillMaxWidth().combinedClickable(onLongClick = onLongClick, onClick = onClick)
            .heightIn(min = 60.dp).padding(start = 20.dp, end = if (trailing == null) 20.dp else 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SiteTile(address.host?.let(icons::get), address.host, 36.dp, Modifier.padding(end = 16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title.ifEmpty { address.site },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                detail ?: address.site,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

/** What people call a site: the part of its host that says whose it is. */
internal fun nameOf(url: String): String {
    val host = PageAddress(url).host ?: return PageAddress(url).site
    val parts = host.removePrefix("www.").split('.')
    // In "example.co.uk", the second part from the end says nothing yet.
    val name = parts.getOrNull(parts.size - 2)?.takeIf { it.length > 3 || parts.size < 3 } ?: parts.getOrNull(parts.size - 3) ?: host
    return name.replaceFirstChar(Char::titlecase)
}

private const val MAXIMUM_ROWS = 5
