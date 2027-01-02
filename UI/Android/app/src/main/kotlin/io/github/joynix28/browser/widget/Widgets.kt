package io.github.joynix28.browser.widget

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.text.format.Formatter
import android.widget.RemoteViews
import androidx.compose.foundation.layout.size
import androidx.core.net.toUri
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.MainActivity
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.Bookmark
import io.github.joynix28.browser.pages.PageAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import kotlin.reflect.KClass

// --- Buttons that take one cell

class NewTabWidget : ButtonWidget(R.drawable.ic_add, R.string.action_new_tab, MainActivity.ACTION_NEW_TAB)

class PrivateTabWidget : ButtonWidget(R.drawable.ic_private, R.string.tabs_private, MainActivity.ACTION_NEW_PRIVATE_TAB)

class SearchButtonWidget : ButtonWidget(R.drawable.ic_search, R.string.action_search, MainActivity.ACTION_SEARCH)

class VoiceButtonWidget : ButtonWidget(R.drawable.ic_mic, R.string.widget_speak, MainActivity.ACTION_SPEAK)

class BookmarksButtonWidget : ButtonWidget(R.drawable.ic_bookmarks, R.string.bookmarks, MainActivity.ACTION_SHOW_BOOKMARKS)

class HistoryButtonWidget : ButtonWidget(R.drawable.ic_history, R.string.history, MainActivity.ACTION_SHOW_HISTORY)

class DownloadsButtonWidget : ButtonWidget(R.drawable.ic_download, R.string.downloads, MainActivity.ACTION_SHOW_DOWNLOADS)

class PasswordsButtonWidget : ButtonWidget(R.drawable.ic_key, R.string.passwords, MainActivity.ACTION_SHOW_PASSWORDS)

class ProtectionButtonWidget : ButtonWidget(R.drawable.ic_shield, R.string.protection, MainActivity.ACTION_SHOW_PROTECTION)

class CopiedLinkWidget : ButtonWidget(R.drawable.ic_paste_search, R.string.widget_copied, MainActivity.ACTION_OPEN_COPIED)

/** How many tabs are open. A tap shows them. */
class TabsButtonWidget : ButtonWidget(R.drawable.ic_tab, R.string.tabs, MainActivity.ACTION_SHOW_TABS) {
    override suspend fun title(context: Context, browser: Browser): String {
        val count = browser.knownTabs().size
        return context.resources.getQuantityString(R.plurals.tabs_count, count, count)
    }
}

/** The page that the user was on last. */
class LastPageButtonWidget : ButtonWidget(R.drawable.ic_history, R.string.home_last_page, MainActivity.ACTION_SHOW_PAGE) {
    override suspend fun title(context: Context, browser: Browser): String =
        browser.database.history().latest(1).first().firstOrNull()?.let { PageAddress(it.url).site } ?: context.getString(R.string.home_last_page)

    override suspend fun intent(context: Context, browser: Browser): Intent? =
        browser.database.history().latest(1).first().firstOrNull()?.let { pageIntent(context, it.url) }
}

/** Another bookmark each time that the widget is made anew. */
class RandomBookmarkWidget : ButtonWidget(R.drawable.ic_dice, R.string.widget_random, MainActivity.ACTION_SHOW_BOOKMARKS) {
    private var bookmark: Bookmark? = null

    override suspend fun title(context: Context, browser: Browser): String {
        val chosen = browser.database.bookmarks().all().first().randomOrNull()
        bookmark = chosen
        return chosen?.title?.ifBlank { chosen.url } ?: context.getString(R.string.widget_nothing)
    }

    override suspend fun intent(context: Context, browser: Browser): Intent? = bookmark?.let { pageIntent(context, it.url) }
}

// --- Bars

class SearchWidget : BarWidget(emptyList())

class SearchAndVoiceWidget : BarWidget(listOf(BarButton.Voice))

class SearchAndPrivateWidget : BarWidget(listOf(BarButton.Private))

class FullSearchWidget : BarWidget(listOf(BarButton.Voice, BarButton.Private, BarButton.Bookmarks))

class PrivateSearchWidget : BarWidget(emptyList(), isPrivate = true, hint = R.string.widget_private_hint)

class ActionsWidget : ButtonsWidget(listOf(RowButton.NewTab, RowButton.PrivateTab, RowButton.Bookmarks, RowButton.Downloads))

class TabActionsWidget : ButtonsWidget(listOf(RowButton.NewTab, RowButton.PrivateTab, RowButton.Tabs))

class LibraryWidget : ButtonsWidget(listOf(RowButton.Bookmarks, RowButton.History, RowButton.Downloads, RowButton.Passwords))

/** The time and the day, above a field for an address. */
class ClockSearchWidget : BrowserWidget() {
    override suspend fun build(context: Context, browser: Browser) = RemoteViews(context.packageName, R.layout.widget_clock).apply {
        setOnClickPendingIntent(R.id.search, browserIntent(context, MainActivity.ACTION_SEARCH).pending(context))
        setOnClickPendingIntent(android.R.id.background, browserIntent(context, MainActivity.ACTION_SHOW_PAGE).pending(context))
    }
}

// --- Pages

class ShortcutsWidget : PagesWidget(R.string.home_shortcuts, isGrid = true) {
    override suspend fun pages(context: Context, browser: Browser) = browser.shortcuts.load().map { WidgetPage(it.title, it.url) }
}

class BookmarksWidget : PagesWidget(R.string.bookmarks, isGrid = true) {
    override suspend fun pages(context: Context, browser: Browser) = browser.database.bookmarks().all().first().map { WidgetPage(it.title, it.url) }
}

