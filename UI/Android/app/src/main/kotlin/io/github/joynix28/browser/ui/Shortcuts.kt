// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import io.github.joynix28.browser.data.HistoryEntry
import io.github.joynix28.browser.home.Shortcut
import io.github.joynix28.browser.pages.AddressInput
import io.github.joynix28.browser.pages.PageAddress
import io.github.joynix28.browser.settings.ButtonSize
import io.github.joynix28.browser.settings.HomeLook
import io.github.joynix28.browser.settings.Tone
import kotlinx.serialization.json.add

/** A site in the grid: one that the user put there, or one that the user goes to often. */
private data class Tile(val shortcut: Shortcut, val isOwn: Boolean)

@Composable
fun Shortcuts(home: HomeLook, own: List<Shortcut>, visited: List<HistoryEntry>, icons: Map<String, ByteArray>, actions: HomeActions) {
    val others = visited.filter { entry -> own.none { it.url == entry.url } }.take((MAXIMUM_SHORTCUTS - 1 - own.size).coerceAtLeast(0))
    val tiles = own.map { Tile(it, isOwn = true) } + others.map { Tile(Shortcut(nameOf(it.url), it.url), isOwn = false) }
    var isAdding by rememberSaveable { mutableStateOf(false) }
    var changed by remember { mutableStateOf<Shortcut?>(null) }
    val size = home.siteSize.tile
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
        val columns = (maxWidth / (size + 20.dp)).toInt().coerceIn(3, 9)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (tiles + null).chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { tile ->
                        Box(Modifier.weight(1f)) {
                            if (tile == null) {
                                AddCell(size, home.showsSiteNames) { isAdding = true }
                            } else {
                                ShortcutTile(tile, size, home.showsSiteNames, own, icons, actions) { changed = tile.shortcut }
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    if (isAdding) {
        ShortcutDialog(null, icons, onDismiss = { isAdding = false }) { shortcut ->
            actions.add(shortcut)
            isAdding = false
        }
    }
    changed?.let { shortcut ->
        ShortcutDialog(shortcut, icons, onDismiss = { changed = null }) { other ->
            actions.replace(shortcut, other)
            changed = null
        }
    }
}

@Composable
private fun AddCell(size: Dp, showsName: Boolean, onAdd: () -> Unit) =
    ShortcutCell(stringResource(R.string.home_add), showsName, onClick = onAdd, tag = "home_add") {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) { BrowserIcon(R.drawable.ic_add, null) }
    }

/** How large the stone of a site is. */
private val ButtonSize.tile: Dp
    get() = when (this) {
        ButtonSize.Small -> 44.dp
        ButtonSize.Normal -> 54.dp
        ButtonSize.Large -> 70.dp
    }

/** The stone of a shortcut, with the sign that the user gave it or else the icon of its site. */
@Composable
fun ShortcutStone(shortcut: Shortcut, icons: Map<String, ByteArray>, size: Dp, modifier: Modifier = Modifier) {
    val host = PageAddress(shortcut.url).host
    if (shortcut.sign.isBlank()) return SiteTile(host?.let(icons::get), host, size, modifier)
    Box(modifier.size(size).clip(tileShape(size)).background(shortcut.tone.color()), contentAlignment = Alignment.Center) {
        val textSize = with(LocalDensity.current) { (size * 0.44f).toSp() }
        Text(shortcut.sign, color = Color.White, maxLines = 1, style = MaterialTheme.typography.titleLargeEmphasized.copy(fontSize = textSize, lineHeight = textSize))
    }
}

@Composable
private fun ShortcutTile(tile: Tile, size: Dp, showsName: Boolean, own: List<Shortcut>, icons: Map<String, ByteArray>, actions: HomeActions, onChange: () -> Unit) {
    var hasMenu by remember { mutableStateOf(false) }
    val shortcut = tile.shortcut
    Box {
        ShortcutCell(shortcut.title, showsName, onClick = { actions.open(shortcut.url) }, onLongClick = { hasMenu = true }, tag = "home_shortcut") {
            ShortcutStone(shortcut, icons, size)
        }
        DropdownMenu(hasMenu, onDismissRequest = { hasMenu = false }) {
            @Composable
            fun item(text: Int, action: () -> Unit) = DropdownMenuItem(
                text = { Text(stringResource(text)) },
                onClick = {
                    hasMenu = false
                    action()
                },
            )
            item(R.string.menu_open_in_new_tab) { actions.openInNewTab(shortcut.url) }
            if (tile.isOwn) {
                item(R.string.home_change, onChange)
                if (own.firstOrNull() != shortcut) item(R.string.home_move_before) { actions.move(shortcut, -1) }
                if (own.lastOrNull() != shortcut) item(R.string.home_move_after) { actions.move(shortcut, 1) }
                item(R.string.home_remove) { actions.remove(shortcut) }
            } else {
                item(R.string.home_keep) { actions.add(shortcut) }
            }
        }
    }
}

@Composable
private fun ShortcutCell(
    title: String,
    showsName: Boolean,
    onClick: () -> Unit,
    tag: String,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) = Column(
    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).combinedClickable(onLongClick = onLongClick, onClick = onClick)
        .semantics { if (!showsName) contentDescription = title }.padding(vertical = 8.dp).testTag(tag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
) {
    content()
    if (showsName) {
        Text(
            title,
            Modifier.padding(horizontal = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Has the user say where a shortcut leads to, what it is called, and what is on its stone. */
@Composable
private fun ShortcutDialog(shortcut: Shortcut?, icons: Map<String, ByteArray>, onDismiss: () -> Unit, onSave: (Shortcut) -> Unit) {
    var name by rememberSaveable { mutableStateOf(shortcut?.title.orEmpty()) }
    var address by rememberSaveable { mutableStateOf(shortcut?.url.orEmpty()) }
    var sign by rememberSaveable { mutableStateOf(shortcut?.sign.orEmpty()) }
    var tone by rememberSaveable { mutableStateOf(shortcut?.tone ?: Tone.Lagoon) }
    val url = (AddressInput.parse(address) as? AddressInput.Address)?.url
    val result = url?.let { Shortcut(name.trim().ifEmpty { nameOf(it) }, it, sign.trim(), tone) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { ShortcutStone(result ?: Shortcut("", "", sign, tone), icons, ButtonSize.Normal.tile) },
        title = { Text(stringResource(if (shortcut == null) R.string.home_add_title else R.string.home_change)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    address,
                    { address = it },
                    Modifier.fillMaxWidth().testTag("shortcut_address"),
                    label = { Text(stringResource(R.string.home_shortcut_address)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(
                    name,
                    { name = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.home_shortcut_name)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    sign,
                    { text -> if (text.codePointCount(0, text.length) <= MAXIMUM_SIGN_LENGTH) sign = text },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.home_shortcut_sign)) },
                    singleLine = true,
                )
                if (sign.isNotBlank()) ToneRow(tone) { tone = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { result?.let(onSave) }, modifier = Modifier.testTag("shortcut_save"), enabled = result != null) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

const val MAXIMUM_SHORTCUTS = 12

/** An emoji can consist of several characters. */
private const val MAXIMUM_SIGN_LENGTH = 7
