// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.engine.ExtensionButton
import io.github.joynix28.browser.engine.ExtensionRights
import io.github.joynix28.browser.engine.InstalledExtension
import io.github.joynix28.browser.engine.PngImage
import io.github.joynix28.browser.extensions.BundledExtension
import io.github.joynix28.browser.settings.BrowserSettings
import kotlinx.coroutines.flow.stateIn

/** The extensions that are there, each with a switch. */
@Composable
fun ExtensionsScreen(browser: Browser, settings: BrowserSettings, onOpen: (String) -> Unit, onFind: () -> Unit, onBack: () -> Unit) {
    val extensions = browser.extensions
    val installed by extensions.installed.collectAsStateWithLifecycle()
    val buttons by extensions.buttons.collectAsStateWithLifecycle()
    val notice by extensions.notice.collectAsStateWithLifecycle()
    val isDark = MaterialTheme.colorScheme.surface.luminance() < DARK
    val pickPackage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) extensions.installFrom(file)
    }

    ListPage(stringResource(R.string.extensions), onBack, Modifier.testTag("extensions")) {
        val all = installed.orEmpty()
        items(all, key = InstalledExtension::id) { extension ->
            ExtensionRow(
                extension,
                buttons.find { it.id == extension.id }?.stateIn(null)?.icon(isDark),
                { isOn -> extensions.setEnabled(extension.id, isOn) },
                { onOpen(extension.id) },
            )
        }
        if (installed != null) {
            items(BundledExtension.entries.filter { bundled -> all.none { it.id == bundled.id } }, key = { it.name }) { extension ->
                ChoiceRow(extension.title, icon = R.drawable.ic_add, detail = stringResource(R.string.extension_put_back)) {
                    extensions.putBack(extension)
                }
            }
        }
        gap()
        if (settings.hasExtensionCatalogue) {
            item {
                ChoiceRow(
                    stringResource(R.string.catalogue),
                    Modifier.testTag("extensions_find"),
                    R.drawable.ic_search,
                    detail = stringResource(R.string.catalogue_text),
                    onClick = onFind,
                )
            }
        }
        item {
            ChoiceRow(stringResource(R.string.extension_add), icon = R.drawable.ic_file_open, detail = stringResource(R.string.extension_add_text)) {
                pickPackage.launch(PACKAGE_TYPES)
            }
        }
    }
    notice?.let { (title, text) ->
        AlertDialog(
            onDismissRequest = extensions::forgetNotice,
            confirmButton = { TextButton(extensions::forgetNotice) { Text(stringResource(R.string.action_ok)) } },
            title = { Text(title.ifEmpty { stringResource(R.string.extensions) }) },
            text = { Text(text) },
        )
    }
}

private val PACKAGE_TYPES = arrayOf("application/x-xpinstall", "application/zip", "application/octet-stream")

/** One of the extensions that the browser comes with, with its name alone. */
@Composable
fun BlockerRow(extension: InstalledExtension, onChange: (Boolean) -> Unit, onOpen: () -> Unit) = ChoiceRow(
    extension.name,
    Modifier.testTag("blocker_${extension.id}"),
    trailing = { Switch(extension.isEnabled, onChange) },
    onClick = onOpen,
)

@Composable
private fun ExtensionRow(extension: InstalledExtension, icon: PngImage?, onChange: (Boolean) -> Unit, onOpen: () -> Unit) = ChoiceRow(
    extension.name,
    Modifier.testTag("extension_${extension.id}"),
    detail = extension.error?.takeIf { extension.isEnabled && !extension.isRunning } ?: stringResource(R.string.version, extension.version),
    leading = { ExtensionIcon(icon, 24.dp) },
    trailing = { Switch(extension.isEnabled, onChange) },
    onClick = onOpen,
)

/** The button of an extension for the page in a view, such as to see what was blocked there. */
@Composable
fun ExtensionButtonRow(extension: ExtensionButton, viewId: Long?, onPress: () -> Unit) {
    val button = extension.stateIn(viewId)
    ChoiceRow(
        extension.name,
        Modifier.testTag("extension_button_${extension.id}"),
        isEnabled = button.isEnabled,
        leading = { ExtensionIcon(button.icon(MaterialTheme.colorScheme.surface.luminance() < DARK), 28.dp) },
        trailing = if (button.badge.isNotEmpty()) {
            {
                Text(
                    button.badge,
                    Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        } else {
            null
        },
        onClick = onPress,
    )
}

private const val DARK = 0.5f

/** The icon that an extension gave its button, or that of extensions if it has none. */
@Composable
fun ExtensionIcon(icon: PngImage?, size: Dp) {
    val bitmap = remember(icon) { icon?.bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap() }
    if (bitmap != null) Image(bitmap, null, Modifier.size(size)) else BrowserIcon(R.drawable.ic_extension, null, Modifier.size(size))
}

/** What an extension may do, and where it may do it. */
@Composable
fun ExtensionScreen(browser: Browser, id: String, actions: SettingsActions) {
    val extensions = browser.extensions
    val installed by extensions.installed.collectAsStateWithLifecycle()
    val extension = installed?.find { it.id == id }
    val bundled = BundledExtension.of(id)
    var isAskingToRemove by rememberSaveable { mutableStateOf(false) }

    ListPage(extension?.name ?: bundled?.title ?: stringResource(R.string.extensions), actions::goBack, Modifier.testTag("extension")) {
        if (extension == null) return@ListPage
        item {
            SwitchRow(
                stringResource(R.string.extension_enabled),
                extension.isEnabled,
                { isOn -> extensions.setEnabled(id, isOn) },
                detail = extension.error ?: stringResource(R.string.version, extension.version),
            )
        }
        item {
            SwitchRow(
                stringResource(R.string.extension_private),
                extension.isAllowedInPrivateTabs,
                { isOn -> extensions.setAllowedInPrivateTabs(id, isOn) },
                isEnabled = extension.isEnabled,
            )
        }
        if (extension.hasOptions) {
            item {
                ChoiceRow(stringResource(R.string.extension_options), Modifier.testTag("extension_options"), R.drawable.ic_settings) {
                    actions.leave()
                    browser.openExtensionOptions(id)
                }
            }
        }
        title(R.string.extension_rights)
        items(extension.rights) { group -> RightsOfExtension(group) }
        if (bundled != null) {
            gap()
            item { ChoiceRow(stringResource(R.string.extension_source), icon = R.drawable.ic_script, detail = bundled.license) { actions.openUrl(bundled.source) } }
        }
        gap()
        item { ChoiceRow(stringResource(R.string.action_delete), icon = R.drawable.ic_delete) { isAskingToRemove = true } }
    }
    if (isAskingToRemove && extension != null) {
        AlertDialog(
            onDismissRequest = { isAskingToRemove = false },
            confirmButton = {
                TextButton({
                    isAskingToRemove = false
                    extensions.remove(id)
                    actions.goBack()
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton({ isAskingToRemove = false }) { Text(stringResource(R.string.action_cancel)) } },
            title = { Text(stringResource(R.string.extension_remove_question, extension.name)) },
            text = { Text(stringResource(R.string.extension_remove_text)) },
        )
    }
}

@Composable
fun RightsOfExtension(group: ExtensionRights) = Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
    if (group.heading.isNotEmpty()) Text(textOfRight(group.heading), style = MaterialTheme.typography.labelLarge)
    group.lines.forEach { line ->
        Text(
            textOfRight(line),
            Modifier.padding(vertical = 2.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
