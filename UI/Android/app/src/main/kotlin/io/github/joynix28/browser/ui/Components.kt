package io.github.joynix28.browser.ui

import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.ui.theme.SmoothCornerShape

/** An icon that only goes along with the text next to it needs no [description]. */
@Composable
fun BrowserIcon(
    @DrawableRes icon: Int,
    description: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) = Icon(painterResource(icon), description, modifier, tint)

/** A page of the browser's own, whose title is large until the user scrolls, so that what matters is within reach. */
@Composable
fun BrowserPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        BrowserIcon(R.drawable.ic_arrow_back, stringResource(R.string.action_back))
                    }
                },
                actions = actions,
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = floatingActionButton,
        snackbarHost = snackbarHost,
        content = content,
    )
}

/** What there is to say where there is nothing to show. */
@Composable
fun EmptyPage(@DrawableRes icon: Int, title: String, text: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier
                .size(112.dp)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            BrowserIcon(icon, null, Modifier.size(48.dp), MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Text(title, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
        Text(
            text,
            modifier = Modifier.widthIn(max = 420.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** The icon of a site, or the first letter of its name until there is one. */
@Composable
fun SiteIconImage(icon: ByteArray?, host: String?, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val bitmap = remember(icon) { icon?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = modifier.size(size).clip(RoundedCornerShape(size / 5)),
            contentScale = ContentScale.Fit,
        )
        return
    }
    val letter = host?.removePrefix("www.")?.firstOrNull { it.isLetterOrDigit() }?.uppercase()
    Box(
        modifier = modifier.size(size).clip(RoundedCornerShape(size / 4))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (letter != null) {
            Text(
                letter,
                style = if (size > 32.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        } else {
            BrowserIcon(R.drawable.ic_globe, null, Modifier.size(size * 0.7f))
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp).semantics { heading() },
    style = MaterialTheme.typography.titleSmallEmphasized,
    color = MaterialTheme.colorScheme.primary,
)

/** Rows that belong together, with room between the groups, so that the eye finds them. */
@Composable
fun RowGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = MaterialTheme.shapes.extraLarge
    Column(
        modifier.padding(horizontal = 16.dp).fillMaxWidth().widthIn(max = 720.dp).clip(shape).background(cardColor)
            .padding(vertical = 4.dp),
        content = content,
    )
}

/** The icon of a site on a tile of its own, or a tile in a color of its own with its first letter. */
@Composable
fun SiteTile(icon: ByteArray?, host: String?, size: Dp, modifier: Modifier = Modifier, shape: Shape = SmoothCornerShape(size * 0.28f)) {
    val bitmap = remember(icon) { icon?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
    val isDark = MaterialTheme.colorScheme.isDark
    if (bitmap != null) {
        Box(
            modifier.size(size).background(if (isDark) Color(0xFF2A2D34) else Color.White, shape).lightEdge(shape).clip(shape),
            contentAlignment = Alignment.Center,
        ) { Image(bitmap, null, Modifier.size(size * 0.6f).clip(RoundedCornerShape(size * 0.08f)), contentScale = ContentScale.Fit) }
        return
    }
    val name = host?.removePrefix("www.").orEmpty()
    val letter = name.firstOrNull(Char::isLetterOrDigit)?.uppercase()
    // The same site has the same color everywhere.
    val hue = (name.fold(7) { sum, character -> sum * 31 + character.code }.mod(HUE_STEPS) * (360 / HUE_STEPS)).toFloat()
    val colors = listOf(Color.hsl(hue, 0.62f, if (isDark) 0.56f else 0.62f), Color.hsl((hue + 18) % 360, 0.66f, if (isDark) 0.4f else 0.46f))
    Box(modifier.size(size).background(Brush.verticalGradient(colors), shape).clip(shape), contentAlignment = Alignment.Center) {
        if (letter == null) {
            BrowserIcon(R.drawable.ic_globe, null, Modifier.size(size * 0.5f), Color.White)
        } else {
            Text(
                letter,
                color = Color.White,
                style = MaterialTheme.typography.titleLargeEmphasized.copy(
                    fontSize = with(LocalDensity.current) { (size * 0.46f).toSp() },
                ),
            )
        }
    }
}

private const val HUE_STEPS = 18

@Composable
fun BrowserSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onDismissRequest = onDismiss,
    modifier = Modifier.semantics { testTagsAsResourceId = true },
    sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    content = content,
)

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
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    content = headlineContent,
)