class BookmarkListWidget : PagesWidget(R.string.bookmarks, isGrid = false) {
    override suspend fun pages(context: Context, browser: Browser) = browser.database.bookmarks().all().first().map { WidgetPage(it.title, it.url) }
}

class HistoryWidget : PagesWidget(R.string.history, isGrid = false) {
    override suspend fun pages(context: Context, browser: Browser) =
        browser.database.history().latest(MAXIMUM_ENTRIES).first().map { WidgetPage(it.title, it.url) }
}

class FrequentPagesWidget : PagesWidget(R.string.widget_frequent, isGrid = true) {
    override suspend fun pages(context: Context, browser: Browser) =
        browser.database.history().mostVisited(MAXIMUM_ENTRIES).first().map { WidgetPage(it.title, it.url) }
}

class TabsWidget : PagesWidget(R.string.tabs, isGrid = false) {
    override suspend fun pages(context: Context, browser: Browser) =
        browser.knownTabs().filter { !it.isNewTab }.sortedByDescending { it.lastUsed }.map { tab ->
            WidgetPage(tab.title, tab.url, intent = Intent().setData(tab.url.toUri()).putExtra(MainActivity.EXTRA_TAB, tab.id))
        }
}

class DownloadsWidget : PagesWidget(R.string.downloads, isGrid = false) {
    override suspend fun pages(context: Context, browser: Browser) = browser.downloads.finished.first().map { download ->
        WidgetPage(
            download.fileName,
            download.url,
            detail = Formatter.formatShortFileSize(context, download.size),
            intent = Intent().setData("widget:downloads".toUri()),
        )
    }
}

private const val MAXIMUM_ENTRIES = 24

// --- Others

/** The page that the user was on last, as it was. */
class LastPageWidget : BrowserWidget() {
    override suspend fun build(context: Context, browser: Browser) = RemoteViews(context.packageName, R.layout.widget_page).apply {
        val tab = browser.knownTabs().filter { !it.isNewTab }.maxByOrNull { it.lastUsed }
        val picture = withContext(Dispatchers.IO) {
            val options = BitmapFactory.Options().apply { inSampleSize = PICTURE_SCALE }
            tab?.snapshot?.takeIf(File::exists)?.let { BitmapFactory.decodeFile(it.path, options) }
        }
        setImageViewBitmap(R.id.picture, picture)
        setTextViewText(R.id.title, tab?.title ?: context.getString(R.string.widget_nothing))
        setTextViewText(R.id.detail, tab?.address?.site.orEmpty())
        setOnClickPendingIntent(android.R.id.background, browserIntent(context, MainActivity.ACTION_SHOW_PAGE).pending(context))
    }

    private companion object {
        const val PICTURE_SCALE = 3
    }
}

/** How much the blocker kept away since the browser is there. */
class BlockedWidget : BrowserWidget() {
    override suspend fun build(context: Context, browser: Browser) = RemoteViews(context.packageName, R.layout.widget_number).apply {
        val count = browser.settingsRepository.blockedTotal.first()
        setTextViewText(R.id.number, NumberFormat.getIntegerInstance().format(count))
        setTextViewText(R.id.title, context.getString(R.string.widget_blocked_text))
        setOnClickPendingIntent(android.R.id.background, browserIntent(context, MainActivity.ACTION_SHOW_PROTECTION).pending(context))
    }
}

/** Has the widgets show what there is by now. */
class WidgetUpdater(private val context: Context, private val browser: Browser) {
    suspend fun follow() = coroutineScope {
        val database = browser.database
        follow(database.bookmarks().all(), BookmarksWidget::class, BookmarkListWidget::class, RandomBookmarkWidget::class)
        follow(database.history().latest(1), HistoryWidget::class, FrequentPagesWidget::class, LastPageButtonWidget::class)
        follow(browser.shortcuts.all, ShortcutsWidget::class)
        follow(browser.downloads.finished, DownloadsWidget::class)
        follow(browser.settingsRepository.blockedTotal, BlockedWidget::class)
        val tabs = browser.tabs.state.map { state -> state.regular.map { Triple(it.id, it.url, it.snapshotTime) } }
        follow(tabs, TabsWidget::class, TabsButtonWidget::class, LastPageWidget::class)
        // The ones that stay the same may still be from an earlier version of the browser.
        STEADY.forEach { BrowserWidget.update(context, it) }
    }

    @OptIn(FlowPreview::class)
    private fun <T> CoroutineScope.follow(flow: Flow<T>, vararg kinds: KClass<out BrowserWidget>) {
        launch {
            flow.distinctUntilChanged().debounce(DELAY_IN_MILLISECONDS).collect { kinds.forEach { BrowserWidget.update(context, it) } }
        }
    }

    private companion object {
        const val DELAY_IN_MILLISECONDS = 1500L
        val STEADY = listOf(
            NewTabWidget::class, PrivateTabWidget::class, SearchButtonWidget::class, VoiceButtonWidget::class,
            BookmarksButtonWidget::class, HistoryButtonWidget::class, DownloadsButtonWidget::class, PasswordsButtonWidget::class,
            ProtectionButtonWidget::class, CopiedLinkWidget::class, SearchWidget::class, SearchAndVoiceWidget::class,
            SearchAndPrivateWidget::class, FullSearchWidget::class, PrivateSearchWidget::class, ClockSearchWidget::class,
            ActionsWidget::class, TabActionsWidget::class, LibraryWidget::class,
        )
    }
}
