// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.core.graphics.scale
import androidx.core.net.toUri
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.BrowserApplication
import io.github.joynix28.browser.MainActivity
import io.github.joynix28.browser.R
import io.github.joynix28.browser.pages.PageAddress
import kotlinx.coroutines.launch
import kotlin.reflect.KClass

/**
 * A widget of the browser.
 *
 * NB: These are made with what the system itself has for it. A library that draws widgets needs a service of its own to run
 *     first, and until it does, the widget only says that it loads.
 */
abstract class BrowserWidget : AppWidgetProvider() {
    protected class Content(val views: RemoteViews)

    /** What the widget shows by now. */
    protected abstract suspend fun build(context: Context, browser: Browser): RemoteViews

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        val browser = (context.applicationContext as BrowserApplication).browser
        browser.scope.launch {
            try {
                manager.updateAppWidget(ids, build(context, browser))
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** Has all widgets of a kind that are on the home screen show what there is by now. */
        fun update(context: Context, kind: KClass<out BrowserWidget>) {
            val component = ComponentName(context, kind.java)
            val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(component)
            if (ids.isEmpty()) return
            context.sendBroadcast(
                Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setComponent(component).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }
    }
}

/** Opens the browser for one of the things that `MainActivity` knows, or at a page. */
internal fun browserIntent(context: Context, action: String, isPrivate: Boolean = false): Intent =
    Intent(context, MainActivity::class.java).setAction(action).setData("widget:$action/$isPrivate".toUri())
        .putExtra(MainActivity.EXTRA_IS_PRIVATE, isPrivate)

internal fun pageIntent(context: Context, url: String): Intent =
    Intent(Intent.ACTION_VIEW, url.toUri(), context, MainActivity::class.java)

internal fun Intent.pending(context: Context): PendingIntent =
    PendingIntent.getActivity(context, 0, this, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

/** One button, which takes one cell of the home screen. */
abstract class ButtonWidget(
    @param:DrawableRes private val icon: Int,
    @param:StringRes private val title: Int,
    private val action: String,
    private val isPrivate: Boolean = false,
) : BrowserWidget() {
    /** What is below the icon, if it is not always the same. */
    protected open suspend fun title(context: Context, browser: Browser): String = context.getString(title)

    /** What a tap does, or null if there is nothing to do. */
    protected open suspend fun intent(context: Context, browser: Browser): Intent? = browserIntent(context, action, isPrivate)

    override suspend fun build(context: Context, browser: Browser) = RemoteViews(context.packageName, R.layout.widget_button).apply {
        setImageViewResource(R.id.icon, icon)
        setTextViewText(R.id.title, title(context, browser))
        val intent = intent(context, browser) ?: browserIntent(context, MainActivity.ACTION_SHOW_PAGE)
        setOnClickPendingIntent(android.R.id.background, intent.pending(context))
    }
}

/** A field that leads to where the user types an address, with buttons next to it. */
abstract class BarWidget(
    private val buttons: List<BarButton>,
    private val isPrivate: Boolean = false,
    @param:StringRes private val hint: Int = R.string.address_hint,
) : BrowserWidget() {
    enum class BarButton(@param:DrawableRes val icon: Int, @param:StringRes val label: Int, val action: String, val isPrivate: Boolean = false) {
        Voice(R.drawable.ic_mic, R.string.widget_speak, MainActivity.ACTION_SPEAK),
        Private(R.drawable.ic_private, R.string.action_new_private_tab, MainActivity.ACTION_SEARCH, isPrivate = true),
        Bookmarks(R.drawable.ic_bookmarks, R.string.bookmarks, MainActivity.ACTION_SHOW_BOOKMARKS),
    }

    override suspend fun build(context: Context, browser: Browser) = RemoteViews(context.packageName, R.layout.widget_bar).apply {
        setImageViewResource(R.id.icon, if (isPrivate) R.drawable.ic_private else R.drawable.ic_search)
        setTextViewText(R.id.title, context.getString(hint))
        setOnClickPendingIntent(android.R.id.background, browserIntent(context, MainActivity.ACTION_SEARCH, isPrivate).pending(context))
        removeAllViews(R.id.buttons)
        buttons.forEach { button ->
            val view = RemoteViews(context.packageName, R.layout.widget_bar_button)
            view.setImageViewResource(R.id.button, button.icon)
            view.setContentDescription(R.id.button, context.getString(button.label))
            view.setOnClickPendingIntent(R.id.button, browserIntent(context, button.action, button.isPrivate).pending(context))
            addView(R.id.buttons, view)
        }
    }
}

/** Buttons in a row. */
abstract class ButtonsWidget(private val buttons: List<RowButton>) : BrowserWidget() {
    enum class RowButton(@param:DrawableRes val icon: Int, @param:StringRes val label: Int, val action: String) {
        NewTab(R.drawable.ic_add, R.string.action_new_tab, MainActivity.ACTION_NEW_TAB),
        PrivateTab(R.drawable.ic_private, R.string.action_new_private_tab, MainActivity.ACTION_NEW_PRIVATE_TAB),
        Tabs(R.drawable.ic_tab, R.string.tabs, MainActivity.ACTION_SHOW_TABS),
        Search(R.drawable.ic_search, R.string.address_hint, MainActivity.ACTION_SEARCH),
        Bookmarks(R.drawable.ic_bookmarks, R.string.bookmarks, MainActivity.ACTION_SHOW_BOOKMARKS),
        History(R.drawable.ic_history, R.string.history, MainActivity.ACTION_SHOW_HISTORY),
        Downloads(R.drawable.ic_download, R.string.downloads, MainActivity.ACTION_SHOW_DOWNLOADS),
        Passwords(R.drawable.ic_key, R.string.passwords, MainActivity.ACTION_SHOW_PASSWORDS),
    }

    override suspend fun build(context: Context, browser: Browser) = RemoteViews(context.packageName, R.layout.widget_buttons).apply {
        removeAllViews(android.R.id.background)
        buttons.forEach { button ->
            val view = RemoteViews(context.packageName, R.layout.widget_buttons_item)
            view.setImageViewResource(R.id.icon, button.icon)
            view.setContentDescription(R.id.icon, context.getString(button.label))
            view.setOnClickPendingIntent(R.id.item, browserIntent(context, button.action).pending(context))
            addView(android.R.id.background, view)
        }
    }
}

/** One page in a list or a grid. */
class WidgetPage(val title: String, val url: String, val detail: String? = null, val icon: ByteArray? = null, val intent: Intent? = null)

/** Pages in a list or a grid. */
abstract class PagesWidget(@param:StringRes private val title: Int, private val isGrid: Boolean) : BrowserWidget() {
    protected abstract suspend fun pages(context: Context, browser: Browser): List<WidgetPage>

    override suspend fun build(context: Context, browser: Browser): RemoteViews {
        val pages = pages(context, browser).take(MAXIMUM_PAGES)
        val icons = browser.database.icons()
        val layout = if (isGrid) R.layout.widget_grid else R.layout.widget_list
        return RemoteViews(context.packageName, layout).apply {
            setTextViewText(R.id.title, context.getString(title))
            setOnClickPendingIntent(R.id.search, browserIntent(context, MainActivity.ACTION_SEARCH).pending(context))
            setOnClickPendingIntent(R.id.title, browserIntent(context, MainActivity.ACTION_SHOW_PAGE).pending(context))
            setTextViewText(R.id.empty, context.getString(R.string.widget_nothing))
            setViewVisibility(R.id.empty, if (pages.isEmpty()) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.items, if (pages.isEmpty()) View.GONE else View.VISIBLE)
            // NB: The system fills in the address of the page that the user taps, so it has to be able to change this.
            val template = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW)
            setPendingIntentTemplate(
                R.id.items,
                PendingIntent.getActivity(context, 1, template, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
            pages.forEachIndexed { index, page ->
                val host = PageAddress(page.url).host
                items.addItem(index.toLong(), item(context, page, host?.let { icons.find(it) }))
            }
            setRemoteAdapter(R.id.items, items.build())
        }
    }

    private fun item(context: Context, page: WidgetPage, icon: ByteArray?) =
        RemoteViews(context.packageName, if (isGrid) R.layout.widget_grid_item else R.layout.widget_list_item).apply {
            val bitmap = icon?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.scaledDown()
            if (bitmap != null) setImageViewBitmap(R.id.icon, bitmap) else setImageViewResource(R.id.icon, R.drawable.ic_globe)
            setTextViewText(R.id.title, page.title.ifBlank { PageAddress(page.url).site })
            if (!isGrid) setTextViewText(R.id.detail, page.detail ?: PageAddress(page.url).site)
            setOnClickFillInIntent(R.id.item, page.intent ?: Intent().setData(page.url.toUri()))
        }

    /** What all pictures of a widget may take is limited. */
    private fun Bitmap.scaledDown(): Bitmap =
        if (maxOf(width, height) <= MAXIMUM_ICON_SIDE) this else scale(MAXIMUM_ICON_SIDE, MAXIMUM_ICON_SIDE)

    private companion object {
        const val MAXIMUM_PAGES = 24
        const val MAXIMUM_ICON_SIDE = 72
    }
}
