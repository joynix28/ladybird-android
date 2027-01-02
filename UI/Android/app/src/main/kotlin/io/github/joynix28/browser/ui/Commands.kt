// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.ButtonSize
import io.github.joynix28.browser.settings.Command
import io.github.joynix28.browser.settings.Labels
import io.github.joynix28.browser.ui.theme.LocalLook

/** What a button says of itself, in one short word. */
@get:StringRes
val Command.shortLabel: Int
    get() = when (this) {
        Command.Back -> R.string.action_back
        Command.Forward -> R.string.short_forward
        Command.Reload -> R.string.action_reload
        Command.Home -> R.string.action_home
        Command.NewTab -> R.string.short_new_tab
        Command.NewPrivateTab -> R.string.short_private
        Command.Tabs -> R.string.short_tabs
        Command.Menu -> R.string.action_menu
        Command.Share -> R.string.action_share
        Command.Bookmark -> R.string.bookmark_keep
        Command.Find -> R.string.tile_find
        Command.Reader -> R.string.tile_reader
        Command.Listen -> R.string.tile_listen
        Command.CopyText -> R.string.tile_copy
        Command.Desktop -> R.string.tile_desktop
        Command.Scan -> R.string.short_scan
        Command.AddShortcut -> R.string.short_add_shortcut
        Command.AddToHomeScreen -> R.string.short_add_to_home
        Command.Source -> R.string.short_source
        Command.Bookmarks -> R.string.bookmarks
        Command.History -> R.string.history
        Command.Downloads -> R.string.downloads_short
        Command.Passwords -> R.string.passwords_short
        Command.Extensions -> R.string.extensions
        Command.Settings -> R.string.settings
        Command.Quit -> R.string.action_quit
    }

/** What a button does, for whoever does not see it, and for where there is room. */
@get:StringRes
val Command.label: Int
    get() = when (this) {
        Command.Forward -> R.string.action_forward
        Command.NewTab -> R.string.action_new_tab
        Command.NewPrivateTab -> R.string.action_new_private_tab
        Command.Tabs -> R.string.tabs_all
        Command.Bookmark -> R.string.bookmark_add
        Command.Find -> R.string.action_find
        Command.Reader -> R.string.action_reader
        Command.Listen -> R.string.listen_to_page
        Command.CopyText -> R.string.copy_page
        Command.Desktop -> R.string.action_desktop_site
        Command.Scan -> R.string.action_scan
        Command.AddShortcut -> R.string.menu_add_shortcut
        Command.AddToHomeScreen -> R.string.add_to_home_screen
        Command.Source -> R.string.menu_source
        Command.Downloads -> R.string.downloads
        Command.Passwords -> R.string.passwords
        else -> shortLabel
    }

@get:DrawableRes
val Command.icon: Int
    get() = when (this) {
        Command.Back -> R.drawable.ic_arrow_left
        Command.Forward -> R.drawable.ic_arrow_right
        Command.Reload -> R.drawable.ic_refresh
        Command.Home -> R.drawable.ic_home
        Command.NewTab -> R.drawable.ic_add
        Command.NewPrivateTab -> R.drawable.ic_private
        Command.Tabs -> R.drawable.ic_tab
        Command.Menu -> R.drawable.ic_more
        Command.Share -> R.drawable.ic_share
        Command.Bookmark -> R.drawable.ic_bookmark
        Command.Find -> R.drawable.ic_find
        Command.Reader -> R.drawable.ic_reader
        Command.Listen -> R.drawable.ic_headphones
        Command.CopyText -> R.drawable.ic_copy_all
        Command.Desktop -> R.drawable.ic_desktop
        Command.Scan -> R.drawable.ic_scan
        Command.AddShortcut -> R.drawable.ic_bookmark_add
        Command.AddToHomeScreen -> R.drawable.ic_add_to_home
        Command.Source -> R.drawable.ic_script
        Command.Bookmarks -> R.drawable.ic_bookmarks
        Command.History -> R.drawable.ic_history
        Command.Downloads -> R.drawable.ic_download
        Command.Passwords -> R.drawable.ic_key
        Command.Extensions -> R.drawable.ic_extension
        Command.Settings -> R.drawable.ic_settings
        Command.Quit -> R.drawable.ic_quit
    }

/** Whether a button is about the page, which a new tab has none of. */
val Command.needsPage: Boolean
    get() = when (this) {
        Command.Back, Command.Forward, Command.Reload, Command.Share, Command.Bookmark, Command.Find, Command.Reader, Command.Listen,
        Command.CopyText, Command.Desktop, Command.AddShortcut, Command.AddToHomeScreen, Command.Source,
        -> true
        else -> false
    }

/** How large the icon of a button is, and how large what the finger has to hit. */
val ButtonSize.icon: Dp
    get() = when (this) {
        ButtonSize.Small -> 21.dp
        ButtonSize.Normal -> 24.dp
        ButtonSize.Large -> 30.dp
    }

val ButtonSize.target: Dp
    get() = when (this) {
        ButtonSize.Small -> 42.dp
        ButtonSize.Normal -> 48.dp
        ButtonSize.Large -> 60.dp
    }

/** A button that shows what the user wants to see of buttons: the icon, the name or both. */
@Composable
fun LabeledButton(
    name: String,
    description: String,
    labels: Labels,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: ButtonSize = LocalLook.current.buttonSize,
    isEnabled: Boolean = true,
    isOn: Boolean = false,
    icon: @Composable (Modifier) -> Unit,
) {
    val color = if (isOn) MaterialTheme.colorScheme.primary else LocalContentColor.current
    Column(
        modifier.clip(MaterialTheme.shapes.medium).clickable(enabled = isEnabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = isOn
            }
            .alpha(if (isEnabled) 1f else 0.34f).heightIn(min = size.target).widthIn(min = size.target)
            .padding(horizontal = 2.dp, vertical = if (labels == Labels.IconsAndNames) 8.dp else 0.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        CompositionLocalProvider(LocalContentColor provides color) {
            if (labels != Labels.Names) icon(Modifier.size(size.icon))
            if (labels != Labels.Icons) {
                val style = when (size) {
                    ButtonSize.Small -> MaterialTheme.typography.labelSmall
                    ButtonSize.Normal -> MaterialTheme.typography.labelMedium
                    ButtonSize.Large -> MaterialTheme.typography.labelLarge
                }
                Text(
                    name,
                    Modifier.clearAndSetSemantics {},
                    textAlign = TextAlign.Center,
                    maxLines = if (labels == Labels.Names) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    style = style,
                )
            }
        }
    }
}
