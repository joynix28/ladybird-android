package io.github.joynix28.browser.widget

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.GridCells
import androidx.glance.appwidget.lazy.LazyVerticalGrid
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import io.github.joynix28.browser.BrowserApplication
import io.github.joynix28.browser.MainActivity
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.Bookmark
import io.github.joynix28.browser.pages.PageAddress
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

private fun browserIntent(context: Context, action: String) = Intent(context, MainActivity::class.java).setAction(action)

private fun openIntent(context: Context, url: String) =
    Intent(Intent.ACTION_VIEW, url.toUri(), context, MainActivity::class.java)

@Composable
private fun WidgetIcon(icon: Int, description: Int?, modifier: GlanceModifier = GlanceModifier) = Image(
    provider = ImageProvider(icon),
    contentDescription = description?.let(LocalContext.current::getString),
    modifier = modifier.size(24.dp),
    colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
)

/** The address bar on the home screen. */
class SearchWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(110.dp, 40.dp), DpSize(220.dp, 40.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent { GlanceTheme { Content() } }

    @Composable
    private fun Content() {
        val context = LocalContext.current
        Row(
            GlanceModifier.fillMaxWidth().height(56.dp).appWidgetBackground().background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(28.dp).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                GlanceModifier.defaultWeight().height(56.dp)
                    .clickable(actionStartActivity(browserIntent(context, MainActivity.ACTION_SEARCH))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WidgetIcon(R.drawable.ic_search, null)
                Spacer(GlanceModifier.width(12.dp))
                Text(
                    context.getString(R.string.address_hint),
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 16.sp),
                    maxLines = 1,
                )
            }
            if (LocalSize.current.width >= 220.dp) {
                val privateSearch = browserIntent(context, MainActivity.ACTION_SEARCH).putExtra(MainActivity.EXTRA_IS_PRIVATE, true)
                Box(
                    GlanceModifier.size(48.dp).clickable(actionStartActivity(privateSearch.setData("widget:private".toUri()))),
                    contentAlignment = Alignment.Center,
                ) { WidgetIcon(R.drawable.ic_private, R.string.action_new_private_tab) }
            }
        }
    }
}

/** The bookmarks on the home screen, with the icons of their sites. */
class BookmarksWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val database = (context.applicationContext as BrowserApplication).browser.database
        provideContent {
            val bookmarks by remember { database.bookmarks().all() }.collectAsState(emptyList())
            val icons by remember { database.icons().all() }.collectAsState(emptyList())
            GlanceTheme { Content(bookmarks, icons.associate { it.host to it.png }) }
        }
    }

    @Composable
    private fun Content(bookmarks: List<Bookmark>, icons: Map<String, ByteArray>) {
        val context = LocalContext.current
        Column(
            GlanceModifier.fillMaxSize().appWidgetBackground().background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(28.dp).padding(horizontal = 12.dp),
        ) {
            Row(GlanceModifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    context.getString(R.string.bookmarks),
                    GlanceModifier.defaultWeight(),
                    TextStyle(GlanceTheme.colors.onSurface, 16.sp, FontWeight.Bold),
                )
                Box(
                    GlanceModifier.size(48.dp).clickable(actionStartActivity(browserIntent(context, MainActivity.ACTION_SEARCH))),
                    contentAlignment = Alignment.Center,
                ) { WidgetIcon(R.drawable.ic_search, R.string.address_hint) }
            }
            if (bookmarks.isEmpty()) {
                Text(
                    context.getString(R.string.bookmarks_empty_text),
                    GlanceModifier.padding(4.dp),
                    TextStyle(GlanceTheme.colors.onSurfaceVariant, 14.sp),
                )
                return@Column
            }
            val columns = (LocalSize.current.width.value / 72).toInt().coerceIn(2, 5)
            LazyVerticalGrid(GridCells.Fixed(columns), GlanceModifier.fillMaxSize()) {
                items(bookmarks.take(MAXIMUM_BOOKMARKS), itemId = Bookmark::id) { bookmark ->
                    BookmarkItem(bookmark, icons[PageAddress(bookmark.url).host])
                }
            }
        }
    }

    @Composable
    private fun BookmarkItem(bookmark: Bookmark, icon: ByteArray?) {
        val context = LocalContext.current
        Column(
            GlanceModifier.fillMaxWidth().padding(4.dp).clickable(actionStartActivity(openIntent(context, bookmark.url))),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                GlanceModifier.size(44.dp).background(GlanceTheme.colors.secondaryContainer).cornerRadius(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                val bitmap = icon?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                if (bitmap != null) {
                    Image(ImageProvider(bitmap), null, GlanceModifier.size(24.dp))
                } else {
                    WidgetIcon(R.drawable.ic_globe, null)
                }
            }
            Text(
                bookmark.title.ifBlank { PageAddress(bookmark.url).site },
                style = TextStyle(GlanceTheme.colors.onSurface, 12.sp, textAlign = TextAlign.Center),
                maxLines = 1,
            )
        }
    }

    private companion object {
        const val MAXIMUM_BOOKMARKS = 20
    }
}

/** Buttons for a new tab and for a private one. */
class ActionsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent { GlanceTheme { Content() } }

    @Composable
    private fun Content() {
        val actions = listOf(
            Triple(R.drawable.ic_add, R.string.action_new_tab, MainActivity.ACTION_NEW_TAB),
            Triple(R.drawable.ic_private, R.string.action_new_private_tab, MainActivity.ACTION_NEW_PRIVATE_TAB),
            Triple(R.drawable.ic_bookmarks, R.string.bookmarks, MainActivity.ACTION_SHOW_BOOKMARKS),
            Triple(R.drawable.ic_download, R.string.downloads, MainActivity.ACTION_SHOW_DOWNLOADS),
        )
        val isWide = LocalSize.current.width > LocalSize.current.height * 2
        Column(
            GlanceModifier.fillMaxSize().appWidgetBackground().background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(28.dp).padding(8.dp),
        ) {
            val rows = if (isWide) listOf(actions) else actions.chunked(2)
            rows.forEach { row ->
                Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                    row.forEach { (icon, label, action) -> ActionButton(icon, label, action, GlanceModifier.defaultWeight()) }
                }
            }
        }
    }

    @Composable
    private fun ActionButton(icon: Int, label: Int, action: String, modifier: GlanceModifier) = Box(
        modifier.fillMaxSize().padding(4.dp),
    ) {
        Box(
            GlanceModifier.fillMaxSize().background(GlanceTheme.colors.secondaryContainer).cornerRadius(20.dp)
                .clickable(actionStartActivity(browserIntent(LocalContext.current, action))),
            contentAlignment = Alignment.Center,
        ) { WidgetIcon(icon, label) }
    }
}

class SearchWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = SearchWidget()
}

class BookmarksWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = BookmarksWidget()
}

class ActionsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = ActionsWidget()
}

/** Has the widget show the bookmarks as they are by now. */
class WidgetUpdater(private val context: Context) {
    @OptIn(FlowPreview::class)
    suspend fun follow(bookmarks: Flow<List<Bookmark>>) =
        bookmarks.distinctUntilChanged().debounce(DELAY_IN_MILLISECONDS).collect { BookmarksWidget().updateAll(context) }

    private companion object {
        const val DELAY_IN_MILLISECONDS = 1000L
    }
}
