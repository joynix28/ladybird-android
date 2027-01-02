package io.github.joynix28.browser.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.Tone

/** What a row lies on: a card in a group, or else whatever the row is in. */
private val LocalRowColor = compositionLocalOf { Color.Transparent }

/** What a row of one's own is to lie on, as the others do. */
val rowColor: Color
    @Composable get() = LocalRowColor.current

/** The color of cards, which stand out from the page that they are on. */
val cardColor: Color
    @Composable get() {
        val colors = MaterialTheme.colorScheme
        return if (colors.surface.luminance() > 0.5f) colors.surfaceContainerLowest else colors.surfaceContainerLow
    }

/** The form of one of several cards that belong together: round on the outside, and nearly straight where the next one is. */
@Composable
fun groupShape(index: Int, count: Int): CornerBasedShape {
    val outside = MaterialTheme.shapes.large.topStart
    val inside = RoundedCornerShape(6.dp).topStart
    val top = if (index == 0) outside else inside
    val bottom = if (index == count - 1) outside else inside
    return RoundedCornerShape(top, top, bottom, bottom)
}

/** A page that is a list of choices, as most are. Those that belong together are in one group of cards. */
@Composable
fun ListPage(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, content: GroupedList.() -> Unit) =
    BrowserPage(title, onBack, modifier) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().testTag("list"),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + 32.dp),
        ) { groups(content) }
    }

/** Rows in groups, as a part of a longer list. */
fun LazyListScope.groups(content: GroupedList.() -> Unit) = GroupedList(this).apply(content).end()

/** Puts rows that come one after the other into a group, until the next title or gap. */
class GroupedList internal constructor(private val list: LazyListScope) {
    private class Entry(val key: Any?, val content: @Composable () -> Unit)

    private val entries = mutableListOf<Entry>()

    /** What the rows below it are about. */
    fun title(@StringRes text: Int) {
        end()
        list.item { SectionTitle(stringResource(text)) }
    }

    /** Ends a group. */
    fun gap() {
        end()
        list.item { Spacer(Modifier.height(16.dp)) }
    }

    fun item(key: Any? = null, content: @Composable () -> Unit) {
        entries += Entry(key, content)
    }

    fun <T> items(items: List<T>, key: ((T) -> Any)? = null, content: @Composable (T) -> Unit) {
        items.mapTo(entries) { item -> Entry(key?.invoke(item)) { content(item) } }
    }

    /** Something that is on no card. */
    fun free(key: Any? = null, content: @Composable () -> Unit) {
        end()
        list.item(key) { content() }
    }

    internal fun end() {
        val group = entries.toList()
        entries.clear()
        group.forEachIndexed { index, entry ->
            list.item(entry.key) { RowCard(index, group.size, entry.content) }
        }
    }
}

@Composable
private fun RowCard(index: Int, count: Int, content: @Composable () -> Unit) {
    val color = cardColor
    Box(
        Modifier.padding(start = 16.dp, end = 16.dp, bottom = if (index == count - 1) 0.dp else 2.dp).fillMaxWidth()
            .clip(groupShape(index, count)).background(color),
    ) { CompositionLocalProvider(LocalRowColor provides Color.Transparent, content) }
}

/** Rows that belong together, outside of a list. */
@Composable
fun RowGroup(modifier: Modifier = Modifier, color: Color = cardColor, content: @Composable ColumnScope.() -> Unit) =
    CompositionLocalProvider(LocalRowColor provides color) {
        Column(
            modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(MaterialTheme.shapes.large),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content,
        )
    }

/** What the rows below it are about. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier = modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 22.dp, bottom = 8.dp).semantics { heading() },
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
)

/** Keeps rows that belong together apart from the next ones. */
@Composable
fun Separator(modifier: Modifier = Modifier) =
    HorizontalDivider(modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

/** An icon on a stone of the color of what it is about. */
@Composable
fun StoneIcon(@DrawableRes icon: Int, tone: Tone, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val (back, front) = tone.stoneColors()
    Box(modifier.size(size).background(back, StoneShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(size * 0.56f), front)
    }
}

/** The color of a stone, and that of what is on it. */
@Composable
fun Tone.stoneColors(): Pair<Color, Color> {
    val isLight = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    return remember(this, isLight) {
        fun shade(chroma: Float, lightness: Float) = Color(ColorUtils.M3HCTToColor(hue, chroma, lightness))
        if (isLight) shade(26f, 89f) to shade(54f, 32f) else shade(30f, 27f) to shade(34f, 84f)
    }
}

/** A stone that the water made round, though not on all sides alike. */
val StoneShape = RoundedCornerShape(topStartPercent = 44, topEndPercent = 34, bottomEndPercent = 46, bottomStartPercent = 36)

/** A line of a list, which has the color of what the list is on. */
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
    colors = ListItemDefaults.colors(containerColor = LocalRowColor.current),
    content = headlineContent,
)

/** A line of a list with an icon, a title, and what is chosen for now below it. */
@Composable
fun ChoiceRow(
    title: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    tone: Tone? = null,
    detail: String? = null,
    isEnabled: Boolean = true,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier.background(LocalRowColor.current).then(modifier).fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(enabled = isEnabled, onClick = onClick) else Modifier)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 9.dp)
            .alpha(if (isEnabled) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            icon != null && tone != null -> StoneIcon(icon, tone, Modifier.padding(end = 14.dp))
            icon != null -> BrowserIcon(icon, null, Modifier.padding(end = 18.dp).size(24.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            leading != null -> Box(Modifier.padding(end = 14.dp)) { leading() }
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
    tone: Tone? = null,
    detail: String? = null,
    isEnabled: Boolean = true,
    leading: @Composable (() -> Unit)? = null,
) = ChoiceRow(
    title = title,
    modifier = modifier.toggleable(isOn, enabled = isEnabled, role = Role.Switch, onValueChange = onChange),
    icon = icon,
    tone = tone,
    detail = detail,
    isEnabled = isEnabled,
    leading = leading,
    trailing = {
        Switch(
            checked = isOn,
            onCheckedChange = null,
            enabled = isEnabled,
            thumbContent = if (isOn) {
                { BrowserIcon(R.drawable.ic_check, null, Modifier.size(SwitchDefaults.IconSize), MaterialTheme.colorScheme.primary) }
            } else {
                null
            },
        )
    },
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
    Modifier.background(if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else LocalRowColor.current)
        .then(modifier).fillMaxWidth()
        .selectable(isSelected, role = Role.RadioButton, onClick = onSelect)
        .heightIn(min = 60.dp)
        .padding(horizontal = 16.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (leading != null) Box(Modifier.padding(end = 14.dp)) { leading() }
    RowText(title, detail, Modifier.weight(1f))
    if (trailing != null) trailing()
    RadioButton(selected = isSelected, onClick = null, modifier = Modifier.padding(start = 12.dp))
}
