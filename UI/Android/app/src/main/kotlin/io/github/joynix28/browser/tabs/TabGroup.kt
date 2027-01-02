// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.tabs

import androidx.compose.runtime.Immutable
import io.github.joynix28.browser.settings.Tone
import kotlinx.serialization.Serializable

/** Tabs that belong together, under a name and a color of their own. */
@Immutable
@Serializable
data class TabGroup(val id: Long, val name: String, val tone: Tone = Tone.Lagoon)
