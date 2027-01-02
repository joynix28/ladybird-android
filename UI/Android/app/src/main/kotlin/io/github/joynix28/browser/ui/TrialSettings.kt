// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import io.github.joynix28.browser.R
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Painting

/** What works for some and not yet for all, each with a switch of its own. */
@Composable
fun TrialSettings(settings: BrowserSettings, actions: SettingsActions) = ListPage(stringResource(R.string.settings_trials), actions::goBack) {
    item { PageNote(stringResource(R.string.trials_text)) }
    item {
        SwitchRow(
            stringResource(R.string.trial_painting),
            settings.painting != Painting.Processor,
            { isOn ->
                actions.change { it.copy(painting = if (isOn) Painting.Trying else Painting.Processor) }
                if (isOn) actions.leave()
            },
            Modifier.testTag("trial_painting"),
            icon = R.drawable.ic_waves,
            detail = stringResource(R.string.trial_painting_text),
        )
    }
    item {
        SwitchRow(
            stringResource(R.string.trial_catalogue),
            settings.hasExtensionCatalogue,
            { isOn -> actions.change { it.copy(hasExtensionCatalogue = isOn) } },
            Modifier.testTag("trial_catalogue"),
            icon = R.drawable.ic_extension,
            detail = stringResource(R.string.trial_catalogue_text),
        )
    }
}
