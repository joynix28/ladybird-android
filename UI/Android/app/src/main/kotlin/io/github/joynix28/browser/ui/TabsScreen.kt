package io.github.joynix28.browser.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.tabs.Tab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** All open tabs, as small pictures of their pages. */
@Composable
fun TabsScreen(browser: Browser, showsPrivate: Boolean, onShowPrivate: (Boolean) -> Unit, onClose: () -> Unit) {
    val state by browser.tabs.state.collectAsStateWithLifecycle()
    val closed by browser.tabs.closed.collectAsStateWithLifecycle()
    val icons by browser.icons.collectAsStateWithLifecycle()
    val tabs = if (showsPrivate) state.private else state.regular
    val gridState = rememberLazyGridState()
    var isMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(showsPrivate) {
        val index = tabs.indexOfFirst { it.id == state.selectedId }
        if (index > 0) gridState.scrollToItem(index)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(end = 8.dp)) {
                        SegmentedButton(
                            selected = !showsPrivate,
                            onClick = { onShowPrivate(false) },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            label = { Text(stringResource(R.string.tabs_regular), maxLines = 1) },
                        )
                        SegmentedButton(
                            selected = showsPrivate,
                            onClick = { onShowPrivate(true) },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            label = { Text(stringResource(R.string.tabs_private), maxLines = 1) },
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        BrowserIcon(R.drawable.ic_arrow_back, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(onClick = { isMenuOpen = true }) {
                        BrowserIcon(R.drawable.ic_more, stringResource(R.string.action_menu))
                    }
                    DropdownMenu(isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.tabs_reopen)) },
                            leadingIcon = { BrowserIcon(R.drawable.ic_undo, null) },
                            enabled = closed.isNotEmpty(),
                            onClick = {
                                isMenuOpen = false
                                browser.tabs.reopenClosedTab()
                                onClose()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.tabs_close_all)) },
                            leadingIcon = { BrowserIcon(R.drawable.ic_clear_all, null) },
                            enabled = tabs.isNotEmpty(),
                            onClick = {
                                isMenuOpen = false
                                browser.tabs.closeAll(showsPrivate)
                            },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = {
                    Text(stringResource(if (showsPrivate) R.string.action_new_private_tab else R.string.action_new_tab))
                },
                icon = { BrowserIcon(R.drawable.ic_add, null) },
                onClick = {
                    browser.tabs.open(url = null, isPrivate = showsPrivate)
                    onClose()
                },
                modifier = Modifier.testTag("new_tab_button"),
            )
        },
    ) { padding ->
        if (tabs.isEmpty()) {
            EmptyPage(
                if (showsPrivate) R.drawable.ic_private else R.drawable.ic_tab,
                stringResource(if (showsPrivate) R.string.tabs_private_empty_title else R.string.tabs_empty_title),
                stringResource(if (showsPrivate) R.string.tabs_private_empty_text else R.string.tabs_empty_text),
                Modifier.padding(padding),
            )
            return@Scaffold
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            modifier = Modifier.fillMaxSize(),
            state = gridState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 96.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(tabs, key = Tab::id) { tab ->
                TabCard(
                    tab = tab,
                    icon = icons[tab.address.host],
                    isSelected = tab.id == state.selectedId,
                    onSelect = {
                        browser.tabs.select(tab.id)
                        onClose()
                    },
                    onClose = { browser.tabs.close(tab.id) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun TabCard(
    tab: Tab,
    icon: ByteArray?,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val swipeState = rememberSwipeToDismissBoxState()
    val closeLabel = stringResource(R.string.tabs_close, tab.title)
    LaunchedEffect(swipeState.currentValue) {
        if (swipeState.currentValue != SwipeToDismissBoxValue.Settled) onClose()
    }
    SwipeToDismissBox(state = swipeState, backgroundContent = {}, modifier = modifier) {
        Card(
            onClick = onSelect,
            modifier = Modifier.fillMaxWidth().semantics {
                selected = isSelected
                // A swipe is out of the reach of a screen reader.
                customActions = listOf(CustomAccessibilityAction(closeLabel) { onClose(); true })
            },
            shape = MaterialTheme.shapes.largeIncreased,
            colors = CardDefaults.cardColors(
                containerColor = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            ),
            border = if (isSelected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
        ) {
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                SiteIconImage(icon.takeUnless { tab.isPrivate }, tab.address.host, size = 18.dp)
                Text(
                    if (tab.isNewTab) stringResource(R.string.new_tab_title) else tab.title,
                    Modifier.weight(1f).padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = onClose) {
                    BrowserIcon(R.drawable.ic_close, closeLabel, Modifier.size(18.dp))
                }
            }
            Snapshot(tab.snapshot)
        }
    }
}

@Composable
private fun Snapshot(file: File?) {
    // NB: The file keeps its name when the page changes, so its time tells one picture from the next.
    val image by produceState<ImageBitmap?>(null, file, file?.lastModified()) {
        value = withContext(Dispatchers.IO) {
            file?.takeIf(File::isFile)?.let { picture ->
                BitmapFactory.decodeFile(picture.path, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()
            }
        }
    }
    val modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f)
    val picture = image
    if (picture != null) {
        Image(picture, null, modifier, alignment = Alignment.TopCenter, contentScale = ContentScale.Crop)
    } else {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerLow), contentAlignment = Alignment.Center) {
            BrowserIcon(R.drawable.ic_globe, null, Modifier.size(32.dp), MaterialTheme.colorScheme.outlineVariant)
        }
    }
}
