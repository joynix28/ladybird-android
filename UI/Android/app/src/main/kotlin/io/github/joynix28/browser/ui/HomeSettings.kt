// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import io.github.joynix28.browser.Browser
import io.github.joynix28.browser.R
import io.github.joynix28.browser.pages.AddressInput
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.ButtonSize
import io.github.joynix28.browser.settings.HomeBlock
import io.github.joynix28.browser.settings.HomeLook
import io.github.joynix28.browser.settings.WaterHeight
import kotlinx.coroutines.launch

/** What a new tab shows, and where the home button leads to. */
@Composable
fun HomeSettings(browser: Browser, settings: BrowserSettings, actions: SettingsActions) {
    val scope = rememberCoroutineScope()
    val home = settings.look.home
    var editing by rememberSaveable { mutableStateOf<HomeField?>(null) }
    fun change(change: (HomeLook) -> HomeLook) = actions.change { it.copy(look = it.look.copy(home = change(it.look.home))) }
    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picture ->
        if (picture != null) scope.launch { if (browser.homePicture.use(picture)) change { it.copy(hasPicture = true) } }
    }
    ListPage(stringResource(R.string.settings_home), actions::goBack) {
        title(R.string.home_page)
        item {
            RadioRow(stringResource(R.string.home_page_lagoon), home.address.isEmpty(), { change { it.copy(address = "", opensInNewTabs = false) } })
        }
        item {
            RadioRow(
                stringResource(R.string.home_page_address),
                home.address.isNotEmpty(),
                { editing = HomeField.Address },
                Modifier.testTag("home_page_address"),
                detail = home.address.ifEmpty { stringResource(R.string.home_page_address_text) },
            )
        }
        if (home.address.isNotEmpty()) {
            item {
                SwitchRow(stringResource(R.string.home_page_new_tabs), home.opensInNewTabs, { isOn -> change { it.copy(opensInNewTabs = isOn) } })
            }
        }
        item {
            SwitchRow(
                stringResource(R.string.home_button),
                settings.look.hasHomeButton,
                { isOn -> actions.change { it.copy(look = it.look.copy(hasHomeButton = isOn)) } },
                icon = R.drawable.ic_home,
                detail = stringResource(R.string.home_button_text),
            )
        }
        title(R.string.home_water)
        item {
            Segments(WaterHeight.entries, home.water, { height -> change { it.copy(water = height) } }, { stringResource(it.label) }, { "water_${it.name}" })
        }
        item { SwitchRow(stringResource(R.string.home_greeting), home.greets, { isOn -> change { it.copy(greets = isOn) } }) }
        if (home.greets) {
            item {
                ChoiceRow(stringResource(R.string.home_name), detail = home.name.ifEmpty { stringResource(R.string.home_name_none) }) { editing = HomeField.Name }
            }
        }
        item { SwitchRow(stringResource(R.string.home_clock), home.showsClock, { isOn -> change { it.copy(showsClock = isOn) } }) }
        item {
            ChoiceRow(stringResource(R.string.home_picture_choose), icon = R.drawable.ic_image) {
                pickPicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }
        if (home.hasPicture) {
            item {
                ChoiceRow(stringResource(R.string.home_picture_remove), icon = R.drawable.ic_delete) { change { it.copy(hasPicture = false) } }
            }
        }
        title(R.string.home_sites)
        item {
            Segments(ButtonSize.entries, home.siteSize, { size -> change { it.copy(siteSize = size) } }, { stringResource(it.label) }, { "sites_${it.name}" })
        }
        item { SwitchRow(stringResource(R.string.home_site_names), home.showsSiteNames, { isOn -> change { it.copy(showsSiteNames = isOn) } }) }
        title(R.string.home_shore)
        // Those that are not shown come last, so that one that is switched on shows up at the end.
        items(home.blocks + (HomeBlock.entries - home.blocks.toSet()), key = { it.name }) { block ->
            OrderedSwitch(stringResource(block.label), block, home.blocks, { blocks -> change { it.copy(blocks = blocks) } }, "home_${block.name}")
        }
    }
    when (editing) {
        HomeField.Address -> TextDialog(
            title = stringResource(R.string.home_page_address),
            label = stringResource(R.string.home_shortcut_address),
            initialText = home.address,
            keyboardType = KeyboardType.Uri,
            isValid = { AddressInput.parse(it) is AddressInput.Address },
            onDismiss = { editing = null },
            onSave = { text ->
                (AddressInput.parse(text) as? AddressInput.Address)?.let { input -> change { it.copy(address = input.url) } }
                editing = null
            },
        )
        HomeField.Name -> TextDialog(
            title = stringResource(R.string.home_name),
            label = stringResource(R.string.welcome_name_text),
            initialText = home.name,
            isValid = { true },
            onDismiss = { editing = null },
            onSave = { text ->
                change { it.copy(name = text.trim()) }
                editing = null
            },
        )
        null -> {}
    }
}

private enum class HomeField { Address, Name }

@get:StringRes
val WaterHeight.label: Int
    get() = when (this) {
        WaterHeight.Low -> R.string.home_water_low
        WaterHeight.Half -> R.string.home_water_half
        WaterHeight.Full -> R.string.home_water_full
    }

@get:StringRes
val HomeBlock.label: Int
    get() = when (this) {
        HomeBlock.Shortcuts -> R.string.home_shortcuts
        HomeBlock.Library -> R.string.home_library_row
        HomeBlock.LastPage -> R.string.home_last_page
        HomeBlock.Bookmarks -> R.string.bookmarks
        HomeBlock.History -> R.string.history
    }
