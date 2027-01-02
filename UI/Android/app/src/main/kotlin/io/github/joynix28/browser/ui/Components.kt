// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.get
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.Corners
import io.github.joynix28.browser.ui.theme.LocalLook
import io.github.joynix28.browser.ui.water.WaterState
import io.github.joynix28.browser.ui.water.dropOn

/** An icon that only goes along with the text next to it needs no [description]. */
@Composable
fun BrowserIcon(
    @DrawableRes icon: Int,
    description: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) = Icon(painterResource(icon), description, modifier, tint)

/** A page of the browser's own: a title that gets small as the page moves, and what there is below it. */
@Composable
fun BrowserPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val scrolling = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrolling.nestedScrollConnection),
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onBack, Modifier.testTag("back")) { BrowserIcon(R.drawable.ic_arrow_left, stringResource(R.string.action_back)) }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
                scrollBehavior = scrolling,
            )
        },
        floatingActionButton = floatingActionButton,
        snackbarHost = snackbarHost,
        bottomBar = bottomBar,
        containerColor = MaterialTheme.colorScheme.surface,
        content = content,
    )
}

/** The button for what the user most likely wants to do. */
@Composable
fun MainButton(onClick: () -> Unit, modifier: Modifier = Modifier, isEnabled: Boolean = true, content: @Composable RowScope.() -> Unit) = Button(
    onClick = onClick,
    modifier = modifier.heightIn(min = 50.dp),
    enabled = isEnabled,
    shape = MaterialTheme.shapes.medium,
    colors = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    ),
    content = content,
)

/** The button for what the user most likely wants to do, as a drop on the water. */
@Composable
fun DropButton(water: WaterState, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = CompositionLocalProvider(
    LocalContentColor provides Color.White,
    LocalTextStyle provides MaterialTheme.typography.titleMedium,
) {
    Row(
        modifier.heightIn(min = 54.dp).dropOn(water).clip(if (LocalLook.current.corners == Corners.Square) MaterialTheme.shapes.large else CircleShape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** The button for something else that the user can do. */
@Composable
fun OtherButton(onClick: () -> Unit, modifier: Modifier = Modifier, isEnabled: Boolean = true, content: @Composable RowScope.() -> Unit) = OutlinedButton(
    onClick = onClick,
    modifier = modifier.heightIn(min = 50.dp),
    enabled = isEnabled,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    content = content,
)

/** What there is to say where there is nothing to show. */
@Composable
fun EmptyPage(@DrawableRes icon: Int, title: String, text: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BrowserIcon(icon, null, Modifier.padding(bottom = 8.dp).size(32.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            text,
            modifier = Modifier.widthIn(max = 420.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The icon of a site, or the first letter of its name until there is one. */
@Composable
fun SiteIconImage(icon: ByteArray?, host: String?, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val bitmap = remember(icon) { icon?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
    if (bitmap != null) {
        Image(bitmap, null, modifier.size(size).clip(RoundedCornerShape(size / 6)), contentScale = ContentScale.Fit)
        return
    }
    val letter = host?.removePrefix("www.")?.firstOrNull { it.isLetterOrDigit() }?.uppercase()
    Box(
        modifier.size(size).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(size / 6)),
        contentAlignment = Alignment.Center,
    ) {
        if (letter != null) {
            Text(
                letter,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = with(LocalDensity.current) { (size * 0.55f).toSp() },
                    lineHeight = with(LocalDensity.current) { (size * 0.7f).toSp() },
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            BrowserIcon(R.drawable.ic_globe, null, Modifier.size(size * 0.7f), MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The icon of a site on a tile, or the first letter of its name until there is one. */
@Composable
fun SiteTile(icon: ByteArray?, host: String?, size: Dp, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainerHigh) {
    val bitmap = remember(icon) { icon?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
    Box(modifier.size(size).clip(tileShape(size)).background(color), contentAlignment = Alignment.Center) {
        val letter = host?.removePrefix("www.")?.firstOrNull { it.isLetterOrDigit() }?.uppercase()
        when {
            bitmap != null -> {
                val fills = remember(bitmap) { bitmap.fillsTile() }
                Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(if (fills) 1f else 0.58f), contentScale = ContentScale.Fit)
            }
            letter != null -> {
                val textSize = with(LocalDensity.current) { (size * 0.44f).toSp() }
                Text(letter, style = MaterialTheme.typography.titleLarge.copy(fontSize = textSize, lineHeight = textSize))
            }
            else -> BrowserIcon(R.drawable.ic_globe, null, Modifier.size(size * 0.5f), MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Whether an icon has a background of its own up to its edges, and is large enough to look good without one of ours. */
private fun Bitmap.fillsTile(): Boolean {
    if (width < LARGE_ICON || height < LARGE_ICON) return false
    val edge = width / 12
    return listOf(edge to height / 2, width - 1 - edge to height / 2, width / 2 to edge, width / 2 to height - 1 - edge).all { (x, y) -> Color(this[x, y]).alpha > 0.95f }
}

private const val LARGE_ICON = 48

/** The corners of a tile, which look alike on small and on large ones. */
@Composable
fun tileShape(size: Dp): Shape = when (LocalLook.current.corners) {
    Corners.Square -> RoundedCornerShape(size * 0.06f)
    Corners.Soft -> RoundedCornerShape(size * 0.24f)
    Corners.Round -> CircleShape
}

@Composable
fun BrowserSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onDismissRequest = onDismiss,
    modifier = Modifier.semantics { testTagsAsResourceId = true },
    sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp)),
    containerColor = MaterialTheme.colorScheme.surface,
    content = content,
)

/** A line for text, without anything around it. */
@Composable
fun PlainField(
    state: TextFieldState,
    hint: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        state = state,
        modifier = modifier.fillMaxWidth(),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        keyboardOptions = keyboardOptions,
        onKeyboardAction = { onDone() },
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(colors.primary),
        decorator = { field ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (state.text.isEmpty()) {
                    Text(
                        hint,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                field()
            }
        },
    )
}

/** A value between two others, which the user slides to. */
@Composable
fun ValueSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    label: String,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onDone: () -> Unit = {},
) {
    val state = remember(range) { SliderState(value, trackRange = range) }
    state.value = value
    Slider(
        state = state,
        onValueChange = onChange,
        modifier = modifier.semantics { contentDescription = label },
        onValueChangeFinished = onDone,
    )
}

/** A question with a text field, such as for a name. */
@Composable
fun TextDialog(
    title: String,
    label: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    initialText: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    isValid: (String) -> Boolean = { it.isNotBlank() },
) {
    var text by rememberSaveable { mutableStateOf(initialText) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                label = { Text(label) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text.trim()) }, enabled = isValid(text)) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
