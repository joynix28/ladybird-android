// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** A page that is a list of choices, as most are. */
@Composable
fun ListPage(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, content: GroupedList.() -> Unit) =
    BrowserPage(title, onBack, modifier) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().testTag("list"),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 32.dp),
        ) { groups(content) }
    }

/** Rows in groups, as a part of a longer list. */
fun LazyListScope.groups(content: GroupedList.() -> Unit) = GroupedList(this).content()

/** Rows that belong together until the next title or gap. */
class GroupedList internal constructor(private val list: LazyListScope) {
    /** What the rows below it are about. */
    fun title(@StringRes text: Int) = list.item { SectionTitle(stringResource(text)) }

    /** Keeps the rows before it apart from those after it. */
    fun gap() = list.item { Separator() }

    fun item(key: Any? = null, content: @Composable () -> Unit) = list.item(key) { content() }

    fun <T> items(items: List<T>, key: ((T) -> Any)? = null, content: @Composable (T) -> Unit) = list.items(items, key) { content(it) }
}

/** What the rows below it are about. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier = modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 6.dp).semantics { heading() },
    style = MaterialTheme.typography.titleMedium,
)

/** A few words about the whole page. */
@Composable
fun PageNote(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** Keeps rows that belong together apart from the next ones. */
@Composable
fun Separator(modifier: Modifier = Modifier) =
    HorizontalDivider(modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

/** A line of a list. */
@Composable
fun ListRow(
    headlineContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    overlineContent: @Composable (() -> Unit)? = null,
    supportingContent: @Composable (() -> Unit)? = null,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) = ListItem(
    modifier = modifier,
    leadingContent = leadingContent,
    trailingContent = trailingContent,
    overlineContent = overlineContent,
    supportingContent = supportingContent,
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    content = headlineContent,
)

/** A line of a list with an icon, a title, and what is chosen for now below it. */
@Composable
fun ChoiceRow(
    title: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    detail: String? = null,
    isEnabled: Boolean = true,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(enabled = isEnabled, onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .alpha(if (isEnabled) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            icon != null -> BrowserIcon(icon, null, Modifier.padding(end = 20.dp).size(24.dp))
            leading != null -> Box(Modifier.padding(end = 16.dp)) { leading() }
        }
        RowText(title, detail, Modifier.weight(1f))
        if (trailing != null) Box(Modifier.padding(start = 12.dp)) { trailing() }
    }
}

@Composable
private fun RowText(title: String, detail: String?, modifier: Modifier) = Column(modifier) {
    Text(title, style = MaterialTheme.typography.bodyLarge)
    if (!detail.isNullOrEmpty()) {
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A line of a list that is on or off. */
@Composable
fun SwitchRow(
    title: String,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    detail: String? = null,
    isEnabled: Boolean = true,
    leading: @Composable (() -> Unit)? = null,
) = ChoiceRow(
    title = title,
    modifier = modifier.toggleable(isOn, enabled = isEnabled, role = Role.Switch, onValueChange = onChange),
    icon = icon,
    detail = detail,
    isEnabled = isEnabled,
    leading = leading,
    trailing = { Switch(checked = isOn, onCheckedChange = null, enabled = isEnabled) },
)

/** One of several choices, of which the user has one at a time. */
@Composable
fun RadioRow(
    title: String,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) = Row(
    modifier.fillMaxWidth()
        .selectable(isSelected, role = Role.RadioButton, onClick = onSelect)
        .heightIn(min = 56.dp)
        .padding(horizontal = 20.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (leading != null) Box(Modifier.padding(end = 16.dp)) { leading() }
    RowText(title, detail, Modifier.weight(1f))
    if (trailing != null) trailing()
    RadioButton(selected = isSelected, onClick = null, modifier = Modifier.padding(start = 12.dp))
}

/** Something that waits for the user, with what pressing it does. */
@Composable
fun NoticeRow(text: String, action: String, @DrawableRes icon: Int, tag: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp).testTag(tag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(20.dp),
) {
    BrowserIcon(icon, null)
    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    Text(action, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
}
